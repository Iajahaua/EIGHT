use dashmap::DashMap;
use futures_util::StreamExt;
use rusqlite::params;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::path::{Component, Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use tauri::State;
use tokio::io::AsyncWriteExt;

use crate::db::DbPool;
use crate::net::AppHttpClient;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadItem {
    pub id: String,
    pub profile_id: String,
    pub media_id: String,
    pub title: String,
    pub episode_label: Option<String>,
    pub poster_url: Option<String>,
    pub source_url: String,
    pub local_path: String,
    pub total_bytes: u64,
    pub downloaded_bytes: u64,
    pub status: String, // QUEUED | DOWNLOADING | PAUSED | COMPLETED | FAILED
    pub error_message: Option<String>,
    pub created_at_ms: i64,
}

#[derive(Clone)]
pub struct ActiveDownload {
    pub cancel: Arc<AtomicBool>,
    pub deleting: Arc<AtomicBool>,
    pub cancel_tx: Arc<tokio::sync::watch::Sender<bool>>,
    pub finished_tx: Arc<tokio::sync::watch::Sender<bool>>,
    pub finished: Arc<AtomicBool>,
}

#[derive(Clone)]
pub struct DownloadManagerState {
    pub cancel_tokens: Arc<DashMap<String, ActiveDownload>>,
}

impl DownloadManagerState {
    pub fn new() -> Self {
        Self {
            cancel_tokens: Arc::new(DashMap::new()),
        }
    }
}

struct SlotGuard {
    tokens: Arc<DashMap<String, ActiveDownload>>,
    id: String,
    active: ActiveDownload,
}

impl Drop for SlotGuard {
    fn drop(&mut self) {
        self.tokens
            .remove_if(&self.id, |_, v| Arc::ptr_eq(&v.cancel, &self.active.cancel));
        self.active.finished.store(true, Ordering::SeqCst);
        let _ = self.active.finished_tx.send_replace(true);
    }
}

fn try_reserve_download_slot(
    tokens: &DashMap<String, ActiveDownload>,
    id: &str,
) -> Option<ActiveDownload> {
    use dashmap::mapref::entry::Entry;
    match tokens.entry(id.to_string()) {
        Entry::Occupied(_) => None,
        Entry::Vacant(slot) => {
            let (cancel_tx, _cancel_rx) = tokio::sync::watch::channel(false);
            let (finished_tx, _finished_rx) = tokio::sync::watch::channel(false);
            let active = ActiveDownload {
                cancel: Arc::new(AtomicBool::new(false)),
                deleting: Arc::new(AtomicBool::new(false)),
                cancel_tx: Arc::new(cancel_tx),
                finished_tx: Arc::new(finished_tx),
                finished: Arc::new(AtomicBool::new(false)),
            };
            slot.insert(active.clone());
            Some(active)
        }
    }
}

#[derive(Debug, PartialEq, Eq)]
struct ParsedContentRange {
    start: u64,
    end: u64,
    total: Option<u64>,
}

fn parse_content_range(header: &str) -> Option<ParsedContentRange> {
    let trimmed = header.trim();
    let (unit, rest) = trimmed.split_once(' ')?;
    if !unit.eq_ignore_ascii_case("bytes") {
        return None;
    }
    let (range_part, total_part) = rest.trim().split_once('/')?;
    let (start_s, end_s) = range_part.trim().split_once('-')?;
    let start = start_s.trim().parse::<u64>().ok()?;
    let end = end_s.trim().parse::<u64>().ok()?;
    if end < start {
        return None;
    }
    let total = match total_part.trim() {
        "*" => None,
        t => Some(t.parse::<u64>().ok()?),
    };
    if let Some(t) = total {
        if end >= t {
            return None;
        }
    }
    Some(ParsedContentRange { start, end, total })
}

#[derive(Debug, PartialEq, Eq)]
struct ResumePlan {
    start_offset: u64,
    expected_total: u64,
    append: bool,
}

fn resolve_resume_plan(
    status_code: u16,
    resume_from_bytes: u64,
    content_range: Option<&str>,
    content_length: Option<u64>,
) -> Result<ResumePlan, String> {
    if resume_from_bytes == 0 {
        return match status_code {
            200 => Ok(ResumePlan {
                start_offset: 0,
                expected_total: content_length.unwrap_or(0),
                append: false,
            }),
            206 => {
                let raw = content_range
                    .ok_or_else(|| "Server returned 206 without Content-Range header".to_string())?;
                let parsed = parse_content_range(raw)
                    .ok_or_else(|| format!("Invalid Content-Range header: {raw}"))?;
                if parsed.start != 0 {
                    return Err(format!(
                        "Unexpected Content-Range start {} for fresh download",
                        parsed.start
                    ));
                }
                let expected_total = parsed
                    .total
                    .or(content_length)
                    .unwrap_or_else(|| parsed.end.saturating_add(1));
                Ok(ResumePlan {
                    start_offset: 0,
                    expected_total,
                    append: false,
                })
            }
            other => Err(format!("Server returned HTTP {other}")),
        };
    }

    match status_code {
        206 => {
            let raw = content_range
                .ok_or_else(|| "Server returned 206 without Content-Range header".to_string())?;
            let parsed = parse_content_range(raw)
                .ok_or_else(|| format!("Invalid Content-Range header: {raw}"))?;
            if parsed.start != resume_from_bytes {
                return Err(format!(
                    "Content-Range start mismatch: expected {resume_from_bytes}, got {}",
                    parsed.start
                ));
            }
            let expected_total = parsed
                .total
                .or_else(|| content_length.map(|c| resume_from_bytes.saturating_add(c)))
                .unwrap_or(0);
            Ok(ResumePlan {
                start_offset: resume_from_bytes,
                expected_total,
                append: true,
            })
        }
        // Server ignored Range header; restart cleanly from byte 0 instead of corrupting the partial file.
        200 => Ok(ResumePlan {
            start_offset: 0,
            expected_total: content_length.unwrap_or(0),
            append: false,
        }),
        416 => Err(format!(
            "Server rejected resume range starting at byte {resume_from_bytes} (HTTP 416)"
        )),
        other => Err(format!("Server returned HTTP {other}")),
    }
}

fn verify_download_complete(
    written: u64,
    expected_total: u64,
    resp_content_length: Option<u64>,
    start_offset: u64,
) -> Result<(), String> {
    let received = written.saturating_sub(start_offset);
    if let Some(cl) = resp_content_length {
        if received != cl {
            return Err(format!(
                "Incomplete download: received {received} of {cl} bytes"
            ));
        }
    }
    if expected_total > 0 && written < expected_total {
        return Err(format!(
            "Incomplete download: wrote {written} of {expected_total} bytes"
        ));
    }
    Ok(())
}

#[derive(Debug, PartialEq, Eq)]
enum WorkerTerminalUpdate {
    SkipDeleted,
    Completed { total: u64, done: u64 },
    Paused { total: u64, done: u64 },
    Failed { error: String },
}

fn compute_terminal_update(
    outcome: Result<(u64, u64), String>,
    cancelled: bool,
    deleting: bool,
    current_status: Option<&str>,
) -> WorkerTerminalUpdate {
    if deleting || current_status.is_none() {
        return WorkerTerminalUpdate::SkipDeleted;
    }
    if cancelled {
        return match outcome {
            Ok((total, done)) => WorkerTerminalUpdate::Paused { total, done },
            Err(_) => WorkerTerminalUpdate::Paused { total: 0, done: 0 },
        };
    }
    match outcome {
        Ok((total, done)) => WorkerTerminalUpdate::Completed { total, done },
        Err(err) => {
            if current_status == Some("PAUSED") {
                WorkerTerminalUpdate::Paused { total: 0, done: 0 }
            } else {
                WorkerTerminalUpdate::Failed { error: err }
            }
        }
    }
}

pub fn default_download_dir() -> PathBuf {
    let base = std::env::var_os("USERPROFILE")
        .map(PathBuf::from)
        .unwrap_or_else(std::env::temp_dir);
    base.join("Videos").join("BYNGE")
}

fn strip_windows_verbatim_drive(path: &Path) -> String {
    let raw = path.to_string_lossy();
    let cleaned = raw
        .strip_prefix(r"\\?\")
        .filter(|rest| {
            let b = rest.as_bytes();
            b.len() >= 3 && b[0].is_ascii_alphabetic() && b[1] == b':' && b[2] == b'\\'
        })
        .unwrap_or(&raw);
    cleaned.to_string()
}

fn is_windows_drive_abs(s: &str) -> bool {
    let b = s.as_bytes();
    b.len() >= 3 && b[0].is_ascii_alphabetic() && b[1] == b':' && (b[2] == b'\\' || b[2] == b'/')
}

fn is_forbidden_system_dir(path: &Path) -> bool {
    let norm = strip_windows_verbatim_drive(path)
        .replace('/', r"\")
        .to_ascii_lowercase();
    let trimmed = norm.trim_end_matches('\\');
    if trimmed.is_empty() || trimmed.starts_with(r"\\") {
        return true;
    }
    if cfg!(windows) {
        if trimmed.len() <= 2 && trimmed.ends_with(':') {
            return true;
        }
        let static_prefixes = [
            r"\windows",
            r"\program files",
            r"\program files (x86)",
            r"\programdata",
            r"\$recycle.bin",
            r"\system volume information",
            r"\recovery",
            r"\boot",
        ];
        if trimmed.len() >= 3 && trimmed.as_bytes()[1] == b':' {
            let rest = &trimmed[2..];
            for prefix in static_prefixes {
                if rest == prefix || rest.starts_with(&format!("{prefix}\\")) {
                    return true;
                }
            }
        }
        for var in ["WINDIR", "SystemRoot", "ProgramFiles", "ProgramFiles(x86)", "ProgramData"] {
            if let Ok(val) = std::env::var(var) {
                let env_norm = val.replace('/', r"\").to_ascii_lowercase();
                let env_trimmed = env_norm.trim_end_matches('\\');
                if !env_trimmed.is_empty()
                    && (trimmed == env_trimmed || trimmed.starts_with(&format!("{env_trimmed}\\")))
                {
                    return true;
                }
            }
        }
    }
    false
}

fn validate_custom_download_dir(raw: &str) -> Result<PathBuf, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.chars().any(|c| c.is_control()) {
        return Err("Invalid download directory".into());
    }
    if trimmed.starts_with(r"\\") || trimmed.starts_with("//") {
        return Err("UNC or network download paths are not allowed".into());
    }
    #[cfg(windows)]
    if !is_windows_drive_abs(trimmed) {
        return Err("Download directory must be an absolute local drive path".into());
    }
    let path = PathBuf::from(trimmed);
    if !path.is_absolute() {
        return Err("Download directory must be an absolute path".into());
    }
    if path.components().any(|c| matches!(c, Component::ParentDir)) {
        return Err("Download directory must not contain '..' traversal segments".into());
    }
    // Walk up to the nearest existing ancestor so we can canonicalize before creating dirs.
    let mut ancestor = path.as_path();
    let mut tail: Vec<&std::ffi::OsStr> = Vec::new();
    while !ancestor.exists() {
        let Some(name) = ancestor.file_name() else {
            return Err("Download directory has no existing root ancestor".into());
        };
        tail.push(name);
        ancestor = ancestor
            .parent()
            .ok_or_else(|| "Download directory has no existing root ancestor".to_string())?;
    }
    let canon_ancestor = std::fs::canonicalize(ancestor)
        .map_err(|e| format!("Cannot resolve download directory: {e}"))?;
    let mut resolved = canon_ancestor;
    for seg in tail.into_iter().rev() {
        resolved.push(seg);
    }
    let cleaned = strip_windows_verbatim_drive(&resolved);
    if cleaned.starts_with(r"\\") || is_forbidden_system_dir(Path::new(&cleaned)) {
        return Err("Refusing system or network download directory".into());
    }
    Ok(PathBuf::from(cleaned))
}

fn sanitize_filename_segment(raw: &str, fallback: &str) -> String {
    let mut filtered: String = raw
        .chars()
        .filter(|&c| {
            !c.is_control()
                && !matches!(c, '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|')
        })
        .map(|c| if c == ' ' { '_' } else { c })
        .collect();
    while filtered.contains("..") {
        filtered = filtered.replace("..", "");
    }
    let trimmed = filtered
        .trim_matches(|c: char| c == '.' || c == '_' || c == ' ')
        .chars()
        .take(120)
        .collect::<String>();
    if trimmed.is_empty() {
        fallback.to_string()
    } else {
        trimmed
    }
}

fn path_matches_or_inside(candidate: &str, base: &str) -> bool {
    if cfg!(windows) {
        let c = candidate.replace('/', r"\").to_ascii_lowercase();
        let b = base.replace('/', r"\").to_ascii_lowercase();
        let bt = b.trim_end_matches('\\');
        !bt.is_empty() && (c == bt || c.starts_with(&format!("{bt}\\")))
    } else {
        Path::new(candidate).starts_with(Path::new(base))
    }
}

fn is_known_download_or_under_default_dir(db: &DbPool, canonical_file: &str) -> bool {
    let default_dir = default_download_dir();
    if let Ok(canon_dir) = std::fs::canonicalize(&default_dir) {
        let cleaned_dir = strip_windows_verbatim_drive(&canon_dir);
        if path_matches_or_inside(canonical_file, &cleaned_dir) {
            return true;
        }
    }
    if let Ok(conn) = db.conn.lock() {
        if let Ok(mut stmt) = conn.prepare("SELECT local_path FROM downloads") {
            if let Ok(rows) = stmt.query_map([], |r| r.get::<_, String>(0)) {
                for row in rows.flatten() {
                    if let Ok(canon_row) = std::fs::canonicalize(&row) {
                        let cleaned_row = strip_windows_verbatim_drive(&canon_row);
                        let matched = if cfg!(windows) {
                            cleaned_row.eq_ignore_ascii_case(canonical_file)
                        } else {
                            cleaned_row == canonical_file
                        };
                        if matched {
                            return true;
                        }
                    }
                }
            }
        }
    }
    false
}

fn infer_video_extension(source_url: &str) -> &'static str {
    let lower = source_url.split('?').next().unwrap_or(source_url).to_lowercase();
    if lower.ends_with(".mkv") {
        "mkv"
    } else if lower.ends_with(".webm") {
        "webm"
    } else if lower.ends_with(".avi") {
        "avi"
    } else if lower.ends_with(".ts") {
        "ts"
    } else {
        "mp4"
    }
}

fn spawn_download_worker(
    db_bg: DbPool,
    http_bg: AppHttpClient,
    item_id: String,
    source_url: String,
    local_path: String,
    headers: HashMap<String, String>,
    resume_from_bytes: u64,
    guard: SlotGuard,
) {
    tokio::spawn(async move {
        let cancel = Arc::clone(&guard.active.cancel);
        let deleting = Arc::clone(&guard.active.deleting);
        let mut cancel_rx = guard.active.cancel_tx.subscribe();

        let mut req = http_bg.stream_client.get(&source_url);
        for (k, v) in headers {
            req = req.header(k, v);
        }
        if resume_from_bytes > 0 {
            req = req.header("Range", format!("bytes={resume_from_bytes}-"));
        }

        let outcome = async {
            let resp = tokio::select! {
                res = req.send() => res.map_err(|e| e.to_string())?,
                _ = cancel_rx.wait_for(|&c| c) => {
                    return Err("Paused/Cancelled".to_string());
                }
            };
            let status_code = resp.status().as_u16();
            let content_range = resp
                .headers()
                .get(reqwest::header::CONTENT_RANGE)
                .and_then(|v| v.to_str().ok());
            let resp_content_length = resp.content_length();
            let plan = resolve_resume_plan(
                status_code,
                resume_from_bytes,
                content_range,
                resp_content_length,
            )?;

            let mut written: u64 = plan.start_offset;
            let total: u64 = plan.expected_total;

            let mut file = if plan.append && plan.start_offset > 0 {
                tokio::fs::OpenOptions::new()
                    .create(true)
                    .append(true)
                    .open(&local_path)
                    .await
                    .map_err(|e| e.to_string())?
            } else {
                tokio::fs::File::create(&local_path)
                    .await
                    .map_err(|e| e.to_string())?
            };

            let mut stream = resp.bytes_stream();
            let mut last_db_flush: u64 = written;

            loop {
                if cancel.load(Ordering::SeqCst) {
                    let _ = file.flush().await;
                    drop(file);
                    if !deleting.load(Ordering::SeqCst) {
                        if let Ok(conn) = db_bg.conn.lock() {
                            let _ = conn.execute(
                                "UPDATE downloads SET total_bytes = ?1, downloaded_bytes = ?2 WHERE id = ?3 AND status != 'COMPLETED'",
                                params![total.max(written) as i64, written as i64, item_id],
                            );
                        }
                    }
                    return Err("Paused/Cancelled".to_string());
                }

                let next_opt = tokio::select! {
                    item = stream.next() => Some(item),
                    _ = cancel_rx.wait_for(|&c| c) => None,
                };
                let Some(next) = next_opt else {
                    let _ = file.flush().await;
                    drop(file);
                    if !deleting.load(Ordering::SeqCst) {
                        if let Ok(conn) = db_bg.conn.lock() {
                            let _ = conn.execute(
                                "UPDATE downloads SET total_bytes = ?1, downloaded_bytes = ?2 WHERE id = ?3 AND status != 'COMPLETED'",
                                params![total.max(written) as i64, written as i64, item_id],
                            );
                        }
                    }
                    return Err("Paused/Cancelled".to_string());
                };
                let Some(chunk) = next else {
                    break;
                };
                let bytes = chunk.map_err(|e| e.to_string())?;
                file.write_all(&bytes).await.map_err(|e| e.to_string())?;
                written += bytes.len() as u64;
                if written.saturating_sub(last_db_flush) >= 256 * 1024 {
                    last_db_flush = written;
                    if !deleting.load(Ordering::SeqCst) {
                        if let Ok(conn) = db_bg.conn.lock() {
                            let _ = conn.execute(
                                "UPDATE downloads SET total_bytes = ?1, downloaded_bytes = ?2 WHERE id = ?3 AND status = 'DOWNLOADING'",
                                params![total.max(written) as i64, written as i64, item_id],
                            );
                        }
                    }
                }
            }

            file.flush().await.map_err(|e| e.to_string())?;
            drop(file);
            verify_download_complete(written, total, resp_content_length, plan.start_offset)?;
            Ok::<(u64, u64), String>((total.max(written), written))
        }
        .await;

        let is_cancelled = cancel.load(Ordering::SeqCst);
        let is_deleting = deleting.load(Ordering::SeqCst);
        if !is_deleting {
            if let Ok(conn) = db_bg.conn.lock() {
                let current_status: Option<String> = conn
                    .query_row(
                        "SELECT status FROM downloads WHERE id = ?1",
                        params![item_id],
                        |r| r.get(0),
                    )
                    .ok();
                match compute_terminal_update(
                    outcome,
                    is_cancelled,
                    is_deleting,
                    current_status.as_deref(),
                ) {
                    WorkerTerminalUpdate::SkipDeleted => {}
                    WorkerTerminalUpdate::Completed { total, done } => {
                        let _ = conn.execute(
                            "UPDATE downloads SET total_bytes = ?1, downloaded_bytes = ?2, status = 'COMPLETED', error_message = NULL WHERE id = ?3 AND status = 'DOWNLOADING'",
                            params![total as i64, done as i64, item_id],
                        );
                    }
                    WorkerTerminalUpdate::Paused { total, done } => {
                        if done > 0 {
                            let _ = conn.execute(
                                "UPDATE downloads SET total_bytes = ?1, downloaded_bytes = ?2, status = 'PAUSED', error_message = NULL WHERE id = ?3 AND status != 'COMPLETED'",
                                params![total.max(done) as i64, done as i64, item_id],
                            );
                        } else {
                            let _ = conn.execute(
                                "UPDATE downloads SET status = 'PAUSED', error_message = NULL WHERE id = ?1 AND status != 'COMPLETED'",
                                params![item_id],
                            );
                        }
                    }
                    WorkerTerminalUpdate::Failed { error } => {
                        let _ = conn.execute(
                            "UPDATE downloads SET status = 'FAILED', error_message = ?1 WHERE id = ?2 AND status = 'DOWNLOADING'",
                            params![error, item_id],
                        );
                    }
                }
            }
        }
        // Release slot and wake any delete_row waiter strictly after file handle & DB writes finish.
        drop(guard);
    });
}

#[tauri::command]
pub async fn downloads_enqueue(
    db: State<'_, DbPool>,
    http: State<'_, AppHttpClient>,
    dl_state: State<'_, DownloadManagerState>,
    profile_id: String,
    media_id: String,
    title: String,
    episode_label: Option<String>,
    poster_url: Option<String>,
    source_url: String,
    headers: HashMap<String, String>,
    custom_dir: Option<String>,
) -> Result<DownloadItem, String> {
    let trimmed_url = source_url.trim();
    if trimmed_url.starts_with("magnet:") || (!trimmed_url.starts_with("http://") && !trimmed_url.starts_with("https://")) {
        return Err("Direct HTTP/HTTPS stream required for offline download (use a Debrid or Direct source).".into());
    }
    let _validated_url = crate::security::url_guard::validate_public_http_url(trimmed_url)?;
    let lower_url = trimmed_url.to_lowercase();
    if lower_url.contains(".m3u8") || lower_url.contains(".mpd") {
        return Err("Adaptive manifest (.m3u8/.mpd) cannot be saved as a single offline .mp4 file; choose a direct MP4/MKV source.".into());
    }

    let id = uuid::Uuid::new_v4().to_string();
    let dir = match custom_dir.filter(|s| !s.trim().is_empty()) {
        Some(custom) => validate_custom_download_dir(&custom)?,
        None => default_download_dir(),
    };
    tokio::fs::create_dir_all(&dir).await.map_err(|e| format!("Cannot create downloads folder: {e}"))?;
    let canon_dir = std::fs::canonicalize(&dir)
        .map_err(|e| format!("Cannot resolve downloads folder: {e}"))?;
    let cleaned_dir = strip_windows_verbatim_drive(&canon_dir);
    if cleaned_dir.starts_with(r"\\") || is_forbidden_system_dir(Path::new(&cleaned_dir)) {
        return Err("Refusing system or network download directory".into());
    }
    let dir = PathBuf::from(cleaned_dir);

    let safe_name: String = title
        .chars()
        .map(|c| if c.is_alphanumeric() || c == ' ' || c == '-' { c } else { '_' })
        .collect();
    let base_label = sanitize_filename_segment(safe_name.trim(), "video");
    let ep_suffix = episode_label
        .as_deref()
        .map(|s| sanitize_filename_segment(s, ""))
        .filter(|s| !s.is_empty())
        .map(|s| format!("_{s}"))
        .unwrap_or_default();
    let ext = infer_video_extension(trimmed_url);
    let filename = format!("{base_label}{ep_suffix}_{}.{ext}", &id[..8]);
    let joined = dir.join(&filename);
    if joined.parent() != Some(dir.as_path()) {
        return Err("Invalid download target filename".into());
    }
    let local_path = joined.to_string_lossy().into_owned();
    let now = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);

    let item = DownloadItem {
        id: id.clone(),
        profile_id,
        media_id,
        title,
        episode_label,
        poster_url,
        source_url: trimmed_url.to_string(),
        local_path: local_path.clone(),
        total_bytes: 0,
        downloaded_bytes: 0,
        status: "DOWNLOADING".into(),
        error_message: None,
        created_at_ms: now,
    };

    let active = try_reserve_download_slot(&dl_state.cancel_tokens, &id)
        .ok_or_else(|| "Download slot collision; please retry".to_string())?;
    let guard = SlotGuard {
        tokens: dl_state.cancel_tokens.clone(),
        id: id.clone(),
        active,
    };

    {
        let conn = db.conn.lock().map_err(|e| e.to_string())?;
        let headers_json = serde_json::to_string(&headers).unwrap_or_else(|_| "{}".into());
        let cookie_val = headers
            .iter()
            .find(|(k, _)| k.eq_ignore_ascii_case("cookie"))
            .map(|(_, v)| v.clone());
        conn.execute(
            "INSERT INTO download_auth_context (download_id, url, headers_json, cookies, updated_at_ms) VALUES (?1, ?2, ?3, ?4, ?5)",
            params![id, item.source_url, headers_json, cookie_val, now],
        )
        .map_err(|e| e.to_string())?;
        conn.execute(
            "INSERT INTO downloads (id, profile_id, media_id, title, episode_label, poster_url, source_url, local_path, total_bytes, downloaded_bytes, status, error_message, created_at_ms) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, 0, 0, 'DOWNLOADING', NULL, ?9)",
            params![item.id, item.profile_id, item.media_id, item.title, item.episode_label, item.poster_url, item.source_url, item.local_path, item.created_at_ms],
        )
        .map_err(|e| e.to_string())?;
    }

    spawn_download_worker(
        db.inner().clone(),
        http.inner().clone(),
        id,
        item.source_url.clone(),
        local_path,
        headers,
        0,
        guard,
    );

    Ok(item)
}

#[tauri::command]
pub async fn downloads_resume(
    db: State<'_, DbPool>,
    http: State<'_, AppHttpClient>,
    dl_state: State<'_, DownloadManagerState>,
    download_id: String,
) -> Result<(), String> {
    // Atomic check-and-insert via DashMap::entry prevents double-resume spawning two workers.
    let Some(active) = try_reserve_download_slot(&dl_state.cancel_tokens, &download_id) else {
        return Ok(());
    };
    let guard = SlotGuard {
        tokens: dl_state.cancel_tokens.clone(),
        id: download_id.clone(),
        active,
    };

    let (source_url, local_path, total_bytes, headers_json, cookies_opt) = {
        let conn = db.conn.lock().map_err(|e| e.to_string())?;
        let row: (String, String, i64) = conn
            .query_row(
                "SELECT source_url, local_path, total_bytes FROM downloads WHERE id = ?1",
                params![download_id],
                |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
            )
            .map_err(|e| format!("Download not found: {e}"))?;
        let auth_row: (String, Option<String>) = conn
            .query_row(
                "SELECT headers_json, cookies FROM download_auth_context WHERE download_id = ?1",
                params![download_id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .unwrap_or_else(|_| ("{}".to_string(), None));
        (row.0, row.1, row.2, auth_row.0, auth_row.1)
    };
    let _validated_url = crate::security::url_guard::validate_public_http_url(&source_url)?;
    let mut headers: HashMap<String, String> = serde_json::from_str(&headers_json).unwrap_or_default();
    if let Some(ck) = cookies_opt.filter(|c| !c.trim().is_empty()) {
        if !headers.keys().any(|k| k.eq_ignore_ascii_case("cookie")) {
            headers.insert("Cookie".into(), ck);
        }
    }
    let resume_offset = tokio::fs::metadata(&local_path)
        .await
        .map(|m| m.len())
        .unwrap_or(0);
    if total_bytes > 0 && resume_offset >= total_bytes as u64 {
        if let Ok(conn) = db.conn.lock() {
            let _ = conn.execute(
                "UPDATE downloads SET status = 'COMPLETED', downloaded_bytes = ?1, error_message = NULL WHERE id = ?2",
                params![resume_offset as i64, download_id],
            );
        }
        return Ok(());
    }
    if let Ok(conn) = db.conn.lock() {
        let _ = conn.execute(
            "UPDATE downloads SET status = 'DOWNLOADING', error_message = NULL WHERE id = ?1",
            params![download_id],
        );
    }

    spawn_download_worker(
        db.inner().clone(),
        http.inner().clone(),
        download_id,
        source_url,
        local_path,
        headers,
        resume_offset,
        guard,
    );
    Ok(())
}

#[tauri::command]
pub fn downloads_list(
    db: State<'_, DbPool>,
    dl_state: State<'_, DownloadManagerState>,
    profile_id: String,
) -> Result<Vec<DownloadItem>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let mut stmt = conn
        .prepare("SELECT id, profile_id, media_id, title, episode_label, poster_url, source_url, local_path, total_bytes, downloaded_bytes, status, error_message, created_at_ms FROM downloads WHERE profile_id = ?1 ORDER BY created_at_ms DESC")
        .map_err(|e| e.to_string())?;
    let rows = stmt
        .query_map(params![profile_id], |r| {
            let id: String = r.get(0)?;
            let raw_status: String = r.get(10)?;
            let status = if raw_status == "DOWNLOADING" && !dl_state.cancel_tokens.contains_key(&id) {
                "PAUSED".to_string()
            } else {
                raw_status
            };
            Ok(DownloadItem {
                id,
                profile_id: r.get(1)?,
                media_id: r.get(2)?,
                title: r.get(3)?,
                episode_label: r.get(4)?,
                poster_url: r.get(5)?,
                source_url: r.get(6)?,
                local_path: r.get(7)?,
                total_bytes: r.get::<_, i64>(8)? as u64,
                downloaded_bytes: r.get::<_, i64>(9)? as u64,
                status,
                error_message: r.get(11)?,
                created_at_ms: r.get(12)?,
            })
        })
        .map_err(|e| e.to_string())?;
    rows.collect::<Result<Vec<_>, _>>().map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn downloads_pause_or_cancel(
    db: State<'_, DbPool>,
    dl_state: State<'_, DownloadManagerState>,
    download_id: String,
    delete_row: bool,
) -> Result<(), String> {
    let active_opt = dl_state
        .cancel_tokens
        .get(&download_id)
        .map(|entry| entry.value().clone());

    if let Some(active) = active_opt {
        active.cancel.store(true, Ordering::SeqCst);
        if delete_row {
            active.deleting.store(true, Ordering::SeqCst);
        }
        let _ = active.cancel_tx.send_replace(true);
        if delete_row && !active.finished.load(Ordering::SeqCst) {
            let mut rx = active.finished_tx.subscribe();
            let _ = tokio::time::timeout(
                std::time::Duration::from_secs(5),
                rx.wait_for(|&done| done),
            )
            .await;
        }
    }

    if delete_row {
        let local_path_opt: Option<String> = {
            let conn = db.conn.lock().map_err(|e| e.to_string())?;
            let path = conn
                .query_row::<String, _, _>(
                    "SELECT local_path FROM downloads WHERE id = ?1",
                    params![download_id],
                    |r| r.get(0),
                )
                .ok();
            let _ = conn.execute(
                "DELETE FROM download_auth_context WHERE download_id = ?1",
                params![download_id],
            );
            conn.execute("DELETE FROM downloads WHERE id = ?1", params![download_id])
                .map_err(|e| e.to_string())?;
            path
        };
        if let Some(path) = local_path_opt {
            let _ = tokio::fs::remove_file(path).await;
        }
    } else if let Ok(conn) = db.conn.lock() {
        let _ = conn.execute(
            "UPDATE downloads SET status = 'PAUSED', error_message = NULL WHERE id = ?1 AND status = 'DOWNLOADING'",
            params![download_id],
        );
    }
    Ok(())
}

#[tauri::command]
pub fn downloads_reveal_in_explorer(db: State<'_, DbPool>, local_path: String) -> Result<(), String> {
    let trimmed = local_path.trim();
    if trimmed.is_empty() || trimmed.chars().any(|c| c.is_control()) {
        return Err("Invalid download path".into());
    }
    if trimmed.starts_with(r"\\") || trimmed.starts_with("//") {
        return Err("Refusing UNC or network path".into());
    }
    let path = Path::new(trimmed);
    if !path.is_file() {
        return Err("Downloaded file does not exist".into());
    }
    let canon = std::fs::canonicalize(path)
        .map_err(|e| format!("Could not resolve download path: {e}"))?;
    let cleaned = strip_windows_verbatim_drive(&canon);
    if cleaned.starts_with(r"\\") || cleaned.starts_with("//") {
        return Err("Refusing canonical UNC or network path".into());
    }
    if !is_known_download_or_under_default_dir(db.inner(), &cleaned) {
        return Err("Path is not inside the downloads directory or known downloads".into());
    }
    #[cfg(target_os = "windows")]
    {
        std::process::Command::new("explorer.exe")
            .args(["/select,", &cleaned])
            .spawn()
            .map_err(|e| e.to_string())?;
    }
    #[cfg(not(target_os = "windows"))]
    {
        let _ = cleaned;
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn content_range_parses_valid_and_rejects_malformed_or_oob() {
        assert_eq!(
            parse_content_range("bytes 100-199/500"),
            Some(ParsedContentRange {
                start: 100,
                end: 199,
                total: Some(500),
            })
        );
        assert_eq!(
            parse_content_range("BYTES 0-99/*"),
            Some(ParsedContentRange {
                start: 0,
                end: 99,
                total: None,
            })
        );
        assert_eq!(parse_content_range("items 0-10/20"), None);
        assert_eq!(parse_content_range("bytes 200-100/500"), None);
        assert_eq!(parse_content_range("bytes 0-500/500"), None);
        assert_eq!(parse_content_range("bytes */500"), None);
        assert_eq!(parse_content_range("éééé"), None);
    }

    #[test]
    fn resume_plan_validates_offset_and_handles_200_fallback() {
        assert_eq!(
            resolve_resume_plan(206, 1024, Some("bytes 1024-2047/4096"), Some(1024)).unwrap(),
            ResumePlan {
                start_offset: 1024,
                expected_total: 4096,
                append: true,
            }
        );
        // Mismatched start byte must fail instead of corrupting the partial file.
        assert!(resolve_resume_plan(206, 1024, Some("bytes 0-2047/4096"), Some(2048)).is_err());
        assert!(resolve_resume_plan(206, 1024, None, Some(1024)).is_err());
        // 200 OK on resume must restart from byte 0 (append=false), never append.
        assert_eq!(
            resolve_resume_plan(200, 1024, None, Some(4096)).unwrap(),
            ResumePlan {
                start_offset: 0,
                expected_total: 4096,
                append: false,
            }
        );
        assert!(resolve_resume_plan(416, 1024, Some("bytes */1024"), None).is_err());
        assert!(verify_download_complete(500, 1000, Some(500), 0).is_err());
        assert!(verify_download_complete(1000, 1000, Some(500), 500).is_ok());
    }

    #[test]
    fn reserve_slot_prevents_concurrent_duplicate_resume() {
        let tokens: Arc<DashMap<String, ActiveDownload>> = Arc::new(DashMap::new());
        let first = try_reserve_download_slot(&tokens, "dl-1").expect("first reservation succeeds");
        assert!(try_reserve_download_slot(&tokens, "dl-1").is_none());
        let guard = SlotGuard {
            tokens: Arc::clone(&tokens),
            id: "dl-1".into(),
            active: first.clone(),
        };
        assert!(tokens.contains_key("dl-1"));
        drop(guard);
        assert!(!tokens.contains_key("dl-1"));
        assert!(first.finished.load(Ordering::SeqCst));
        assert!(try_reserve_download_slot(&tokens, "dl-1").is_some());
    }

    #[test]
    fn terminal_update_never_overwrites_paused_or_deleted_with_failed() {
        assert_eq!(
            compute_terminal_update(Err("network reset".into()), true, false, Some("DOWNLOADING")),
            WorkerTerminalUpdate::Paused { total: 0, done: 0 }
        );
        assert_eq!(
            compute_terminal_update(Err("network reset".into()), false, false, Some("PAUSED")),
            WorkerTerminalUpdate::Paused { total: 0, done: 0 }
        );
        assert_eq!(
            compute_terminal_update(Err("network reset".into()), false, true, Some("DOWNLOADING")),
            WorkerTerminalUpdate::SkipDeleted
        );
        assert_eq!(
            compute_terminal_update(Ok((100, 100)), false, false, None),
            WorkerTerminalUpdate::SkipDeleted
        );
        assert_eq!(
            compute_terminal_update(Err("boom".into()), false, false, Some("DOWNLOADING")),
            WorkerTerminalUpdate::Failed {
                error: "boom".into()
            }
        );
        assert_eq!(
            compute_terminal_update(Ok((1000, 1000)), false, false, Some("DOWNLOADING")),
            WorkerTerminalUpdate::Completed {
                total: 1000,
                done: 1000,
            }
        );
    }
}
