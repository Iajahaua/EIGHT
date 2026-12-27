use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use crate::net::AppHttpClient;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TrailerStreamResult {
    pub stream_url: String,
    pub mime_type: String,
    pub quality_label: String,
    pub audio_url: Option<String>,
}

const INNERTUBE_PLAYER_URL: &str = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false";

struct ClientProfile {
    name: &'static str,
    version: &'static str,
    ua: &'static str,
    extra_client_json: &'static str,
}

const PROFILES: &[ClientProfile] = &[
    ClientProfile {
        name: "IOS",
        version: "19.29.1",
        ua: "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X;)",
        extra_client_json: r#"{"deviceModel":"iPhone16,2","osName":"iOS","osVersion":"17.5.1.21F90"}"#,
    },
    ClientProfile {
        name: "ANDROID",
        version: "19.29.37",
        ua: "com.google.android.youtube/19.29.37 (Linux; U; Android 14) gzip",
        extra_client_json: r#"{"androidSdkVersion":34,"osName":"Android","osVersion":"14"}"#,
    },
    ClientProfile {
        name: "MWEB",
        version: "2.20240726.00.00",
        ua: "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36",
        extra_client_json: "{}",
    },
];

pub async fn resolve_youtube_trailer_stream(
    http: &AppHttpClient,
    video_key: &str,
) -> Result<TrailerStreamResult, String> {
    let clean_key = video_key.trim();
    if clean_key.is_empty() || !clean_key.chars().all(|c| c.is_ascii_alphanumeric() || c == '_' || c == '-') {
        return Err("Invalid YouTube key".to_string());
    }

    for prof in PROFILES {
        let extra: Value = serde_json::from_str(prof.extra_client_json).unwrap_or_else(|_| json!({}));
        let mut client_obj = serde_json::Map::new();
        client_obj.insert("clientName".into(), json!(prof.name));
        client_obj.insert("clientVersion".into(), json!(prof.version));
        client_obj.insert("hl".into(), json!("en"));
        client_obj.insert("gl".into(), json!("US"));
        if let Some(map) = extra.as_object() {
            for (k, v) in map {
                client_obj.insert(k.clone(), v.clone());
            }
        }

        let body = json!({
            "videoId": clean_key,
            "context": {
                "client": Value::Object(client_obj),
            },
            "playbackContext": {
                "contentPlaybackContext": {
                    "html5Preference": "HTML5_PREF_WANTS"
                }
            },
            "contentCheckOk": true,
            "racyCheckOk": true
        });

        let Ok(resp) = http
            .client
            .post(INNERTUBE_PLAYER_URL)
            .header("User-Agent", prof.ua)
            .header("Content-Type", "application/json")
            .json(&body)
            .send()
            .await
        else {
            continue;
        };
        if !resp.status().is_success() {
            continue;
        }
        let Ok(json) = resp.json::<Value>().await else {
            continue;
        };

        // Prefer combined progressive mp4 formats from streamingData.formats
        if let Some(formats) = json.pointer("/streamingData/formats").and_then(|f| f.as_array()) {
            let best = formats
                .iter()
                .filter_map(|f| {
                    let url = f.get("url").and_then(|u| u.as_str())?;
                    let mime = f.get("mimeType").and_then(|m| m.as_str()).unwrap_or("video/mp4");
                    let height = f.get("height").and_then(|h| h.as_u64()).unwrap_or(0);
                    let label = f.get("qualityLabel").and_then(|q| q.as_str()).unwrap_or("HD");
                    Some((height, url.to_string(), mime.to_string(), label.to_string()))
                })
                .filter(|(_, _, mime, _)| mime.contains("video/mp4") || mime.contains("avc1") || mime.contains("mp4"))
                .max_by_key(|(h, _, _, _)| *h);

            if let Some((_, stream_url, mime_type, quality_label)) = best {
                return Ok(TrailerStreamResult {
                    stream_url,
                    mime_type,
                    quality_label,
                    audio_url: None,
                });
            }
        }

        // Fallback to adaptiveFormats (separate best MP4 video + best MP4 audio)
        if let Some(adaptive) = json.pointer("/streamingData/adaptiveFormats").and_then(|f| f.as_array()) {
            let best_video = adaptive
                .iter()
                .filter_map(|f| {
                    let url = f.get("url").and_then(|u| u.as_str())?;
                    let mime = f.get("mimeType").and_then(|m| m.as_str()).unwrap_or("");
                    if !mime.starts_with("video/mp4") {
                        return None;
                    }
                    let height = f.get("height").and_then(|h| h.as_u64()).unwrap_or(0);
                    let label = f.get("qualityLabel").and_then(|q| q.as_str()).unwrap_or("HD");
                    Some((height, url.to_string(), mime.to_string(), label.to_string()))
                })
                .filter(|(h, _, _, _)| *h <= 1080)
                .max_by_key(|(h, _, _, _)| *h);
            let best_audio = adaptive
                .iter()
                .filter_map(|f| {
                    let url = f.get("url").and_then(|u| u.as_str())?;
                    let mime = f.get("mimeType").and_then(|m| m.as_str()).unwrap_or("");
                    if !mime.starts_with("audio/mp4") {
                        return None;
                    }
                    let bitrate = f.get("bitrate").and_then(|b| b.as_u64()).unwrap_or(0);
                    Some((bitrate, url.to_string()))
                })
                .max_by_key(|(b, _)| *b)
                .map(|(_, u)| u);
            if let Some((_, stream_url, mime_type, quality_label)) = best_video {
                return Ok(TrailerStreamResult {
                    stream_url,
                    mime_type,
                    quality_label,
                    audio_url: best_audio,
                });
            }
        }

        // Fallback to HLS manifest URL if IOS returned hlsManifestUrl
        if let Some(hls_url) = json.pointer("/streamingData/hlsManifestUrl").and_then(|u| u.as_str()) {
            return Ok(TrailerStreamResult {
                stream_url: hls_url.to_string(),
                mime_type: "application/x-mpegURL".to_string(),
                quality_label: "Auto HLS".to_string(),
                audio_url: None,
            });
        }
    }

    Err("Unable to extract direct trailer stream from YouTube InnerTube".to_string())
}
