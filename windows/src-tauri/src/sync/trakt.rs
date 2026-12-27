use serde::{Deserialize, Serialize};
use crate::net::AppHttpClient;

pub const TRAKT_BASE_URL: &str = "https://api.trakt.tv";
pub const TRAKT_AUTHORIZE_URL: &str = "https://trakt.tv/oauth/authorize";
pub const TRAKT_REDIRECT_URI: &str = "https://thearcreactorguy.github.io/Euthopiar/auth/trakt/";

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct TraktDeviceCodeResponse {
    pub device_code: String,
    pub user_code: String,
    pub verification_url: String,
    pub expires_in: u64,
    pub interval: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct TraktTokenResponse {
    pub access_token: String,
    pub refresh_token: String,
    pub expires_in: u64,
    pub created_at: Option<u64>,
}

pub async fn generate_device_code(
    http: &AppHttpClient,
    client_id: &str,
) -> Result<TraktDeviceCodeResponse, String> {
    if client_id.trim().is_empty() {
        return Err("Trakt Client ID missing. Set it in Settings -> Integrations.".into());
    }
    let resp = http
        .client
        .post(format!("{TRAKT_BASE_URL}/oauth/device/code"))
        .json(&serde_json::json!({ "client_id": client_id.trim() }))
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("Trakt device code HTTP {}", resp.status()));
    }
    resp.json::<TraktDeviceCodeResponse>()
        .await
        .map_err(|e| e.to_string())
}

pub async fn poll_device_token(
    http: &AppHttpClient,
    client_id: &str,
    client_secret: &str,
    device_code: &str,
) -> Result<Option<TraktTokenResponse>, String> {
    let resp = http
        .client
        .post(format!("{TRAKT_BASE_URL}/oauth/device/token"))
        .json(&serde_json::json!({
            "code": device_code,
            "client_id": client_id.trim(),
            "client_secret": client_secret.trim(),
        }))
        .send()
        .await
        .map_err(|e| e.to_string())?;

    if resp.status().as_u16() == 400 || resp.status().as_u16() == 429 {
        return Ok(None); // Authorization pending / rate limit backoff
    }
    if !resp.status().is_success() {
        return Err(format!("Trakt device token poll HTTP {}", resp.status()));
    }
    let tok = resp.json::<TraktTokenResponse>().await.map_err(|e| e.to_string())?;
    Ok(Some(tok))
}

pub async fn scrobble(
    http: &AppHttpClient,
    client_id: &str,
    access_token: &str,
    action: &str,
    tmdb_id: i64,
    media_type: &str,
    progress_percent: f64,
    season: Option<u32>,
    episode: Option<u32>,
) -> Result<(), String> {
    let endpoint = match action {
        "start" | "pause" | "stop" => action,
        other => return Err(format!("Invalid Trakt scrobble action: {other}")),
    };
    let is_tv = media_type.eq_ignore_ascii_case("TV_SERIES")
        || media_type.eq_ignore_ascii_case("tv")
        || media_type.eq_ignore_ascii_case("series")
        || media_type.eq_ignore_ascii_case("anime");
    let payload = if is_tv {
        serde_json::json!({
            "show": { "ids": { "tmdb": tmdb_id } },
            "episode": { "season": season.unwrap_or(1), "number": episode.unwrap_or(1) },
            "progress": progress_percent
        })
    } else {
        serde_json::json!({ "movie": { "ids": { "tmdb": tmdb_id } }, "progress": progress_percent })
    };

    let resp = http
        .client
        .post(format!("{TRAKT_BASE_URL}/scrobble/{endpoint}"))
        .header("trakt-api-version", "2")
        .header("trakt-api-key", client_id.trim())
        .header("Authorization", format!("Bearer {access_token}"))
        .json(&payload)
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("Trakt scrobble HTTP {}", resp.status()));
    }
    Ok(())
}
