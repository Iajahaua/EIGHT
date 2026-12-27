use super::{
    client::AppHttpClient,
    doh::DohDnsResolver,
    proxy::{
        headers_for_target_origin,
        looks_like_hls_manifest_bytes,
        rewrite_hls_manifest,
        should_attempt_hls_rewrite,
        LocalServer,
        ProxyTarget,
    },
};
use axum::{http::HeaderMap, http::StatusCode, routing::get, Router};
use dashmap::DashMap;
use std::collections::HashMap;
use std::net::{IpAddr, Ipv4Addr};
use tokio::net::TcpListener;

#[test]
fn parses_doh_json_a_records_and_caches_with_ttl() {
    let sample = r#"{
        "Status": 0,
        "Answer": [
            {"name": "example.org", "type": 5, "data": "alias.example.org"},
            {"name": "example.org", "type": 1, "data": "93.184.216.34"}
        ]
    }"#;
    let ips = DohDnsResolver::parse_doh_json(sample);
    assert_eq!(ips, vec![IpAddr::V4(Ipv4Addr::new(93, 184, 216, 34))]);

    let resolver = DohDnsResolver::new();
    resolver.insert_cache("example.org", ips.clone());
    assert_eq!(resolver.get_cached("example.org"), Some(ips));
}

#[test]
fn strips_sensitive_headers_cross_origin_and_preserves_same_origin() {
    let mut hdrs = HashMap::new();
    hdrs.insert("Cookie".into(), "session=secret".into());
    hdrs.insert("authorization".into(), "Bearer tok".into());
    hdrs.insert("Referer".into(), "https://origin.example/".into());
    hdrs.insert("User-Agent".into(), "BYNGE".into());

    let parent = reqwest::Url::parse("https://origin.example/hls/master.m3u8").unwrap();
    let same = reqwest::Url::parse("https://origin.example:443/hls/seg0.ts").unwrap();
    let cross_host = reqwest::Url::parse("https://cdn.other.example/hls/seg0.ts").unwrap();
    let cross_scheme = reqwest::Url::parse("http://origin.example/hls/seg0.ts").unwrap();
    let cross_port = reqwest::Url::parse("https://origin.example:8443/hls/seg0.ts").unwrap();

    let kept = headers_for_target_origin(&parent, &same, &hdrs);
    assert_eq!(kept.get("Cookie").map(String::as_str), Some("session=secret"));
    assert_eq!(kept.get("authorization").map(String::as_str), Some("Bearer tok"));

    for cross in [cross_host, cross_scheme, cross_port] {
        let stripped = headers_for_target_origin(&parent, &cross, &hdrs);
        assert!(!stripped.contains_key("Cookie"));
        assert!(!stripped.contains_key("authorization"));
        assert_eq!(
            stripped.get("Referer").map(String::as_str),
            Some("https://origin.example/")
        );
        assert_eq!(stripped.get("User-Agent").map(String::as_str), Some("BYNGE"));
    }
}

#[test]
fn rewrite_hls_leaves_data_key_uri_untouched_and_strips_cross_origin_creds() {
    let manifest = concat!(
        "#EXTM3U\n",
        "#EXT-X-KEY:METHOD=AES-128,URI=\"data:text/plain;base64,AAAA\"\n",
        "#EXT-X-KEY:METHOD=AES-128,URI=\"https://keys.other.example/key.bin\"\n",
        "seg0.ts\n"
    );
    let mut hdrs = HashMap::new();
    hdrs.insert("Cookie".into(), "sid=abc".into());
    hdrs.insert("Authorization".into(), "Bearer xyz".into());
    hdrs.insert("Referer".into(), "https://origin.example/".into());

    let targets: DashMap<String, ProxyTarget> = DashMap::new();
    let out = rewrite_hls_manifest(
        manifest,
        "https://origin.example/hls/master.m3u8",
        &hdrs,
        &targets,
        45678,
    );

    assert!(out.contains("URI=\"data:text/plain;base64,AAAA\""));
    assert_eq!(targets.len(), 2);

    for entry in targets.iter() {
        let t = entry.value();
        if t.url.contains("keys.other.example") {
            assert!(!t.headers.contains_key("Cookie"));
            assert!(!t.headers.contains_key("Authorization"));
            assert_eq!(
                t.headers.get("Referer").map(String::as_str),
                Some("https://origin.example/")
            );
        } else {
            assert_eq!(t.url, "https://origin.example/hls/seg0.ts");
            assert_eq!(t.headers.get("Cookie").map(String::as_str), Some("sid=abc"));
            assert_eq!(
                t.headers.get("Authorization").map(String::as_str),
                Some("Bearer xyz")
            );
        }
    }
}

#[test]
fn detects_extm3u_magic_with_optional_bom_and_whitespace() {
    assert!(looks_like_hls_manifest_bytes(b"#EXTM3U\n#EXT-X-VERSION:3\n"));
    assert!(looks_like_hls_manifest_bytes(b"\xEF\xBB\xBF  \n#EXTM3U\nseg0.ts"));
    assert!(!looks_like_hls_manifest_bytes(b"\x00\x00\x00\x18ftypmp42"));
    assert!(!looks_like_hls_manifest_bytes(b""));
}

#[test]
fn never_rewrites_partial_or_content_range_responses_as_hls_manifests() {
    assert!(!should_attempt_hls_rewrite(
        StatusCode::PARTIAL_CONTENT,
        false,
        "application/vnd.apple.mpegurl",
        true,
        true
    ));
    assert!(!should_attempt_hls_rewrite(
        StatusCode::OK,
        true,
        "application/vnd.apple.mpegurl",
        true,
        true
    ));
    assert!(!should_attempt_hls_rewrite(
        StatusCode::OK,
        false,
        "video/mp4",
        true,
        false
    ));
    assert!(!should_attempt_hls_rewrite(
        StatusCode::OK,
        false,
        "application/octet-stream",
        false,
        false
    ));
    assert!(should_attempt_hls_rewrite(
        StatusCode::OK,
        false,
        "application/vnd.apple.mpegurl",
        true,
        false
    ));
    assert!(should_attempt_hls_rewrite(
        StatusCode::OK,
        false,
        "application/octet-stream",
        true,
        false
    ));
}

#[tokio::test]
async fn axum_proxy_forwards_headers_ranges_and_rewrites_hls_playlists() {
    let mock_app = Router::new()
        .route(
            "/video.mp4",
            get(|headers: HeaderMap| async move {
                let ref_hdr = headers.get("referer").and_then(|v| v.to_str().ok()).unwrap_or("");
                let rng_hdr = headers.get("range").and_then(|v| v.to_str().ok()).unwrap_or("");
                (StatusCode::PARTIAL_CONTENT, format!("ref={ref_hdr};range={rng_hdr}"))
            }),
        )
        .route(
            "/master.m3u8",
            get(|headers: HeaderMap| async move {
                assert!(
                    headers.get("range").is_none(),
                    "Range must not be forwarded onto .m3u8 manifest fetches"
                );
                (
                    [("content-type", "application/vnd.apple.mpegurl")],
                    "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\nseg0.ts\n",
                )
            }),
        )
        .route(
            "/opaque_playlist",
            get(|| async {
                (
                    [("content-type", "application/octet-stream")],
                    "#EXTM3U\nseg0.ts\n",
                )
            }),
        )
        .route(
            "/partial_m3u8",
            get(|| async {
                (
                    StatusCode::PARTIAL_CONTENT,
                    [
                        ("content-type", "application/vnd.apple.mpegurl"),
                        ("content-range", "bytes 0-15/100"),
                    ],
                    "#EXTM3U\nseg0.ts\n",
                )
            }),
        );

    let mock_listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let mock_port = mock_listener.local_addr().unwrap().port();
    tokio::spawn(async move {
        let _ = axum::serve(mock_listener, mock_app).await;
    });

    // Production LocalServer must reject loopback SSRF upstream targets
    let strict_proxy = LocalServer::start(AppHttpClient::new(), None).await.unwrap();
    let blocked_url = strict_proxy.register_target(
        format!("http://127.0.0.1:{mock_port}/video.mp4"),
        HashMap::new(),
    );
    let blocked_resp = reqwest::Client::new().get(&blocked_url).send().await.unwrap();
    assert_eq!(blocked_resp.status(), StatusCode::FORBIDDEN);

    // /torrent requires exact auth_token
    let no_tok = reqwest::Client::new()
        .get(format!("http://127.0.0.1:{}/torrent/0/0", strict_proxy.port))
        .send()
        .await
        .unwrap();
    assert_eq!(no_tok.status(), StatusCode::UNAUTHORIZED);

    let bad_tok = reqwest::Client::new()
        .get(format!("http://127.0.0.1:{}/torrent/0/0?token=wrong", strict_proxy.port))
        .send()
        .await
        .unwrap();
    assert_eq!(bad_tok.status(), StatusCode::UNAUTHORIZED);

    let ok_tok = reqwest::Client::new()
        .get(strict_proxy.torrent_url(0, 0))
        .send()
        .await
        .unwrap();
    // Auth passed, P2P manager is None in unit test
    assert_eq!(ok_tok.status(), StatusCode::SERVICE_UNAVAILABLE);

    // Test forwarding, Range suppression on .m3u8, and octet-stream #EXTM3U detection against mock loopback
    let http = AppHttpClient::new();
    let proxy = LocalServer::start_allowing_loopback_for_tests(http, None)
        .await
        .unwrap();
    let mut custom_headers = HashMap::new();
    custom_headers.insert("Referer".into(), "https://stream.example.com/".into());
    let local_url = proxy.register_target(
        format!("http://127.0.0.1:{mock_port}/video.mp4"),
        custom_headers.clone(),
    );

    let resp = reqwest::Client::new()
        .get(&local_url)
        .header("Range", "bytes=0-127")
        .send()
        .await
        .unwrap();
    assert_eq!(resp.status(), StatusCode::PARTIAL_CONTENT);
    assert_eq!(
        resp.text().await.unwrap(),
        "ref=https://stream.example.com/;range=bytes=0-127"
    );

    let m3u8_url = proxy.register_target(
        format!("http://127.0.0.1:{mock_port}/master.m3u8"),
        custom_headers.clone(),
    );
    let m3u8_body = reqwest::Client::new()
        .get(&m3u8_url)
        .header("Range", "bytes=0-64")
        .send()
        .await
        .unwrap()
        .text()
        .await
        .unwrap();
    assert!(m3u8_body.contains(&format!("http://127.0.0.1:{}/proxy?token=", proxy.port)));
    assert!(!m3u8_body.contains("\nseg0.ts"));

    let opaque_url = proxy.register_target(
        format!("http://127.0.0.1:{mock_port}/opaque_playlist"),
        custom_headers,
    );
    let opaque_resp = reqwest::Client::new().get(&opaque_url).send().await.unwrap();
    assert_eq!(
        opaque_resp
            .headers()
            .get("content-type")
            .and_then(|v| v.to_str().ok()),
        Some("application/vnd.apple.mpegurl")
    );
    let opaque_body = opaque_resp.text().await.unwrap();
    assert!(opaque_body.contains(&format!("http://127.0.0.1:{}/proxy?token=", proxy.port)));

    let partial_url = proxy.register_target(
        format!("http://127.0.0.1:{mock_port}/partial_m3u8"),
        HashMap::new(),
    );
    let partial_resp = reqwest::Client::new().get(&partial_url).send().await.unwrap();
    assert_eq!(partial_resp.status(), StatusCode::PARTIAL_CONTENT);
    assert_eq!(
        partial_resp
            .headers()
            .get("content-range")
            .and_then(|v| v.to_str().ok()),
        Some("bytes 0-15/100")
    );
    assert_eq!(partial_resp.text().await.unwrap(), "#EXTM3U\nseg0.ts\n");

    let probe_res =
        super::probe::probe_http_stream(&AppHttpClient::new(), &local_url, &HashMap::new()).await;
    assert_eq!(probe_res.health_category, "EXCELLENT");
}
