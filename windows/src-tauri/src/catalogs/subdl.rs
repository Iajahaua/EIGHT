use serde::Deserialize;
use crate::net::AppHttpClient;
use super::models::SubDlSubtitleTrack;

#[derive(Deserialize)]
struct SubDlResponse {
    #[serde(default)]
    subtitles: Vec<SubDlItem>,
}

#[derive(Deserialize)]
struct SubDlItem {
    #[serde(default)]
    release_name: String,
    #[serde(default)]
    name: String,
    #[serde(default)]
    lang: String,
    #[serde(default)]
    url: String,
    #[serde(default)]
    hearing_impaired: bool,
}

pub fn parse_subdl_response(raw: &str, clean_lang: &str) -> Vec<SubDlSubtitleTrack> {
    let Ok(parsed) = serde_json::from_str::<SubDlResponse>(raw) else {
        return Vec::new();
    };
    parsed
        .subtitles
        .into_iter()
        .filter(|s| !s.url.trim().is_empty())
        .take(16)
        .map(|sub| {
            let full_url = if sub.url.starts_with("http") {
                sub.url
            } else {
                format!("https://dl.subdl.com/{}", sub.url.trim_start_matches('/'))
            };
            let code = if sub.lang.trim().is_empty() {
                if clean_lang.is_empty() || clean_lang == "all" {
                    "EN".to_string()
                } else {
                    clean_lang.to_uppercase()
                }
            } else {
                sub.lang.to_uppercase()
            };
            let release = if !sub.release_name.trim().is_empty() {
                sub.release_name.trim().to_string()
            } else {
                sub.name.trim().to_string()
            };
            let label = if !release.is_empty() {
                let short: String = release.chars().take(26).collect();
                format!("{code} · {short}")
            } else {
                format!("{code} (SubDL)")
            };
            SubDlSubtitleTrack {
                url: full_url,
                language: code,
                label,
                hearing_impaired: sub.hearing_impaired,
            }
        })
        .collect()
}

pub async fn search_subtitles(
    http: &AppHttpClient,
    tmdb_id: Option<&str>,
    imdb_id: Option<&str>,
    media_type: &str,
    season: Option<u32>,
    episode: Option<u32>,
    language: &str,
    api_key: &str,
) -> Result<Vec<SubDlSubtitleTrack>, String> {
    if api_key.trim().is_empty() {
        return Err("SubDL API key not configured in Settings -> Integrations".into());
    }
    let clean_type = if media_type.eq_ignore_ascii_case("tv")
        || media_type.eq_ignore_ascii_case("TV_SERIES")
        || media_type.eq_ignore_ascii_case("series")
        || media_type.eq_ignore_ascii_case("anime")
    {
        "tv"
    } else {
        "movie"
    };
    let enc = |s: &str| -> String {
        url::form_urlencoded::byte_serialize(s.trim().as_bytes()).collect()
    };
    let clean_lang = language.trim().to_lowercase();
    let mut url = format!("https://api.subdl.com/api/v1/subtitles?api_key={}&type={clean_type}", enc(api_key));
    if let Some(tid) = tmdb_id.filter(|s| !s.trim().is_empty()) {
        url.push_str(&format!("&tmdb_id={}", enc(tid)));
    }
    if let Some(iid) = imdb_id.filter(|s| !s.trim().is_empty()) {
        url.push_str(&format!("&imdb_id={}", enc(iid)));
    }
    if let Some(s) = season.filter(|&n| n > 0) {
        url.push_str(&format!("&season_number={s}"));
    }
    if let Some(e) = episode.filter(|&n| n > 0) {
        url.push_str(&format!("&episode_number={e}"));
    }
    if !clean_lang.is_empty() && clean_lang != "all" {
        url.push_str(&format!("&languages={}", enc(&clean_lang)));
    }

    let resp = http
        .client
        .get(&url)
        .send()
        .await
        .map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("SubDL API HTTP {}", resp.status()));
    }
    let raw = resp.text().await.map_err(|e| e.to_string())?;
    Ok(parse_subdl_response(&raw, &clean_lang))
}
