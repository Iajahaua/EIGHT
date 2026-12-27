pub mod browser_bridge;
pub mod crypto_bridge;
pub mod dom_bridge;
pub mod extractor_sdk;
pub mod models;
pub mod repo_manager;
pub mod runtime;
pub mod search;

#[cfg(test)]
mod tests;

use dashmap::DashMap;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use tauri::{AppHandle, State};

use crate::db::DbPool;
use crate::net::AppHttpClient;
use models::{PluginScraper, StreamSource};
use runtime::{execute_plugin_script, PluginExecutionConfig};

#[derive(Clone)]
pub struct PluginManagerState {
    pub active_cancels: Arc<DashMap<String, Arc<AtomicBool>>>,
    pub logs: Arc<Mutex<Vec<String>>>,
}

impl PluginManagerState {
    pub fn new() -> Self {
        Self {
            active_cancels: Arc::new(DashMap::new()),
            logs: Arc::new(Mutex::new(Vec::new())),
        }
    }
}

#[tauri::command]
pub async fn plugins_install_repo(
    db: State<'_, DbPool>,
    http: State<'_, AppHttpClient>,
    manifest_url: String,
) -> Result<Vec<PluginScraper>, String> {
    repo_manager::fetch_and_install_repo(&db, &http, &manifest_url).await
}

#[tauri::command]
pub async fn plugins_sync_curated_repos(
    db: State<'_, DbPool>,
    http: State<'_, AppHttpClient>,
    force_refresh: Option<bool>,
) -> Result<Vec<PluginScraper>, String> {
    repo_manager::sync_curated_repos(&db, &http, force_refresh.unwrap_or(false)).await
}

#[tauri::command]
pub fn plugins_list(db: State<'_, DbPool>) -> Result<Vec<PluginScraper>, String> {
    repo_manager::list_scrapers(&db)
}

#[tauri::command]
pub fn plugins_set_enabled(
    db: State<'_, DbPool>,
    scraper_id: String,
    enabled: bool,
) -> Result<(), String> {
    repo_manager::set_scraper_enabled(&db, &scraper_id, enabled)
}

#[tauri::command]
pub fn plugins_set_setting(
    db: State<'_, DbPool>,
    scraper_id: String,
    key: String,
    value: String,
) -> Result<(), String> {
    repo_manager::set_plugin_kv(&db, &scraper_id, &key, &value)
}

#[tauri::command]
pub fn plugins_get_logs(state: State<'_, PluginManagerState>) -> Vec<String> {
    state.logs.lock().map(|g| g.clone()).unwrap_or_default()
}

#[tauri::command]
pub fn plugins_cancel_all(state: State<'_, PluginManagerState>) {
    for entry in state.active_cancels.iter() {
        entry.value().store(true, Ordering::Relaxed);
    }
}

#[tauri::command]
pub async fn plugins_execute_streams(
    app: AppHandle,
    db: State<'_, DbPool>,
    http: State<'_, AppHttpClient>,
    state: State<'_, PluginManagerState>,
    scraper_id: String,
    tmdb_id: String,
    media_type: String,
    season: Option<u32>,
    episode: Option<u32>,
    tmdb_api_key: Option<String>,
    freekz_token: Option<String>,
    extra_args_json: Option<String>,
) -> Result<Vec<StreamSource>, String> {
    let target = repo_manager::get_scraper_by_id(&db, &scraper_id)?
        .filter(|s| s.enabled)
        .ok_or_else(|| format!("Plugin {scraper_id} not found or disabled"))?;

    let inv_id = uuid::Uuid::new_v4().to_string();
    let cancel_flag = Arc::new(AtomicBool::new(false));
    state.active_cancels.insert(inv_id.clone(), Arc::clone(&cancel_flag));

    let is_official = models::is_official_euthopiar_repo(&target.repository_url);
    let secrets = crate::built_in_secrets();
    let cfg = PluginExecutionConfig {
        scraper_id: target.id,
        code: target.code,
        tmdb_id,
        media_type,
        season,
        episode,
        extra_args_json: extra_args_json
            .filter(|s| !s.trim().is_empty())
            .unwrap_or_else(|| "{}".into()),
        tmdb_api_key: if is_official {
            tmdb_api_key.filter(|s| !s.is_empty()).unwrap_or(secrets.tmdb_api_key)
        } else {
            String::new()
        },
        freekz_token: if is_official {
            freekz_token.filter(|s| !s.is_empty()).unwrap_or(secrets.freekz_key_token)
        } else {
            String::new()
        },
        is_official,
        timeout: runtime::default_timeout(),
        app_handle: Some(app),
    };

    let res = execute_plugin_script(
        db.inner().clone(),
        http.inner().clone(),
        cfg,
        cancel_flag,
        Arc::clone(&state.logs),
    )
    .await;

    state.active_cancels.remove(&inv_id);
    res
}

#[derive(serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PluginTestResult {
    pub ok: bool,
    pub stream_count: usize,
    pub latency_ms: u64,
    pub sample_name: Option<String>,
    pub error: Option<String>,
}

#[tauri::command]
pub fn plugins_delete_repo(db: State<'_, DbPool>, repo_url_or_id: String) -> Result<(), String> {
    repo_manager::delete_repo_scrapers(&db, &repo_url_or_id)
}

#[tauri::command]
pub fn plugins_import_local_js(
    db: State<'_, DbPool>,
    name: String,
    filename: String,
    code: String,
) -> Result<PluginScraper, String> {
    repo_manager::import_local_scraper(&db, name, filename, code)
}

#[tauri::command]
pub async fn plugins_test_scraper(
    app: AppHandle,
    db: State<'_, DbPool>,
    http: State<'_, AppHttpClient>,
    state: State<'_, PluginManagerState>,
    scraper_id: String,
) -> Result<PluginTestResult, String> {
    let start = std::time::Instant::now();
    let target = repo_manager::get_scraper_by_id(&db, &scraper_id)?
        .ok_or_else(|| format!("Plugin {scraper_id} not found"))?;
    let inv_id = uuid::Uuid::new_v4().to_string();
    let cancel_flag = Arc::new(AtomicBool::new(false));
    state.active_cancels.insert(inv_id.clone(), Arc::clone(&cancel_flag));
    let is_official = models::is_official_euthopiar_repo(&target.repository_url);
    let secrets = crate::built_in_secrets();
    let cfg = PluginExecutionConfig {
        scraper_id: target.id,
        code: target.code,
        tmdb_id: "550".into(),
        media_type: "movie".into(),
        season: None,
        episode: None,
        extra_args_json: r#"{"tmdbId":"550","id":"550","imdbId":"tt0137523","title":"Fight Club","year":1999,"mediaType":"movie"}"#.into(),
        tmdb_api_key: if is_official { secrets.tmdb_api_key } else { String::new() },
        freekz_token: if is_official { secrets.freekz_key_token } else { String::new() },
        is_official,
        timeout: std::time::Duration::from_secs(10),
        app_handle: Some(app),
    };
    let exec_res = execute_plugin_script(
        db.inner().clone(),
        http.inner().clone(),
        cfg,
        cancel_flag,
        Arc::clone(&state.logs),
    )
    .await;
    state.active_cancels.remove(&inv_id);
    match exec_res {
        Ok(streams) => Ok(PluginTestResult {
            ok: !streams.is_empty(),
            stream_count: streams.len(),
            latency_ms: start.elapsed().as_millis() as u64,
            sample_name: streams.first().map(|s| s.name.clone()),
            error: if streams.is_empty() {
                Some("Executed cleanly but returned 0 streams".into())
            } else {
                None
            },
        }),
        Err(err) => Ok(PluginTestResult {
            ok: false,
            stream_count: 0,
            latency_ms: start.elapsed().as_millis() as u64,
            sample_name: None,
            error: Some(err),
        }),
    }
}
