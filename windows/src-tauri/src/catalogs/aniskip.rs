use serde::Deserialize;
use crate::net::AppHttpClient;
use super::models::SkipInterval;

#[derive(Deserialize)]
struct AniSkipResponse {
    #[serde(default)]
    found: bool,
    #[serde(default)]
    results: Vec<AniSkipResult>,
}

#[derive(Deserialize)]
struct AniSkipResult {
    interval: AniSkipRange,
    #[serde(alias = "skipType")]
    skip_type: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct AniSkipRange {
    start_time: f64,
    end_time: f64,
}

pub fn parse_aniskip_response(raw: &str) -> Vec<SkipInterval> {
    let Ok(parsed) = serde_json::from_str::<AniSkipResponse>(raw) else {
        return Vec::new();
    };
    if !parsed.found {
        return Vec::new();
    }
    parsed
        .results
        .into_iter()
        .filter(|r| r.interval.end_time > r.interval.start_time)
        .map(|r| SkipInterval {
            kind: r.skip_type,
            start_sec: r.interval.start_time,
            end_sec: r.interval.end_time,
        })
        .collect()
}

pub async fn resolve_mal_id_by_title(http: &AppHttpClient, title: &str) -> Option<i64> {
    let trimmed = title.trim();
    if trimmed.is_empty() {
        return None;
    }
    let encoded: String = url::form_urlencoded::byte_serialize(trimmed.as_bytes()).collect();
    let url = format!("https://api.jikan.moe/v4/anime?q={encoded}&limit=1");
    let resp = http.client.get(&url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let val: serde_json::Value = resp.json().await.ok()?;
    val.pointer("/data/0/mal_id").and_then(|v| v.as_i64())
}

pub async fn fetch_skip_intervals(
    http: &AppHttpClient,
    mal_id: i64,
    episode: u32,
) -> Vec<SkipInterval> {
    let url = format!(
        "https://api.aniskip.com/v2/skip-times/{mal_id}/{episode}?types=op&types=ed&episodeLength=0"
    );
    match http.client.get(&url).send().await {
        Ok(resp) if resp.status().is_success() => {
            let text = resp.text().await.unwrap_or_default();
            parse_aniskip_response(&text)
        }
        _ => Vec::new(),
    }
}
