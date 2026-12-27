pub mod tests;

use dashmap::DashMap;
use librqbit::{AddTorrent, AddTorrentOptions, ManagedTorrent, Session};
use serde::Serialize;
use std::collections::HashSet;
use std::path::PathBuf;
use std::sync::Arc;
use tauri::State;
use tokio::sync::OnceCell;

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct P2pStreamHandle {
    pub torrent_id: usize,
    pub info_hash: String,
    pub file_idx: usize,
    pub file_name: String,
    pub total_bytes: u64,
    pub local_stream_url: String,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct P2pStats {
    pub torrent_id: usize,
    pub downloaded_bytes: u64,
    pub total_bytes: u64,
    pub download_kbps: f64,
    pub upload_kbps: f64,
    pub live_peers: u32,
    pub buffer_percent: f64,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum ByteRangeResult {
    Satisfied { start: u64, end: u64 },
    Unsatisfiable,
}

/// Parses HTTP `Range: bytes=...` headers cleanly against `total_len`, clamping end-of-file
/// and returning `Unsatisfiable` (HTTP 416) for requests starting at or beyond `total_len`.
pub fn parse_http_range(range_header: Option<&str>, total_len: u64) -> ByteRangeResult {
    if total_len == 0 {
        return ByteRangeResult::Unsatisfiable;
    }
    let Some(raw) = range_header else {
        return ByteRangeResult::Satisfied {
            start: 0,
            end: total_len - 1,
        };
    };
    let Some(spec) = raw.trim().strip_prefix("bytes=") else {
        return ByteRangeResult::Satisfied {
            start: 0,
            end: total_len - 1,
        };
    };
    let first = spec.split(',').next().unwrap_or("").trim();
    let Some((left, right)) = first.split_once('-') else {
        return ByteRangeResult::Unsatisfiable;
    };

    if left.is_empty() {
        let Ok(suffix) = right.parse::<u64>() else {
            return ByteRangeResult::Unsatisfiable;
        };
        if suffix == 0 {
            return ByteRangeResult::Unsatisfiable;
        }
        let start = total_len.saturating_sub(suffix);
        return ByteRangeResult::Satisfied {
            start,
            end: total_len - 1,
        };
    }

    let Ok(start) = left.parse::<u64>() else {
        return ByteRangeResult::Unsatisfiable;
    };
    if start >= total_len {
        return ByteRangeResult::Unsatisfiable;
    }

    let end = if right.is_empty() {
        total_len - 1
    } else {
        match right.parse::<u64>() {
            Ok(e) if e >= start => e.min(total_len - 1),
            _ => return ByteRangeResult::Unsatisfiable,
        }
    };

    ByteRangeResult::Satisfied { start, end }
}

#[derive(Clone)]
pub struct P2pManager {
    session: Arc<OnceCell<Arc<Session>>>,
    handles: Arc<DashMap<usize, Arc<ManagedTorrent>>>,
    cache_dir: PathBuf,
}

impl P2pManager {
    pub fn new(cache_dir: PathBuf) -> Self {
        Self {
            session: Arc::new(OnceCell::new()),
            handles: Arc::new(DashMap::new()),
            cache_dir,
        }
    }

    pub async fn get_session(&self) -> Result<Arc<Session>, String> {
        self.session
            .get_or_try_init(|| async {
                let _ = std::fs::create_dir_all(&self.cache_dir);
                Session::new(self.cache_dir.clone())
                    .await
                    .map_err(|e| format!("Failed to start librqbit P2P session: {e}"))
            })
            .await
            .cloned()
    }

fn is_video_file(name: &str) -> bool {
    let lower = name.to_lowercase();
    lower.ends_with(".mkv")
        || lower.ends_with(".mp4")
        || lower.ends_with(".m4v")
        || lower.ends_with(".webm")
        || lower.ends_with(".avi")
        || lower.ends_with(".mov")
}

fn matches_season_episode(name: &str, season: u32, episode: u32) -> bool {
    let pat = format!(r"(?i)(?:^|[^a-z0-9])(?:s0?{season}\s*e0?{episode}|{season}x0?{episode})(?:[^0-9]|$)");
    regex::Regex::new(&pat)
        .map(|re| re.is_match(name))
        .unwrap_or(false)
}

    pub async fn add_and_pick_video(
        &self,
        magnet_or_url: &str,
        local_port: u16,
        auth_token: &str,
        season: Option<u32>,
        episode: Option<u32>,
        preferred_file_idx: Option<usize>,
    ) -> Result<P2pStreamHandle, String> {
        let session = self.get_session().await?;
        let opts = AddTorrentOptions {
            overwrite: true,
            ..Default::default()
        };
        let resp = session
            .add_torrent(AddTorrent::from_url(magnet_or_url), Some(opts))
            .await
            .map_err(|e| format!("Failed to add torrent: {e}"))?;
        let handle = resp
            .into_handle()
            .ok_or_else(|| "Torrent already exists without handle".to_string())?;

        tokio::time::timeout(std::time::Duration::from_secs(30), handle.wait_until_initialized())
            .await
            .map_err(|_| "Torrent metadata initialization timed out after 30s".to_string())?
            .map_err(|e| format!("Torrent metadata failed: {e}"))?;
        let torrent_id = handle.id();
        let info_hash = handle.info_hash().as_string();
        let (file_idx, file_name, total_bytes, file_count) = handle
            .with_metadata(|meta| {
                let files: Vec<(usize, String, u64)> = meta
                    .info
                    .iter_file_details()
                    .enumerate()
                    .map(|(idx, f)| (idx, f.filename.to_string(), f.len))
                    .collect();
                let total_count = files.len();
                let picked = if let Some(pref) = preferred_file_idx {
                    files.iter().find(|(i, _, _)| *i == pref).cloned()
                } else {
                    None
                }
                .or_else(|| {
                    if let (Some(s), Some(e)) = (season, episode) {
                        files
                            .iter()
                            .filter(|(_, n, _)| Self::is_video_file(n) && Self::matches_season_episode(n, s, e))
                            .max_by_key(|(_, _, len)| *len)
                            .cloned()
                    } else {
                        None
                    }
                })
                .or_else(|| {
                    files
                        .iter()
                        .filter(|(_, n, _)| Self::is_video_file(n))
                        .max_by_key(|(_, _, len)| *len)
                        .cloned()
                })
                .or_else(|| files.into_iter().max_by_key(|(_, _, len)| *len));
                picked.map(|(idx, name, len)| (idx, name, len, total_count))
            })
            .map_err(|e| format!("Metadata unavailable: {e}"))?
            .ok_or_else(|| "No files in torrent".to_string())?;

        if file_count > 1 {
            let mut only = HashSet::new();
            only.insert(file_idx);
            let _ = session.update_only_files(&handle, &only).await;
        }

        self.handles.insert(torrent_id, Arc::clone(&handle));

        Ok(P2pStreamHandle {
            torrent_id,
            info_hash: info_hash.clone(),
            file_idx,
            file_name,
            total_bytes,
            local_stream_url: format!("http://127.0.0.1:{local_port}/torrent/{torrent_id}/{file_idx}?token={auth_token}"),
        })
    }

    pub fn get_handle(&self, torrent_id: usize) -> Option<Arc<ManagedTorrent>> {
        self.handles.get(&torrent_id).map(|h| Arc::clone(&h))
    }

    pub async fn stop_torrent(&self, torrent_id: usize) {
        if let Some((_, handle)) = self.handles.remove(&torrent_id) {
            if let Some(session) = self.session.get() {
                let _ = session.delete(handle.info_hash().into(), false).await;
            }
        }
    }

    pub async fn clear_cache_async(&self) -> Result<(), String> {
        let keys: Vec<usize> = self.handles.iter().map(|r| *r.key()).collect();
        for k in keys {
            self.stop_torrent(k).await;
        }
        self.handles.clear();
        let dir = self.cache_dir.clone();
        if dir.exists() {
            let _ = tokio::task::spawn_blocking(move || {
                let _ = std::fs::remove_dir_all(&dir);
                let _ = std::fs::create_dir_all(&dir);
            })
            .await;
        }
        Ok(())
    }
}

#[tauri::command]
pub async fn p2p_start_stream(
    p2p: State<'_, P2pManager>,
    server: State<'_, crate::net::LocalServer>,
    magnet_or_url: String,
    season: Option<u32>,
    episode: Option<u32>,
    file_idx: Option<usize>,
) -> Result<P2pStreamHandle, String> {
    p2p.add_and_pick_video(&magnet_or_url, server.port, server.auth_token(), season, episode, file_idx)
        .await
}

#[tauri::command]
pub fn p2p_get_stats(p2p: State<'_, P2pManager>, torrent_id: usize) -> Result<P2pStats, String> {
    let handle = p2p
        .get_handle(torrent_id)
        .ok_or_else(|| "Torrent handle not active".to_string())?;
    let stats = handle.stats();
    let total = stats.total_bytes.max(1);
    let dl = stats.progress_bytes;
    let pct = ((dl as f64 / total as f64) * 100.0).clamp(0.0, 100.0);
    let (dl_kbps, ul_kbps, peers) = match &stats.live {
        Some(live) => (
            live.download_speed.mbps * 125.0,
            live.upload_speed.mbps * 125.0,
            live.snapshot.peer_stats.live,
        ),
        None => (0.0, 0.0, 0),
    };
    Ok(P2pStats {
        torrent_id,
        downloaded_bytes: dl,
        total_bytes: stats.total_bytes,
        download_kbps: dl_kbps,
        upload_kbps: ul_kbps,
        live_peers: peers,
        buffer_percent: pct,
    })
}

#[tauri::command]
pub async fn p2p_clear_cache(p2p: State<'_, P2pManager>) -> Result<(), String> {
    p2p.clear_cache_async().await
}

#[tauri::command]
pub async fn p2p_stop_stream(p2p: State<'_, P2pManager>, torrent_id: usize) -> Result<(), String> {
    p2p.stop_torrent(torrent_id).await;
    Ok(())
}
