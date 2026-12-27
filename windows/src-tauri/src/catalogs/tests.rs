use super::{aniskip, stremio, subdl, tmdb};

#[test]
fn tmdb_url_uses_worker_fallback_when_no_key_and_direct_api_with_override() {
    assert_eq!(
        tmdb::resolve_tmdb_url("/trending/all/week?language=en-US", "", ""),
        "https://euthopiar-vault.sehgalvansh716.workers.dev/3/trending/all/week?language=en-US"
    );
    assert_eq!(
        tmdb::resolve_tmdb_url("/movie/550", "user_key_123", "builtin_key"),
        "https://api.themoviedb.org/3/movie/550?api_key=user_key_123"
    );
}

#[test]
fn parses_stremio_addon_streams_with_proxy_headers() {
    let raw = r#"{
        "streams": [
            {
                "name": "Torrentio\n4K",
                "title": "Movie.2024.2160p",
                "infoHash": "abcdef0123456789abcdef0123456789abcdef01",
                "fileIdx": 0
            },
            {
                "name": "Direct",
                "url": "https://cdn.example/video.mp4",
                "behaviorHints": {
                    "proxyHeaders": {
                        "request": { "Referer": "https://ref.example/" }
                    }
                }
            }
        ]
    }"#;
    let items = stremio::parse_stremio_streams(raw);
    assert_eq!(items.len(), 2);
    assert_eq!(items[0].info_hash.as_deref(), Some("abcdef0123456789abcdef0123456789abcdef01"));
    assert_eq!(items[1].headers.get("Referer").map(String::as_str), Some("https://ref.example/"));
    assert_eq!(
        stremio::build_stremio_subtitle_url("https://opensubtitles-v3.strem.io/manifest.json?apikey=abc", "MOVIE", "tt1431045"),
        "https://opensubtitles-v3.strem.io/subtitles/movie/tt1431045.json?apikey=abc"
    );
    let sub_items = stremio::parse_stremio_subtitles(r#"{"subtitles":[{"url":"https://subs.test/1.srt","lang":"eng","label":"English"}]}"#);
    assert_eq!(sub_items.len(), 1);
    assert_eq!(sub_items[0].lang, "eng");
}

#[test]
fn parses_subdl_and_aniskip_responses() {
    let subdl_json = r#"{
        "status": true,
        "subtitles": [{"release_name": "Test.1080p.WEB", "lang": "en", "url": "/subtitle/1.zip"}]
    }"#;
    let subs = subdl::parse_subdl_response(subdl_json, "en");
    assert_eq!(subs.len(), 1);
    assert_eq!(subs[0].url, "https://dl.subdl.com/subtitle/1.zip");

    let skip_json = r#"{"found": true, "results": [{"skipType": "op", "interval": {"startTime": 12.5, "endTime": 102.5}}, {"skip_type": "ed", "interval": {"startTime": 1200.0, "endTime": 1290.0}}]}"#;
    let skips = aniskip::parse_aniskip_response(skip_json);
    assert_eq!(skips.len(), 2);
    assert_eq!(skips[0].kind, "op");
    assert_eq!(skips[1].kind, "ed");
}
