pub mod backup;
pub mod oauth_webview;
pub mod simkl;
pub mod trakt;

#[cfg(test)]
mod tests;

use std::path::PathBuf;
use tauri::{AppHandle, State};
use crate::db::DbPool;
use crate::net::AppHttpClient;

#[tauri::command]
pub async fn sync_trakt_device_code(
    http: State<'_, AppHttpClient>,
    custom_client_id: Option<String>,
) -> Result<trakt::TraktDeviceCodeResponse, String> {
    let secrets = crate::built_in_secrets();
    let cid = custom_client_id
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(secrets.trakt_client_id);
    trakt::generate_device_code(&http, &cid).await
}

#[tauri::command]
pub async fn sync_trakt_poll_token(
    http: State<'_, AppHttpClient>,
    device_code: String,
    custom_client_id: Option<String>,
    custom_client_secret: Option<String>,
) -> Result<Option<trakt::TraktTokenResponse>, String> {
    let secrets = crate::built_in_secrets();
    let cid = custom_client_id
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(secrets.trakt_client_id);
    let csec = custom_client_secret
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(secrets.trakt_client_secret);
    trakt::poll_device_token(&http, &cid, &csec, &device_code).await
}

#[tauri::command]
pub async fn sync_trakt_scrobble(
    http: State<'_, AppHttpClient>,
    access_token: String,
    action: String,
    tmdb_id: i64,
    media_type: String,
    progress_percent: f64,
    season: Option<u32>,
    episode: Option<u32>,
    custom_client_id: Option<String>,
) -> Result<(), String> {
    let secrets = crate::built_in_secrets();
    let cid = custom_client_id
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(secrets.trakt_client_id);
    if cid.trim().is_empty() || access_token.trim().is_empty() {
        return Ok(());
    }
    trakt::scrobble(&http, &cid, &access_token, &action, tmdb_id, &media_type, progress_percent, season, episode).await
}

#[tauri::command]
pub async fn sync_simkl_oauth(
    app: AppHandle,
    http: State<'_, AppHttpClient>,
    custom_client_id: Option<String>,
) -> Result<simkl::SimklTokenResponse, String> {
    let secrets = crate::built_in_secrets();
    let cid = custom_client_id
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(secrets.simkl_client_id);
    if cid.trim().is_empty() {
        return Err("Simkl Client ID missing. Set it in Settings -> Integrations.".into());
    }
    let (verifier, challenge, expected_state) = simkl::create_pkce_challenge();
    let url = simkl::build_authorize_url(&cid, &challenge, &expected_state);
    let callback = oauth_webview::open_oauth_interceptor(&app, &url, "Euthopiar://auth/", "Connect Simkl").await?;
    if callback.state.as_deref() != Some(expected_state.as_str()) {
        return Err("OAuth PKCE state verification failed".into());
    }
    simkl::exchange_code(&http, &cid, &callback.code, &verifier).await
}

#[tauri::command]
pub fn backup_export_json(db: State<'_, DbPool>, dest_path: String) -> Result<String, String> {
    let payload = backup::build_backup_json(&db)?;
    std::fs::write(&dest_path, &payload).map_err(|e| e.to_string())?;
    Ok(dest_path)
}

#[tauri::command]
pub fn backup_inspect_json(path: String) -> Result<backup::BackupInspectionResult, String> {
    let bytes = std::fs::read(&path).map_err(|e| e.to_string())?;
    Ok(backup::inspect_backup_bytes(&bytes))
}

#[tauri::command]
pub fn backup_import_json(db: State<'_, DbPool>, path: String) -> Result<backup::BackupSummary, String> {
    backup::import_backup_file(&db, &PathBuf::from(path))
}
