use serde::{Deserialize, Serialize};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use tauri::{AppHandle, WebviewUrl, WebviewWindowBuilder};
use crate::net::AppHttpClient;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BrowserResolveResult {
    pub url: String,
    pub html: String,
    pub cookies: String,
}

const MAX_RESOLVE_FRAGMENT_BYTES: usize = 1_000_000;

struct BrowserWindowGuard {
    app: AppHandle,
    win: Option<tauri::WebviewWindow>,
    eval_task: Option<tokio::task::JoinHandle<()>>,
}

impl Drop for BrowserWindowGuard {
    fn drop(&mut self) {
        if let Some(task) = self.eval_task.take() {
            task.abort();
        }
        if let Some(w) = self.win.take() {
            let _ = self.app.run_on_main_thread(move || {
                let _ = w.close();
            });
        }
    }
}

fn origins_match(expected: &(String, String, Option<u16>), candidate_url: &str) -> bool {
    let Ok(parsed) = crate::security::url_guard::validate_public_http_url(candidate_url) else {
        return false;
    };
    parsed.scheme() == expected.0
        && parsed
            .host_str()
            .map(|h| h.to_ascii_lowercase())
            .as_deref()
            == Some(expected.1.as_str())
        && parsed.port_or_known_default() == expected.2
}

/// Spawns an invisible WebView2 window to clear JS/Cloudflare challenges and captures HTML + cookies via navigation interception.
pub async fn resolve_with_headless_webview(
    app: &AppHandle,
    http: &AppHttpClient,
    url: &str,
    wait_ms: u64,
) -> Result<BrowserResolveResult, String> {
    resolve_with_headless_webview_cancellable(app, http, url, wait_ms, None).await
}

pub async fn resolve_with_headless_webview_cancellable(
    app: &AppHandle,
    http: &AppHttpClient,
    url: &str,
    wait_ms: u64,
    cancel_flag: Option<Arc<AtomicBool>>,
) -> Result<BrowserResolveResult, String> {
    if cancel_flag
        .as_ref()
        .map(|f| f.load(Ordering::Relaxed))
        .unwrap_or(false)
    {
        return Err("Headless WebView2 resolve cancelled".into());
    }
    let validated = crate::security::url_guard::validate_public_http_url(url)?;
    let parsed: tauri::Url = validated
        .as_str()
        .parse()
        .map_err(|e| format!("Invalid URL: {e}"))?;
    let initial_origin = (
        validated.scheme().to_string(),
        validated.host_str().unwrap_or("").to_ascii_lowercase(),
        validated.port_or_known_default(),
    );
    let nav_origin = initial_origin.clone();
    let resolve_token = uuid::Uuid::new_v4().simple().to_string();
    let callback_prefix = format!("bynge-resolve://done/{resolve_token}#");
    let eval_token = resolve_token;
    let label = format!("cf_{}", uuid::Uuid::new_v4().simple());

    let (tx, rx) = tokio::sync::oneshot::channel::<BrowserResolveResult>();
    let tx_cell = Arc::new(std::sync::Mutex::new(Some(tx)));
    let app_clone = app.clone();
    let label_clone = label.clone();
    let (build_tx, build_rx) = tokio::sync::oneshot::channel::<Result<tauri::WebviewWindow, String>>();
    app.run_on_main_thread(move || {
        let tx_nav = Arc::clone(&tx_cell);
        let built = WebviewWindowBuilder::new(&app_clone, &label_clone, WebviewUrl::External(parsed))
            .title("EIGHT Resolver")
            .visible(false)
            .inner_size(1024.0, 720.0)
            .on_navigation(move |nav_url| {
                let raw = nav_url.as_str();
                if let Some(fragment) = raw.strip_prefix(&callback_prefix) {
                    if fragment.len() <= MAX_RESOLVE_FRAGMENT_BYTES {
                        if let Ok(decoded) = urlencoding_decode(fragment) {
                            if let Ok(parsed_res) = serde_json::from_str::<BrowserResolveResult>(&decoded) {
                                if origins_match(&nav_origin, &parsed_res.url) {
                                    if let Some(sender) = tx_nav.lock().ok().and_then(|mut g| g.take()) {
                                        let _ = sender.send(parsed_res);
                                    }
                                }
                            }
                        }
                    }
                    return false;
                }
                if raw.eq_ignore_ascii_case("about:blank") {
                    return true;
                }
                crate::security::url_guard::validate_public_http_url(raw).is_ok()
            })
            .build()
            .map_err(|e| format!("Failed to spawn headless WebView2: {e}"));
        let _ = build_tx.send(built);
    })
    .map_err(|e| format!("Main-thread dispatch failed for browser_bridge: {e}"))?;

    let win = build_rx
        .await
        .map_err(|e| format!("Headless WebView2 build channel closed: {e}"))??;

    let win_clone = win.clone();
    let eval_task = tokio::spawn(async move {
        tokio::time::sleep(std::time::Duration::from_millis(wait_ms.clamp(1200, 18000))).await;
        let script = format!(
            r#"
            (function(){{
                try {{
                    var html = document.documentElement ? document.documentElement.outerHTML : '';
                    if (html.length > 450000) html = html.slice(0, 450000);
                    var payload = JSON.stringify({{
                        url: window.location.href,
                        html: html,
                        cookies: document.cookie || ''
                    }});
                    window.location.href = 'bynge-resolve://done/{eval_token}#' + encodeURIComponent(payload);
                }} catch (_) {{}}
            }})();
        "#
        );
        let _ = win_clone.eval(&script);
    });

    let _guard = BrowserWindowGuard {
        app: app.clone(),
        win: Some(win),
        eval_task: Some(eval_task),
    };

    let cancel_fut = async {
        match cancel_flag {
            Some(flag) => {
                while !flag.load(Ordering::Relaxed) {
                    tokio::time::sleep(std::time::Duration::from_millis(50)).await;
                }
            }
            None => std::future::pending::<()>().await,
        }
    };

    let res = tokio::select! {
        out = tokio::time::timeout(std::time::Duration::from_secs(22), rx) => {
            out.map_err(|_| "Headless WebView2 challenge timed out".to_string())?
                .map_err(|e| e.to_string())?
        }
        _ = cancel_fut => {
            return Err("Headless WebView2 resolve cancelled".to_string());
        }
    };

    if !res.cookies.is_empty() && origins_match(&initial_origin, &res.url) {
        http.add_cookie_header(&res.url, &res.cookies);
    }
    Ok(res)
}

fn urlencoding_decode(input: &str) -> Result<String, String> {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            let hex_slice = std::str::from_utf8(&bytes[i + 1..i + 3]).map_err(|e| e.to_string())?;
            let val = u8::from_str_radix(hex_slice, 16).map_err(|e| e.to_string())?;
            out.push(val);
            i += 3;
        } else {
            out.push(bytes[i]);
            i += 1;
        }
    }
    String::from_utf8(out).map_err(|e| e.to_string())
}
