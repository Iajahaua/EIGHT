use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::collections::HashMap;

pub const OFFICIAL_EUTHOPIAR_REPO_URL: &str =
    "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json";
pub const ALL_IN_ONE_REPO_URL: &str =
    "https://raw.githubusercontent.com/NuvioPlugin/All-in-One-Nuvio/refs/heads/main/manifest.json";
pub const SECONDARY_REPO_URL: &str =
    "https://raw.githubusercontent.com/yoruix/nuvio-providers/refs/heads/main/manifest.json";
pub const SPIDEY_REGIONAL_REPO_URL: &str =
    "https://raw.githubusercontent.com/Abinanthankv/NuvioRepo/refs/heads/master/manifest.json";

pub const CURATED_DEFAULT_REPOS: &[&str] = &[
    OFFICIAL_EUTHOPIAR_REPO_URL,
    ALL_IN_ONE_REPO_URL,
    SECONDARY_REPO_URL,
    SPIDEY_REGIONAL_REPO_URL,
];

pub const CURATED_REPOS_VERSION: i64 = 4;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct JsRepoManifest {
    pub name: String,
    #[serde(default = "default_version")]
    pub version: String,
    pub description: Option<String>,
    pub author: Option<String>,
    #[serde(default)]
    pub scrapers: Vec<JsScraperMeta>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct JsScraperMeta {
    pub id: String,
    pub name: String,
    pub description: Option<String>,
    #[serde(default = "default_version")]
    pub version: String,
    pub filename: String,
    #[serde(default = "default_types")]
    pub supported_types: Vec<String>,
    #[serde(default = "default_true")]
    pub enabled: bool,
    #[serde(default)]
    pub has_settings: bool,
    pub logo: Option<String>,
    pub content_language: Option<Vec<String>>,
    pub formats: Option<Vec<String>>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PluginScraper {
    pub id: String,
    pub repository_url: String,
    pub repo_id: String,
    pub name: String,
    pub description: String,
    pub version: String,
    pub filename: String,
    pub supported_types: Vec<String>,
    pub enabled: bool,
    pub has_settings: bool,
    pub logo: Option<String>,
    pub code: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct StreamSubtitle {
    pub url: String,
    #[serde(default, alias = "language")]
    pub lang: String,
    #[serde(default, alias = "name")]
    pub label: Option<String>,
    #[serde(default)]
    pub headers: HashMap<String, String>,
    #[serde(default)]
    pub mime_type: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct StreamSource {
    pub name: String,
    #[serde(default)]
    pub title: String,
    pub url: String,
    pub quality: Option<String>,
    pub size: Option<String>,
    #[serde(default)]
    pub headers: HashMap<String, String>,
    #[serde(default)]
    pub subtitles: Vec<StreamSubtitle>,
    pub provider_id: Option<String>,
    #[serde(default)]
    pub is_torrent: bool,
    pub seeders: Option<u32>,
    pub info_hash: Option<String>,
    #[serde(default)]
    pub file_idx: Option<usize>,
    #[serde(default)]
    pub trackers: Vec<String>,
    #[serde(default)]
    pub language: Option<String>,
    #[serde(default)]
    pub stream_type: Option<String>,
    #[serde(default)]
    pub hdr_type: Option<String>,
    #[serde(default)]
    pub codec: Option<String>,
    #[serde(default)]
    pub audio_format: Option<String>,
}

fn json_val_to_opt_string(v: Option<&serde_json::Value>) -> Option<String> {
    match v? {
        serde_json::Value::String(s) => {
            let trimmed = s.trim();
            if trimmed.is_empty() { None } else { Some(trimmed.to_string()) }
        }
        serde_json::Value::Number(n) => Some(n.to_string()),
        _ => None,
    }
}

fn insert_json_headers(map: &mut HashMap<String, String>, v: Option<&serde_json::Value>) {
    if let Some(hobj) = v.and_then(|x| x.as_object()) {
        for (k, val) in hobj {
            let clean = match val {
                serde_json::Value::String(s) => Some(s.clone()),
                serde_json::Value::Number(n) => Some(n.to_string()),
                serde_json::Value::Bool(b) => Some(b.to_string()),
                _ => None,
            };
            if let Some(sv) = clean {
                if !sv.is_empty() {
                    map.insert(k.clone(), sv);
                }
            }
        }
    }
}

fn seeder_regex() -> &'static regex::Regex {
    static RE: std::sync::OnceLock<regex::Regex> = std::sync::OnceLock::new();
    RE.get_or_init(|| regex::Regex::new(r"👤\s*(\d+)").expect("seeder regex"))
}

/// Parses real-world Nuvio / BYNGE `.js` plugin return values tolerantly:
/// supports arrays `[...]`, `{ streams: [...] }`, `{ results: [...] }`, `{ data: [...] }`, or single objects,
/// aliases (`streamUrl`/`link`/`file`/`externalUrl`/`magnet`), `behaviorHints.proxyHeaders`, `cookie`,
/// `subtitles`/`tracks`/`captions`, `fileIdx`, and `infoHash` magnet synthesis.
pub fn parse_streams_payload(raw_json: &str, default_provider_name: &str) -> Vec<StreamSource> {
    let Ok(root) = serde_json::from_str::<serde_json::Value>(raw_json) else {
        return Vec::new();
    };
    let single_vec: Vec<serde_json::Value>;
    let arr: &[serde_json::Value] = if let Some(list) = root.as_array() {
        list.as_slice()
    } else if let Some(list) = root
        .get("streams")
        .or_else(|| root.get("results"))
        .or_else(|| root.get("data"))
        .and_then(|v| v.as_array())
    {
        list.as_slice()
    } else if root.is_object() {
        single_vec = vec![root];
        single_vec.as_slice()
    } else {
        return Vec::new();
    };

    arr.iter()
        .filter_map(|item| {
            let obj = item.as_object()?;
            let mut nested_headers = HashMap::new();

            let mut url = if let Some(u_obj) = obj.get("url").and_then(|v| v.as_object()) {
                insert_json_headers(&mut nested_headers, u_obj.get("headers"));
                if let Some(ck) = json_val_to_opt_string(u_obj.get("cookie")) {
                    nested_headers.entry("Cookie".to_string()).or_insert(ck);
                }
                json_val_to_opt_string(
                    u_obj
                        .get("url")
                        .or_else(|| u_obj.get("link"))
                        .or_else(|| u_obj.get("file"))
                        .or_else(|| u_obj.get("streamUrl")),
                )
                .unwrap_or_default()
            } else {
                json_val_to_opt_string(
                    obj.get("url")
                        .or_else(|| obj.get("streamUrl"))
                        .or_else(|| obj.get("link"))
                        .or_else(|| obj.get("file"))
                        .or_else(|| obj.get("externalUrl"))
                        .or_else(|| obj.get("magnet"))
                        .or_else(|| obj.get("stream")),
                )
                .or_else(|| {
                    json_val_to_opt_string(
                        item.pointer("/clientResolve/magnetUri")
                            .or_else(|| item.pointer("/clientResolve/magnet")),
                    )
                })
                .unwrap_or_default()
            };

            let info_hash = json_val_to_opt_string(
                obj.get("infoHash")
                    .or_else(|| item.pointer("/clientResolve/infoHash")),
            );
            if url.is_empty() {
                if let Some(ref ih) = info_hash {
                    url = format!("magnet:?xt=urn:btih:{ih}");
                }
            }
            if url.is_empty() && info_hash.is_none() {
                return None;
            }

            let server = json_val_to_opt_string(obj.get("server"));
            let sub_server = json_val_to_opt_string(obj.get("subServer"));
            let combined_server = match (server, sub_server) {
                (Some(s), Some(sub)) if !sub.eq_ignore_ascii_case(&s) => Some(format!("{s} · {sub}")),
                (Some(s), _) => Some(s),
                (None, Some(sub)) => Some(sub),
                _ => None,
            };
            let name = combined_server
                .or_else(|| json_val_to_opt_string(obj.get("name")))
                .or_else(|| json_val_to_opt_string(obj.get("provider")))
                .unwrap_or_else(|| default_provider_name.to_string());

            let title = json_val_to_opt_string(obj.get("title"))
                .or_else(|| json_val_to_opt_string(obj.get("rawTitle")))
                .or_else(|| json_val_to_opt_string(obj.get("description")))
                .unwrap_or_else(|| name.clone());

            let quality = json_val_to_opt_string(
                obj.get("quality")
                    .or_else(|| obj.get("resolution"))
                    .or_else(|| obj.get("res")),
            );
            let size = json_val_to_opt_string(obj.get("size").or_else(|| obj.get("fileSize")));

            let mut headers = nested_headers;
            insert_json_headers(&mut headers, obj.get("headers"));
            insert_json_headers(&mut headers, item.pointer("/behaviorHints/proxyHeaders/request"));
            insert_json_headers(&mut headers, item.pointer("/behaviorHints/proxyHeaders/headers"));
            if let Some(ck) = json_val_to_opt_string(obj.get("cookie")) {
                headers.entry("Cookie".to_string()).or_insert(ck);
            }

            let mut subtitles = Vec::new();
            let sub_arr = obj
                .get("subtitles")
                .or_else(|| obj.get("tracks"))
                .or_else(|| obj.get("captions"))
                .and_then(|v| v.as_array());
            if let Some(subs) = sub_arr {
                for sub in subs {
                    if let Some(sub_obj) = sub.as_object() {
                        if let Some(sub_url) = json_val_to_opt_string(
                            sub_obj
                                .get("url")
                                .or_else(|| sub_obj.get("file"))
                                .or_else(|| sub_obj.get("src"))
                                .or_else(|| sub_obj.get("link")),
                        ) {
                            let lang = json_val_to_opt_string(
                                sub_obj.get("lang").or_else(|| sub_obj.get("language")),
                            )
                            .unwrap_or_else(|| "und".into());
                            let label = json_val_to_opt_string(
                                sub_obj
                                    .get("label")
                                    .or_else(|| sub_obj.get("name"))
                                    .or_else(|| sub_obj.get("title")),
                            );
                            let mut sub_hdrs = HashMap::new();
                            insert_json_headers(&mut sub_hdrs, sub_obj.get("headers"));
                            let mime_type = json_val_to_opt_string(
                                sub_obj.get("mimeType").or_else(|| sub_obj.get("type")),
                            );
                            subtitles.push(StreamSubtitle {
                                url: sub_url,
                                lang,
                                label,
                                headers: sub_hdrs,
                                mime_type,
                            });
                        }
                    }
                }
            }

            let url_lower = url.to_ascii_lowercase();
            let is_torrent = obj
                .get("isTorrent")
                .and_then(|v| v.as_bool())
                .unwrap_or(false)
                || url_lower.starts_with("magnet:")
                || url_lower.starts_with("torrent:")
                || info_hash.is_some();

            let seeders = obj
                .get("seeders")
                .and_then(|v| v.as_u64().or_else(|| v.as_str().and_then(|s| s.trim().parse().ok())))
                .map(|n| n as u32)
                .or_else(|| {
                    seeder_regex()
                        .captures(&title)
                        .and_then(|c| c.get(1))
                        .and_then(|m| m.as_str().parse::<u32>().ok())
                });

            let file_idx = obj
                .get("fileIdx")
                .or_else(|| obj.get("fileIndex"))
                .and_then(|v| v.as_u64())
                .map(|n| n as usize);

            let trackers = obj
                .get("sources")
                .or_else(|| obj.get("trackers"))
                .and_then(|v| v.as_array())
                .map(|a| a.iter().filter_map(|x| x.as_str().map(String::from)).collect())
                .unwrap_or_default();

            Some(StreamSource {
                name,
                title,
                url,
                quality,
                size,
                headers,
                subtitles,
                provider_id: json_val_to_opt_string(obj.get("providerId"))
                    .or_else(|| Some(default_provider_name.to_string())),
                is_torrent,
                seeders,
                info_hash,
                file_idx,
                trackers,
                language: json_val_to_opt_string(obj.get("language")),
                stream_type: json_val_to_opt_string(obj.get("type").or_else(|| obj.get("format"))),
                hdr_type: json_val_to_opt_string(obj.get("hdrType")),
                codec: json_val_to_opt_string(obj.get("codec")),
                audio_format: json_val_to_opt_string(obj.get("audioFormat")),
            })
        })
        .collect()
}

pub fn compute_canonical_repo_id(repo_url: &str) -> String {
    let trimmed = repo_url.trim();
    if trimmed.is_empty() || trimmed.eq_ignore_ascii_case("local") {
        return "local".into();
    }
    let mut hasher = Sha256::new();
    hasher.update(trimmed.as_bytes());
    let digest = hasher.finalize();
    let hex_part: String = digest.iter().take(16).map(|b| format!("{b:02x}")).collect();
    format!("repo_{hex_part}")
}

/// Strictly validates whether `repo_url` is the exact official Euthopiar plugin repository URL
/// over HTTPS with no spoofed host/path substrings, credentials, or non-standard ports.
pub fn is_official_euthopiar_repo(repo_url: &str) -> bool {
    let Ok(parsed) = reqwest::Url::parse(repo_url.trim()) else {
        return false;
    };
    if parsed.scheme() != "https" {
        return false;
    }
    if !parsed.username().is_empty() || parsed.password().is_some() {
        return false;
    }
    if parsed.port().is_some() && parsed.port() != Some(443) {
        return false;
    }
    let Some(host) = parsed.host_str() else {
        return false;
    };
    if !host.eq_ignore_ascii_case("raw.githubusercontent.com") {
        return false;
    }
    let path = parsed.path();
    let lower_path = path.to_ascii_lowercase();
    if path.contains('\\')
        || lower_path.contains("%2e")
        || lower_path.contains("%2f")
        || lower_path.contains("%5c")
    {
        return false;
    }
    lower_path == "/thearcreactorguy/plugins/main/manifest.json"
        || lower_path == "/thearcreactorguy/plugins/refs/heads/main/manifest.json"
}

fn default_version() -> String {
    "1.0.0".into()
}
fn default_types() -> Vec<String> {
    vec!["movie".into(), "tv".into()]
}
fn default_true() -> bool {
    true
}
