use serde::{Deserialize, Serialize};
use crate::net::AppHttpClient;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct ResolvedDebridStream {
    pub url: String,
    pub filename: String,
    pub provider: String,
}

#[derive(Deserialize)]
struct RdTorrentFile {
    id: u64,
    #[serde(default)]
    path: String,
    #[serde(default)]
    bytes: u64,
    #[serde(default)]
    selected: u8,
}

#[derive(Deserialize)]
struct RdTorrentInfo {
    #[serde(default)]
    links: Vec<String>,
    #[serde(default)]
    files: Vec<RdTorrentFile>,
    #[serde(default)]
    status: String,
}

#[derive(Deserialize)]
struct RdUnrestrictResp {
    download: Option<String>,
    filename: Option<String>,
    error: Option<String>,
}

pub fn parse_rd_unrestrict(raw: &str) -> Result<ResolvedDebridStream, String> {
    let parsed: RdUnrestrictResp = serde_json::from_str(raw).map_err(|e| e.to_string())?;
    let url = parsed.download.ok_or_else(|| {
        parsed
            .error
            .unwrap_or_else(|| "Missing download URL in Real-Debrid response".into())
    })?;
    Ok(ResolvedDebridStream {
        url,
        filename: parsed.filename.unwrap_or_else(|| "video.mp4".into()),
        provider: "real_debrid".into(),
    })
}

pub async fn resolve_magnet(
    http: &AppHttpClient,
    api_key: &str,
    magnet_uri: &str,
    season: Option<u32>,
    episode: Option<u32>,
    file_idx: Option<usize>,
) -> Result<ResolvedDebridStream, String> {
    let auth = format!("Bearer {}", api_key.trim());
    let add_resp = http
        .client
        .post("https://api.real-debrid.com/rest/1.0/torrents/addMagnet")
        .header("Authorization", &auth)
        .form(&[("magnet", magnet_uri)])
        .send()
        .await
        .map_err(|e| e.to_string())?;

    if !add_resp.status().is_success() {
        return Err(format!("Real-Debrid addMagnet failed: {}", add_resp.status()));
    }
    let add_json: serde_json::Value = add_resp.json().await.map_err(|e| e.to_string())?;
    let torrent_id = add_json
        .get("id")
        .and_then(|v| v.as_str())
        .ok_or("Missing torrent id")?;

    // Fetch torrent file list first so season packs select exact episode file
    let mut selected_arg = "all".to_string();
    if let Ok(pre_resp) = http
        .client
        .get(&format!("https://api.real-debrid.com/rest/1.0/torrents/info/{torrent_id}"))
        .header("Authorization", &auth)
        .send()
        .await
    {
        if pre_resp.status().is_success() {
            if let Ok(pre_info) = pre_resp.json::<RdTorrentInfo>().await {
                let video_files: Vec<&RdTorrentFile> = pre_info
                    .files
                    .iter()
                    .filter(|f| {
                        let low = f.path.to_lowercase();
                        low.ends_with(".mkv") || low.ends_with(".mp4") || low.ends_with(".avi") || low.ends_with(".webm")
                    })
                    .collect();
                let matched = file_idx
                    .and_then(|idx| pre_info.files.get(idx))
                    .or_else(|| {
                        if let (Some(s), Some(e)) = (season, episode) {
                            video_files
                                .iter()
                                .copied()
                                .filter(|f| super::matches_episode_name(&f.path, s, e))
                                .max_by_key(|f| f.bytes)
                        } else {
                            None
                        }
                    })
                    .or_else(|| video_files.iter().copied().max_by_key(|f| f.bytes));
                if let Some(target_file) = matched {
                    selected_arg = target_file.id.to_string();
                }
            }
        }
    }

    let sel_resp = http
        .client
        .post(&format!("https://api.real-debrid.com/rest/1.0/torrents/selectFiles/{torrent_id}"))
        .header("Authorization", &auth)
        .form(&[("files", selected_arg.as_str())])
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !sel_resp.status().is_success() && selected_arg != "all" {
        let _ = http
            .client
            .post(&format!("https://api.real-debrid.com/rest/1.0/torrents/selectFiles/{torrent_id}"))
            .header("Authorization", &auth)
            .form(&[("files", "all")])
            .send()
            .await;
    }

    for _ in 0..8 {
        let info_resp = http
            .client
            .get(&format!("https://api.real-debrid.com/rest/1.0/torrents/info/{torrent_id}"))
            .header("Authorization", &auth)
            .send()
            .await
            .map_err(|e| e.to_string())?;
        if !info_resp.status().is_success() {
            return Err(format!("Real-Debrid info HTTP {}", info_resp.status()));
        }
        let info: RdTorrentInfo = info_resp.json().await.map_err(|e| e.to_string())?;
        if !info.links.is_empty() {
            let link_idx = if info.links.len() == 1 {
                0
            } else {
                let selected_files: Vec<&RdTorrentFile> = info.files.iter().filter(|f| f.selected == 1).collect();
                selected_files
                    .iter()
                    .position(|f| {
                        if let (Some(s), Some(e)) = (season, episode) {
                            super::matches_episode_name(&f.path, s, e)
                        } else {
                            false
                        }
                    })
                    .filter(|&i| i < info.links.len())
                    .unwrap_or(0)
            };
            if let Some(link) = info.links.get(link_idx).or_else(|| info.links.first()) {
                let unrestrict_resp = http
                    .client
                    .post("https://api.real-debrid.com/rest/1.0/unrestrict/link")
                    .header("Authorization", &auth)
                    .form(&[("link", link.as_str())])
                    .send()
                    .await
                    .map_err(|e| e.to_string())?;
                if !unrestrict_resp.status().is_success() {
                    return Err(format!("Real-Debrid unrestrict HTTP {}", unrestrict_resp.status()));
                }
                let unrestrict_raw = unrestrict_resp.text().await.map_err(|e| e.to_string())?;
                return parse_rd_unrestrict(&unrestrict_raw);
            }
        }
        if info.status == "error" || info.status == "dead" {
            return Err(format!("Real-Debrid torrent error: {}", info.status));
        }
        tokio::time::sleep(std::time::Duration::from_millis(800)).await;
    }

    Err("Real-Debrid torrent is not instantaneously cached yet".into())
}
