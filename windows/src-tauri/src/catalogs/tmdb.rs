use serde_json::Value;
use crate::net::AppHttpClient;
use super::models::{CastMember, CatalogRow, EpisodeItem, MediaDetails, MediaItem};

pub const TMDB_WORKER_BASE: &str = "https://euthopiar-vault.sehgalvansh716.workers.dev/3";
pub const TMDB_DIRECT_BASE: &str = "https://api.themoviedb.org/3";
pub const TMDB_IMAGE_BASE: &str = "https://image.tmdb.org/t/p";

pub fn resolve_tmdb_url(path_and_query: &str, custom_api_key: &str, built_in_api_key: &str) -> String {
    let key = if !custom_api_key.trim().is_empty() {
        custom_api_key.trim()
    } else {
        built_in_api_key.trim()
    };
    if key.is_empty() {
        format!("{TMDB_WORKER_BASE}{path_and_query}")
    } else {
        let sep = if path_and_query.contains('?') { '&' } else { '?' };
        format!("{TMDB_DIRECT_BASE}{path_and_query}{sep}api_key={key}")
    }
}

fn img_url(path: Option<&str>, size: &str) -> Option<String> {
    path.filter(|s| !s.is_empty()).map(|p| format!("{TMDB_IMAGE_BASE}/{size}{p}"))
}

pub fn parse_tmdb_item(val: &Value, default_type: &str) -> Option<MediaItem> {
    let tmdb_id = val.get("id")?.as_i64()?;
    let mtype_raw = val.get("media_type").and_then(|v| v.as_str()).unwrap_or(default_type);
    if mtype_raw == "person" {
        return None;
    }
    let media_type = if mtype_raw == "tv" { "TV_SERIES" } else { "MOVIE" }.to_string();
    let title = val
        .get("title")
        .or_else(|| val.get("name"))
        .and_then(|v| v.as_str())?
        .to_string();
    let date_str = val
        .get("release_date")
        .or_else(|| val.get("first_air_date"))
        .and_then(|v| v.as_str())
        .unwrap_or("");
    let year = date_str.get(0..4).and_then(|y| y.parse::<i64>().ok());

    Some(MediaItem {
        id: format!("tmdb:{tmdb_id}"),
        tmdb_id: Some(tmdb_id),
        imdb_id: None,
        title,
        overview: val.get("overview").and_then(|v| v.as_str()).unwrap_or("").to_string(),
        media_type,
        poster_url: img_url(val.get("poster_path").and_then(|v| v.as_str()), "w500"),
        backdrop_url: img_url(val.get("backdrop_path").and_then(|v| v.as_str()), "w1280"),
        logo_url: None,
        rating: val.get("vote_average").and_then(|v| v.as_f64()),
        year,
        genres: Vec::new(),
    })
}

fn preset_to_region_and_lang(preset: &str) -> (&'static str, Option<&'static str>, &'static str) {
    match preset.trim().to_uppercase().as_str() {
        "INDIA_ALL" | "IN" | "INDIA" => ("IN", None, "Indian Cinema"),
        "NORTH_INDIA_HINDI" => ("IN", Some("hi"), "Hindi & North India"),
        "SOUTH_INDIA_ALL" | "SOUTH_INDIA" => ("IN", Some("ta|te|ml|kn"), "South Indian Hits"),
        "SOUTH_INDIA_TELUGU" => ("IN", Some("te"), "Telugu Tollywood"),
        "SOUTH_INDIA_TAMIL" => ("IN", Some("ta"), "Tamil Kollywood"),
        "SOUTH_INDIA_MALAYALAM" => ("IN", Some("ml"), "Malayalam Mollywood"),
        "SOUTH_INDIA_KANNADA" => ("IN", Some("kn"), "Kannada Sandalwood"),
        "KR" => ("KR", Some("ko"), "Korean Hits"),
        "JP" => ("JP", Some("ja"), "Japanese & Anime"),
        "CN" => ("CN", Some("zh"), "Chinese Cinema"),
        "TH" => ("TH", Some("th"), "Thai Cinema"),
        "ID" => ("ID", Some("id"), "Indonesian Picks"),
        "US" => ("US", Some("en"), "US Releases"),
        "MX" => ("MX", Some("es"), "Latin America"),
        "BR" => ("BR", Some("pt"), "Brazil Hits"),
        "EG" => ("EG", Some("ar"), "Arabic & MENA"),
        "GB" => ("GB", Some("en"), "British Picks"),
        "ES" => ("ES", Some("es"), "Spain Hits"),
        "FR" => ("FR", Some("fr"), "French Cinema"),
        "DE" => ("DE", Some("de"), "German Cinema"),
        "IT" => ("IT", Some("it"), "Italian Cinema"),
        "SE" => ("SE", Some("sv|no|da"), "Nordic Noir & Drama"),
        "TR" => ("TR", Some("tr"), "Turkish Series"),
        _ => ("US", None, "Global Picks"),
    }
}

async fn run_rail_defs(
    http: &AppHttpClient,
    custom_key: &str,
    built_in_key: &str,
    defs: Vec<(String, String, String, bool, String, &'static str)>,
) -> Vec<CatalogRow> {
    let futs = defs.into_iter().map(|(id, title, eyebrow, is_top_10, path, def_type)| {
        let url = resolve_tmdb_url(&path, custom_key, built_in_key);
        let client = http.client.clone();
        async move {
            let resp = client.get(&url).send().await.ok()?;
            let json = resp.json::<Value>().await.ok()?;
            let items: Vec<MediaItem> = json
                .get("results")
                .and_then(|r| r.as_array())
                .map(|arr| {
                    let limit = if is_top_10 { 10 } else { 20 };
                    arr.iter()
                        .filter_map(|v| parse_tmdb_item(v, def_type))
                        .take(limit)
                        .collect()
                })
                .unwrap_or_default();
            if items.is_empty() {
                None
            } else {
                Some(CatalogRow {
                    id,
                    title,
                    eyebrow: Some(eyebrow),
                    is_top_10,
                    items,
                })
            }
        }
    });
    futures_util::future::join_all(futs).await.into_iter().flatten().collect()
}

pub async fn fetch_home_rows(
    http: &AppHttpClient,
    custom_key: &str,
    built_in_key: &str,
    presets_csv: &str,
    filter_tab: &str,
) -> Result<Vec<CatalogRow>, String> {
    let presets: Vec<String> = presets_csv
        .split(',')
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
        .take(4)
        .collect();
    let primary_preset = presets.first().map(String::as_str).unwrap_or("GLOBAL");
    let (region, lang_opt, region_label) = preset_to_region_and_lang(primary_preset);

    let mut defs: Vec<(String, String, String, bool, String, &'static str)> = match filter_tab.to_lowercase().as_str() {
        "movies" => vec![
            ("trending_movies".into(), "Trending Movies".into(), "TOP 10 FILMS".into(), true, "/trending/movie/week?language=en-US".into(), "movie"),
            ("popular_movies".into(), "Popular Movies".into(), "CINEMA".into(), false, format!("/movie/popular?region={region}&language=en-US"), "movie"),
            ("filmed_for_imax".into(), "Filmed for IMAX".into(), "LARGE FORMAT".into(), false, "/discover/movie?sort_by=vote_count.desc&vote_average.gte=7.2&with_genres=878|12&language=en-US".into(), "movie"),
            ("top_movies".into(), "Top Rated Films".into(), "CRITICS PICK".into(), false, format!("/movie/top_rated?region={region}&language=en-US"), "movie"),
        ],
        "tv" | "series" => vec![
            ("trending_tv".into(), "Trending Series".into(), "TOP 10 SHOWS".into(), true, "/trending/tv/week?language=en-US".into(), "tv"),
            ("popular_series".into(), "Popular Series".into(), "BINGE".into(), false, format!("/tv/popular?region={region}&language=en-US"), "tv"),
            ("top_series".into(), "Critically Acclaimed".into(), "ESSENTIALS".into(), false, "/tv/top_rated?language=en-US".into(), "tv"),
            ("crime_mystery_tv".into(), "Dark Mysteries & Crime".into(), "THRILLER".into(), false, "/discover/tv?with_genres=9648,80&sort_by=popularity.desc&language=en-US".into(), "tv"),
        ],
        "anime" => vec![
            ("anime_top".into(), "Top 10 Anime".into(), "JAPAN ANIMATION".into(), true, "/discover/tv?with_genres=16&with_original_language=ja&sort_by=popularity.desc&language=en-US".into(), "tv"),
            ("anime_top_rated".into(), "Highest Rated Anime".into(), "MASTERPIECES".into(), false, "/discover/tv?with_genres=16&with_original_language=ja&vote_count.gte=250&sort_by=vote_average.desc&language=en-US".into(), "tv"),
            ("anime_movies".into(), "Anime Films".into(), "THEATRICAL".into(), false, "/discover/movie?with_genres=16&with_original_language=ja&sort_by=popularity.desc&language=en-US".into(), "movie"),
            ("anime_action".into(), "Shonen & Action".into(), "ADRENALINE".into(), false, "/discover/tv?with_genres=16,10759&with_original_language=ja&sort_by=popularity.desc&language=en-US".into(), "tv"),
        ],
        "trending" => vec![
            ("trending_day".into(), "Top 10 Today".into(), "LIVE PULSE".into(), true, "/trending/all/day?language=en-US".into(), "movie"),
            ("trending_all".into(), "Trending This Week".into(), "WEEKLY".into(), true, "/trending/all/week?language=en-US".into(), "movie"),
            ("now_playing".into(), "In Theaters Now".into(), "NEW RELEASES".into(), false, format!("/movie/now_playing?region={region}&language=en-US"), "movie"),
            ("on_the_air".into(), "New TV Episodes".into(), "ON AIR".into(), false, "/tv/on_the_air?language=en-US".into(), "tv"),
        ],
        _ => vec![
            ("trending_all".into(), "Trending Now".into(), "WEEKLY PULSE".into(), true, "/trending/all/week?language=en-US".into(), "movie"),
            ("popular_movies".into(), "Popular Movies".into(), "CINEMA".into(), false, format!("/movie/popular?region={region}&language=en-US"), "movie"),
            ("top_series".into(), "Top 10 Series".into(), "BINGE PICKS".into(), true, "/tv/top_rated?language=en-US".into(), "tv"),
            ("filmed_for_imax".into(), "Filmed for IMAX".into(), "IMAX ENHANCED".into(), false, "/discover/movie?sort_by=vote_count.desc&vote_average.gte=7.2&with_genres=878|12&language=en-US".into(), "movie"),
            ("anime_hits".into(), "Anime & Animation".into(), "CURATED".into(), false, "/discover/tv?with_genres=16&with_original_language=ja&sort_by=popularity.desc&language=en-US".into(), "tv"),
        ],
    };

    // Add up to 2 blended regional spotlight rails for chosen regions (Android parity multi-region blending)
    for preset in presets.iter().take(2) {
        let (p_region, p_lang, p_label) = preset_to_region_and_lang(preset);
        if preset.to_uppercase() != "GLOBAL" {
            let lang_q = p_lang.map(|l| format!("&with_original_language={l}")).unwrap_or_else(|| format!("&with_origin_country={p_region}"));
            defs.push((
                format!("region_{}", preset.to_lowercase()),
                format!("{p_label} Highlights"),
                p_region.to_string(),
                false,
                format!("/discover/movie?sort_by=popularity.desc&vote_count.gte=40{lang_q}&language=en-US"),
                "movie",
            ));
        }
    }

    if let Some(l) = lang_opt {
        if filter_tab.eq_ignore_ascii_case("all") {
            defs.push((
                "regional_series".into(),
                format!("{region_label} Series"),
                region.to_string(),
                false,
                format!("/discover/tv?sort_by=popularity.desc&with_original_language={l}&language=en-US"),
                "tv",
            ));
        }
    }

    Ok(run_rail_defs(http, custom_key, built_in_key, defs).await)
}

pub async fn fetch_progressive_home_rails(
    http: &AppHttpClient,
    custom_key: &str,
    built_in_key: &str,
    presets_csv: &str,
    filter_tab: &str,
    batch_index: usize,
) -> Result<Vec<CatalogRow>, String> {
    let primary_preset = presets_csv.split(',').next().unwrap_or("GLOBAL");
    let (region, _, _) = preset_to_region_and_lang(primary_preset);

    let all_rails: Vec<(&'static str, &'static str, &'static str, &'static str, &'static str)> = vec![
        ("prog_action", "High-Octane Action", "GENRE", "/discover/movie?with_genres=28&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_scifi", "Sci-Fi & Cyberpunk", "FUTURES", "/discover/movie?with_genres=878&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_thriller", "Edge-of-Seat Thrillers", "SUSPENSE", "/discover/movie?with_genres=53&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_comedy", "Comedy Crowd-Pleasers", "LAUGHS", "/discover/movie?with_genres=35&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_kdrama", "Korean Dramas (K-Drama)", "SEOUL", "/discover/tv?with_original_language=ko&sort_by=popularity.desc&language=en-US", "tv"),
        ("prog_indian_bolly", "Hindi Blockbusters", "BOLLYWOOD", "/discover/movie?with_original_language=hi&sort_by=popularity.desc&vote_count.gte=20&language=en-US", "movie"),
        ("prog_south_india", "South Indian Cinema", "TOLLYWOOD / KOLLYWOOD", "/discover/movie?with_original_language=ta|te|ml|kn&sort_by=popularity.desc&vote_count.gte=15&language=en-US", "movie"),
        ("prog_crime_tv", "Acclaimed Crime Series", "PRESTIGE", "/discover/tv?with_genres=80&sort_by=vote_average.desc&vote_count.gte=300&language=en-US", "tv"),
        ("prog_horror", "Horror After Dark", "CHILLS", "/discover/movie?with_genres=27&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_mystery", "Mind-Bending Mysteries", "ENIGMA", "/discover/movie?with_genres=9648&sort_by=vote_count.desc&language=en-US", "movie"),
        ("prog_fantasy", "Epic Fantasy Realms", "WORLDS", "/discover/movie?with_genres=14&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_romance", "Modern Romance", "FEELS", "/discover/movie?with_genres=10749&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_docs", "Documentaries & Real Stories", "NON-FICTION", "/discover/movie?with_genres=99&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_family", "Family Movie Night", "ALL AGES", "/discover/movie?with_genres=10751&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_war", "War & History Epics", "HISTORY", "/discover/movie?with_genres=10752&sort_by=vote_count.desc&language=en-US", "movie"),
        ("prog_adventure", "Grand Adventures", "JOURNEYS", "/discover/movie?with_genres=12&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_anime_films", "Studio Anime Films", "ANIME CINEMA", "/discover/movie?with_genres=16&with_original_language=ja&sort_by=vote_average.desc&vote_count.gte=250&language=en-US", "movie"),
        ("prog_seinen", "Dark & Seinen Anime", "ANIME", "/discover/tv?with_genres=16,18&with_original_language=ja&sort_by=popularity.desc&language=en-US", "tv"),
        ("prog_scifi_tv", "Sci-Fi & Fantasy Series", "BINGE", "/discover/tv?with_genres=10765&sort_by=popularity.desc&language=en-US", "tv"),
        ("prog_docuseries", "Investigative Docuseries", "SERIES", "/discover/tv?with_genres=99&sort_by=popularity.desc&language=en-US", "tv"),
        ("prog_comedy_tv", "Sitcoms & Comedy Series", "SERIES", "/discover/tv?with_genres=35&sort_by=popularity.desc&language=en-US", "tv"),
        ("prog_drama_films", "Prestige Drama Films", "AWARDS", "/discover/movie?with_genres=18&vote_average.gte=7.6&vote_count.gte=1000&sort_by=vote_average.desc&language=en-US", "movie"),
        ("prog_classics", "Timeless Cinema Classics", "CLASSICS", "/discover/movie?primary_release_date.lte=1999-12-31&vote_count.gte=3000&sort_by=vote_average.desc&language=en-US", "movie"),
        ("prog_90s", "90s Essentials", "DECADE", "/discover/movie?primary_release_date.gte=1990-01-01&primary_release_date.lte=1999-12-31&sort_by=vote_count.desc&language=en-US", "movie"),
        ("prog_2000s", "2000s Icons", "DECADE", "/discover/movie?primary_release_date.gte=2000-01-01&primary_release_date.lte=2009-12-31&sort_by=vote_count.desc&language=en-US", "movie"),
        ("prog_superhero", "Superheroes & Multiverse", "BLOCKBUSTERS", "/discover/movie?with_keywords=9715&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_space", "Deep Space Odysseys", "COSMOS", "/discover/movie?with_keywords=9882&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_heist", "Heist & Espionage", "THRILLER", "/discover/movie?with_keywords=10051|470&sort_by=vote_count.desc&language=en-US", "movie"),
        ("prog_time_travel", "Time Loops & Paradoxes", "MIND-BENDING", "/discover/movie?with_keywords=4379&sort_by=vote_count.desc&language=en-US", "movie"),
        ("prog_cyberpunk", "Dystopian Futures", "CYBERPUNK", "/discover/movie?with_keywords=4565|12190&sort_by=vote_count.desc&language=en-US", "movie"),
        ("prog_spanish", "Spanish Thrillers & Hits", "ESPAÑA", "/discover/tv?with_original_language=es&sort_by=popularity.desc&language=en-US", "tv"),
        ("prog_french", "French Cinema Picks", "FRANCE", "/discover/movie?with_original_language=fr&sort_by=popularity.desc&vote_count.gte=150&language=en-US", "movie"),
        ("prog_japanese_live", "Japanese Live-Action", "TOKYO", "/discover/movie?with_original_language=ja&without_genres=16&sort_by=popularity.desc&vote_count.gte=100&language=en-US", "movie"),
        ("prog_indian_series", "Indian Web Series", "INDIA", "/discover/tv?with_original_language=hi|ta|te&sort_by=popularity.desc&language=en-US", "tv"),
        ("prog_upcoming", "Coming Soon to Theaters", "UPCOMING", "/movie/upcoming?language=en-US", "movie"),
        ("prog_music", "Music & Biopics", "SOUNDTRACK", "/discover/movie?with_genres=10402&sort_by=popularity.desc&language=en-US", "movie"),
        ("prog_western", "Modern & Classic Westerns", "FRONTIER", "/discover/movie?with_genres=37&sort_by=vote_count.desc&language=en-US", "movie"),
        ("prog_animation_adult", "Critically Acclaimed Animation", "ANIMATION", "/discover/movie?with_genres=16&vote_average.gte=7.4&vote_count.gte=500&sort_by=vote_average.desc&language=en-US", "movie"),
    ];

    let tab_filtered: Vec<_> = all_rails
        .into_iter()
        .filter(|(id, _, _, _, def_t)| match filter_tab.to_lowercase().as_str() {
            "movies" => *def_t == "movie",
            "tv" | "series" => *def_t == "tv",
            "anime" => id.contains("anime") || id.contains("seinen") || id.contains("animation"),
            _ => true,
        })
        .collect();

    let batch_size = 4;
    let start = batch_index * batch_size;
    if start >= tab_filtered.len() {
        return Ok(Vec::new());
    }
    let slice = &tab_filtered[start..(start + batch_size).min(tab_filtered.len())];
    let defs = slice
        .iter()
        .map(|(id, title, eye, path, def_t)| {
            let final_path = if path.contains("/movie/upcoming") {
                format!("{path}&region={region}")
            } else {
                (*path).to_string()
            };
            ((*id).to_string(), (*title).to_string(), (*eye).to_string(), false, final_path, *def_t)
        })
        .collect();

    Ok(run_rail_defs(http, custom_key, built_in_key, defs).await)
}

pub async fn discover_tmdb_media(
    http: &AppHttpClient,
    media_filter: &str,
    genre_id: Option<u32>,
    year: Option<u32>,
    sort_by: &str,
    page: u32,
    is_anime: bool,
    custom_key: &str,
    built_in_key: &str,
) -> Result<Vec<MediaItem>, String> {
    let is_tv = media_filter.eq_ignore_ascii_case("TV_SERIES") || media_filter.eq_ignore_ascii_case("tv");
    let endpoint = if is_tv { "/discover/tv" } else { "/discover/movie" };
    let sort_param = match sort_by {
        "rating" => "vote_average.desc&vote_count.gte=150",
        "newest" => if is_tv { "first_air_date.desc" } else { "primary_release_date.desc" },
        "votes" => "vote_count.desc",
        _ => "popularity.desc",
    };

    let mut path = format!("{endpoint}?sort_by={sort_param}&page={}&include_adult=false&language=en-US", page.max(1));
    let mut genres: Vec<String> = Vec::new();
    if is_anime {
        genres.push("16".to_string());
        path.push_str("&with_original_language=ja");
    }
    if let Some(g) = genre_id {
        if g > 0 && !genres.contains(&g.to_string()) {
            genres.push(g.to_string());
        }
    }
    if !genres.is_empty() {
        path.push_str(&format!("&with_genres={}", genres.join(",")));
    }
    if let Some(y) = year {
        if y >= 1900 {
            if is_tv {
                path.push_str(&format!("&first_air_date_year={y}"));
            } else {
                path.push_str(&format!("&primary_release_year={y}"));
            }
        }
    }

    let url = resolve_tmdb_url(&path, custom_key, built_in_key);
    let resp = http.client.get(&url).send().await.map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("TMDB discover HTTP {}", resp.status()));
    }
    let json: Value = resp.json().await.map_err(|e| e.to_string())?;
    let def_type = if is_tv { "tv" } else { "movie" };
    Ok(json
        .get("results")
        .and_then(|r| r.as_array())
        .map(|arr| arr.iter().filter_map(|v| parse_tmdb_item(v, def_type)).collect())
        .unwrap_or_default())
}

pub async fn search_tmdb(
    http: &AppHttpClient,
    query: &str,
    media_filter: &str,
    custom_key: &str,
    built_in_key: &str,
) -> Result<Vec<MediaItem>, String> {
    let endpoint = match media_filter.to_ascii_uppercase().as_str() {
        "MOVIE" => "/search/movie",
        "TV_SERIES" | "TV" | "SERIES" | "ANIME" => "/search/tv",
        _ => "/search/multi",
    };
    let encoded: String = url::form_urlencoded::byte_serialize(query.trim().as_bytes()).collect();
    let url = resolve_tmdb_url(&format!("{endpoint}?query={encoded}&include_adult=false"), custom_key, built_in_key);
    let resp = http.client.get(&url).send().await.map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("TMDB search HTTP {}", resp.status()));
    }
    let json: Value = resp.json().await.map_err(|e| e.to_string())?;

    let default_type = if matches!(
        media_filter.to_ascii_uppercase().as_str(),
        "TV_SERIES" | "TV" | "SERIES" | "ANIME"
    ) {
        "tv"
    } else {
        "movie"
    };
    Ok(json
        .get("results")
        .and_then(|r| r.as_array())
        .map(|arr| arr.iter().filter_map(|v| parse_tmdb_item(v, default_type)).collect())
        .unwrap_or_default())
}

pub async fn fetch_media_details(
    http: &AppHttpClient,
    tmdb_id: i64,
    media_type: &str,
    custom_key: &str,
    built_in_key: &str,
) -> Result<MediaDetails, String> {
    let tmdb_kind = if media_type.eq_ignore_ascii_case("TV_SERIES")
        || media_type.eq_ignore_ascii_case("tv")
        || media_type.eq_ignore_ascii_case("series")
        || media_type.eq_ignore_ascii_case("anime")
    {
        "tv"
    } else {
        "movie"
    };
    let url = resolve_tmdb_url(
        &format!("/{tmdb_kind}/{tmdb_id}?append_to_response=credits,videos,images,recommendations,external_ids&include_image_language=en,null"),
        custom_key,
        built_in_key,
    );
    let resp = http.client.get(&url).send().await.map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("TMDB details HTTP {}", resp.status()));
    }
    let json: Value = resp.json().await.map_err(|e| e.to_string())?;

    let mut item = parse_tmdb_item(&json, tmdb_kind).ok_or("Invalid TMDB details response")?;
    item.imdb_id = json
        .pointer("/external_ids/imdb_id")
        .and_then(|v| v.as_str())
        .map(|s| s.to_string());
    item.logo_url = json
        .pointer("/images/logos/0/file_path")
        .and_then(|v| v.as_str())
        .and_then(|p| img_url(Some(p), "w500"));
    item.genres = json
        .get("genres")
        .and_then(|g| g.as_array())
        .map(|arr| arr.iter().filter_map(|x| x.get("name").and_then(|n| n.as_str()).map(String::from)).collect())
        .unwrap_or_default();

    let seasons: Vec<u32> = json
        .get("seasons")
        .and_then(|s| s.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|s| s.get("season_number").and_then(|n| n.as_u64()).map(|n| n as u32))
                .filter(|&n| n > 0)
                .collect()
        })
        .unwrap_or_default();

    let cast: Vec<CastMember> = json
        .pointer("/credits/cast")
        .and_then(|c| c.as_array())
        .map(|arr| {
            arr.iter()
                .take(18)
                .filter_map(|c| {
                    Some(CastMember {
                        id: c.get("id")?.as_i64()?,
                        name: c.get("name")?.as_str()?.to_string(),
                        character: c.get("character").and_then(|x| x.as_str()).unwrap_or("").to_string(),
                        profile_url: img_url(c.get("profile_path").and_then(|x| x.as_str()), "w185"),
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let trailer_youtube_key = json
        .pointer("/videos/results")
        .and_then(|v| v.as_array())
        .and_then(|arr| {
            arr.iter()
                .find(|v| {
                    v.get("site").and_then(|s| s.as_str()) == Some("YouTube")
                        && v.get("type").and_then(|t| t.as_str()) == Some("Trailer")
                })
                .or_else(|| arr.iter().find(|v| v.get("site").and_then(|s| s.as_str()) == Some("YouTube")))
                .and_then(|v| v.get("key").and_then(|k| k.as_str()).map(String::from))
        });

    let recommendations: Vec<MediaItem> = json
        .pointer("/recommendations/results")
        .and_then(|r| r.as_array())
        .map(|arr| arr.iter().filter_map(|v| parse_tmdb_item(v, tmdb_kind)).take(14).collect())
        .unwrap_or_default();

    let runtime_minutes = json
        .get("runtime")
        .and_then(|r| r.as_u64())
        .or_else(|| json.pointer("/episode_run_time/0").and_then(|r| r.as_u64()))
        .map(|n| n as u32);

    Ok(MediaDetails {
        item,
        tagline: json.get("tagline").and_then(|v| v.as_str()).filter(|s| !s.is_empty()).map(String::from),
        runtime_minutes,
        season_count: seasons.len() as u32,
        seasons,
        trailer_youtube_key,
        cast,
        recommendations,
    })
}

pub async fn fetch_season_episodes(
    http: &AppHttpClient,
    tmdb_id: i64,
    season_number: u32,
    custom_key: &str,
    built_in_key: &str,
) -> Result<Vec<EpisodeItem>, String> {
    let url = resolve_tmdb_url(
        &format!("/tv/{tmdb_id}/season/{season_number}?language=en-US"),
        custom_key,
        built_in_key,
    );
    let resp = http.client.get(&url).send().await.map_err(|e| e.to_string())?;
    if !resp.status().is_success() {
        return Err(format!("TMDB episodes HTTP {}", resp.status()));
    }
    let json: Value = resp.json().await.map_err(|e| e.to_string())?;

    Ok(json
        .get("episodes")
        .and_then(|e| e.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|e| {
                    Some(EpisodeItem {
                        season_number,
                        episode_number: e.get("episode_number")?.as_u64()? as u32,
                        title: e.get("name").and_then(|n| n.as_str()).unwrap_or("Episode").to_string(),
                        overview: e.get("overview").and_then(|o| o.as_str()).unwrap_or("").to_string(),
                        still_url: img_url(e.get("still_path").and_then(|s| s.as_str()), "w500"),
                        air_date: e.get("air_date").and_then(|a| a.as_str()).map(String::from),
                        runtime_minutes: e.get("runtime").and_then(|r| r.as_u64()).map(|n| n as u32),
                    })
                })
                .collect()
        })
        .unwrap_or_default())
}
