use crate::net::AppHttpClient;
use super::real_debrid::ResolvedDebridStream;

pub async fn resolve_magnet_alldebrid(
    http: &AppHttpClient,
    api_key: &str,
    magnet_uri: &str,
    season: Option<u32>,
    episode: Option<u32>,
    file_idx: Option<usize>,
) -> Result<ResolvedDebridStream, String> {
    let upload_resp = http
        .client
        .get("https://api.alldebrid.com/v4/magnet/upload")
        .query(&[("agent", "BYNGE"), ("apikey", api_key.trim()), ("magnets[]", magnet_uri)])
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !upload_resp.status().is_success() {
        return Err(format!("AllDebrid upload HTTP {}", upload_resp.status()));
    }
    let resp: serde_json::Value = upload_resp.json().await.map_err(|e| e.to_string())?;
    if resp.get("status").and_then(|v| v.as_str()) == Some("error") {
        let msg = resp.pointer("/error/message").and_then(|v| v.as_str()).unwrap_or("AllDebrid upload error");
        return Err(msg.to_string());
    }

    let id = resp
        .pointer("/data/magnets/0/id")
        .and_then(|v| v.as_i64())
        .ok_or_else(|| "AllDebrid upload failed".to_string())?;

    let mut chosen_link: Option<String> = None;
    for _ in 0..6 {
        let st_resp = http
            .client
            .get("https://api.alldebrid.com/v4/magnet/status")
            .query(&[("agent", "BYNGE"), ("apikey", api_key.trim()), ("id", &id.to_string())])
            .send()
            .await
            .map_err(|e| e.to_string())?;
        if !st_resp.status().is_success() {
            return Err(format!("AllDebrid status HTTP {}", st_resp.status()));
        }
        let status_json: serde_json::Value = st_resp.json().await.map_err(|e| e.to_string())?;
        let links_opt = status_json
            .pointer("/data/magnets/links")
            .or_else(|| status_json.pointer("/data/magnets/0/links"))
            .and_then(|v| v.as_array());
        if let Some(links) = links_opt {
            if !links.is_empty() {
                let picked = file_idx
                    .and_then(|idx| links.get(idx))
                    .or_else(|| {
                        if let (Some(s), Some(e)) = (season, episode) {
                            links.iter().find(|l| {
                                l.get("filename")
                                    .and_then(|f| f.as_str())
                                    .map(|name| super::matches_episode_name(name, s, e))
                                    .unwrap_or(false)
                            })
                        } else {
                            None
                        }
                    })
                    .or_else(|| {
                        links
                            .iter()
                            .max_by_key(|l| l.get("size").and_then(|s| s.as_u64()).unwrap_or(0))
                    })
                    .or_else(|| links.first());
                if let Some(link) = picked.and_then(|l| l.get("link")).and_then(|v| v.as_str()) {
                    chosen_link = Some(link.to_string());
                    break;
                }
            }
        }
        tokio::time::sleep(std::time::Duration::from_millis(800)).await;
    }

    let first_link = chosen_link.ok_or("AllDebrid magnet not yet cached/ready")?;
    let unlock_resp = http
        .client
        .get("https://api.alldebrid.com/v4/link/unlock")
        .query(&[("agent", "BYNGE"), ("apikey", api_key.trim()), ("link", first_link.as_str())])
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !unlock_resp.status().is_success() {
        return Err(format!("AllDebrid unlock HTTP {}", unlock_resp.status()));
    }
    let unlock_json: serde_json::Value = unlock_resp.json().await.map_err(|e| e.to_string())?;

    let url = unlock_json
        .pointer("/data/link")
        .and_then(|v| v.as_str())
        .ok_or("AllDebrid unlock failed")?
        .to_string();
    let filename = unlock_json
        .pointer("/data/filename")
        .and_then(|v| v.as_str())
        .unwrap_or("video.mkv")
        .to_string();

    Ok(ResolvedDebridStream {
        url,
        filename,
        provider: "alldebrid".into(),
    })
}

pub async fn resolve_magnet_torbox(
    http: &AppHttpClient,
    api_key: &str,
    magnet_uri: &str,
    season: Option<u32>,
    episode: Option<u32>,
    file_idx: Option<usize>,
) -> Result<ResolvedDebridStream, String> {
    let auth = format!("Bearer {}", api_key.trim());
    let create_resp = http
        .client
        .post("https://api.torbox.app/v1/api/torrents/createtorrent")
        .header("Authorization", &auth)
        .form(&[("magnet", magnet_uri)])
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !create_resp.status().is_success() {
        return Err(format!("TorBox create HTTP {}", create_resp.status()));
    }
    let create_json: serde_json::Value = create_resp.json().await.map_err(|e| e.to_string())?;
    if create_json.get("success").and_then(|v| v.as_bool()) == Some(false) {
        let msg = create_json.get("detail").and_then(|v| v.as_str()).unwrap_or("TorBox creation failed");
        return Err(msg.to_string());
    }

    let torrent_id = create_json
        .pointer("/data/torrent_id")
        .and_then(|v| v.as_i64())
        .ok_or("TorBox torrent creation failed")?;

    let mut best_file_id: i64 = 0;
    let mut best_filename = "stream.mkv".to_string();
    if let Ok(resp) = http
        .client
        .get("https://api.torbox.app/v1/api/torrents/mylist")
        .header("Authorization", &auth)
        .query(&[("id", &torrent_id.to_string())])
        .send()
        .await
    {
        if resp.status().is_success() {
            if let Ok(info_json) = resp.json::<serde_json::Value>().await {
                if let Some(files) = info_json.pointer("/data/files").and_then(|f| f.as_array()) {
                    let chosen_file = file_idx
                        .and_then(|idx| files.get(idx))
                        .or_else(|| {
                            if let (Some(s), Some(e)) = (season, episode) {
                                files
                                    .iter()
                                    .filter(|f| {
                                        f.get("short_name")
                                            .or_else(|| f.get("name"))
                                            .and_then(|v| v.as_str())
                                            .map(|n| super::matches_episode_name(n, s, e))
                                            .unwrap_or(false)
                                    })
                                    .max_by_key(|f| f.get("size").and_then(|s| s.as_u64()).unwrap_or(0))
                            } else {
                                None
                            }
                        })
                        .or_else(|| {
                            files
                                .iter()
                                .max_by_key(|f| f.get("size").and_then(|s| s.as_u64()).unwrap_or(0))
                        });
                    if let Some(f) = chosen_file {
                        if let Some(fid) = f.get("id").and_then(|v| v.as_i64()) {
                            best_file_id = fid;
                        }
                        if let Some(nm) = f.get("short_name").or_else(|| f.get("name")).and_then(|v| v.as_str()) {
                            best_filename = nm.to_string();
                        }
                    }
                }
            }
        }
    }

    let dl_resp = http
        .client
        .get("https://api.torbox.app/v1/api/torrents/requestdl")
        .header("Authorization", &auth)
        .query(&[
            ("token", api_key.trim()),
            ("torrent_id", &torrent_id.to_string()),
            ("file_id", &best_file_id.to_string()),
        ])
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !dl_resp.status().is_success() {
        return Err(format!("TorBox requestdl HTTP {}", dl_resp.status()));
    }
    let dl_json: serde_json::Value = dl_resp.json().await.map_err(|e| e.to_string())?;

    let url = dl_json
        .pointer("/data")
        .and_then(|v| v.as_str())
        .ok_or("TorBox requestdl returned no link")?
        .to_string();

    Ok(ResolvedDebridStream {
        url,
        filename: best_filename,
        provider: "torbox".into(),
    })
}
