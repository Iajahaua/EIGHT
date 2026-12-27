use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::HashSet;
use std::time::Duration;
use tauri::State;

use crate::net::AppHttpClient;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PluginSearchResult {
    pub id: String,
    pub tmdb_id: Option<i64>,
    pub imdb_id: Option<String>,
    pub title: String,
    pub overview: String,
    pub media_type: String,
    pub poster_url: Option<String>,
    pub backdrop_url: Option<String>,
    pub year: Option<i64>,
    pub rating: Option<f64>,
    pub source_addon: String,
}

fn split_base_and_query(raw: &str) -> (String, Option<String>) {
    let trimmed = raw.trim();
    let (before_q, query) = match trimmed.split_once('?') {
        Some((b, q)) => (b, Some(q.to_string())),
        None => (trimmed, None),
    };
    let clean = before_q
        .strip_suffix("/manifest.json")
        .unwrap_or(before_q)
        .trim_end_matches('/')
        .to_string();
    (clean, query)
}

fn encode_search_segment(q: &str) -> String {
    url::form_urlencoded::byte_serialize(q.trim().as_bytes()).collect()
}

pub fn dedupe_plugin_search_results(items: Vec<PluginSearchResult>) -> Vec<PluginSearchResult> {
    let mut seen: HashSet<String> = HashSet::new();
    let mut out = Vec::new();
    for item in items {
        let norm_title = item.title.trim().to_ascii_lowercase();
        if norm_title.is_empty() {
            continue;
        }
        let year_key = item.year.unwrap_or(0);
        let key = format!("{}|{}|{}", norm_title, item.media_type.to_ascii_uppercase(), year_key);
        if seen.insert(key) {
            out.push(item);
        }
    }
    out
}

async fn search_single_stremio_addon(
    http: &AppHttpClient,
    addon_url: String,
    encoded_query: String,
) -> Vec<PluginSearchResult> {
    let (clean_base, extra_q) = split_base_and_query(&addon_url);
    let manifest_url = match extra_q.as_deref().filter(|s| !s.is_empty()) {
        Some(q) => format!("{clean_base}/manifest.json?{q}"),
        None => format!("{clean_base}/manifest.json"),
    };
    if crate::security::url_guard::validate_public_http_url(&manifest_url).is_err() {
        return Vec::new();
    }
    let Ok(resp) = http.client.get(&manifest_url).send().await else {
        return Vec::new();
    };
    if !resp.status().is_success() {
        return Vec::new();
    }
    let Ok(manifest) = resp.json::<Value>().await else {
        return Vec::new();
    };
    let addon_name = manifest
        .get("name")
        .and_then(|v| v.as_str())
        .unwrap_or("Addon")
        .to_string();
    let Some(catalogs) = manifest.get("catalogs").and_then(|v| v.as_array()) else {
        return Vec::new();
    };

    let mut search_futs = Vec::new();
    for cat in catalogs.iter().take(4) {
        let supports_search = cat
            .get("extra")
            .and_then(|e| e.as_array())
            .map(|arr| {
                arr.iter()
                    .any(|x| x.get("name").and_then(|n| n.as_str()) == Some("search"))
            })
            .unwrap_or(false);
        if !supports_search {
            continue;
        }
        let Some(ctype) = cat.get("type").and_then(|v| v.as_str()) else {
            continue;
        };
        let Some(cid) = cat.get("id").and_then(|v| v.as_str()) else {
            continue;
        };
        let base_path = format!("{clean_base}/catalog/{ctype}/{cid}/search={encoded_query}.json");
        let search_url = match extra_q.as_deref().filter(|s| !s.is_empty()) {
            Some(q) => format!("{base_path}?{q}"),
            None => base_path,
        };
        if crate::security::url_guard::validate_public_http_url(&search_url).is_err() {
            continue;
        }
        let client = http.client.clone();
        let mtype = if ctype.eq_ignore_ascii_case("series")
            || ctype.eq_ignore_ascii_case("tv")
            || ctype.eq_ignore_ascii_case("anime")
        {
            "TV_SERIES".to_string()
        } else {
            "MOVIE".to_string()
        };
        let src_name = addon_name.clone();
        search_futs.push(async move {
            let resp = client.get(&search_url).send().await.ok()?;
            if !resp.status().is_success() {
                return None;
            }
            let json = resp.json::<Value>().await.ok()?;
            let metas = json.get("metas").and_then(|m| m.as_array())?;
            let rows: Vec<PluginSearchResult> = metas
                .iter()
                .take(15)
                .filter_map(|m| {
                    let id = m.get("id").and_then(|v| v.as_str())?.to_string();
                    let title = m.get("name").and_then(|v| v.as_str())?.to_string();
                    let year = m
                        .get("releaseInfo")
                        .and_then(|v| v.as_str())
                        .map(|s| s.chars().take(4).collect::<String>())
                        .and_then(|y| y.parse::<i64>().ok());
                    Some(PluginSearchResult {
                        tmdb_id: id.strip_prefix("tmdb:").and_then(|x| x.parse::<i64>().ok()),
                        imdb_id: if id.starts_with("tt") {
                            Some(id.clone())
                        } else {
                            None
                        },
                        id,
                        title,
                        overview: m
                            .get("description")
                            .and_then(|v| v.as_str())
                            .unwrap_or("")
                            .to_string(),
                        media_type: mtype.clone(),
                        poster_url: m.get("poster").and_then(|v| v.as_str()).map(String::from),
                        backdrop_url: m
                            .get("background")
                            .and_then(|v| v.as_str())
                            .map(String::from),
                        year,
                        rating: m
                            .get("imdbRating")
                            .and_then(|v| v.as_str())
                            .and_then(|s| s.parse::<f64>().ok()),
                        source_addon: src_name.clone(),
                    })
                })
                .collect();
            Some(rows)
        });
    }

    futures_util::future::join_all(search_futs)
        .await
        .into_iter()
        .flatten()
        .flatten()
        .collect()
}

#[tauri::command]
pub async fn plugins_search_media(
    http: State<'_, AppHttpClient>,
    query: String,
    stremio_addons: Vec<String>,
) -> Result<Vec<PluginSearchResult>, String> {
    let trimmed = query.trim();
    if trimmed.is_empty() {
        return Ok(Vec::new());
    }
    let encoded = encode_search_segment(trimmed);
    let addon_futs = stremio_addons
        .into_iter()
        .filter(|u| {
            let l = u.to_ascii_lowercase();
            !l.trim().is_empty() && !l.contains("opensubtitles")
        })
        .take(6)
        .map(|addon_url| {
            let http_ref = http.inner().clone();
            let eq = encoded.clone();
            async move { search_single_stremio_addon(&http_ref, addon_url, eq).await }
        });

    let all_res = tokio::time::timeout(
        Duration::from_millis(4500),
        futures_util::future::join_all(addon_futs),
    )
    .await
    .unwrap_or_default();
    let flat: Vec<PluginSearchResult> = all_res.into_iter().flatten().collect();
    Ok(dedupe_plugin_search_results(flat))
}
