pub mod catalogs;
pub mod db;
pub mod debrid;
pub mod downloads;
pub mod net;
pub mod p2p;
pub mod player;
pub mod plugins;
pub mod profiles;
pub mod reminders;
pub mod security;
pub mod sync;
pub mod updater;

use tauri::Manager;

#[tauri::command]
fn ping_backend() -> &'static str {
    "bynge-windows-ok"
}

#[tauri::command]
fn window_ready(app: tauri::AppHandle) {
    if let Some(win) = app.get_webview_window("main") {
        let _ = win.show();
    }
}

pub fn built_in_secrets() -> BuiltInSecrets {
    BuiltInSecrets {
        tmdb_api_key: option_env!("TMDB_API_KEY").unwrap_or("").to_string(),
        subdl_api_key: option_env!("SUBDL_API_KEY").unwrap_or("").to_string(),
        trakt_client_id: option_env!("TRAKT_CLIENT_ID").unwrap_or("").to_string(),
        trakt_client_secret: option_env!("TRAKT_CLIENT_SECRET").unwrap_or("").to_string(),
        simkl_client_id: option_env!("SIMKL_CLIENT_ID").unwrap_or("").to_string(),
        freekz_key_token: option_env!("FREEKZ_KEY_TOKEN").unwrap_or("").to_string(),
        static_catalog_base_url: option_env!("STATIC_CATALOG_BASE_URL")
            .filter(|s| !s.is_empty())
            .unwrap_or("https://thearcreactorguy.github.io/Euthopiar-Catalogs")
            .to_string(),
    }
}

#[derive(Debug, Clone)]
pub struct BuiltInSecrets {
    pub tmdb_api_key: String,
    pub subdl_api_key: String,
    pub trakt_client_id: String,
    pub trakt_client_secret: String,
    pub simkl_client_id: String,
    pub freekz_key_token: String,
    pub static_catalog_base_url: String,
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_shell::init())
        .setup(|app| {
            let data_dir = app
                .path()
                .app_data_dir()
                .unwrap_or_else(|_| std::env::temp_dir().join("bynge-desktop"));
            let db_pool = db::DbPool::open(&data_dir.join("bynge.db"))
                .map_err(|e| Box::new(e) as Box<dyn std::error::Error>)?;
            {
                let conn = db_pool.conn.lock().expect("db lock");
                profiles::ensure_default_profile(&conn)
                    .map_err(|e| Box::new(e) as Box<dyn std::error::Error>)?;
            }
            app.manage(db_pool);
            let p2p_manager = p2p::P2pManager::new(data_dir.join("p2p_cache"));
            let http_client = net::AppHttpClient::new();
            let local_server = tauri::async_runtime::block_on(net::LocalServer::start(
                http_client.clone(),
                Some(p2p_manager.clone()),
            ))
            .map_err(|e| Box::new(e) as Box<dyn std::error::Error>)?;
            app.manage(http_client);
            app.manage(p2p_manager);
            app.manage(local_server);
            app.manage(plugins::PluginManagerState::new());
            app.manage(downloads::DownloadManagerState::new());
            app.manage(player::PlayerManager::new());

            let app_handle = app.handle().clone();
            if let Some(main_win) = app.get_webview_window("main") {
                let win_show = main_win.clone();
                std::thread::spawn(move || {
                    std::thread::sleep(std::time::Duration::from_millis(2500));
                    let _ = win_show.show();
                });

                let win_clone = main_win.clone();
                main_win.on_window_event(move |ev| {
                    let is_geom_event = matches!(
                        ev,
                        tauri::WindowEvent::Moved(_)
                            | tauri::WindowEvent::Resized(_)
                            | tauri::WindowEvent::ScaleFactorChanged { .. }
                            | tauri::WindowEvent::Focused(_)
                    );
                    if !is_geom_event {
                        return;
                    }
                    let pm = app_handle.state::<player::PlayerManager>();
                    if !pm.is_player_active() {
                        return;
                    }
                    let minimized = win_clone.is_minimized().unwrap_or(false);
                    let scale = win_clone.scale_factor().unwrap_or(1.0);
                    if let (Ok(pos), Ok(size)) = (win_clone.inner_position(), win_clone.inner_size()) {
                        if pos.x > -30000 && size.width > 160 && size.height > 120 {
                            pm.set_window_bounds(pos.x, pos.y, size.width as i32, size.height as i32, minimized, scale);
                        } else if minimized {
                            pm.set_window_bounds(0, 0, 0, 0, true, scale);
                        }
                    }
                    #[cfg(target_os = "windows")]
                    if let Ok(hwnd) = win_clone.hwnd() {
                        pm.sync_window_geometry(&app_handle, Some(hwnd.0 as isize));
                    }
                });
            }
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            ping_backend,
            window_ready,
            db::db_upsert_watchlist,
            db::db_get_watchlist,
            db::db_remove_watchlist,
            db::db_upsert_history,
            db::db_get_continue_watching,
            db::db_set_preference,
            db::db_get_all_preferences,
            db::db_get_playlists,
            db::db_upsert_playlist,
            db::db_delete_playlist,
            db::db_add_playlist_item,
            db::db_remove_playlist_item,
            profiles::profiles_list,
            profiles::profiles_verify_pin,
            profiles::profiles_create,
            profiles::profiles_switch,
            profiles::profiles_update,
            profiles::profiles_delete,
            plugins::plugins_install_repo,
            plugins::plugins_sync_curated_repos,
            plugins::plugins_list,
            plugins::plugins_set_enabled,
            plugins::plugins_set_setting,
            plugins::plugins_delete_repo,
            plugins::plugins_import_local_js,
            plugins::plugins_test_scraper,
            plugins::plugins_get_logs,
            plugins::plugins_cancel_all,
            plugins::plugins_execute_streams,
            plugins::search::plugins_search_media,
            reminders::reminders_toggle,
            reminders::reminders_list,
            reminders::reminders_refresh_dates,
            catalogs::get_home_feed,
            catalogs::get_home_progressive_rails,
            catalogs::discover_media,
            catalogs::search_media,
            catalogs::get_media_details,
            catalogs::get_episode_list,
            catalogs::get_trailer_stream,
            catalogs::get_stremio_streams,
            catalogs::get_stremio_subtitles,
            catalogs::search_subdl_subtitles,
            catalogs::get_skip_intervals,
            net::probe::net_probe_stream,
            debrid::debrid_resolve_stream,
            p2p::p2p_start_stream,
            p2p::p2p_get_stats,
            p2p::p2p_clear_cache,
            p2p::p2p_stop_stream,
            downloads::downloads_enqueue,
            downloads::downloads_resume,
            downloads::downloads_list,
            downloads::downloads_pause_or_cancel,
            downloads::downloads_reveal_in_explorer,
            sync::sync_trakt_device_code,
            sync::sync_trakt_poll_token,
            sync::sync_trakt_scrobble,
            sync::sync_simkl_oauth,
            sync::backup_export_json,
            sync::backup_inspect_json,
            sync::backup_import_json,
            player::player_open,
            player::player_set_paused,
            player::player_seek,
            player::player_set_volume,
            player::player_set_speed,
            player::player_set_audio_track,
            player::player_set_sub_track,
            player::player_add_external_sub,
            player::player_set_delays,
            player::player_set_aspect,
            player::player_set_dsp,
            player::player_set_brightness,
            player::player_set_decoder,
            player::player_set_picture_mode,
            player::player_set_sub_style,
            player::player_sync_viewport,
            player::player_stop_and_hide,
            player::open_in_external_player,
            updater::check_windows_update,
            updater::download_and_launch_installer,
        ])
        .run(tauri::generate_context!())
        .expect("error while running BYNGE Windows application");
}
