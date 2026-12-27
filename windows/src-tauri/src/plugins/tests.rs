use super::{
    models::{compute_canonical_repo_id, is_official_euthopiar_repo, JsRepoManifest, OFFICIAL_EUTHOPIAR_REPO_URL},
    runtime::{execute_plugin_script, rewrite_plugin_fetch_url, PluginExecutionConfig},
};
use crate::db::DbPool;
use crate::net::AppHttpClient;
use axum::{routing::get, Router};
use std::sync::atomic::AtomicBool;
use std::sync::{Arc, Mutex};
use std::time::Duration;
use tokio::net::TcpListener;

#[test]
fn parses_manifest_and_canonical_repo_id() {
    let json = r#"{
        "name": "BYNGE Repo",
        "version": "1.2.0",
        "scrapers": [
            {"id": "cine", "name": "Cine", "filename": "cine.js"}
        ]
    }"#;
    let parsed: JsRepoManifest = serde_json::from_str(json).unwrap();
    assert_eq!(parsed.scrapers.len(), 1);
    assert_eq!(compute_canonical_repo_id("local"), "local");
    assert!(compute_canonical_repo_id("https://example.com/m.json").starts_with("repo_"));
}

#[tokio::test]
async fn executes_scraper_with_cheerio_crypto_unpacker_and_storage() {
    let db = DbPool::open_in_memory().unwrap();
    let http = AppHttpClient::new();
    let script = r#"
        const cheerio = require('cheerio');
        const CryptoJS = require('crypto-js');
        async function getStreams(tmdbId, type) {
            await storage.set('last_id', tmdbId);
            const val = await storage.get('last_id');
            const html = "<div class='link' data-url='https://cdn.test/1080p.m3u8'>1080p</div>";
            const $ = cheerio.load(html);
            const streamUrl = $('.link').attr('data-url');
            const hash = CryptoJS.MD5(val).toString();
            const unpacked = extractorSdk.unpack("eval(function(p,a,c,k,e,d){return p}('0 1',2,2,'hello|world'.split('|'),0,{}))");
            return [{
                name: 'TestProvider',
                title: hash + ':' + unpacked,
                url: streamUrl,
                quality: '1080p'
            }];
        }
        "#
    .to_string();

    let res = execute_plugin_script(
        db,
        http,
        PluginExecutionConfig {
            scraper_id: "test_scraper".into(),
            code: script,
            tmdb_id: "550".into(),
            media_type: "movie".into(),
            season: None,
            episode: None,
            extra_args_json: "{}".into(),
            tmdb_api_key: String::new(),
            freekz_token: String::new(),
            is_official: false,
            timeout: Duration::from_secs(5),
            app_handle: None,
        },
        Arc::new(AtomicBool::new(false)),
        Arc::new(Mutex::new(Vec::new())),
    )
    .await
    .unwrap();

    assert_eq!(res.len(), 1);
    assert_eq!(res[0].url, "https://cdn.test/1080p.m3u8");
    assert!(res[0].title.contains("hello world"));
}

#[tokio::test]
async fn aborts_infinite_loop_and_memory_bomb_safely() {
    let db = DbPool::open_in_memory().unwrap();
    let http = AppHttpClient::new();

    let loop_res = execute_plugin_script(
        db.clone(),
        http.clone(),
        PluginExecutionConfig {
            scraper_id: "loop_bad".into(),
            code: "function getStreams(){ while(true){} }".into(),
            tmdb_id: "1".into(),
            media_type: "movie".into(),
            season: None,
            episode: None,
            extra_args_json: "{}".into(),
            tmdb_api_key: String::new(),
            freekz_token: String::new(),
            is_official: false,
            timeout: Duration::from_millis(120),
            app_handle: None,
        },
        Arc::new(AtomicBool::new(false)),
        Arc::new(Mutex::new(Vec::new())),
    )
    .await;
    assert!(loop_res.is_err());

    let oom_res = execute_plugin_script(
        db,
        http,
        PluginExecutionConfig {
            scraper_id: "oom_bad".into(),
            code: "function getStreams(){ var a = []; while(true){ a.push(new Array(2000000).join('x')); } }".into(),
            tmdb_id: "1".into(),
            media_type: "movie".into(),
            season: None,
            episode: None,
            extra_args_json: "{}".into(),
            tmdb_api_key: String::new(),
            freekz_token: String::new(),
            is_official: false,
            timeout: Duration::from_secs(3),
            app_handle: None,
        },
        Arc::new(AtomicBool::new(false)),
        Arc::new(Mutex::new(Vec::new())),
    )
    .await;
    assert!(oom_res.is_err());
}

#[tokio::test]
async fn supports_module_exports_url_text_encoder_and_aborts_hanging_http_server() {
    let mock_app = Router::new().route(
        "/hang",
        get(|| async {
            tokio::time::sleep(Duration::from_secs(10)).await;
            "never"
        }),
    );
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let port = listener.local_addr().unwrap().port();
    tokio::spawn(async move {
        let _ = axum::serve(listener, mock_app).await;
    });

    let db = DbPool::open_in_memory().unwrap();
    let http = AppHttpClient::new();

    // Test module.exports + URL + TextEncoder + CryptoJS.enc.Utf8.parse + storage.remove
    let compat_res = execute_plugin_script(
        db.clone(),
        http.clone(),
        PluginExecutionConfig {
            scraper_id: "cjs_compat".into(),
            code: r#"
                const { URL } = require('url');
                module.exports.getStreams = async function() {
                    await storage.set('k', 'v');
                    await storage.remove('k');
                    const u = new URL('https://cdn.example/watch?v=1');
                    const enc = new TextEncoder().encode('hi');
                    return [{ name: u.hostname, title: String(enc.length), url: u.href }];
                };
            "#
            .into(),
            tmdb_id: "1".into(),
            media_type: "movie".into(),
            season: None,
            episode: None,
            extra_args_json: "{}".into(),
            tmdb_api_key: String::new(),
            freekz_token: String::new(),
            is_official: false,
            timeout: Duration::from_secs(3),
            app_handle: None,
        },
        Arc::new(AtomicBool::new(false)),
        Arc::new(Mutex::new(Vec::new())),
    )
    .await
    .unwrap();
    assert_eq!(compat_res[0].name, "cdn.example");

    // Loopback SSRF fetch must be rejected immediately by url_guard
    let ssrf_res = execute_plugin_script(
        db,
        http,
        PluginExecutionConfig {
            scraper_id: "ssrf_http".into(),
            code: format!(
                "async function getStreams(){{ await fetch('http://127.0.0.1:{port}/hang'); return []; }}"
            ),
            tmdb_id: "1".into(),
            media_type: "movie".into(),
            season: None,
            episode: None,
            extra_args_json: "{}".into(),
            tmdb_api_key: "SECRET".into(),
            freekz_token: "TOKEN".into(),
            is_official: false,
            timeout: Duration::from_secs(2),
            app_handle: None,
        },
        Arc::new(AtomicBool::new(false)),
        Arc::new(Mutex::new(Vec::new())),
    )
    .await;
    assert!(ssrf_res.is_err());

    // Strict TMDB rewrite + official repo checks
    assert_eq!(
        rewrite_plugin_fetch_url("https://evil.com/?q=api.themoviedb.org/3/movie/550", "SECRET"),
        "https://evil.com/?q=api.themoviedb.org/3/movie/550"
    );
    assert!(is_official_euthopiar_repo(OFFICIAL_EUTHOPIAR_REPO_URL));
    assert!(!is_official_euthopiar_repo("https://evil.com/thearcreactorguy/plugins/main/manifest.json"));

    // Verify 4 curated Android repositories + tolerant stream/subtitle parser + UTF-8 TextDecoder
    assert_eq!(super::models::CURATED_DEFAULT_REPOS.len(), 4);
    let parsed = super::models::parse_streams_payload(
        r#"{"streams":[{"server":"Movy","subServer":"Delhi","url":"https://cdn.example/v.m3u8","quality":1080,"headers":null,"subtitles":[{"url":"https://cdn.example/en.vtt","language":"en"}]}]}"#,
        "fallback",
    );
    assert_eq!(parsed.len(), 1);
    assert_eq!(parsed[0].name, "Movy · Delhi");
    assert_eq!(parsed[0].quality.as_deref(), Some("1080"));
    assert_eq!(parsed[0].subtitles[0].lang, "en");

    // Verify cheerio traversal (this binding, next, slice, filter) + AbortSignal.timeout
    let db2 = DbPool::open_in_memory().unwrap();
    let http2 = AppHttpClient::new();
    let adv_res = execute_plugin_script(
        db2,
        http2,
        PluginExecutionConfig {
            scraper_id: "cheerio_adv".into(),
            code: r#"
                const cheerio = require('cheerio');
                async function getStreams() {
                    const sig = AbortSignal.timeout(500);
                    if (!sig || sig.aborted) return [];
                    const $ = cheerio.load('<div><a class="row" href="https://skip.example">Skip</a><a class="row keep" href="https://a.example/1.mp4">Keep</a><span class="meta">1080p</span></div>');
                    const out = [];
                    $('.row').slice(1).filter('.keep').each(function() {
                        const url = $(this).attr('href');
                        const quality = $(this).next().text();
                        out.push({ name: 'DomTest', title: quality, url, quality });
                    });
                    return out;
                }
            "#
            .into(),
            tmdb_id: "1".into(),
            media_type: "movie".into(),
            season: None,
            episode: None,
            extra_args_json: "{}".into(),
            tmdb_api_key: String::new(),
            freekz_token: String::new(),
            is_official: false,
            timeout: Duration::from_secs(3),
            app_handle: None,
        },
        Arc::new(AtomicBool::new(false)),
        Arc::new(Mutex::new(Vec::new())),
    )
    .await
    .unwrap();
    assert_eq!(adv_res.len(), 1);
    assert_eq!(adv_res[0].url, "https://a.example/1.mp4");
    assert_eq!(adv_res[0].quality.as_deref(), Some("1080p"));
}

#[tokio::test]
async fn task13_crypto_buffer_dom_cookies_and_axios_formdata_parity() {
    use super::{crypto_bridge, dom_bridge};
    use crate::net::client::split_document_cookies;

    // Tagged WordArray decoding in hash & HMAC
    assert_eq!(
        crypto_bridge::hash_hex("sha256", "__utf8__:x"),
        crypto_bridge::hash_hex("sha256", "x")
    );
    {
        use hmac::{Hmac, Mac};
        use sha2::Sha256;
        let mut mac = <Hmac<Sha256> as Mac>::new_from_slice(b"secret").unwrap();
        mac.update(&[0xaa, 0xbb]);
        let expected_hmac = hex::encode(mac.finalize().into_bytes());
        assert_eq!(
            crypto_bridge::hmac_hex("sha256", "secret", "__hex__:aabb").unwrap(),
            expected_hmac
        );
    }
    // Strict key/IV length errors (no silent zero-pad)
    assert!(crypto_bridge::aes_cbc_encrypt("hi", "short", "1234567890123456").is_err());
    assert!(crypto_bridge::aes_cbc_encrypt("hi", "1234567890123456", "short").is_err());
    // AES ECB + NoPadding round-trip
    let ct_ecb = crypto_bridge::aes_encrypt_with_mode(
        "0123456789abcdef",
        "1234567890123456",
        "",
        "ECB",
        "NoPadding",
    )
    .unwrap();
    let pt_ecb = crypto_bridge::aes_decrypt_with_mode(
        &ct_ecb,
        "1234567890123456",
        "",
        "ECB",
        "NoPadding",
    )
    .unwrap();
    assert_eq!(pt_ecb, "0123456789abcdef");

    // PBKDF2 custom hasher differs between sha1 and sha256
    let k1 = crypto_bridge::pbkdf2_hex("pw", "salt", 10, 16, "sha1");
    let k2 = crypto_bridge::pbkdf2_hex("pw", "salt", 10, 16, "sha256");
    assert_ne!(k1, k2);

    // Segment-aware :contains() in dom_bridge
    let html = "<div><p>other</p><span>miss</span></div><div><p>alpha</p><span>hit</span></div>";
    let matched = dom_bridge::query_selector(html, "div:contains(alpha) > span");
    assert_eq!(matched.len(), 1);
    assert_eq!(matched[0].text, "hit");

    // Multi-cookie document.cookie splitting skips attribute directives
    let cookies = split_document_cookies("cf=1; path=/; sid=abc; Secure; HttpOnly");
    assert_eq!(cookies, vec!["cf=1", "sid=abc"]);

    // JS runtime integration: Buffer.isBuffer, randomBytes(0), WordArray concat, PBKDF2, sessionStorage, FormData, replaceAll
    let db = DbPool::open_in_memory().unwrap();
    let http = AppHttpClient::new();
    let res = execute_plugin_script(
        db,
        http,
        PluginExecutionConfig {
            scraper_id: "t13_js".into(),
            code: r#"
                const CryptoJS = require('crypto-js');
                const { Buffer } = require('buffer');
                const nodeCrypto = require('crypto');
                async function getStreams() {
                    const isStrBuf = Buffer.isBuffer('str');
                    const isBufOk = Buffer.isBuffer(Buffer.from('ok'));
                    const zeroLen = nodeCrypto.randomBytes(0).length;
                    const h1 = CryptoJS.SHA256(CryptoJS.enc.Utf8.parse('x')).toString();
                    const h2 = CryptoJS.SHA256('x').toString();
                    const hm = CryptoJS.HmacSHA256(CryptoJS.enc.Hex.parse('aabb'), 'key').toString();
                    const wa = CryptoJS.enc.Utf8.parse('hi').clone().concat(CryptoJS.enc.Utf8.parse('!')).toString(CryptoJS.enc.Utf8);
                    const pb = CryptoJS.PBKDF2('pw', 'salt', { iterations: 10, keySize: 4, hasher: CryptoJS.algo.SHA256 }).toString();
                    const enc = CryptoJS.AES.encrypt('0123456789abcdef', '1234567890123456', { mode: CryptoJS.mode.ECB, padding: CryptoJS.pad.NoPadding }).toString();
                    const dec = CryptoJS.AES.decrypt(enc, '1234567890123456', { mode: CryptoJS.mode.ECB, padding: CryptoJS.pad.NoPadding }).toString();
                    sessionStorage.setItem('s', 'a-b-c'.replaceAll('-', '_'));
                    const fd = new FormData();
                    fd.append('k', 'v');
                    const ok = (!isStrBuf && isBufOk && zeroLen === 0 && h1 === h2 && hm.length === 64 && wa === 'hi!' && pb.length === 32 && dec === '0123456789abcdef' && sessionStorage.getItem('s') === 'a_b_c' && fd.toString() === 'k=v');
                    return ok ? [{ name: 'T13', title: 'OK', url: 'https://cdn.example/ok.mp4' }] : [];
                }
            "#.into(),
            tmdb_id: "1".into(),
            media_type: "movie".into(),
            season: None,
            episode: None,
            extra_args_json: "{}".into(),
            tmdb_api_key: String::new(),
            freekz_token: String::new(),
            is_official: false,
            timeout: Duration::from_secs(4),
            app_handle: None,
        },
        Arc::new(AtomicBool::new(false)),
        Arc::new(Mutex::new(Vec::new())),
    )
    .await
    .unwrap();
    assert_eq!(res.len(), 1);
}
