use serde::Serialize;
use std::collections::HashMap;
use tauri::{AppHandle, WebviewUrl, WebviewWindowBuilder};

#[derive(Debug, Clone, Serialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct OAuthCallbackParams {
    pub code: String,
    pub state: Option<String>,
    pub raw_url: String,
}

pub fn parse_oauth_callback_url(raw_url: &str, expected_prefix: &str) -> Option<OAuthCallbackParams> {
    if !raw_url.to_lowercase().starts_with(&expected_prefix.to_lowercase()) {
        return None;
    }
    let parsed = url::Url::parse(raw_url).ok()?;
    let pairs: HashMap<String, String> = parsed.query_pairs().into_owned().collect();
    let code = pairs.get("code")?.clone();
    if code.trim().is_empty() {
        return None;
    }
    Some(OAuthCallbackParams {
        code,
        state: pairs.get("state").cloned(),
        raw_url: raw_url.to_string(),
    })
}

pub fn validate_oauth_auth_url(auth_url: &str) -> Result<tauri::Url, String> {
    let validated = crate::security::url_guard::validate_public_http_url(auth_url)?;
    if validated.scheme() != "https" {
        return Err("OAuth URL must use https://".into());
    }
    if !validated.username().is_empty() || validated.password().is_some() {
        return Err("OAuth URL must not include credentials".into());
    }
    if validated.port().is_some() && validated.port() != Some(443) {
        return Err("OAuth URL must use standard HTTPS port".into());
    }
    let host = validated
        .host_str()
        .ok_or_else(|| "OAuth URL is missing a host".to_string())?;
    if !host.eq_ignore_ascii_case("trakt.tv") && !host.eq_ignore_ascii_case("simkl.com") {
        return Err(format!("Disallowed OAuth host: {host}"));
    }
    validated
        .as_str()
        .parse::<tauri::Url>()
        .map_err(|e| format!("Invalid OAuth URL: {e}"))
}

/// Opens a centered Tauri OAuth WebView2 window and intercepts navigation back to `Euthopiar://auth/...`.
/// Works cleanly on both NSIS-installed and portable .zip builds without Windows Registry edits.
pub async fn open_oauth_interceptor(
    app: &AppHandle,
    auth_url: &str,
    expected_prefix: &str,
    window_title: &str,
) -> Result<OAuthCallbackParams, String> {
    let parsed = validate_oauth_auth_url(auth_url)?;
    let label = format!("oauth_{}", uuid::Uuid::new_v4().simple());
    let prefix = expected_prefix.to_string();

    let (tx, rx) = tokio::sync::oneshot::channel::<OAuthCallbackParams>();
    let tx_cell = std::sync::Arc::new(std::sync::Mutex::new(Some(tx)));
    let app_clone = app.clone();
    let title_clone = window_title.to_string();
    let (build_tx, build_rx) = tokio::sync::oneshot::channel::<Result<tauri::WebviewWindow, String>>();

    app.run_on_main_thread(move || {
        let tx_nav = std::sync::Arc::clone(&tx_cell);
        let built = WebviewWindowBuilder::new(&app_clone, &label, WebviewUrl::External(parsed))
            .title(title_clone)
            .inner_size(520.0, 680.0)
            .center()
            .on_navigation(move |nav_url| {
                if let Some(params) = parse_oauth_callback_url(nav_url.as_str(), &prefix) {
                    if let Some(sender) = tx_nav.lock().ok().and_then(|mut g| g.take()) {
                        let _ = sender.send(params);
                    }
                    return false;
                }
                nav_url.scheme() == "https"
                    && crate::security::url_guard::validate_public_http_url(nav_url.as_str()).is_ok()
            })
            .build()
            .map_err(|e| format!("Failed to open OAuth window: {e}"));
        let _ = build_tx.send(built);
    })
    .map_err(|e| format!("Failed to dispatch OAuth window: {e}"))?;

    let win = build_rx
        .await
        .map_err(|e| format!("OAuth window builder channel closed: {e}"))??;

    struct OAuthWindowGuard {
        app: AppHandle,
        win: Option<tauri::WebviewWindow>,
    }

    impl Drop for OAuthWindowGuard {
        fn drop(&mut self) {
            if let Some(w) = self.win.take() {
                let _ = self.app.run_on_main_thread(move || {
                    let _ = w.close();
                });
            }
        }
    }

    let _win_guard = OAuthWindowGuard {
        app: app.clone(),
        win: Some(win),
    };

    let result = tokio::time::timeout(std::time::Duration::from_secs(180), rx)
        .await
        .map_err(|_| "OAuth sign-in timed out".to_string())?
        .map_err(|_| "OAuth window closed before completing sign-in".to_string())?;

    Ok(result)
}
