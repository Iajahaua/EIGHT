use serde_json::Value;
use std::collections::HashMap;
use crate::net::AppHttpClient;
use super::models::{CatalogRow, MediaItem, StremioStreamItem, StremioSubtitleItem};

fn split_stremio_base_and_query(raw: &str) -> (String, Option<String>) {
    let trimmed = raw.trim();
    let (before_q, query) = match trimmed.split_once('?') {
        Some((b, q)) => (b, Some(q.to_string())),
        None => (trimmed, None),
    };
    let clean_base = before_q
        .strip_suffix("/manifest.json")
        .unwrap_or(before_q)
        .trim_end_matches('/')
        .to_string();
    (clean_base, query)
}

fn build_addon_endpoint(clean_base: &str, query: Option<&str>, path: &str) -> String {
    match query.filter(|q| !q.is_empty()) {
        Some(q) => format!("{clean_base}{path}?{q}"),
        None => format!("{clean_base}{path}"),
    }
}

pub async fn fetch_stremio_home_catalogs(
    http: &AppHttpClient,
    addon_base_urls: &[String],
) -> Vec<CatalogRow> {
    let futs = addon_base_urls.iter().take(4).map(|raw_url| {
        let trimmed = raw_url.trim().to_string();
        let client = http.client.clone();
        async move {
            let mut addon_rows = Vec::new();
            if trimmed.is_empty() || trimmed.contains("opensubtitles") || trimmed.contains("torrentio") {
                return addon_rows;
            }
            let (clean_base, query) = split_stremio_base_and_query(&trimmed);
            let manifest_url = build_addon_endpoint(&clean_base, query.as_deref(), "/manifest.json");
            let Ok(resp) = client.get(&manifest_url).send().await else {
                return addon_rows;
            };
            if !resp.status().is_success() {
                return addon_rows;
            }
            let Ok(manifest) = resp.json::<Value>().await else {
                return addon_rows;
            };
            let addon_name = manifest
                .get("name")
                .and_then(|v| v.as_str())
                .unwrap_or("Addon")
                .to_string();
            let Some(cats) = manifest.get("catalogs").and_then(|v| v.as_array()) else {
                return addon_rows;
            };
            let cat_futs = cats.iter().take(2).map(|cat| {
                let client_c = client.clone();
                let clean_base_c = clean_base.clone();
                let query_c = query.clone();
                let addon_name_c = addon_name.clone();
                async move {
                    let needs_search = cat
                        .get("extra")
                        .and_then(|e| e.as_array())
                        .map(|arr| {
                            arr.iter().any(|x| {
                                x.get("name").and_then(|n| n.as_str()) == Some("search")
                                    && x.get("isRequired").and_then(|r| r.as_bool()) == Some(true)
                            })
                        })
                        .unwrap_or(false);
                    if needs_search {
                        return None;
                    }
                    let ctype = cat.get("type").and_then(|v| v.as_str())?;
                    let cid = cat.get("id").and_then(|v| v.as_str())?;
                    let cname = cat.get("name").and_then(|v| v.as_str()).unwrap_or(cid);
                    let cat_url = build_addon_endpoint(
                        &clean_base_c,
                        query_c.as_deref(),
                        &format!("/catalog/{ctype}/{cid}.json"),
                    );
                    let cat_resp = client_c.get(&cat_url).send().await.ok()?;
                    if !cat_resp.status().is_success() {
                        return None;
                    }
                    let cat_json = cat_resp.json::<Value>().await.ok()?;
                    let media_type = if ctype.eq_ignore_ascii_case("series")
                        || ctype.eq_ignore_ascii_case("tv")
                        || ctype.eq_ignore_ascii_case("anime")
                    {
                        "TV_SERIES".to_string()
                    } else {
                        "MOVIE".to_string()
                    };
                    let items: Vec<MediaItem> = cat_json
                        .get("metas")
                        .and_then(|m| m.as_array())
                        .map(|arr| {
                            arr.iter()
                                .take(18)
                                .filter_map(|m| {
                                    let id = m.get("id").and_then(|v| v.as_str())?;
                                    let title = m.get("name").and_then(|v| v.as_str())?;
                                    let year = m
                                        .get("releaseInfo")
                                        .and_then(|v| v.as_str())
                                        .and_then(|s| s.get(0..4))
                                        .and_then(|y| y.parse::<i64>().ok());
                                    Some(MediaItem {
                                        id: id.to_string(),
                                        tmdb_id: id.strip_prefix("tmdb:").and_then(|x| x.parse::<i64>().ok()),
                                        imdb_id: if id.starts_with("tt") { Some(id.to_string()) } else { None },
                                        title: title.to_string(),
                                        overview: m.get("description").and_then(|v| v.as_str()).unwrap_or("").to_string(),
                                        media_type: media_type.clone(),
                                        poster_url: m.get("poster").and_then(|v| v.as_str()).map(String::from),
                                        backdrop_url: m.get("background").and_then(|v| v.as_str()).map(String::from),
                                        logo_url: m.get("logo").and_then(|v| v.as_str()).map(String::from),
                                        rating: m
                                            .get("imdbRating")
                                            .and_then(|v| v.as_str())
                                            .and_then(|s| s.parse::<f64>().ok()),
                                        year,
                                        genres: m
                                            .get("genres")
                                            .and_then(|g| g.as_array())
                                            .map(|a| a.iter().filter_map(|x| x.as_str().map(String::from)).collect())
                                            .unwrap_or_default(),
                                    })
                                })
                                .collect()
                        })
                        .unwrap_or_default();
                    if items.is_empty() {
                        None
                    } else {
                        Some(CatalogRow {
                            id: format!("stremio:{cid}"),
                            title: format!("{addon_name_c} · {cname}"),
                            eyebrow: Some("ADDON CATALOG".to_string()),
                            is_top_10: false,
                            items,
                        })
                    }
                }
            });
            addon_rows.extend(futures_util::future::join_all(cat_futs).await.into_iter().flatten());
            addon_rows
        }
    });
    futures_util::future::join_all(futs).await.into_iter().flatten().collect()
}

pub fn build_stremio_stream_url(base_url: &str, media_type: &str, media_id: &str) -> String {
    let (clean_base, query) = split_stremio_base_and_query(base_url);
    let stremio_type = if media_type.eq_ignore_ascii_case("TV_SERIES")
        || media_type.eq_ignore_ascii_case("series")
        || media_type.eq_ignore_ascii_case("tv")
        || media_type.eq_ignore_ascii_case("anime")
    {
        "series"
    } else {
        "movie"
    };
    build_addon_endpoint(&clean_base, query.as_deref(), &format!("/stream/{stremio_type}/{media_id}.json"))
}

pub fn build_stremio_subtitle_url(base_url: &str, media_type: &str, media_id: &str) -> String {
    let (clean_base, query) = split_stremio_base_and_query(base_url);
    let stremio_type = if media_type.eq_ignore_ascii_case("TV_SERIES")
        || media_type.eq_ignore_ascii_case("series")
        || media_type.eq_ignore_ascii_case("tv")
        || media_type.eq_ignore_ascii_case("anime")
    {
        "series"
    } else {
        "movie"
    };
    build_addon_endpoint(&clean_base, query.as_deref(), &format!("/subtitles/{stremio_type}/{media_id}.json"))
}

pub fn parse_stremio_streams(raw_json: &str) -> Vec<StremioStreamItem> {
    let Ok(val) = serde_json::from_str::<Value>(raw_json) else {
        return Vec::new();
    };
    let Some(arr) = val.get("streams").and_then(|s| s.as_array()) else {
        return Vec::new();
    };
    arr.iter()
        .filter_map(|item| {
            let url = item.get("url").and_then(|u| u.as_str()).map(String::from);
            let info_hash = item.get("infoHash").and_then(|h| h.as_str()).map(String::from);
            if url.is_none() && info_hash.is_none() {
                return None;
            }
            let mut headers = HashMap::new();
            if let Some(hdrs) = item.pointer("/behaviorHints/proxyHeaders/request").and_then(|h| h.as_object()) {
                for (k, v) in hdrs {
                    if let Some(vs) = v.as_str() {
                        headers.insert(k.clone(), vs.to_string());
                    }
                }
            }
            let file_size = item
                .pointer("/behaviorHints/videoSize")
                .and_then(|v| v.as_u64());
            let sources = item
                .get("sources")
                .and_then(|s| s.as_array())
                .map(|a| a.iter().filter_map(|v| v.as_str().map(String::from)).collect())
                .unwrap_or_default();
            let subtitles = item
                .get("subtitles")
                .and_then(|s| s.as_array())
                .map(|a| {
                    a.iter()
                        .filter_map(|sub| {
                            let s_url = sub.get("url").and_then(|u| u.as_str())?.to_string();
                            let lang = sub.get("lang").and_then(|l| l.as_str()).unwrap_or("und").to_string();
                            let label = sub.get("label").and_then(|l| l.as_str()).map(String::from);
                            Some(StremioSubtitleItem { url: s_url, lang, label })
                        })
                        .collect()
                })
                .unwrap_or_default();
            Some(StremioStreamItem {
                name: item.get("name").and_then(|n| n.as_str()).unwrap_or("Stremio").to_string(),
                title: item.get("title").or_else(|| item.get("description")).and_then(|t| t.as_str()).unwrap_or("Stream").to_string(),
                url,
                info_hash,
                file_idx: item.get("fileIdx").and_then(|i| i.as_u64()).map(|n| n as usize),
                headers,
                file_size,
                sources,
                subtitles,
            })
        })
        .collect()
}

pub fn parse_stremio_subtitles(raw_json: &str) -> Vec<StremioSubtitleItem> {
    let Ok(val) = serde_json::from_str::<Value>(raw_json) else {
        return Vec::new();
    };
    let Some(arr) = val.get("subtitles").and_then(|s| s.as_array()) else {
        return Vec::new();
    };
    arr.iter()
        .filter_map(|sub| {
            let url = sub.get("url").and_then(|u| u.as_str())?.trim().to_string();
            if url.is_empty() {
                return None;
            }
            let lang = sub
                .get("lang")
                .and_then(|l| l.as_str())
                .unwrap_or("und")
                .trim()
                .to_string();
            let label = sub.get("label").and_then(|l| l.as_str()).map(String::from);
            Some(StremioSubtitleItem { url, lang, label })
        })
        .collect()
}

pub async fn fetch_stremio_streams(
    http: &AppHttpClient,
    addon_base_url: &str,
    media_type: &str,
    media_id: &str,
) -> Result<Vec<StremioStreamItem>, String> {
    let url = build_stremio_stream_url(addon_base_url, media_type, media_id);
    let resp = http.client.get(&url).send().await.map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("Stremio addon HTTP {}", resp.status()));
    }
    let raw = resp.text().await.map_err(|e| e.to_string())?;
    Ok(parse_stremio_streams(&raw))
}

pub async fn fetch_stremio_subtitles(
    http: &AppHttpClient,
    addon_base_url: &str,
    media_type: &str,
    media_id: &str,
) -> Result<Vec<StremioSubtitleItem>, String> {
    let url = build_stremio_subtitle_url(addon_base_url, media_type, media_id);
    let resp = http.client.get(&url).send().await.map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("Stremio subtitles HTTP {}", resp.status()));
    }
    let raw = resp.text().await.map_err(|e| e.to_string())?;
    Ok(parse_stremio_subtitles(&raw))
}
