pub mod external_player;
pub mod mpv_backdrop;
pub mod mpv_ffi;
pub mod sub_loader;

#[cfg(test)]
mod tests;

use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use tauri::{AppHandle, Emitter, Manager, State};

use mpv_backdrop::{scaled_titlebar_px, BackdropSyncState};
use mpv_ffi::{
    build_mpv_header_fields, subtitle_track_mpv_value, MpvHandle, MPV_EVENT_END_FILE,
    MPV_EVENT_NONE, MPV_EVENT_SHUTDOWN,
};

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExternalSubRequest {
    pub url: String,
    #[serde(default)]
    pub headers: HashMap<String, String>,
    pub lang: Option<String>,
    pub label: Option<String>,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MpvOpenRequest {
    pub url: String,
    pub title: String,
    #[serde(default)]
    pub headers: HashMap<String, String>,
    #[serde(default = "default_true")]
    pub hardware_decode: bool,
    #[serde(default)]
    pub audio_passthrough: bool,
    pub start_position_sec: Option<f64>,
    #[serde(default)]
    pub fullscreen: bool,
    #[serde(default = "default_vol")]
    pub initial_volume: f64,
    #[serde(default = "default_speed")]
    pub initial_speed: f64,
    #[serde(default)]
    pub initial_aspect: Option<String>,
    #[serde(default)]
    pub initial_dsp: Option<String>,
    #[serde(default)]
    pub initial_audio_delay_ms: i64,
    #[serde(default)]
    pub initial_sub_delay_ms: i64,
    #[serde(default)]
    pub initial_brightness: i64,
    #[serde(default)]
    pub imax_picture: bool,
    #[serde(default)]
    pub auto_crop: bool,
    #[serde(default)]
    pub max_video_height: Option<u32>,
    #[serde(default)]
    pub preferred_audio_lang: Option<String>,
    #[serde(default)]
    pub preferred_sub_lang: Option<String>,
    #[serde(default)]
    pub external_subs: Vec<ExternalSubRequest>,
}

fn default_true() -> bool {
    true
}

fn default_vol() -> f64 {
    100.0
}

fn default_speed() -> f64 {
    1.0
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SubStyleConfig {
    pub size_px: u32,
    pub color: String,
    pub background: bool,
    pub outline: bool,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct MpvTrackInfo {
    pub id: i64,
    pub track_type: String,
    pub title: Option<String>,
    pub lang: Option<String>,
    pub selected: bool,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct MpvStatePayload {
    pub position_sec: f64,
    pub duration_sec: f64,
    pub paused: bool,
    pub buffering: bool,
    pub eof_reached: bool,
    pub volume: f64,
    pub speed: f64,
    pub tracks: Vec<MpvTrackInfo>,
    pub error: Option<String>,
}

#[derive(Clone)]
pub struct PlayerManager {
    handle: Arc<Mutex<Option<MpvHandle>>>,
    lifecycle_mutex: Arc<tokio::sync::Mutex<()>>,
    sync_state: Arc<Mutex<BackdropSyncState>>,
    #[cfg(target_os = "windows")]
    backdrop: Arc<Mutex<Option<mpv_backdrop::win32::MpvBackdropWindow>>>,
    running: Arc<AtomicBool>,
    sub_user_disabled: Arc<AtomicBool>,
    audio_passthrough: Arc<AtomicBool>,
    session_gen: Arc<AtomicU64>,
    sync_gen: Arc<AtomicU64>,
}

impl PlayerManager {
    pub fn new() -> Self {
        Self {
            handle: Arc::new(Mutex::new(None)),
            lifecycle_mutex: Arc::new(tokio::sync::Mutex::new(())),
            sync_state: Arc::new(Mutex::new(BackdropSyncState {
                player_active: false,
                main_minimized: false,
                fullscreen: false,
                outer_x: 0,
                outer_y: 0,
                outer_width: 1280,
                outer_height: 800,
                titlebar_px: 32,
            })),
            #[cfg(target_os = "windows")]
            backdrop: Arc::new(Mutex::new(None)),
            running: Arc::new(AtomicBool::new(false)),
            sub_user_disabled: Arc::new(AtomicBool::new(false)),
            audio_passthrough: Arc::new(AtomicBool::new(false)),
            session_gen: Arc::new(AtomicU64::new(0)),
            sync_gen: Arc::new(AtomicU64::new(0)),
        }
    }

    pub fn sync_window_geometry(&self, app: &AppHandle, main_hwnd: Option<isize>) {
        #[cfg(target_os = "windows")]
        if let Some(hwnd) = main_hwnd {
            let expected_gen = self.sync_gen.fetch_add(1, Ordering::SeqCst) + 1;
            let sync_params = {
                let state = self.sync_state.lock().ok();
                let bd = self.backdrop.lock().ok();
                match (state, bd) {
                    (Some(s), Some(b)) => b.as_ref().map(|w| (w.hwnd, s.compute_target_rect())),
                    _ => None,
                }
            };
            if let Some((bd_hwnd, rect)) = sync_params {
                let sync_gen_ref = Arc::clone(&self.sync_gen);
                let sync_state_ref = Arc::clone(&self.sync_state);
                let _ = app.run_on_main_thread(move || {
                    if sync_gen_ref.load(Ordering::SeqCst) != expected_gen {
                        return;
                    }
                    let final_rect = match sync_state_ref.lock().ok() {
                        Some(st) if !st.player_active => None,
                        _ => rect,
                    };
                    mpv_backdrop::win32::sync_hwnd_behind(bd_hwnd, hwnd, final_rect);
                });
            }
        }
        #[cfg(not(target_os = "windows"))]
        let _ = (app, main_hwnd);
    }

    pub fn is_player_active(&self) -> bool {
        self.sync_state
            .lock()
            .map(|s| s.player_active)
            .unwrap_or(false)
    }

    pub fn set_window_bounds(&self, x: i32, y: i32, w: i32, h: i32, minimized: bool, scale_factor: f64) {
        if let Ok(mut s) = self.sync_state.lock() {
            s.outer_x = x;
            s.outer_y = y;
            s.outer_width = w;
            s.outer_height = h;
            s.main_minimized = minimized;
            s.titlebar_px = scaled_titlebar_px(scale_factor);
        }
    }
}

pub fn format_mpv_end_error(event_id: i32, err_code: i32) -> Option<String> {
    if event_id == MPV_EVENT_END_FILE && err_code < 0 {
        Some(format!("Playback failed (libmpv code {err_code})"))
    } else {
        None
    }
}

#[tauri::command]
pub async fn player_open(
    app: AppHandle,
    pm: State<'_, PlayerManager>,
    http: State<'_, crate::net::AppHttpClient>,
    net_server: State<'_, crate::net::LocalServer>,
    payload: MpvOpenRequest,
) -> Result<(), String> {
    let trimmed = payload.url.trim();
    let target_url = if let Ok(parsed) = reqwest::Url::parse(trimmed) {
        if parsed.scheme() == "http" || parsed.scheme() == "https" {
            let validated = crate::security::url_guard::validate_playback_url(trimmed, net_server.port)?;
            if crate::security::url_guard::is_allowed_loopback_proxy_url(&validated, net_server.port) {
                validated.to_string()
            } else {
                net_server.register_target(validated.to_string(), payload.headers.clone())
            }
        } else if external_player::is_windows_drive_path(trimmed) {
            external_player::validate_external_target(trimmed, Some(net_server.port))?
        } else {
            return Err(format!("Unsupported playback URL scheme: {}", parsed.scheme()));
        }
    } else {
        external_player::validate_external_target(trimmed, Some(net_server.port))?
    };

    if let Some(main_win) = app.get_webview_window("main") {
        let _ = main_win.set_fullscreen(payload.fullscreen);
        let minimized = main_win.is_minimized().unwrap_or(false);
        let scale = main_win.scale_factor().unwrap_or(1.0);
        if let (Ok(pos), Ok(size)) = (main_win.inner_position(), main_win.inner_size()) {
            pm.set_window_bounds(pos.x, pos.y, size.width as i32, size.height as i32, minimized, scale);
        }
    }

    #[cfg(target_os = "windows")]
    let (wid, main_hwnd_opt) = {
        let main_hwnd = {
            let main_win = app.get_webview_window("main").ok_or("Missing main window")?;
            main_win.hwnd().map_err(|e| e.to_string())?.0 as isize
        };
        let existing_wid = {
            let bd = pm.backdrop.lock().map_err(|e| e.to_string())?;
            bd.as_ref().map(|w| w.hwnd)
        };
        let bd_hwnd = if let Some(h) = existing_wid {
            h
        } else {
            let (tx, rx) = tokio::sync::oneshot::channel();
            app.run_on_main_thread(move || {
                let _ = tx.send(mpv_backdrop::win32::MpvBackdropWindow::create());
            })
            .map_err(|e| format!("Main-thread dispatch failed: {e}"))?;
            let created = rx
                .await
                .map_err(|e| format!("Backdrop creation channel closed: {e}"))??;
            let h = created.hwnd;
            let mut bd = pm.backdrop.lock().map_err(|e| e.to_string())?;
            if bd.is_none() {
                *bd = Some(created);
                h
            } else {
                let _ = app.run_on_main_thread(move || drop(created));
                bd.as_ref().map(|w| w.hwnd).unwrap_or(h)
            }
        };
        (Some(bd_hwnd), Some(main_hwnd))
    };
    #[cfg(not(target_os = "windows"))]
    let (wid, main_hwnd_opt): (Option<isize>, Option<isize>) = (None, None);

    let _lifecycle_guard = pm.lifecycle_mutex.lock().await;

    // Invalidate any previous polling thread & subtitle loader BEFORE replacing the MpvHandle
    pm.running.store(false, Ordering::SeqCst);
    let prev_gen = pm.session_gen.fetch_add(1, Ordering::SeqCst);
    let my_gen = prev_gen + 1;
    if prev_gen > 0 {
        std::thread::spawn(move || sub_loader::cleanup_session_subs(prev_gen));
    }

    // Release any previous MpvHandle asynchronously so D3D11/FFmpeg teardown never stalls IPC/UI
    {
        let mut guard = pm.handle.lock().map_err(|e| e.to_string())?;
        if let Some(old_mpv) = guard.take() {
            let _ = old_mpv.command(&["stop"]);
            std::thread::spawn(move || drop(old_mpv));
        }
    }

    let mpv = match MpvHandle::create(
        wid,
        payload.hardware_decode,
        payload.audio_passthrough,
        payload.start_position_sec,
    ) {
        Ok(m) => m,
        Err(err) => {
            if let Ok(mut st) = pm.sync_state.lock() {
                st.player_active = false;
            }
            pm.sync_window_geometry(&app, main_hwnd_opt);
            return Err(err);
        }
    };

    if let Some(max_h) = payload.max_video_height.filter(|&h| h >= 360) {
        let _ = mpv.set_property("ytdl-format", "");
        let _ = mpv.set_property(
            "hls-bitrate",
            if max_h <= 480 {
                "1200000"
            } else if max_h <= 720 {
                "3500000"
            } else if max_h <= 1080 {
                "6500000"
            } else {
                "max"
            },
        );
    }
    let (ua, referer, fields) = build_mpv_header_fields(&payload.headers);
    if let Some(u) = ua {
        let _ = mpv.set_property("user-agent", &u);
    }
    if let Some(r) = referer {
        let _ = mpv.set_property("referrer", &r);
    }
    if let Some(f) = fields {
        let _ = mpv.set_property("http-header-fields", &f);
    }
    if payload.initial_volume.is_finite() && (payload.initial_volume - 100.0).abs() > 0.1 {
        let _ = mpv.set_property("volume", &format!("{:.0}", payload.initial_volume.clamp(0.0, 150.0)));
    }
    if payload.initial_speed.is_finite() && (payload.initial_speed - 1.0).abs() > 0.01 {
        let _ = mpv.set_property("speed", &format!("{:.2}", payload.initial_speed.clamp(0.25, 3.0)));
    }
    if payload.initial_audio_delay_ms != 0 {
        let _ = mpv.set_property("audio-delay", &format!("{:.3}", payload.initial_audio_delay_ms as f64 / 1000.0));
    }
    if payload.initial_sub_delay_ms != 0 {
        let _ = mpv.set_property("sub-delay", &format!("{:.3}", payload.initial_sub_delay_ms as f64 / 1000.0));
    }
    if let Some(ref aspect) = payload.initial_aspect {
        apply_aspect_to_mpv(&mpv, aspect);
    }
    if let Some(ref dsp) = payload.initial_dsp {
        if !payload.audio_passthrough {
            apply_dsp_to_mpv(&mpv, dsp);
        }
    }
    if let Some(ref alang) = payload.preferred_audio_lang {
        let langs = expand_lang_list(alang);
        if !langs.is_empty() {
            let _ = mpv.set_property("alang", &langs);
        }
    }
    let pref_sub_off = payload
        .preferred_sub_lang
        .as_deref()
        .map(is_subtitle_off_pref)
        .unwrap_or(false);
    if pref_sub_off {
        let _ = mpv.set_property("sid", "no");
        let _ = mpv.set_property("sub-visibility", "no");
    } else if let Some(ref slang) = payload.preferred_sub_lang {
        let langs = expand_lang_list(slang);
        if !langs.is_empty() {
            let _ = mpv.set_property("slang", &langs);
        }
    }
    if payload.initial_brightness != 0 {
        let _ = mpv.set_property("brightness", &payload.initial_brightness.clamp(-100, 100).to_string());
    }
    apply_picture_options_to_mpv(&mpv, payload.auto_crop, payload.imax_picture);

    if let Err(err) = mpv.command(&["loadfile", &target_url, "replace"]) {
        if let Ok(mut st) = pm.sync_state.lock() {
            st.player_active = false;
        }
        pm.sync_window_geometry(&app, main_hwnd_opt);
        return Err(err);
    }

    if let Ok(mut st) = pm.sync_state.lock() {
        st.player_active = true;
        st.fullscreen = payload.fullscreen;
    }
    if let Some(main_win) = app.get_webview_window("main") {
        let minimized = main_win.is_minimized().unwrap_or(false);
        let scale = main_win.scale_factor().unwrap_or(1.0);
        if let (Ok(pos), Ok(size)) = (main_win.inner_position(), main_win.inner_size()) {
            if pos.x > -30000 && size.width > 160 && size.height > 120 {
                pm.set_window_bounds(pos.x, pos.y, size.width as i32, size.height as i32, minimized, scale);
            }
        }
    }
    pm.sync_window_geometry(&app, main_hwnd_opt);

    {
        let mut guard = pm.handle.lock().map_err(|e| e.to_string())?;
        *guard = Some(mpv);
    }

    pm.sub_user_disabled.store(pref_sub_off, Ordering::SeqCst);
    pm.audio_passthrough.store(payload.audio_passthrough, Ordering::SeqCst);
    pm.running.store(true, Ordering::SeqCst);

    if !pref_sub_off && !payload.external_subs.is_empty() {
        let subs_to_load: Vec<ExternalSubRequest> = payload.external_subs.into_iter().take(4).collect();
        let pm_subs = pm.inner().clone();
        let http_subs = http.inner().clone();
        let sub_gen = my_gen;
        tokio::spawn(async move {
            tokio::time::sleep(std::time::Duration::from_millis(900)).await;
            for (idx, sub_req) in subs_to_load.into_iter().enumerate() {
                if !pm_subs.running.load(Ordering::Relaxed)
                    || pm_subs.session_gen.load(Ordering::Relaxed) != sub_gen
                    || pm_subs.sub_user_disabled.load(Ordering::SeqCst)
                {
                    break;
                }
                let hdr_opt = if sub_req.headers.is_empty() { None } else { Some(&sub_req.headers) };
                if let Ok(resolved) = sub_loader::resolve_external_sub_path_for_session(
                    &http_subs,
                    &sub_req.url,
                    hdr_opt,
                    &[],
                    sub_gen,
                )
                .await
                {
                    if !pm_subs.running.load(Ordering::Relaxed)
                        || pm_subs.session_gen.load(Ordering::Relaxed) != sub_gen
                        || pm_subs.sub_user_disabled.load(Ordering::SeqCst)
                    {
                        break;
                    }
                    if let Ok(guard) = pm_subs.handle.lock() {
                        if pm_subs.session_gen.load(Ordering::Relaxed) != sub_gen
                            || pm_subs.sub_user_disabled.load(Ordering::SeqCst)
                        {
                            break;
                        }
                        if let Some(mpv_ref) = guard.as_ref() {
                            let mode = if idx == 0 { "select" } else { "auto" };
                            let title = sub_req.label.as_deref().or(sub_req.lang.as_deref()).unwrap_or("External");
                            let lang = sub_req.lang.as_deref().unwrap_or("und");
                            let _ = mpv_ref.command(&["sub-add", &resolved, mode, title, lang]);
                        }
                    }
                }
            }
        });
    }

    let pm_loop = pm.inner().clone();
    let app_loop = app.clone();
    std::thread::spawn(move || {
        let mut last_raw_tracks = String::new();
        let mut cached_tracks: Vec<MpvTrackInfo> = Vec::new();
        let mut last_emit_tick: u64 = 0;
        let mut tick_count: u64 = 0;
        while pm_loop.running.load(Ordering::Relaxed)
            && pm_loop.session_gen.load(Ordering::Relaxed) == my_gen
        {
            std::thread::sleep(std::time::Duration::from_millis(250));
            tick_count += 1;
            if !pm_loop.running.load(Ordering::Relaxed)
                || pm_loop.session_gen.load(Ordering::Relaxed) != my_gen
            {
                break;
            }
            let state_opt = {
                let guard = pm_loop.handle.lock().ok();
                guard.and_then(|g| {
                    let mpv = g.as_ref()?;
                    let mut error_msg: Option<String> = None;
                    let mut saw_shutdown = false;
                    for _ in 0..16 {
                        let (ev_id, err) = mpv.wait_event_status(0.0);
                        if ev_id == MPV_EVENT_NONE {
                            break;
                        }
                        if ev_id == MPV_EVENT_SHUTDOWN {
                            saw_shutdown = true;
                            pm_loop.running.store(false, Ordering::SeqCst);
                            break;
                        }
                        if let Some(msg) = format_mpv_end_error(ev_id, err) {
                            error_msg = Some(msg);
                        }
                    }
                    if saw_shutdown {
                        return Some(MpvStatePayload {
                            position_sec: 0.0,
                            duration_sec: 0.0,
                            paused: true,
                            buffering: false,
                            eof_reached: true,
                            volume: 100.0,
                            speed: 1.0,
                            tracks: cached_tracks.clone(),
                            error: Some("Playback backend shut down unexpectedly".into()),
                        });
                    }
                    let pos = mpv.get_property_string("time-pos").and_then(|v| v.parse().ok()).unwrap_or(0.0);
                    let dur = mpv.get_property_string("duration").and_then(|v| v.parse().ok()).unwrap_or(0.0);
                    let paused = mpv.get_property_string("pause").map(|v| v == "yes").unwrap_or(false);
                    let buffering = mpv.get_property_string("paused-for-cache").map(|v| v == "yes").unwrap_or(false);
                    let eof = mpv.get_property_string("eof-reached").map(|v| v == "yes").unwrap_or(false);
                    let vol = mpv.get_property_string("volume").and_then(|v| v.parse().ok()).unwrap_or(100.0);
                    let speed = mpv.get_property_string("speed").and_then(|v| v.parse().ok()).unwrap_or(1.0);
                    let raw_tracks = mpv.get_property_string("track-list").unwrap_or_default();
                    if raw_tracks != last_raw_tracks {
                        last_raw_tracks = raw_tracks.clone();
                        cached_tracks = serde_json::from_str::<Vec<serde_json::Value>>(&raw_tracks)
                            .ok()
                            .map(|arr| {
                                arr.into_iter()
                                    .filter_map(|t| {
                                        Some(MpvTrackInfo {
                                            id: t.get("id")?.as_i64()?,
                                            track_type: t.get("type")?.as_str()?.to_string(),
                                            title: t.get("title").and_then(|v| v.as_str()).map(String::from),
                                            lang: t.get("lang").and_then(|v| v.as_str()).map(String::from),
                                            selected: t.get("selected").and_then(|v| v.as_bool()).unwrap_or(false),
                                        })
                                    })
                                    .collect()
                            })
                            .unwrap_or_default();
                    }
                    let should_emit = !paused
                        || buffering
                        || eof
                        || error_msg.is_some()
                        || (tick_count - last_emit_tick) >= 4;
                    if !should_emit {
                        return None;
                    }
                    last_emit_tick = tick_count;
                    Some(MpvStatePayload {
                        position_sec: pos,
                        duration_sec: dur,
                        paused,
                        buffering,
                        eof_reached: eof,
                        volume: vol,
                        speed,
                        tracks: cached_tracks.clone(),
                        error: error_msg,
                    })
                })
            };
            if let Some(payload) = state_opt {
                let _ = app_loop.emit("mpv://state", payload);
            }
        }
    });

    Ok(())
}

#[tauri::command]
pub fn player_set_paused(pm: State<'_, PlayerManager>, paused: bool) -> Result<(), String> {
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        mpv.set_property("pause", if paused { "yes" } else { "no" })?;
    }
    Ok(())
}

#[tauri::command]
pub fn player_seek(pm: State<'_, PlayerManager>, seconds: f64, exact: bool) -> Result<(), String> {
    if !seconds.is_finite() {
        return Err("Seek position must be a finite number".into());
    }
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        mpv.command(&[
            "seek",
            &format!("{seconds:.3}"),
            if exact { "absolute" } else { "relative" },
        ])?;
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_volume(pm: State<'_, PlayerManager>, volume: f64) -> Result<(), String> {
    if !volume.is_finite() {
        return Err("Volume must be a finite number".into());
    }
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        mpv.set_property("volume", &format!("{:.0}", volume.clamp(0.0, 150.0)))?;
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_speed(pm: State<'_, PlayerManager>, speed: f64) -> Result<(), String> {
    if !speed.is_finite() {
        return Err("Speed must be a finite number".into());
    }
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        mpv.set_property("speed", &format!("{:.2}", speed.clamp(0.25, 3.0)))?;
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_audio_track(pm: State<'_, PlayerManager>, track_id: i64) -> Result<(), String> {
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        mpv.set_property("aid", &track_id.to_string())?;
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_sub_track(pm: State<'_, PlayerManager>, track_id: Option<i64>) -> Result<(), String> {
    let val = subtitle_track_mpv_value(track_id);
    pm.sub_user_disabled.store(val == "no", Ordering::SeqCst);
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        mpv.set_property("sid", &val)?;
        mpv.set_property("sub-visibility", if val == "no" { "no" } else { "yes" })?;
    }
    Ok(())
}

#[tauri::command]
pub async fn player_add_external_sub(
    app: AppHandle,
    pm: State<'_, PlayerManager>,
    http: State<'_, crate::net::AppHttpClient>,
    path_or_url: String,
    headers: Option<HashMap<String, String>>,
) -> Result<(), String> {
    let mut allowed_roots = Vec::new();
    if let Ok(d) = app.path().app_cache_dir() {
        allowed_roots.push(d);
    }
    if let Ok(d) = app.path().temp_dir() {
        allowed_roots.push(d);
    }
    let sub_gen = pm.session_gen.load(Ordering::SeqCst);
    let resolved = sub_loader::resolve_external_sub_path_for_session(
        &http,
        &path_or_url,
        headers.as_ref(),
        &allowed_roots,
        sub_gen,
    )
    .await?;
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if pm.session_gen.load(Ordering::SeqCst) != sub_gen {
        return Ok(());
    }
    pm.sub_user_disabled.store(false, Ordering::SeqCst);
    if let Some(mpv) = guard.as_ref() {
        mpv.command(&["sub-add", &resolved, "select"])?;
        let _ = mpv.set_property("sub-visibility", "yes");
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_delays(pm: State<'_, PlayerManager>, audio_ms: i64, sub_ms: i64) -> Result<(), String> {
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        mpv.set_property("audio-delay", &format!("{:.3}", audio_ms as f64 / 1000.0))?;
        mpv.set_property("sub-delay", &format!("{:.3}", sub_ms as f64 / 1000.0))?;
    }
    Ok(())
}

pub(crate) fn is_subtitle_off_pref(code: &str) -> bool {
    matches!(code.trim().to_ascii_lowercase().as_str(), "off" | "none" | "disabled")
}

pub(crate) fn expand_lang_list(code: &str) -> String {
    match code.trim().to_lowercase().as_str() {
        "" | "off" | "none" | "disabled" => String::new(),
        "hi" | "hin" => "hi,hin,en,eng".into(),
        "en" | "eng" => "en,eng".into(),
        "ta" | "tam" => "ta,tam,en,eng".into(),
        "te" | "tel" => "te,tel,en,eng".into(),
        "ml" | "mal" => "ml,mal,en,eng".into(),
        "kn" | "kan" => "kn,kan,en,eng".into(),
        "ja" | "jpn" => "ja,jpn,en,eng".into(),
        "ko" | "kor" => "ko,kor,en,eng".into(),
        "es" | "spa" => "es,spa,en,eng".into(),
        "fr" | "fre" | "fra" => "fr,fre,fra,en,eng".into(),
        other => format!("{other},en,eng"),
    }
}

pub(crate) fn normalize_mpv_color(raw: &str) -> &str {
    let trimmed = raw.trim();
    match trimmed.to_uppercase().as_str() {
        "WHITE" => "#FFFFFF",
        "YELLOW" => "#FFD700",
        "CYAN" => "#38D9FF",
        "GREEN" => "#34C759",
        "BLACK" => "#000000",
        _ => {
            if let Some(hex) = trimmed.strip_prefix('#') {
                if (hex.len() == 6 || hex.len() == 8)
                    && hex.bytes().all(|b| b.is_ascii_hexdigit())
                {
                    return trimmed;
                }
            }
            "#FFFFFF"
        }
    }
}

pub(crate) fn aspect_mpv_properties(mode: &str) -> (&'static str, &'static str, &'static str) {
    match mode {
        "fill" | "zoom" => ("yes", "1.0", "-1"),
        // Real IMAX edition only — never apply panscan=0.45 crop or aspect distortion.
        "imax" => ("yes", "0.0", "-1"),
        "stretch" => ("no", "0.0", "-1"),
        "16:9" => ("yes", "0.0", "16:9"),
        "21:9" => ("yes", "0.0", "21:9"),
        _ => ("yes", "0.0", "-1"),
    }
}

fn apply_aspect_to_mpv(mpv: &MpvHandle, mode: &str) {
    let (keepaspect, panscan, aspect_override) = aspect_mpv_properties(mode);
    let _ = mpv.set_property("keepaspect", keepaspect);
    let _ = mpv.set_property("panscan", panscan);
    let _ = mpv.set_property("video-aspect-override", aspect_override);
}

fn apply_dsp_to_mpv(mpv: &MpvHandle, preset: &str) {
    let af = match preset {
        "night" => "acompressor=threshold=0.1:ratio=4:attack=5:release=100",
        "voice" | "dialogue_med" => "equalizer=f=1400:t=q:w=1.5:g=6,alimiter=limit=0.95",
        "dialogue_low" => "equalizer=f=1400:t=q:w=1.5:g=3,alimiter=limit=0.95",
        "dialogue_high" => "equalizer=f=1400:t=q:w=1.5:g=9,alimiter=limit=0.95",
        "dialogue_med+night" => "equalizer=f=1400:t=q:w=1.5:g=6,acompressor=threshold=0.1:ratio=4:attack=5:release=100,alimiter=limit=0.95",
        "dialogue_low+night" => "equalizer=f=1400:t=q:w=1.5:g=3,acompressor=threshold=0.1:ratio=4:attack=5:release=100,alimiter=limit=0.95",
        "dialogue_high+night" => "equalizer=f=1400:t=q:w=1.5:g=9,acompressor=threshold=0.1:ratio=4:attack=5:release=100,alimiter=limit=0.95",
        "imax" => "acompressor=threshold=0.15:ratio=2.5:attack=10:release=150,equalizer=f=65:t=q:w=1.2:g=4.5,alimiter=limit=0.95",
        "bass" => "equalizer=f=90:t=q:w=1.2:g=7,alimiter=limit=0.95",
        _ => "",
    };
    let _ = mpv.set_property("af", af);
}

fn apply_picture_options_to_mpv(mpv: &MpvHandle, _auto_crop: bool, imax_picture: bool) {
    if imax_picture {
        let _ = mpv.set_property("tone-mapping", "bt.2446a");
        let _ = mpv.set_property("contrast", "4");
        let _ = mpv.set_property("saturation", "6");
    } else {
        let _ = mpv.set_property("tone-mapping", "auto");
        let _ = mpv.set_property("contrast", "0");
        let _ = mpv.set_property("saturation", "0");
    }
    // Keep vf empty so d3d11va hardware zero-copy stays intact without CPU lavfi filter overhead
    let _ = mpv.set_property("vf", "");
}

#[tauri::command]
pub fn player_set_aspect(pm: State<'_, PlayerManager>, mode: String) -> Result<(), String> {
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        apply_aspect_to_mpv(mpv, mode.as_str());
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_dsp(pm: State<'_, PlayerManager>, preset: String) -> Result<(), String> {
    if pm.audio_passthrough.load(Ordering::SeqCst) {
        return Ok(());
    }
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        apply_dsp_to_mpv(mpv, preset.as_str());
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_brightness(pm: State<'_, PlayerManager>, value: i64) -> Result<(), String> {
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        mpv.set_property("brightness", &value.clamp(-100, 100).to_string())?;
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_decoder(pm: State<'_, PlayerManager>, mode: String) -> Result<(), String> {
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        let hwdec = match mode.as_str() {
            "sw" => "no",
            "hw" => "auto-safe",
            _ => "auto",
        };
        mpv.set_property("hwdec", hwdec)?;
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_picture_mode(
    pm: State<'_, PlayerManager>,
    auto_crop: bool,
    imax_picture: bool,
) -> Result<(), String> {
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        apply_picture_options_to_mpv(mpv, auto_crop, imax_picture);
    }
    Ok(())
}

#[tauri::command]
pub fn player_set_sub_style(pm: State<'_, PlayerManager>, style: SubStyleConfig) -> Result<(), String> {
    let guard = pm.handle.lock().map_err(|e| e.to_string())?;
    if let Some(mpv) = guard.as_ref() {
        let _ = mpv.set_property("sub-font-size", &style.size_px.to_string());
        let _ = mpv.set_property("sub-color", normalize_mpv_color(&style.color));
        let _ = mpv.set_property("sub-border-style", if style.background { "opaque-box" } else { "outline-and-shadow" });
        let _ = mpv.set_property("sub-border-size", if style.outline { "2.2" } else { "0" });
        let _ = mpv.set_property(
            "sub-back-color",
            if style.background { "#B8000000" } else { "#00000000" },
        );
    }
    Ok(())
}

#[tauri::command]
pub fn player_sync_viewport(app: AppHandle, pm: State<'_, PlayerManager>, fullscreen: bool) -> Result<(), String> {
    if let Ok(mut st) = pm.sync_state.lock() {
        st.fullscreen = fullscreen;
    }
    #[cfg(target_os = "windows")]
    if let Some(win) = app.get_webview_window("main") {
        let _ = win.set_fullscreen(fullscreen);
        let minimized = win.is_minimized().unwrap_or(false);
        let scale = win.scale_factor().unwrap_or(1.0);
        if let (Ok(pos), Ok(size)) = (win.inner_position(), win.inner_size()) {
            if pos.x > -30000 && size.width > 160 && size.height > 120 {
                pm.set_window_bounds(pos.x, pos.y, size.width as i32, size.height as i32, minimized, scale);
            }
        }
        if let Ok(hwnd) = win.hwnd() {
            pm.sync_window_geometry(&app, Some(hwnd.0 as isize));
        }
    }
    #[cfg(not(target_os = "windows"))]
    let _ = app;
    Ok(())
}

#[tauri::command]
pub async fn player_stop_and_hide(
    app: AppHandle,
    pm: State<'_, PlayerManager>,
    net_server: State<'_, crate::net::LocalServer>,
) -> Result<(), String> {
    let _lifecycle_guard = pm.lifecycle_mutex.lock().await;
    pm.running.store(false, Ordering::SeqCst);
    let stopped_gen = pm.session_gen.fetch_add(1, Ordering::SeqCst);
    pm.sub_user_disabled.store(false, Ordering::SeqCst);
    pm.audio_passthrough.store(false, Ordering::SeqCst);
    net_server.clear_targets();
    // Tear down libmpv handle asynchronously so FFmpeg/D3D11 shutdown never freezes WebView2
    if let Ok(mut guard) = pm.handle.lock() {
        if let Some(old_mpv) = guard.take() {
            let _ = old_mpv.command(&["stop"]);
            std::thread::spawn(move || drop(old_mpv));
        }
    }
    if stopped_gen > 0 {
        std::thread::spawn(move || sub_loader::cleanup_session_subs(stopped_gen));
    }
    if let Ok(mut st) = pm.sync_state.lock() {
        st.player_active = false;
        st.fullscreen = false;
    }
    #[cfg(target_os = "windows")]
    if let Some(win) = app.get_webview_window("main") {
        let _ = win.set_always_on_top(false);
        let _ = win.set_fullscreen(false);
        if let Ok(hwnd) = win.hwnd() {
            pm.sync_window_geometry(&app, Some(hwnd.0 as isize));
        }
    }
    #[cfg(not(target_os = "windows"))]
    let _ = app;
    Ok(())
}

#[tauri::command]
pub fn open_in_external_player(
    net_server: State<'_, crate::net::LocalServer>,
    player_kind: String,
    url: String,
    title: String,
) -> Result<(), String> {
    external_player::launch_external_with_port(&player_kind, &url, &title, Some(net_server.port))
}
