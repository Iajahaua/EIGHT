pub mod aniskip;
pub mod models;
pub mod stremio;
pub mod subdl;
pub mod tmdb;
pub mod youtube;

#[cfg(test)]
mod tests;

use tauri::State;
use crate::net::AppHttpClient;
use models::{
    CatalogRow, EpisodeItem, MediaDetails, MediaItem, SkipInterval, StremioStreamItem,
    StremioSubtitleItem, SubDlSubtitleTrack,
};

#[tauri::command]
pub async fn get_home_feed(
    http: State<'_, AppHttpClient>,
    region: String,
    filter_tab: Option<String>,
    stremio_addons: Option<Vec<String>>,
    custom_tmdb_key: Option<String>,
) -> Result<Vec<CatalogRow>, String> {
    let secrets = crate::built_in_secrets();
    let tab = filter_tab.as_deref().unwrap_or("all");
    let custom_k = custom_tmdb_key.as_deref().unwrap_or("");
    let (tmdb_res, addon_rows) = tokio::join!(
        tmdb::fetch_home_rows(&http, custom_k, &secrets.tmdb_api_key, &region, tab),
        async {
            if tab.eq_ignore_ascii_case("all") {
                if let Some(ref addons) = stremio_addons {
                    stremio::fetch_stremio_home_catalogs(&http, addons).await
                } else {
                    Vec::new()
                }
            } else {
                Vec::new()
            }
        }
    );
    let mut rows = tmdb_res?;
    rows.extend(addon_rows);
    Ok(rows)
}

#[tauri::command]
pub async fn get_home_progressive_rails(
    http: State<'_, AppHttpClient>,
    region: String,
    filter_tab: Option<String>,
    batch_index: usize,
    custom_tmdb_key: Option<String>,
) -> Result<Vec<CatalogRow>, String> {
    let secrets = crate::built_in_secrets();
    tmdb::fetch_progressive_home_rails(
        &http,
        custom_tmdb_key.as_deref().unwrap_or(""),
        &secrets.tmdb_api_key,
        &region,
        filter_tab.as_deref().unwrap_or("all"),
        batch_index,
    )
    .await
}

#[tauri::command]
pub async fn discover_media(
    http: State<'_, AppHttpClient>,
    media_filter: String,
    genre_id: Option<u32>,
    year: Option<u32>,
    sort_by: Option<String>,
    page: Option<u32>,
    is_anime: Option<bool>,
    custom_tmdb_key: Option<String>,
) -> Result<Vec<MediaItem>, String> {
    let secrets = crate::built_in_secrets();
    tmdb::discover_tmdb_media(
        &http,
        &media_filter,
        genre_id,
        year,
        sort_by.as_deref().unwrap_or("popularity"),
        page.unwrap_or(1),
        is_anime.unwrap_or(false),
        custom_tmdb_key.as_deref().unwrap_or(""),
        &secrets.tmdb_api_key,
    )
    .await
}

#[tauri::command]
pub async fn search_media(
    http: State<'_, AppHttpClient>,
    query: String,
    media_filter: String,
    custom_tmdb_key: Option<String>,
) -> Result<Vec<MediaItem>, String> {
    let secrets = crate::built_in_secrets();
    tmdb::search_tmdb(
        &http,
        &query,
        &media_filter,
        custom_tmdb_key.as_deref().unwrap_or(""),
        &secrets.tmdb_api_key,
    )
    .await
}

#[tauri::command]
pub async fn get_media_details(
    http: State<'_, AppHttpClient>,
    tmdb_id: i64,
    media_type: String,
    custom_tmdb_key: Option<String>,
) -> Result<MediaDetails, String> {
    let secrets = crate::built_in_secrets();
    tmdb::fetch_media_details(
        &http,
        tmdb_id,
        &media_type,
        custom_tmdb_key.as_deref().unwrap_or(""),
        &secrets.tmdb_api_key,
    )
    .await
}

#[tauri::command]
pub async fn get_episode_list(
    http: State<'_, AppHttpClient>,
    tmdb_id: i64,
    season_number: u32,
    custom_tmdb_key: Option<String>,
) -> Result<Vec<EpisodeItem>, String> {
    let secrets = crate::built_in_secrets();
    tmdb::fetch_season_episodes(
        &http,
        tmdb_id,
        season_number,
        custom_tmdb_key.as_deref().unwrap_or(""),
        &secrets.tmdb_api_key,
    )
    .await
}

#[tauri::command]
pub async fn get_trailer_stream(
    http: State<'_, AppHttpClient>,
    youtube_key: String,
) -> Result<youtube::TrailerStreamResult, String> {
    youtube::resolve_youtube_trailer_stream(&http, &youtube_key).await
}

#[tauri::command]
pub async fn get_stremio_streams(
    http: State<'_, AppHttpClient>,
    addon_base_url: String,
    media_type: String,
    media_id: String,
) -> Result<Vec<StremioStreamItem>, String> {
    stremio::fetch_stremio_streams(&http, &addon_base_url, &media_type, &media_id).await
}

#[tauri::command]
pub async fn get_stremio_subtitles(
    http: State<'_, AppHttpClient>,
    addon_base_url: String,
    media_type: String,
    media_id: String,
) -> Result<Vec<StremioSubtitleItem>, String> {
    stremio::fetch_stremio_subtitles(&http, &addon_base_url, &media_type, &media_id).await
}

#[tauri::command]
pub async fn search_subdl_subtitles(
    http: State<'_, AppHttpClient>,
    tmdb_id: Option<String>,
    imdb_id: Option<String>,
    media_type: String,
    season: Option<u32>,
    episode: Option<u32>,
    language: String,
    custom_subdl_key: Option<String>,
) -> Result<Vec<SubDlSubtitleTrack>, String> {
    let secrets = crate::built_in_secrets();
    let key = custom_subdl_key
        .filter(|s| !s.trim().is_empty())
        .unwrap_or(secrets.subdl_api_key);
    subdl::search_subtitles(
        &http,
        tmdb_id.as_deref(),
        imdb_id.as_deref(),
        &media_type,
        season,
        episode,
        &language,
        &key,
    )
    .await
}

#[tauri::command]
pub async fn get_skip_intervals(
    http: State<'_, AppHttpClient>,
    mal_id: i64,
    episode: u32,
    title: Option<String>,
) -> Result<Vec<SkipInterval>, String> {
    let resolved_mal = if let Some(ref t) = title {
        aniskip::resolve_mal_id_by_title(&http, t)
            .await
            .filter(|&id| id > 0)
            .unwrap_or(mal_id)
    } else {
        mal_id
    };
    if resolved_mal <= 0 {
        return Ok(Vec::new());
    }
    Ok(aniskip::fetch_skip_intervals(&http, resolved_mal, episode).await)
}
