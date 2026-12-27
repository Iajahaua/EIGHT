use base64::{engine::general_purpose::URL_SAFE_NO_PAD, Engine as _};
use rand::RngCore;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use crate::net::AppHttpClient;

pub const SIMKL_BASE_URL: &str = "https://api.simkl.com";
pub const SIMKL_AUTHORIZE_URL: &str = "https://simkl.com/oauth2/authorize";
pub const SIMKL_REDIRECT_URI: &str = "Euthopiar://auth/simkl";

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct SimklTokenResponse {
    pub access_token: String,
    pub token_type: Option<String>,
    pub scope: Option<String>,
}

pub fn create_pkce_challenge() -> (String, String, String) {
    let mut bytes = [0u8; 32];
    rand::thread_rng().fill_bytes(&mut bytes);
    let verifier = URL_SAFE_NO_PAD.encode(bytes);
    let digest = Sha256::digest(verifier.as_bytes());
    let challenge = URL_SAFE_NO_PAD.encode(digest);
    let state = uuid::Uuid::new_v4().simple().to_string();
    (verifier, challenge, state)
}

pub fn build_authorize_url(client_id: &str, challenge: &str, state: &str) -> String {
    let encoded_redirect: String = url::form_urlencoded::byte_serialize(SIMKL_REDIRECT_URI.as_bytes()).collect();
    let encoded_challenge: String = url::form_urlencoded::byte_serialize(challenge.as_bytes()).collect();
    let encoded_state: String = url::form_urlencoded::byte_serialize(state.as_bytes()).collect();
    format!(
        "{SIMKL_AUTHORIZE_URL}?response_type=code&client_id={}&redirect_uri={encoded_redirect}&code_challenge={encoded_challenge}&code_challenge_method=S256&state={encoded_state}",
        client_id.trim()
    )
}

pub async fn exchange_code(
    http: &AppHttpClient,
    client_id: &str,
    code: &str,
    code_verifier: &str,
) -> Result<SimklTokenResponse, String> {
    let resp = http
        .client
        .post(format!("{SIMKL_BASE_URL}/oauth2/token"))
        .header("simkl-api-key", client_id.trim())
        .json(&serde_json::json!({
            "grant_type": "authorization_code",
            "client_id": client_id.trim(),
            "redirect_uri": SIMKL_REDIRECT_URI,
            "code": code,
            "code_verifier": code_verifier,
        }))
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("Simkl token exchange HTTP {}", resp.status()));
    }
    resp.json::<SimklTokenResponse>().await.map_err(|e| e.to_string())
}
