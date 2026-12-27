pub mod all_debrid;
pub mod real_debrid;

#[cfg(test)]
mod tests;

use tauri::State;
use crate::net::AppHttpClient;
use real_debrid::ResolvedDebridStream;

pub fn build_magnet_from_hash(info_hash: &str) -> String {
    let clean = info_hash.trim();
    if clean.to_ascii_lowercase().starts_with("magnet:") {
        clean.to_string()
    } else {
        format!("magnet:?xt=urn:btih:{clean}")
    }
}

pub fn matches_episode_name(name: &str, season: u32, episode: u32) -> bool {
    let pat = format!(r"(?i)(?:^|[^a-z0-9])(?:s0?{season}\s*e0?{episode}|{season}x0?{episode})(?:[^0-9]|$)");
    regex::Regex::new(&pat)
        .map(|re| re.is_match(name))
        .unwrap_or(false)
}

#[tauri::command]
pub async fn debrid_resolve_stream(
    http: State<'_, AppHttpClient>,
    provider: String,
    api_key: String,
    magnet_or_hash: String,
    season: Option<u32>,
    episode: Option<u32>,
    file_idx: Option<usize>,
) -> Result<ResolvedDebridStream, String> {
    if api_key.trim().is_empty() {
        return Err("Debrid API key is missing in Settings -> Integrations".into());
    }
    let magnet = build_magnet_from_hash(&magnet_or_hash);
    match provider.as_str() {
        "alldebrid" => {
            all_debrid::resolve_magnet_alldebrid(&http, &api_key, &magnet, season, episode, file_idx).await
        }
        "torbox" => {
            all_debrid::resolve_magnet_torbox(&http, &api_key, &magnet, season, episode, file_idx).await
        }
        _ => real_debrid::resolve_magnet(&http, &api_key, &magnet, season, episode, file_idx).await,
    }
}
