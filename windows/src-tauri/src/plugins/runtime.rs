use base64::{engine::general_purpose::STANDARD as B64, Engine as _};
use futures_util::StreamExt;
use rand::RngCore;
use rquickjs::{CatchResultExt, Context, Function, Runtime, Value};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::{Duration, Instant};

use crate::db::DbPool;
use crate::net::AppHttpClient;

use super::{browser_bridge, crypto_bridge, dom_bridge, extractor_sdk, models::StreamSource, repo_manager};

const MAX_JS_HEAP_BYTES: usize = 64 * 1024 * 1024;
const DEFAULT_EXEC_TIMEOUT: Duration = Duration::from_secs(15);
const MAX_PLUGIN_RESPONSE_BYTES: usize = 10 * 1024 * 1024;
const MAX_PLUGIN_LOG_CHARS: usize = 4096;
const MAX_PLUGIN_REDIRECTS: usize = 5;
const TMDB_WORKER_BASE: &str = "https://euthopiar-vault.sehgalvansh716.workers.dev/3";

pub(crate) async fn read_response_bytes_capped(
    mut resp: reqwest::Response,
    max_bytes: usize,
) -> Result<Vec<u8>, String> {
    if let Some(cl) = resp.content_length() {
        if cl > max_bytes as u64 {
            return Err(format!("Response body exceeded {max_bytes} bytes limit"));
        }
    }
    let mut buf: Vec<u8> = Vec::new();
    while let Some(chunk) = resp.chunk().await.map_err(|e| e.to_string())? {
        if buf.len().saturating_add(chunk.len()) > max_bytes {
            return Err(format!("Response body exceeded {max_bytes} bytes limit"));
        }
        buf.extend_from_slice(&chunk);
    }
    Ok(buf)
}

fn plugin_semaphore() -> &'static tokio::sync::Semaphore {
    static SEM: OnceLock<tokio::sync::Semaphore> = OnceLock::new();
    SEM.get_or_init(|| tokio::sync::Semaphore::new(10))
}

fn is_tmdb_parsed_url(parsed: &reqwest::Url) -> bool {
    if !matches!(parsed.scheme(), "http" | "https") {
        return false;
    }
    let host_ok = parsed
        .host_str()
        .map(|h| {
            h.eq_ignore_ascii_case("api.themoviedb.org")
                || h.eq_ignore_ascii_case("euthopiar-vault.sehgalvansh716.workers.dev")
        })
        .unwrap_or(false);
    let path = parsed.path();
    host_ok && (path == "/3" || path.starts_with("/3/"))
}

fn scrub_api_key_from_url(raw_url: &str) -> String {
    let Ok(mut parsed) = reqwest::Url::parse(raw_url) else {
        return raw_url.to_string();
    };
    let kept: Vec<(String, String)> = parsed
        .query_pairs()
        .filter(|(k, _)| !k.eq_ignore_ascii_case("api_key"))
        .map(|(k, v)| (k.into_owned(), v.into_owned()))
        .collect();
    parsed.set_query(None);
    if !kept.is_empty() {
        let mut qp = parsed.query_pairs_mut();
        for (k, v) in &kept {
            qp.append_pair(k, v);
        }
    }
    parsed.to_string()
}

fn rewrite_plugin_fetch_url_inner(raw_url: &str, tmdb_api_key: &str) -> (String, bool) {
    let trimmed = raw_url.trim();
    let Ok(parsed) = reqwest::Url::parse(trimmed) else {
        return (trimmed.to_string(), false);
    };
    if !is_tmdb_parsed_url(&parsed) {
        return (trimmed.to_string(), false);
    }

    let user_key = tmdb_api_key.trim();
    let is_direct_tmdb = parsed
        .host_str()
        .map(|h| h.eq_ignore_ascii_case("api.themoviedb.org"))
        .unwrap_or(false);
    let mut target = if user_key.is_empty() && is_direct_tmdb {
        let mut base = reqwest::Url::parse(TMDB_WORKER_BASE).expect("tmdb worker base");
        let suffix = parsed.path().strip_prefix("/3").unwrap_or("");
        base.set_path(&format!("/3{suffix}"));
        base
    } else {
        let mut upgraded = parsed.clone();
        let _ = upgraded.set_scheme("https");
        upgraded
    };

    let mut has_valid_api_key = false;
    let mut new_pairs: Vec<(String, String)> = Vec::new();
    for (k, v) in parsed.query_pairs() {
        if k.eq_ignore_ascii_case("api_key") {
            let lower_v = v.trim().to_ascii_lowercase();
            if lower_v.is_empty() || lower_v == "undefined" || lower_v == "null" {
                continue;
            }
            has_valid_api_key = true;
        }
        new_pairs.push((k.into_owned(), v.into_owned()));
    }

    let mut injected_key = false;
    if !user_key.is_empty() && !has_valid_api_key {
        new_pairs.push(("api_key".to_string(), user_key.to_string()));
        injected_key = true;
    }

    target.set_query(None);
    if !new_pairs.is_empty() {
        let mut qp = target.query_pairs_mut();
        for (k, v) in &new_pairs {
            qp.append_pair(k, v);
        }
    }

    (target.to_string(), injected_key)
}

#[cfg(test)]
pub(crate) fn rewrite_plugin_fetch_url(raw_url: &str, tmdb_api_key: &str) -> String {
    rewrite_plugin_fetch_url_inner(raw_url, tmdb_api_key).0
}

#[derive(Debug, Clone, Serialize, Deserialize)]
struct FetchRequestPayload {
    url: String,
    #[serde(default = "default_method")]
    method: String,
    #[serde(default)]
    headers: HashMap<String, String>,
    body: Option<String>,
    #[serde(default)]
    timeout_ms: Option<u64>,
    #[serde(default)]
    redirect: Option<String>,
}

fn default_method() -> String {
    "GET".into()
}

#[derive(Debug, Clone, Serialize)]
struct FetchResponsePayload {
    ok: bool,
    status: u16,
    url: String,
    text: String,
    body_base64: String,
    headers: HashMap<String, String>,
    set_cookies: Vec<String>,
}

async fn perform_single_fetch(
    client: reqwest::Client,
    payload: FetchRequestPayload,
    tmdb_key_http: String,
    remaining: Duration,
    cancel_http: Arc<AtomicBool>,
) -> FetchResponsePayload {
    let (target_url, injected_key) = rewrite_plugin_fetch_url_inner(&payload.url, &tmdb_key_http);
    let public_url = if injected_key {
        scrub_api_key_from_url(&target_url)
    } else {
        target_url.clone()
    };
    let validated_initial = match crate::security::url_guard::validate_public_http_url(&target_url) {
        Ok(u) => u,
        Err(err) => {
            return FetchResponsePayload {
                ok: false,
                status: 0,
                url: public_url,
                text: err,
                body_base64: String::new(),
                headers: HashMap::new(),
                set_cookies: Vec::new(),
            };
        }
    };
    let effective_remaining = match payload.timeout_ms {
        Some(req_ms) => remaining.min(Duration::from_millis(req_ms.max(200))),
        None => remaining,
    };
    if effective_remaining.is_zero() || cancel_http.load(Ordering::Relaxed) {
        return FetchResponsePayload {
            ok: false,
            status: 0,
            url: public_url,
            text: "Plugin execution aborted/timed out".into(),
            body_base64: String::new(),
            headers: HashMap::new(),
            set_cookies: Vec::new(),
        };
    }

    let use_manual_redirect = payload
        .redirect
        .as_deref()
        .map(|r| r.eq_ignore_ascii_case("manual"))
        .unwrap_or(false);
    let cf = Arc::clone(&cancel_http);
    let public_url_timeout = public_url.clone();
    let public_url_cancel = public_url.clone();

    let req_fut = async {
        let mut current_url = validated_initial;
        let mut current_method =
            reqwest::Method::from_bytes(payload.method.as_bytes()).unwrap_or(reqwest::Method::GET);
        let mut current_headers = payload.headers;
        let mut current_body = payload.body;

        for hop in 0..=MAX_PLUGIN_REDIRECTS {
            let mut builder = client.request(current_method.clone(), current_url.clone());
            for (k, v) in &current_headers {
                builder = builder.header(k.as_str(), v.as_str());
            }
            if let Some(ref body) = current_body {
                builder = builder.body(body.clone());
            }
            match builder.send().await {
                Ok(resp) => {
                    let status = resp.status().as_u16();
                    if !use_manual_redirect && matches!(status, 301 | 302 | 303 | 307 | 308) {
                        if let Some(loc) = resp
                            .headers()
                            .get(reqwest::header::LOCATION)
                            .and_then(|v| v.to_str().ok())
                        {
                            if hop == MAX_PLUGIN_REDIRECTS {
                                return FetchResponsePayload {
                                    ok: false,
                                    status: 0,
                                    url: public_url.clone(),
                                    text: "Too many redirects".into(),
                                    body_base64: String::new(),
                                    headers: HashMap::new(),
                                    set_cookies: Vec::new(),
                                };
                            }
                            let next_url = match current_url.join(loc) {
                                Ok(u) => u,
                                Err(e) => {
                                    return FetchResponsePayload {
                                        ok: false,
                                        status: 0,
                                        url: public_url.clone(),
                                        text: format!("Invalid redirect URL: {e}"),
                                        body_base64: String::new(),
                                        headers: HashMap::new(),
                                        set_cookies: Vec::new(),
                                    };
                                }
                            };
                            if let Err(err) =
                                crate::security::url_guard::validate_public_http_url(next_url.as_str())
                            {
                                return FetchResponsePayload {
                                    ok: false,
                                    status: 0,
                                    url: public_url.clone(),
                                    text: err,
                                    body_base64: String::new(),
                                    headers: HashMap::new(),
                                    set_cookies: Vec::new(),
                                };
                            }
                            let same_host = next_url.host_str().map(|h| h.to_ascii_lowercase())
                                == current_url.host_str().map(|h| h.to_ascii_lowercase());
                            current_headers.retain(|k, _| !k.eq_ignore_ascii_case("host"));
                            if !same_host {
                                current_headers.retain(|k, _| {
                                    !k.eq_ignore_ascii_case("authorization")
                                        && !k.eq_ignore_ascii_case("cookie")
                                });
                            }
                            if status == 303
                                || ((status == 301 || status == 302)
                                    && current_method != reqwest::Method::GET
                                    && current_method != reqwest::Method::HEAD)
                            {
                                current_method = reqwest::Method::GET;
                                current_body = None;
                                current_headers.retain(|k, _| {
                                    !k.eq_ignore_ascii_case("content-length")
                                        && !k.eq_ignore_ascii_case("content-type")
                                });
                            }
                            current_url = next_url;
                            continue;
                        }
                    }

                    let raw_final_url = resp.url().to_string();
                    let final_url = if injected_key {
                        scrub_api_key_from_url(&raw_final_url)
                    } else {
                        raw_final_url
                    };
                    let mut hdrs = HashMap::new();
                    let mut set_cookies = Vec::new();
                    for val in resp.headers().get_all(reqwest::header::SET_COOKIE).iter() {
                        if let Ok(vs) = val.to_str() {
                            set_cookies.push(vs.to_string());
                        }
                    }
                    for (k, v) in resp.headers() {
                        if k == reqwest::header::SET_COOKIE {
                            continue;
                        }
                        if let Ok(vs) = v.to_str() {
                            hdrs.insert(k.to_string().to_lowercase(), vs.to_string());
                        }
                    }
                    if !set_cookies.is_empty() {
                        hdrs.insert("set-cookie".to_string(), set_cookies.join(", "));
                    }
                    match read_response_bytes_capped(resp, MAX_PLUGIN_RESPONSE_BYTES).await {
                        Ok(bytes) => {
                            let body_base64 = B64.encode(&bytes);
                            let text = String::from_utf8_lossy(&bytes).into_owned();
                            return FetchResponsePayload {
                                ok: (200..300).contains(&status),
                                status,
                                url: final_url,
                                text,
                                body_base64,
                                headers: hdrs,
                                set_cookies,
                            };
                        }
                        Err(err) => {
                            return FetchResponsePayload {
                                ok: false,
                                status: 0,
                                url: final_url,
                                text: err,
                                body_base64: String::new(),
                                headers: HashMap::new(),
                                set_cookies: Vec::new(),
                            };
                        }
                    }
                }
                Err(e) => {
                    return FetchResponsePayload {
                        ok: false,
                        status: 0,
                        url: public_url.clone(),
                        text: e.to_string(),
                        body_base64: String::new(),
                        headers: HashMap::new(),
                        set_cookies: Vec::new(),
                    };
                }
            }
        }
        FetchResponsePayload {
            ok: false,
            status: 0,
            url: public_url,
            text: "Too many redirects".into(),
            body_base64: String::new(),
            headers: HashMap::new(),
            set_cookies: Vec::new(),
        }
    };

    tokio::select! {
        out = req_fut => out,
        _ = tokio::time::sleep(effective_remaining) => FetchResponsePayload {
            ok: false,
            status: 0,
            url: public_url_timeout,
            text: "Plugin HTTP request timed out".into(),
            body_base64: String::new(),
            headers: HashMap::new(),
            set_cookies: Vec::new(),
        },
        _ = async {
            while !cf.load(Ordering::Relaxed) {
                tokio::time::sleep(Duration::from_millis(50)).await;
            }
        } => FetchResponsePayload {
            ok: false,
            status: 0,
            url: public_url_cancel,
            text: "Plugin HTTP request cancelled".into(),
            body_base64: String::new(),
            headers: HashMap::new(),
            set_cookies: Vec::new(),
        }
    }
}

pub struct PluginExecutionConfig {
    pub scraper_id: String,
    pub code: String,
    pub tmdb_id: String,
    pub media_type: String,
    pub season: Option<u32>,
    pub episode: Option<u32>,
    pub extra_args_json: String,
    pub tmdb_api_key: String,
    pub freekz_token: String,
    pub is_official: bool,
    pub timeout: Duration,
    pub app_handle: Option<tauri::AppHandle>,
}

pub async fn execute_plugin_script(
    db: DbPool,
    http: AppHttpClient,
    cfg: PluginExecutionConfig,
    cancel_flag: Arc<AtomicBool>,
    logs: Arc<Mutex<Vec<String>>>,
) -> Result<Vec<StreamSource>, String> {
    let _permit = plugin_semaphore()
        .acquire()
        .await
        .map_err(|_| "Plugin concurrency semaphore closed".to_string())?;
    if cancel_flag.load(Ordering::Relaxed) {
        return Err("Plugin interrupted before execution".into());
    }
    let handle = tokio::runtime::Handle::current();

    tokio::task::spawn_blocking(move || {
        execute_sync_in_quickjs(&handle, &db, &http, &cfg, &cancel_flag, &logs)
    })
    .await
    .map_err(|e| format!("Plugin thread join error: {e}"))?
}

fn execute_sync_in_quickjs(
    rt_handle: &tokio::runtime::Handle,
    db: &DbPool,
    http: &AppHttpClient,
    cfg: &PluginExecutionConfig,
    cancel_flag: &Arc<AtomicBool>,
    logs: &Arc<Mutex<Vec<String>>>,
) -> Result<Vec<StreamSource>, String> {
    let runtime = Runtime::new().map_err(|e| format!("QuickJS init error: {e}"))?;
    runtime.set_memory_limit(MAX_JS_HEAP_BYTES);
    runtime.set_max_stack_size(1024 * 1024);

    let start = Instant::now();
    let timeout = cfg.timeout;
    let cancel_clone = Arc::clone(cancel_flag);
    runtime.set_interrupt_handler(Some(Box::new(move || {
        cancel_clone.load(Ordering::Relaxed) || start.elapsed() > timeout
    })));

    let context = Context::full(&runtime).map_err(|e| format!("QuickJS context error: {e}"))?;
    let initial_kv = repo_manager::get_plugin_kv_all(db, &cfg.scraper_id).unwrap_or_default();
    let kv_json = serde_json::to_string(&initial_kv).unwrap_or_else(|_| "{}".into());

    context.with(|ctx| -> Result<Vec<StreamSource>, String> {
        let globals = ctx.globals();

        let logs_ref = Arc::clone(logs);
        let sid_log = cfg.scraper_id.clone();
        globals
            .set(
                "__bynge_log",
                Function::new(ctx.clone(), move |level: String, msg: String| {
                    if let Ok(mut guard) = logs_ref.lock() {
                        if guard.len() > 400 {
                            guard.remove(0);
                        }
                        let safe_level: String = level.chars().take(16).collect();
                        let safe_msg: String = if msg.chars().count() > MAX_PLUGIN_LOG_CHARS {
                            let truncated: String = msg.chars().take(MAX_PLUGIN_LOG_CHARS).collect();
                            format!("{truncated}...[truncated]")
                        } else {
                            msg
                        };
                        guard.push(format!("[{sid_log}][{safe_level}] {safe_msg}"));
                    }
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        globals
            .set(
                "__bynge_b64_encode",
                Function::new(ctx.clone(), |s: String| {
                    let bytes: Vec<u8> = s.chars().map(|c| (c as u32 & 0xFF) as u8).collect();
                    B64.encode(&bytes)
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;
        globals
            .set(
                "__bynge_b64_decode",
                Function::new(ctx.clone(), |s: String| {
                    B64.decode(s.trim())
                        .map(|b| b.into_iter().map(char::from).collect::<String>())
                        .unwrap_or_default()
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;
        globals
            .set(
                "__bynge_random_hex",
                Function::new(ctx.clone(), |n: usize| {
                    if n == 0 {
                        return String::new();
                    }
                    let len = n.min(256);
                    let mut buf = vec![0u8; len];
                    rand::thread_rng().fill_bytes(&mut buf);
                    hex::encode(buf)
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        let db_set = db.clone();
        let sid_set = cfg.scraper_id.clone();
        globals
            .set(
                "__bynge_storage_set",
                Function::new(ctx.clone(), move |k: String, v: String| {
                    let _ = repo_manager::set_plugin_kv(&db_set, &sid_set, &k, &v);
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        let db_rem = db.clone();
        let sid_rem = cfg.scraper_id.clone();
        globals
            .set(
                "__bynge_storage_remove",
                Function::new(ctx.clone(), move |k: String| {
                    let _ = repo_manager::remove_plugin_kv(&db_rem, &sid_rem, &k);
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        let db_clr = db.clone();
        let sid_clr = cfg.scraper_id.clone();
        globals
            .set(
                "__bynge_storage_clear",
                Function::new(ctx.clone(), move || {
                    let _ = repo_manager::clear_plugin_kv(&db_clr, &sid_clr);
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        globals
            .set(
                "__bynge_dom_query",
                Function::new(ctx.clone(), |html: String, sel: String| {
                    let matches = dom_bridge::query_selector(&html, &sel);
                    serde_json::to_string(&matches).unwrap_or_else(|_| "[]".into())
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;
        globals
            .set(
                "__bynge_dom_traverse",
                Function::new(ctx.clone(), |html: String, paths: String, op: String, arg: String| {
                    let matches = dom_bridge::traverse(&html, &paths, &op, &arg);
                    serde_json::to_string(&matches).unwrap_or_else(|_| "[]".into())
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        globals
            .set(
                "__bynge_crypto_hash",
                Function::new(ctx.clone(), |algo: String, input: String| {
                    crypto_bridge::hash_hex(&algo, &input)
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;
        globals
            .set(
                "__bynge_crypto_hmac",
                Function::new(ctx.clone(), |algo: String, key: String, msg: String| {
                    crypto_bridge::hmac_hex(&algo, &key, &msg).unwrap_or_default()
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;
        globals
            .set(
                "__bynge_crypto_pbkdf2",
                Function::new(ctx.clone(), |pw: String, salt: String, iters: u32, key_bytes: usize, algo: String| {
                    crypto_bridge::pbkdf2_hex(&pw, &salt, iters, key_bytes, &algo)
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;
        globals
            .set(
                "__bynge_aes_decrypt",
                Function::new(
                    ctx.clone(),
                    |ct: String, key: String, iv: String, mode: String, padding: String| {
                        match crypto_bridge::aes_decrypt_with_mode(&ct, &key, &iv, &mode, &padding) {
                            Ok(plain) => plain,
                            Err(err) => format!("__err__:{err}"),
                        }
                    },
                )
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;
        globals
            .set(
                "__bynge_aes_encrypt",
                Function::new(
                    ctx.clone(),
                    |pt: String, key: String, iv: String, mode: String, padding: String| {
                        match crypto_bridge::aes_encrypt_with_mode(&pt, &key, &iv, &mode, &padding) {
                            Ok(ct) => ct,
                            Err(err) => format!("__err__:{err}"),
                        }
                    },
                )
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        globals
            .set(
                "__bynge_unpack",
                Function::new(ctx.clone(), |packed: String| {
                    extractor_sdk::unpack_packer(&packed)
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        // Headless WebView2 browser challenge bridge (propagates plugin cancel_flag)
        let app_opt = cfg.app_handle.clone();
        let http_browser = http.clone();
        let h_browser = rt_handle.clone();
        let cancel_browser = Arc::clone(cancel_flag);
        globals
            .set(
                "__bynge_browser_fetch",
                Function::new(ctx.clone(), move |target_url: String, wait_ms: u64| -> String {
                    let Some(app) = &app_opt else {
                        return serde_json::json!({"url": target_url, "html": "", "cookies": ""}).to_string();
                    };
                    let app_clone = app.clone();
                    let hc = http_browser.clone();
                    let cf = Arc::clone(&cancel_browser);
                    h_browser.block_on(async move {
                        match browser_bridge::resolve_with_headless_webview_cancellable(&app_clone, &hc, &target_url, wait_ms, Some(cf)).await {
                            Ok(res) => serde_json::to_string(&res).unwrap_or_else(|_| "{}".into()),
                            Err(_) => serde_json::json!({"url": target_url, "html": "", "cookies": ""}).to_string(),
                        }
                    })
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        // Bounded concurrent HTTP fetch batch (up to 8 in parallel) + single fallback helper
        let http_ref = http.clone();
        let h = rt_handle.clone();
        let cancel_http = Arc::clone(cancel_flag);
        let tmdb_key_http = if cfg.is_official {
            cfg.tmdb_api_key.clone()
        } else {
            String::new()
        };
        let http_single = http_ref.clone();
        let h_single = h.clone();
        let cancel_single = Arc::clone(&cancel_http);
        let tmdb_key_single = tmdb_key_http.clone();
        globals
            .set(
                "__bynge_http_fetch",
                Function::new(ctx.clone(), move |req_json: String| -> String {
                    let Ok(payload) = serde_json::from_str::<FetchRequestPayload>(&req_json) else {
                        return serde_json::to_string(&FetchResponsePayload {
                            ok: false,
                            status: 0,
                            url: String::new(),
                            text: "Invalid fetch payload".into(),
                            body_base64: String::new(),
                            headers: HashMap::new(),
                            set_cookies: Vec::new(),
                        })
                        .unwrap();
                    };
                    let remaining = timeout.saturating_sub(start.elapsed());
                    let client = http_single.no_redirect_client.clone();
                    let cf = Arc::clone(&cancel_single);
                    let tk = tmdb_key_single.clone();
                    let res = h_single.block_on(perform_single_fetch(client, payload, tk, remaining, cf));
                    serde_json::to_string(&res).unwrap_or_else(|_| "{}".into())
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        globals
            .set(
                "__bynge_http_fetch_batch",
                Function::new(ctx.clone(), move |reqs_json: String| -> String {
                    let payloads: Vec<FetchRequestPayload> = match serde_json::from_str(&reqs_json) {
                        Ok(list) => list,
                        Err(_) => return "[]".into(),
                    };
                    if payloads.is_empty() {
                        return "[]".into();
                    }
                    let remaining = timeout.saturating_sub(start.elapsed());
                    let client = http_ref.no_redirect_client.clone();
                    let cf = Arc::clone(&cancel_http);
                    let tk = tmdb_key_http.clone();
                    let results = h.block_on(async move {
                        let mut indexed: Vec<(usize, FetchResponsePayload)> =
                            futures_util::stream::iter(payloads.into_iter().enumerate())
                                .map(|(idx, payload)| {
                                    let c = client.clone();
                                    let flag = Arc::clone(&cf);
                                    let key = tk.clone();
                                    async move {
                                        let r = perform_single_fetch(c, payload, key, remaining, flag).await;
                                        (idx, r)
                                    }
                                })
                                .buffer_unordered(8)
                                .collect()
                                .await;
                        indexed.sort_by_key(|(idx, _)| *idx);
                        indexed.into_iter().map(|(_, r)| r).collect::<Vec<_>>()
                    });
                    serde_json::to_string(&results).unwrap_or_else(|_| "[]".into())
                })
                .map_err(|e| e.to_string())?,
            )
            .map_err(|e| e.to_string())?;

        let preamble = build_js_preamble(cfg, &kv_json);
        ctx.eval::<(), _>(preamble)
            .catch(&ctx)
            .map_err(|e| format!("JS preamble error: {e}"))?;

        let wrapped_code = format!(
            "(function(module, exports) {{\n{}\n;try{{if(typeof getStreams==='function'&&!module.exports.getStreams)module.exports.getStreams=getStreams;if(typeof getStreams==='function'&&typeof globalThis.getStreams!=='function')globalThis.getStreams=getStreams;}}catch(_){{}}\n}})(globalThis.module, globalThis.module.exports);",
            cfg.code
        );
        ctx.eval::<(), _>(wrapped_code.as_str())
            .catch(&ctx)
            .map_err(|e| format!("Plugin syntax/runtime error: {e}"))?;

        let season_js = cfg.season.map(|v| v.to_string()).unwrap_or_else(|| "undefined".into());
        let ep_js = cfg.episode.map(|v| v.to_string()).unwrap_or_else(|| "undefined".into());
        let call_js = format!(
            r#"
            (async function(){{
                globalThis.__bynge_result_json = null;
                globalThis.__bynge_result_err = null;
                try {{
                    var args = globalThis.__CALL_ARGS__ || {{}};
                    var fn = (globalThis.module && globalThis.module.exports && (globalThis.module.exports.getStreams || (globalThis.module.exports.default && globalThis.module.exports.default.getStreams)))
                        || (typeof getStreams === 'function' ? getStreams : null)
                        || (globalThis.module && typeof globalThis.module.exports === 'function' ? globalThis.module.exports : null)
                        || (globalThis.module && globalThis.module.exports && typeof globalThis.module.exports.default === 'function' ? globalThis.module.exports.default : null);
                    if (!fn) {{
                        globalThis.__bynge_result_json = '[]';
                        return;
                    }}
                    var rawId = {tmdb};
                    var effectiveTmdbId = (args.tmdbId && /^\d+$/.test(String(args.tmdbId)))
                        ? String(args.tmdbId)
                        : ((args.id && /^\d+$/.test(String(args.id))) ? String(args.id) : (rawId || args.imdbId || ''));
                    var effectiveType = {mtype};
                    var s = {season};
                    var e = {ep};
                    var res;
                    try {{
                        res = await fn(effectiveTmdbId, effectiveType, s, e, args);
                    }} catch (firstErr) {{
                        if (effectiveType === 'tv' || effectiveType === 'anime') {{
                            var alt = (effectiveType === 'tv') ? 'anime' : 'tv';
                            try {{ res = await fn(effectiveTmdbId, alt, s, e, args); }}
                            catch (_) {{ throw firstErr; }}
                        }} else {{
                            throw firstErr;
                        }}
                    }}
                    if ((!res || (Array.isArray(res) && res.length === 0)) && (effectiveType === 'tv' || effectiveType === 'anime')) {{
                        var alt2 = (effectiveType === 'tv') ? 'anime' : 'tv';
                        try {{
                            var altRes = await fn(effectiveTmdbId, alt2, s, e, args);
                            if (altRes && Array.isArray(altRes) && altRes.length > 0) res = altRes;
                        }} catch (_) {{}}
                    }}
                    if (Array.isArray(res) && globalThis.EmbedExtractor) {{
                        var unwrapped = [];
                        for (var ui = 0; ui < res.length; ui++) {{
                            var item = res[ui];
                            var itemUrl = item ? String(item.url || item.externalUrl || item.link || item.file || item.streamUrl || '') : '';
                            var cleanU = itemUrl.split(/[?#]/)[0].toLowerCase();
                            var isDirect = cleanU.endsWith('.m3u8') || cleanU.endsWith('.mpd') || cleanU.endsWith('.mp4') ||
                                cleanU.endsWith('.mkv') || cleanU.endsWith('.webm') || cleanU.indexOf('/hls/') >= 0 ||
                                itemUrl.toLowerCase().startsWith('magnet:') || itemUrl.toLowerCase().startsWith('torrent:');
                            if (itemUrl && !isDirect && globalThis.EmbedExtractor.canHandle(itemUrl)) {{
                                try {{
                                    var exList = await globalThis.EmbedExtractor.resolve(itemUrl, {{
                                        name: item.name || item.title,
                                        title: item.title || item.name,
                                        quality: item.quality,
                                        headers: item.headers
                                    }});
                                    if (exList && exList.length > 0) {{
                                        for (var ej = 0; ej < exList.length; ej++) {{
                                            var ex = exList[ej];
                                            unwrapped.push(Object.assign({{}}, item, ex, {{
                                                name: ex.name || item.name,
                                                title: ex.title || item.title || ex.name || item.name,
                                                quality: ex.quality || item.quality,
                                                headers: Object.assign({{}}, item.headers || {{}}, ex.headers || {{}}),
                                                subtitles: (item.subtitles || []).concat(ex.subtitles || [])
                                            }}));
                                        }}
                                        continue;
                                    }}
                                }} catch (_) {{}}
                            }}
                            unwrapped.push(item);
                        }}
                        res = unwrapped;
                    }}
                    globalThis.__bynge_result_json = JSON.stringify(res || []);
                }} catch (err) {{
                    globalThis.__bynge_result_err = String(err && err.stack ? err.stack : err);
                }}
            }})();
            "#,
            tmdb = serde_json::to_string(&cfg.tmdb_id).unwrap(),
            mtype = serde_json::to_string(&cfg.media_type).unwrap(),
            season = season_js,
            ep = ep_js,
        );
        ctx.eval::<(), _>(call_js)
            .catch(&ctx)
            .map_err(|e| format!("getStreams invocation error: {e}"))?;

        // Drain QuickJS microtasks + deadline timers until __bynge_result_json/__bynge_result_err settles
        loop {
            if let Err(err) = ctx.drain_jobs() {
                if cancel_flag.load(Ordering::Relaxed) || start.elapsed() > timeout {
                    return Err("Plugin interrupted during async execution".into());
                }
                return Err(format!("Plugin async job error: {err}"));
            }
            if cancel_flag.load(Ordering::Relaxed) || start.elapsed() > timeout {
                return Err("Plugin interrupted during async execution".into());
            }

            let err_check: Value = globals.get("__bynge_result_err").map_err(|e| e.to_string())?;
            let res_check: Value = globals.get("__bynge_result_json").map_err(|e| e.to_string())?;
            if !err_check.is_null() || !res_check.is_null() {
                break;
            }

            let flushed_fetch: bool = ctx
                .eval::<bool, _>("globalThis.__bynge_flush_fetches()")
                .unwrap_or(false);
            if flushed_fetch {
                continue;
            }

            let pending_fetches: i64 = ctx
                .eval::<i64, _>("globalThis.__bynge_pending_fetch_count()")
                .unwrap_or(0);
            let delay_ms: i64 = ctx
                .eval::<i64, _>("globalThis.__bynge_next_timer_delay()")
                .unwrap_or(-1);
            if delay_ms < 0 && pending_fetches <= 0 {
                break;
            }
            if delay_ms > 0 {
                let remaining_ms = timeout
                    .saturating_sub(start.elapsed())
                    .as_millis() as i64;
                if remaining_ms <= 0 {
                    return Err("Plugin interrupted during async execution".into());
                }
                std::thread::sleep(Duration::from_millis((delay_ms.min(remaining_ms).min(50)) as u64));
            }
            let _ = ctx.eval::<(), _>("globalThis.__bynge_pump_timers()");
        }

        let err_val: Value = globals.get("__bynge_result_err").map_err(|e| e.to_string())?;
        if let Some(err_str) = err_val.as_string().and_then(|s| s.to_string().ok()) {
            return Err(format!("Plugin rejected: {err_str}"));
        }

        let res_val: Value = globals.get("__bynge_result_json").map_err(|e| e.to_string())?;
        let raw_json = res_val
            .as_string()
            .and_then(|s| s.to_string().ok())
            .unwrap_or_else(|| "[]".into());
        Ok(super::models::parse_streams_payload(&raw_json, &cfg.scraper_id))
    })
}

fn escape_js_json(raw: &str) -> String {
    raw.replace('\u{2028}', r"\u2028")
        .replace('\u{2029}', r"\u2029")
}

fn build_js_preamble(cfg: &PluginExecutionConfig, kv_json: &str) -> String {
    let effective_tmdb_key = if cfg.is_official {
        cfg.tmdb_api_key.as_str()
    } else {
        ""
    };
    let effective_freekz = if cfg.is_official {
        cfg.freekz_token.as_str()
    } else {
        ""
    };
    let safe_extra = if cfg.extra_args_json.trim().is_empty() {
        "{}".to_string()
    } else {
        match serde_json::from_str::<serde_json::Value>(&cfg.extra_args_json) {
            Ok(val) => serde_json::to_string(&val).unwrap_or_else(|_| "{}".to_string()),
            Err(_) => "{}".to_string(),
        }
    };
    let header = format!(
        r#"
        globalThis.SCRAPER_ID = {scraper_id};
        globalThis.TMDB_API_KEY = {tmdb_key};
        globalThis.FREEKZ_KEY_TOKEN = {freekz};
        globalThis.__CALL_ARGS__ = {extra};
        globalThis.__BYNGE_INIT_KV__ = {kv};
        "#,
        scraper_id = escape_js_json(&serde_json::to_string(&cfg.scraper_id).unwrap()),
        tmdb_key = escape_js_json(&serde_json::to_string(effective_tmdb_key).unwrap()),
        freekz = escape_js_json(&serde_json::to_string(effective_freekz).unwrap()),
        extra = escape_js_json(&safe_extra),
        kv = escape_js_json(kv_json)
    );
    format!("{header}\n{STATIC_JS_PREAMBLE}")
}

const STATIC_JS_PREAMBLE: &str = r#"
(function(g){
g.global = g;
g.window = g;
g.self = g;
var _kvStore = g.__BYNGE_INIT_KV__ || {};
g.SCRAPER_SETTINGS = Object.assign({}, _kvStore);
g.exports = {};
g.module = { exports: g.exports };

g.console = {
    log: function(){ __bynge_log('info', Array.prototype.slice.call(arguments).join(' ')); },
    warn: function(){ __bynge_log('warn', Array.prototype.slice.call(arguments).join(' ')); },
    error: function(){ __bynge_log('error', Array.prototype.slice.call(arguments).join(' ')); }
};

function btoa(s){ return __bynge_b64_encode(String(s)); }
function atob(s){ return __bynge_b64_decode(String(s)); }
g.btoa = btoa;
g.atob = atob;

function TextEncoder(){}
TextEncoder.prototype.encode = function(s){
    var str = unescape(encodeURIComponent(String(s || '')));
    var out = new Uint8Array(str.length);
    for (var i = 0; i < str.length; i++) out[i] = str.charCodeAt(i);
    return out;
};
function TextDecoder(){}
TextDecoder.prototype.decode = function(arr){
    if (!arr) return '';
    if (arr instanceof ArrayBuffer) arr = new Uint8Array(arr);
    var s = '';
    for (var i = 0; i < arr.length; i++) s += String.fromCharCode(arr[i] & 0xff);
    try { return decodeURIComponent(escape(s)); } catch(_) { return s; }
};
g.TextEncoder = TextEncoder;
g.TextDecoder = TextDecoder;

if (!String.prototype.replaceAll) {
    String.prototype.replaceAll = function(search, replacement){
        if (search instanceof RegExp) {
            if (!search.global) throw new TypeError('replaceAll must be called with a global RegExp');
            return this.replace(search, replacement);
        }
        var s = String(search);
        if (s === '') return String(this).split('').join(String(replacement));
        return String(this).split(s).join(String(replacement));
    };
}
if (!Array.prototype.at) {
    Array.prototype.at = function(idx){
        var n = Math.trunc(Number(idx)) || 0;
        if (n < 0) n += this.length;
        return (n < 0 || n >= this.length) ? undefined : this[n];
    };
}
if (!Array.prototype.flat) {
    Array.prototype.flat = function(depth){
        var d = depth === undefined ? 1 : Number(depth);
        var res = [];
        for (var i = 0; i < this.length; i++) {
            var item = this[i];
            if (Array.isArray(item) && d > 0) res = res.concat(item.flat(d - 1));
            else res.push(item);
        }
        return res;
    };
}
if (!Array.prototype.flatMap) {
    Array.prototype.flatMap = function(cb, thisArg){
        return this.map(cb, thisArg).flat(1);
    };
}
if (!Object.fromEntries) {
    Object.fromEntries = function(entries){
        var obj = {};
        for (var i = 0; i < entries.length; i++) obj[entries[i][0]] = entries[i][1];
        return obj;
    };
}
if (!Object.hasOwn) {
    Object.hasOwn = function(obj, prop){ return Object.prototype.hasOwnProperty.call(obj, prop); };
}

function Headers(init, setCookies){
    this._map = {};
    this._setCookies = Array.isArray(setCookies) ? setCookies.slice() : [];
    if (init) {
        if (Array.isArray(init)) {
            for (var i = 0; i < init.length; i++) this.append(init[i][0], init[i][1]);
        } else if (typeof init.forEach === 'function') {
            var selfH = this;
            init.forEach(function(v, k){ selfH.set(k, v); });
        } else if (typeof init === 'object') {
            for (var k in init) if (Object.prototype.hasOwnProperty.call(init, k)) this.set(k, init[k]);
        }
    }
}
Headers.prototype.set = function(k, v){
    var lk = String(k).toLowerCase();
    if (lk === 'set-cookie') {
        this._setCookies = Array.isArray(v) ? v.map(String) : [String(v)];
        this._map[lk] = this._setCookies.join(', ');
    } else {
        this._map[lk] = String(v);
    }
};
Headers.prototype.append = function(k, v){
    var lk = String(k).toLowerCase();
    if (lk === 'set-cookie') {
        this._setCookies.push(String(v));
        this._map[lk] = this._setCookies.join(', ');
    } else {
        this._map[lk] = this._map[lk] ? (this._map[lk] + ', ' + String(v)) : String(v);
    }
};
Headers.prototype.get = function(k){ return this._map[String(k).toLowerCase()] || null; };
Headers.prototype.getSetCookie = function(){ return this._setCookies.slice(); };
Headers.prototype.has = function(k){ return this._map[String(k).toLowerCase()] !== undefined; };
Headers.prototype.entries = function(){
    var m = this._map;
    return Object.keys(m).map(function(k){ return [k, m[k]]; });
};
Headers.prototype.forEach = function(cb){
    var m = this._map;
    Object.keys(m).forEach(function(k){ cb(m[k], k); });
};
g.Headers = Headers;

function safeDecodeURIComponent(s){
    try { return decodeURIComponent(String(s).replace(/\+/g, ' ')); } catch(_) { return String(s); }
}
function URLSearchParams(init){
    this._entries = [];
    if (typeof init === 'string') {
        var qs = init.replace(/^\?/, '');
        if (qs) {
            qs.split('&').forEach(function(pair){
                if (!pair) return;
                var eq = pair.indexOf('=');
                var k = eq >= 0 ? pair.slice(0, eq) : pair;
                var v = eq >= 0 ? pair.slice(eq + 1) : '';
                this._entries.push([safeDecodeURIComponent(k), safeDecodeURIComponent(v)]);
            }.bind(this));
        }
    } else if (Array.isArray(init)) {
        for (var i = 0; i < init.length; i++) this._entries.push([String(init[i][0]), String(init[i][1])]);
    } else if (init && typeof init === 'object') {
        for (var k in init) if (Object.prototype.hasOwnProperty.call(init, k)) this._entries.push([k, String(init[k])]);
    }
}
URLSearchParams.prototype.get = function(k){
    for (var i = 0; i < this._entries.length; i++) if (this._entries[i][0] === k) return this._entries[i][1];
    return null;
};
URLSearchParams.prototype.getAll = function(k){
    return this._entries.filter(function(e){ return e[0] === k; }).map(function(e){ return e[1]; });
};
URLSearchParams.prototype.set = function(k, v){
    var sk = String(k), sv = String(v), replaced = false, next = [];
    for (var i = 0; i < this._entries.length; i++) {
        if (this._entries[i][0] === sk) {
            if (!replaced) { next.push([sk, sv]); replaced = true; }
        } else next.push(this._entries[i]);
    }
    if (!replaced) next.push([sk, sv]);
    this._entries = next;
};
URLSearchParams.prototype.append = function(k, v){ this._entries.push([String(k), String(v)]); };
URLSearchParams.prototype.delete = function(k){ this._entries = this._entries.filter(function(e){ return e[0] !== k; }); };
URLSearchParams.prototype.has = function(k){ return this._entries.some(function(e){ return e[0] === k; }); };
URLSearchParams.prototype.keys = function(){ return this._entries.map(function(e){ return e[0]; }); };
URLSearchParams.prototype.values = function(){ return this._entries.map(function(e){ return e[1]; }); };
URLSearchParams.prototype.entries = function(){ return this._entries.slice(); };
URLSearchParams.prototype.forEach = function(cb){ this._entries.forEach(function(e){ cb(e[1], e[0], this); }.bind(this)); };
URLSearchParams.prototype.sort = function(){ this._entries.sort(function(a, b){ return a[0] < b[0] ? -1 : (a[0] > b[0] ? 1 : 0); }); };
URLSearchParams.prototype.toString = function(){
    return this._entries.map(function(e){ return encodeURIComponent(e[0]) + '=' + encodeURIComponent(e[1]); }).join('&');
};
g.URLSearchParams = URLSearchParams;

function normalizePath(p){
    var parts = String(p || '/').split('/'), stack = [];
    for (var i = 0; i < parts.length; i++) {
        var seg = parts[i];
        if (!seg || seg === '.') { if (i === 0) stack.push(''); continue; }
        if (seg === '..') { if (stack.length > 1) stack.pop(); continue; }
        stack.push(seg);
    }
    var joined = stack.join('/');
    return joined.charAt(0) === '/' ? joined : ('/' + joined);
}
function URL(raw, base){
    var s = String(raw);
    if (base && !/^https?:\/\//i.test(s)) {
        var bm = String(base).match(/^(https?:)\/\/([^\/?#]+)(\/[^?#]*)?/i);
        var proto = bm ? bm[1] : 'https:';
        var origin = bm ? (bm[1] + '//' + bm[2]) : String(base).replace(/\/+$/, '');
        if (s.indexOf('//') === 0) s = proto + s;
        else if (s.charAt(0) === '/') s = origin + s;
        else {
            var baseDir = (bm && bm[3]) ? bm[3].replace(/\/[^\/]*$/, '/') : '/';
            s = origin + baseDir + s;
        }
    }
    var m = s.match(/^(https?:)\/\/([^\/:?#]+)(?::(\d+))?([^?#]*)(\?[^#]*)?(#.*)?$/i) || [];
    this.protocol = m[1] || 'https:';
    this.hostname = m[2] || '';
    this.port = m[3] || '';
    this.host = this.port ? (this.hostname + ':' + this.port) : this.hostname;
    this.origin = this.protocol + '//' + this.host;
    this.pathname = normalizePath(m[4] || '/');
    this.search = m[5] || '';
    this.hash = m[6] || '';
    this.href = this.origin + this.pathname + this.search + this.hash;
    this.searchParams = new URLSearchParams(this.search);
}
URL.prototype.toString = function(){
    var qs = this.searchParams.toString();
    return this.origin + this.pathname + (qs ? ('?' + qs) : '') + this.hash;
};
g.URL = URL;

function wrapRawBuffer(raw){
    return {
        _isBuffer: true,
        _raw: raw,
        length: raw.length,
        toString: function(outEnc){
            if (outEnc === 'base64') return btoa(raw);
            if (outEnc === 'hex') {
                var hx = '';
                for (var k = 0; k < raw.length; k++) hx += ('0' + (raw.charCodeAt(k) & 0xff).toString(16)).slice(-2);
                return hx;
            }
            if (outEnc === 'utf8' || outEnc === 'utf-8') {
                try { return decodeURIComponent(escape(raw)); } catch(_) { return raw; }
            }
            return raw;
        },
        slice: function(a, b){ return wrapRawBuffer(raw.slice(a, b)); }
    };
}

var Buffer = {
    from: function(input, enc){
        if (typeof input === 'string') {
            var raw = input;
            if (enc === 'base64') raw = atob(input);
            else if (enc === 'hex') {
                raw = '';
                for (var h = 0; h < input.length; h += 2) raw += String.fromCharCode(parseInt(input.substr(h, 2), 16));
            } else if (enc === 'utf8' || enc === 'utf-8' || !enc) {
                raw = unescape(encodeURIComponent(input));
            }
            return wrapRawBuffer(raw);
        }
        if (input instanceof ArrayBuffer) input = new Uint8Array(input);
        if (Array.isArray(input) || (input && typeof input.length === 'number')) {
            var r = '';
            for (var i = 0; i < input.length; i++) r += String.fromCharCode((input[i] || 0) & 0xff);
            return wrapRawBuffer(r);
        }
        return wrapRawBuffer(String(input || ''));
    },
    alloc: function(size, fill){
        var ch = typeof fill === 'number' ? String.fromCharCode(fill & 0xff) : '\0';
        var r = '';
        for (var i = 0; i < (Number(size) || 0); i++) r += ch;
        return wrapRawBuffer(r);
    },
    allocUnsafe: function(size){ return Buffer.alloc(size, 0); },
    concat: function(list){
        var out = '';
        for (var i = 0; i < (list || []).length; i++) {
            var b = list[i];
            out += (b && b._raw !== undefined) ? b._raw : Buffer.from(b)._raw;
        }
        return wrapRawBuffer(out);
    },
    isBuffer: function(v){ return Boolean(v && v._isBuffer === true); }
};
g.Buffer = Buffer;
g.navigator = { userAgent: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36', language: 'en-US' };

var _timers = {};
var _nextTimerId = 1;
function AbortController(){ this.signal = { aborted: false }; this.abort = function(){ this.signal.aborted = true; }; }
var AbortSignal = {
    timeout: function(ms){ return { aborted: false, _timeoutMs: Math.max(200, Number(ms) || 5000) }; },
    abort: function(){ return { aborted: true }; }
};
function FormData(){ this._entries = []; }
FormData.prototype.append = function(k, v){ this._entries.push([String(k), String(v)]); };
FormData.prototype.get = function(k){ for (var i = 0; i < this._entries.length; i++) if (this._entries[i][0] === k) return this._entries[i][1]; return null; };
FormData.prototype.toString = function(){ return this._entries.map(function(e){ return encodeURIComponent(e[0]) + '=' + encodeURIComponent(e[1]); }).join('&'); };
g.AbortController = AbortController;
g.AbortSignal = AbortSignal;
g.FormData = FormData;

function setTimeout(fn, ms){
    var args = Array.prototype.slice.call(arguments, 2);
    var id = _nextTimerId++;
    var delay = Math.max(0, Number(ms) || 0);
    _timers[id] = { fn: function(){ fn.apply(g, args); }, fireAt: Date.now() + delay, intervalMs: 0 };
    if (delay <= 10) {
        Promise.resolve().then(function(){
            var t = _timers[id];
            if (!t) return;
            delete _timers[id];
            try { t.fn(); } catch(_){}
        });
    }
    return id;
}
function clearTimeout(id){ delete _timers[id]; }
function setInterval(fn, ms){
    var args = Array.prototype.slice.call(arguments, 2);
    var id = _nextTimerId++;
    var intervalMs = Math.max(10, Number(ms) || 10);
    _timers[id] = { fn: function(){ fn.apply(g, args); }, fireAt: Date.now() + intervalMs, intervalMs: intervalMs };
    return id;
}
function clearInterval(id){ delete _timers[id]; }
g.__bynge_next_timer_delay = function(){
    var keys = Object.keys(_timers);
    if (!keys.length) return -1;
    var now = Date.now();
    var minDelay = Infinity;
    for (var i = 0; i < keys.length; i++) {
        var t = _timers[keys[i]];
        if (!t) continue;
        var d = t.fireAt - now;
        if (d < minDelay) minDelay = d;
    }
    if (minDelay === Infinity) return -1;
    return minDelay <= 0 ? 0 : Math.ceil(minDelay);
};
g.__bynge_pump_timers = function(){
    var now = Date.now();
    var keys = Object.keys(_timers);
    for (var i = 0; i < keys.length; i++) {
        var k = keys[i];
        var t = _timers[k];
        if (t && t.fireAt <= now) {
            if (t.intervalMs > 0) t.fireAt = now + t.intervalMs;
            else delete _timers[k];
            try { t.fn(); } catch(_){}
        }
    }
};
g.setTimeout = setTimeout;
g.clearTimeout = clearTimeout;
g.setInterval = setInterval;
g.clearInterval = clearInterval;

g.storage = {
    get: function(k){ return Promise.resolve(_kvStore[k] !== undefined ? _kvStore[k] : null); },
    set: function(k, v){ _kvStore[k] = String(v); __bynge_storage_set(String(k), String(v)); return Promise.resolve(true); },
    remove: function(k){ delete _kvStore[k]; __bynge_storage_remove(String(k)); return Promise.resolve(true); },
    clear: function(){ _kvStore = {}; __bynge_storage_clear(); return Promise.resolve(true); }
};
g.localStorage = {
    getItem: function(k){ return _kvStore[k] !== undefined ? _kvStore[k] : null; },
    setItem: function(k, v){ _kvStore[k] = String(v); __bynge_storage_set(String(k), String(v)); },
    removeItem: function(k){ delete _kvStore[k]; __bynge_storage_remove(String(k)); },
    clear: function(){ _kvStore = {}; __bynge_storage_clear(); }
};

var _sessionStore = {};
g.sessionStorage = {
    getItem: function(k){ return _sessionStore[k] !== undefined ? _sessionStore[k] : null; },
    setItem: function(k, v){ _sessionStore[k] = String(v); },
    removeItem: function(k){ delete _sessionStore[k]; },
    clear: function(){ _sessionStore = {}; }
};

function normalizeFetchHeaders(h){
    var out = {};
    if (!h) return out;
    if (typeof h.forEach === 'function') { h.forEach(function(v, k){ out[String(k)] = String(v); }); }
    else if (Array.isArray(h)) { for (var i = 0; i < h.length; i++) out[String(h[i][0])] = String(h[i][1]); }
    else if (typeof h === 'object') { for (var k in h) if (Object.prototype.hasOwnProperty.call(h, k) && h[k] != null) out[String(k)] = String(h[k]); }
    return out;
}

var _pendingFetches = [];
function buildFetchResponseObj(parsed){
    var hdrs = new Headers(parsed.headers, parsed.set_cookies || []);
    return {
        ok: parsed.ok,
        status: parsed.status,
        statusText: parsed.ok ? 'OK' : '',
        url: parsed.url,
        headers: hdrs,
        text: function(){ return Promise.resolve(parsed.text); },
        json: function(){
            if (!parsed.text || !parsed.text.trim()) return Promise.resolve(null);
            try { return Promise.resolve(JSON.parse(parsed.text)); } catch(e) { return Promise.reject(e); }
        },
        arrayBuffer: function(){
            if (parsed.body_base64) {
                var bin = atob(parsed.body_base64);
                var arr = new Uint8Array(bin.length);
                for (var i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
                return Promise.resolve(arr.buffer);
            }
            return Promise.resolve(new TextEncoder().encode(parsed.text).buffer);
        }
    };
}
g.__bynge_pending_fetch_count = function(){ return _pendingFetches.length; };
g.__bynge_flush_fetches = function(){
    if (!_pendingFetches.length) return false;
    var batch = _pendingFetches.splice(0, 8);
    var responses = JSON.parse(__bynge_http_fetch_batch(JSON.stringify(batch.map(function(b){ return b.req; }))));
    for (var i = 0; i < batch.length; i++) {
        var parsed = responses[i];
        if (!parsed || (!parsed.ok && parsed.status === 0)) {
            batch[i].reject(new Error((parsed && parsed.text) || 'Network error'));
        } else {
            batch[i].resolve(buildFetchResponseObj(parsed));
        }
    }
    return true;
};

g.fetch = function(url, opts){
    opts = opts || {};
    if (opts.signal && opts.signal.aborted) return Promise.reject(new Error('Aborted'));
    var reqHeaders = normalizeFetchHeaders(opts.headers);
    var bodyStr = null;
    if (opts.body instanceof FormData || opts.body instanceof URLSearchParams) {
        bodyStr = opts.body.toString();
        if (!reqHeaders['Content-Type'] && !reqHeaders['content-type']) reqHeaders['Content-Type'] = 'application/x-www-form-urlencoded';
    } else if (opts.body instanceof ArrayBuffer || (opts.body && opts.body.buffer instanceof ArrayBuffer)) {
        bodyStr = new TextDecoder().decode(opts.body);
    } else if (opts.body != null) {
        bodyStr = String(opts.body);
    }
    var req = {
        url: String(url),
        method: (opts.method || 'GET').toUpperCase(),
        headers: reqHeaders,
        body: bodyStr,
        timeout_ms: (opts.signal && opts.signal._timeoutMs) ? opts.signal._timeoutMs : null,
        redirect: opts.redirect || null
    };
    return new Promise(function(resolve, reject){
        _pendingFetches.push({ req: req, resolve: resolve, reject: reject });
    });
};

function bytesToHexStr(bytes){
    var hx = '';
    for (var i = 0; i < bytes.length; i++) hx += ('0' + (bytes[i] & 0xff).toString(16)).slice(-2);
    return hx;
}
function hexStrToBytes(hx){
    var clean = String(hx || '').replace(/[^0-9a-fA-F]/g, '');
    var out = [];
    for (var i = 0; i + 1 < clean.length; i += 2) out.push(parseInt(clean.substr(i, 2), 16));
    return out;
}
function taggedToHex(tag){
    if (typeof tag === 'string' && tag.indexOf('__hex__:') === 0) return tag.slice(8);
    if (typeof tag === 'string' && tag.indexOf('__b64__:') === 0) {
        var bin = atob(tag.slice(8));
        var arr = [];
        for (var i = 0; i < bin.length; i++) arr.push(bin.charCodeAt(i) & 0xff);
        return bytesToHexStr(arr);
    }
    var rawStr = (typeof tag === 'string' && tag.indexOf('__utf8__:') === 0) ? tag.slice(9) : String(tag == null ? '' : tag);
    var enc = unescape(encodeURIComponent(rawStr));
    var b = [];
    for (var j = 0; j < enc.length; j++) b.push(enc.charCodeAt(j) & 0xff);
    return bytesToHexStr(b);
}
function makeWordArray(hexStr){
    var clean = String(hexStr || '').toLowerCase();
    var byteLen = Math.floor(clean.length / 2);
    var words = [];
    for (var i = 0; i < clean.length; i += 8) {
        var chunk = (clean.substr(i, 8) + '00000000').substr(0, 8);
        words.push(parseInt(chunk, 16) | 0);
    }
    return {
        __encTag: '__hex__:' + clean,
        words: words,
        sigBytes: byteLen,
        clone: function(){ return makeWordArray(clean); },
        clamp: function(){
            var clampedHex = clean.substr(0, Math.max(0, this.sigBytes * 2));
            return makeWordArray(clampedHex);
        },
        concat: function(other){
            var otherHex = taggedToHex(toTaggedArg(other));
            var merged = clean + otherHex;
            this.sigBytes = Math.floor(merged.length / 2);
            clean = merged;
            this.__encTag = '__hex__:' + merged;
            var nw = [];
            for (var k = 0; k < merged.length; k += 8) {
                nw.push(parseInt((merged.substr(k, 8) + '00000000').substr(0, 8), 16) | 0);
            }
            this.words = nw;
            return this;
        },
        toString: function(enc){
            if (enc && enc.__encKind === 'Base64') {
                var raw = '';
                for (var h = 0; h < clean.length; h += 2) raw += String.fromCharCode(parseInt(clean.substr(h, 2), 16));
                return btoa(raw);
            }
            if (enc && enc.__encKind === 'Latin1') {
                var lr = '';
                for (var h2 = 0; h2 < clean.length; h2 += 2) lr += String.fromCharCode(parseInt(clean.substr(h2, 2), 16));
                return lr;
            }
            if (enc && enc.__encKind === 'Utf8') {
                var ur = '';
                for (var h3 = 0; h3 < clean.length; h3 += 2) ur += String.fromCharCode(parseInt(clean.substr(h3, 2), 16));
                try { return decodeURIComponent(escape(ur)); } catch(_) { return ur; }
            }
            return clean;
        }
    };
}
function wrapHashResult(hexStr){
    return makeWordArray(hexStr);
}
function toTaggedArg(v){
    if (v && typeof v === 'object' && v.__encTag) return v.__encTag;
    if (v && v._isBuffer) {
        var arr = [];
        for (var i = 0; i < v._raw.length; i++) arr.push(v._raw.charCodeAt(i) & 0xff);
        return '__hex__:' + bytesToHexStr(arr);
    }
    return String(v == null ? '' : v);
}
function hexToBytesStr(hx){
    var s = '';
    for (var i = 0; i < hx.length; i += 2) s += String.fromCharCode(parseInt(hx.substr(i, 2), 16));
    return s;
}

var CryptoJS = {
    algo: { MD5: 'md5', SHA1: 'sha1', SHA256: 'sha256', SHA384: 'sha384', SHA512: 'sha512' },
    MD5: function(s){ return wrapHashResult(__bynge_crypto_hash('md5', toTaggedArg(s))); },
    SHA1: function(s){ return wrapHashResult(__bynge_crypto_hash('sha1', toTaggedArg(s))); },
    SHA256: function(s){ return wrapHashResult(__bynge_crypto_hash('sha256', toTaggedArg(s))); },
    SHA384: function(s){ return wrapHashResult(__bynge_crypto_hash('sha384', toTaggedArg(s))); },
    SHA512: function(s){ return wrapHashResult(__bynge_crypto_hash('sha512', toTaggedArg(s))); },
    HmacMD5: function(msg, k){ return wrapHashResult(__bynge_crypto_hmac('md5', toTaggedArg(k), toTaggedArg(msg))); },
    HmacSHA1: function(msg, k){ return wrapHashResult(__bynge_crypto_hmac('sha1', toTaggedArg(k), toTaggedArg(msg))); },
    HmacSHA256: function(msg, k){ return wrapHashResult(__bynge_crypto_hmac('sha256', toTaggedArg(k), toTaggedArg(msg))); },
    HmacSHA384: function(msg, k){ return wrapHashResult(__bynge_crypto_hmac('sha384', toTaggedArg(k), toTaggedArg(msg))); },
    HmacSHA512: function(msg, k){ return wrapHashResult(__bynge_crypto_hmac('sha512', toTaggedArg(k), toTaggedArg(msg))); },
    PBKDF2: function(pw, salt, cfg){
        var ks = ((cfg && cfg.keySize) ? cfg.keySize : 4) * 4;
        var iters = (cfg && cfg.iterations) ? cfg.iterations : 1;
        var hasher = (cfg && cfg.hasher) ? String(cfg.hasher).toLowerCase() : 'sha1';
        return wrapHashResult(__bynge_crypto_pbkdf2(toTaggedArg(pw), toTaggedArg(salt), iters, ks, hasher));
    },
    lib: {
        WordArray: {
            create: function(words, sigBytes){
                var hx = '';
                var arr = words || [];
                for (var i = 0; i < arr.length; i++) {
                    hx += ('00000000' + ((arr[i] >>> 0).toString(16))).slice(-8);
                }
                if (typeof sigBytes === 'number') hx = hx.slice(0, Math.max(0, sigBytes * 2));
                return makeWordArray(hx);
            },
            random: function(nBytes){ return makeWordArray(__bynge_random_hex(Math.max(0, Number(nBytes) || 0))); }
        }
    },
    enc: {
        Utf8: {
            __encKind: 'Utf8',
            parse: function(s){ return makeWordArray(taggedToHex('__utf8__:' + String(s))); },
            stringify: function(v){ return (v && v.toString) ? v.toString(CryptoJS.enc.Utf8) : String(v); }
        },
        Base64: {
            __encKind: 'Base64',
            parse: function(s){ return makeWordArray(taggedToHex('__b64__:' + String(s))); },
            stringify: function(v){ return (v && v.__encTag) ? v.toString(CryptoJS.enc.Base64) : btoa(String(v)); }
        },
        Hex: {
            __encKind: 'Hex',
            parse: function(s){ return makeWordArray(String(s)); },
            stringify: function(v){ return (v && v.toString) ? v.toString(CryptoJS.enc.Hex) : String(v); }
        },
        Latin1: {
            __encKind: 'Latin1',
            parse: function(s){
                var str = String(s), arr = [];
                for (var i = 0; i < str.length; i++) arr.push(str.charCodeAt(i) & 0xff);
                return makeWordArray(bytesToHexStr(arr));
            },
            stringify: function(v){ return (v && v.toString) ? v.toString(CryptoJS.enc.Latin1) : String(v); }
        }
    },
    mode: { CBC: 'CBC', ECB: 'ECB' },
    pad: { Pkcs7: 'Pkcs7', NoPadding: 'NoPadding' },
    format: { OpenSSL: { parse: function(s){ return String(s); }, stringify: function(p){ return String(p); } } },
    AES: {
        decrypt: function(ct, key, opts){
            var cipherStr = (ct && typeof ct === 'object' && ct.ciphertext) ? String(ct.ciphertext) : String(ct);
            var iv = (opts && opts.iv) ? toTaggedArg(opts.iv) : '';
            var mode = (opts && opts.mode) ? String(opts.mode) : 'CBC';
            var pad = (opts && opts.padding) ? String(opts.padding) : 'Pkcs7';
            var out = __bynge_aes_decrypt(cipherStr, toTaggedArg(key), iv, mode, pad);
            if (typeof out === 'string' && out.indexOf('__err__:') === 0) throw new Error(out.slice(8));
            return { toString: function(){ return out; } };
        },
        encrypt: function(pt, key, opts){
            var iv = (opts && opts.iv) ? toTaggedArg(opts.iv) : '';
            var mode = (opts && opts.mode) ? String(opts.mode) : 'CBC';
            var pad = (opts && opts.padding) ? String(opts.padding) : 'Pkcs7';
            var out = __bynge_aes_encrypt(toTaggedArg(pt), toTaggedArg(key), iv, mode, pad);
            if (typeof out === 'string' && out.indexOf('__err__:') === 0) throw new Error(out.slice(8));
            return { toString: function(){ return out; }, ciphertext: out };
        }
    }
};
g.CryptoJS = CryptoJS;

g.crypto = {
    getRandomValues: function(arr){
        if (!arr || !arr.length) return arr;
        var hx = __bynge_random_hex(arr.length);
        for (var i = 0; i < arr.length; i++) arr[i] = parseInt(hx.substr(i * 2, 2), 16);
        return arr;
    },
    randomUUID: function(){
        var hx = __bynge_random_hex(16);
        return hx.substr(0,8)+'-'+hx.substr(8,4)+'-4'+hx.substr(13,3)+'-a'+hx.substr(17,3)+'-'+hx.substr(20,12);
    },
    subtle: {
        digest: function(algo, data){
            var txt = (typeof data === 'string') ? data : new TextDecoder().decode(data);
            var hx = __bynge_crypto_hash(String(algo), txt);
            var bytes = new Uint8Array(hx.length / 2);
            for (var i = 0; i < bytes.length; i++) bytes[i] = parseInt(hx.substr(i * 2, 2), 16);
            return Promise.resolve(bytes.buffer);
        }
    }
};

function makeSelection(nodes, rootHtml){
    var sel = {
        length: nodes.length,
        _nodes: nodes,
        text: function(){ return nodes.map(function(n){ return n.text; }).join(' ').trim(); },
        html: function(){ return nodes[0] ? nodes[0].innerHtml : ''; },
        attr: function(name){ return nodes[0] ? (nodes[0].attrs[name] !== undefined ? nodes[0].attrs[name] : undefined) : undefined; },
        data: function(name){ return nodes[0] ? (nodes[0].attrs['data-' + name] !== undefined ? nodes[0].attrs['data-' + name] : undefined) : undefined; },
        hasClass: function(cls){ return Boolean(nodes[0] && (' ' + (nodes[0].attrs['class'] || '') + ' ').indexOf(' ' + cls + ' ') !== -1); },
        first: function(){ return makeSelection(nodes.slice(0, 1), rootHtml); },
        last: function(){ return makeSelection(nodes.length ? [nodes[nodes.length - 1]] : [], rootHtml); },
        eq: function(idx){
            var i = idx < 0 ? (nodes.length + idx) : idx;
            return makeSelection(nodes[i] ? [nodes[i]] : [], rootHtml);
        },
        slice: function(start, end){ return makeSelection(nodes.slice(start, end), rootHtml); },
        get: function(idx){ return idx === undefined ? nodes : nodes[idx]; },
        toArray: function(){ return nodes.slice(); },
        find: function(q){
            if (!nodes.length) return makeSelection([], rootHtml);
            var paths = JSON.stringify(nodes.map(function(n){ return n.path || []; }));
            return makeSelection(JSON.parse(__bynge_dom_traverse(rootHtml, paths, 'find', String(q || ''))), rootHtml);
        },
        children: function(q){
            if (!nodes.length) return makeSelection([], rootHtml);
            var paths = JSON.stringify(nodes.map(function(n){ return n.path || []; }));
            return makeSelection(JSON.parse(__bynge_dom_traverse(rootHtml, paths, 'children', String(q || ''))), rootHtml);
        },
        next: function(q){
            if (!nodes.length) return makeSelection([], rootHtml);
            var paths = JSON.stringify(nodes.map(function(n){ return n.path || []; }));
            return makeSelection(JSON.parse(__bynge_dom_traverse(rootHtml, paths, 'next', String(q || ''))), rootHtml);
        },
        prev: function(q){
            if (!nodes.length) return makeSelection([], rootHtml);
            var paths = JSON.stringify(nodes.map(function(n){ return n.path || []; }));
            return makeSelection(JSON.parse(__bynge_dom_traverse(rootHtml, paths, 'prev', String(q || ''))), rootHtml);
        },
        parent: function(q){
            if (!nodes.length) return makeSelection([], rootHtml);
            var paths = JSON.stringify(nodes.map(function(n){ return n.path || []; }));
            return makeSelection(JSON.parse(__bynge_dom_traverse(rootHtml, paths, 'parent', String(q || ''))), rootHtml);
        },
        closest: function(q){
            if (!nodes.length) return makeSelection([], rootHtml);
            var paths = JSON.stringify(nodes.map(function(n){ return n.path || []; }));
            return makeSelection(JSON.parse(__bynge_dom_traverse(rootHtml, paths, 'closest', String(q || ''))), rootHtml);
        },
        filter: function(qOrFn){
            if (typeof qOrFn === 'function') {
                return makeSelection(nodes.filter(function(n, i){ return qOrFn.call(n, i, n); }), rootHtml);
            }
            if (!nodes.length) return makeSelection([], rootHtml);
            var paths = JSON.stringify(nodes.map(function(n){ return n.path || []; }));
            return makeSelection(JSON.parse(__bynge_dom_traverse(rootHtml, paths, 'filter', String(qOrFn || ''))), rootHtml);
        },
        is: function(q){ return sel.filter(q).length > 0; },
        each: function(cb){ nodes.forEach(function(n, i){ cb.call(n, i, n); }); return sel; },
        map: function(cb){
            var mapped = nodes.map(function(n, i){ return cb.call(n, i, n); });
            return { get: function(){ return mapped; }, toArray: function(){ return mapped; } };
        }
    };
    return sel;
}

var cheerio = {
    load: function(html){
        var rootHtml = String(html || '');
        var $ = function(q, ctxNode){
            if (typeof q === 'object' && q && (q.innerHtml !== undefined || q.html !== undefined)) return makeSelection([q], rootHtml);
            if (ctxNode) return $(ctxNode).find(q);
            var list = JSON.parse(__bynge_dom_query(rootHtml, String(q || '')));
            return makeSelection(list, rootHtml);
        };
        $.html = function(el){
            if (!el) return rootHtml;
            if (el._nodes && el._nodes[0]) return el._nodes[0].html || '';
            return el.html || '';
        };
        return $;
    }
};
g.cheerio = cheerio;

function createAxios(baseConfig){
    var fn = function(configOrUrl, maybeConfig){
        var config = Object.assign({}, baseConfig || {});
        if (typeof configOrUrl === 'string') { Object.assign(config, maybeConfig || {}); config.url = configOrUrl; }
        else if (configOrUrl) Object.assign(config, configOrUrl);
        if (baseConfig && baseConfig.headers) config.headers = Object.assign({}, baseConfig.headers, config.headers || {});
        var url = config.url || '';
        if (config.baseURL && !/^https?:\/\//i.test(url)) url = config.baseURL.replace(/\/+$/, '') + '/' + url.replace(/^\/+/, '');
        if (config.params && typeof config.params === 'object') {
            var qs = Object.keys(config.params).map(function(k){ return encodeURIComponent(k)+'='+encodeURIComponent(config.params[k]); }).join('&');
            if (qs) url += (url.indexOf('?') >= 0 ? '&' : '?') + qs;
        }
        var method = (config.method || 'GET').toUpperCase();
        var headers = Object.assign({}, config.headers || {});
        var opts = { method: method, headers: headers };
        if (config.timeout) opts.signal = AbortSignal.timeout(config.timeout);
        if (config.maxRedirects === 0) opts.redirect = 'manual';
        if (config.data !== undefined && method !== 'GET' && method !== 'HEAD') {
            if (config.data instanceof FormData || config.data instanceof URLSearchParams) {
                opts.body = config.data.toString();
                if (!headers['Content-Type'] && !headers['content-type']) headers['Content-Type'] = 'application/x-www-form-urlencoded';
            } else if (typeof config.data === 'string') {
                opts.body = config.data;
            } else {
                opts.body = JSON.stringify(config.data);
                if (!headers['Content-Type'] && !headers['content-type']) headers['Content-Type'] = 'application/json';
            }
        }
        return fetch(url, opts).then(function(res){
            return res.text().then(function(txt){
                var data = txt;
                if (config.responseType !== 'text') { try { data = JSON.parse(txt); } catch(_){} }
                var hdrs = {};
                if (res.headers && res.headers.forEach) res.headers.forEach(function(v, k){ hdrs[k] = v; });
                if (res.headers && res.headers.getSetCookie) {
                    var sc = res.headers.getSetCookie();
                    if (sc && sc.length) hdrs['set-cookie'] = sc;
                }
                var axResp = { data: data, status: res.status, statusText: res.statusText || '', headers: hdrs, config: config };
                if (!res.ok && (config.validateStatus ? !config.validateStatus(res.status) : res.status >= 400)) {
                    var e = new Error('Request failed with status code ' + res.status);
                    e.response = axResp; e.isAxiosError = true;
                    throw e;
                }
                return axResp;
            });
        });
    };
    fn.get = function(u, c){ return fn(u, Object.assign({}, c, { method: 'GET' })); };
    fn.post = function(u, d, c){ return fn(u, Object.assign({}, c, { method: 'POST', data: d })); };
    fn.put = function(u, d, c){ return fn(u, Object.assign({}, c, { method: 'PUT', data: d })); };
    fn.delete = function(u, c){ return fn(u, Object.assign({}, c, { method: 'DELETE' })); };
    fn.head = function(u, c){ return fn(u, Object.assign({}, c, { method: 'HEAD' })); };
    fn.request = fn;
    fn.create = function(cfg){ return createAxios(cfg); };
    fn.defaults = { headers: { common: {} } };
    fn.isAxiosError = function(e){ return Boolean(e && e.isAxiosError); };
    return fn;
}

var Unpacker = {
    isPacked: function(s){ return typeof s === 'string' && /eval\(function\(p,a,c,k,e,[rd]/i.test(s); },
    unpack: function(s){ return typeof s === 'string' ? __bynge_unpack(s) : ''; },
    extractMediaUrls: function(text, baseUrl){
        if (!text || typeof text !== 'string') return { sources: [], subtitles: [] };
        var sources = []; var subtitles = []; var seen = {};
        function addSrc(u, lbl){
            if (!u) return;
            var fu = u.trim();
            if (fu.indexOf('//') === 0) fu = 'https:' + fu;
            else if (fu.charAt(0) === '/' && baseUrl) { var m = baseUrl.match(/^(https?:\/\/[^\/]+)/); if (m) fu = m[1] + fu; }
            if (!seen[fu] && /^https?:\/\//i.test(fu)) { seen[fu] = true; sources.push({ url: fu, label: lbl || 'Auto' }); }
        }
        var m;
        var vidRe = /["'](https?:\/\/[^"'\s]+\.(?:m3u8|mp4|mpd|mkv)(?:\?[^"'\s]*)?)["']/gi;
        while ((m = vidRe.exec(text)) !== null) addSrc(m[1]);
        var subRe = /["'](https?:\/\/[^"'\s]+\.(?:vtt|srt|ass)(?:\?[^"'\s]*)?)["']/gi;
        while ((m = subRe.exec(text)) !== null) subtitles.push({ url: m[1], lang: 'en', label: 'Subtitles' });
        return { sources: sources, subtitles: subtitles };
    }
};
g.Unpacker = Unpacker;
g.extractorSdk = { unpack: Unpacker.unpack };

g.browser = {
    fetchHtml: function(url, waitMs){
        return Promise.resolve(JSON.parse(__bynge_browser_fetch(String(url), Number(waitMs || 3500))));
    }
};
g.Browser = {
    resolve: async function(urlOrOpts, maybeOpts){
        var opts = (typeof urlOrOpts === 'object' && urlOrOpts) ? urlOrOpts : (maybeOpts || {});
        var target = (typeof urlOrOpts === 'string') ? urlOrOpts : opts.url;
        var out = JSON.parse(__bynge_browser_fetch(String(target || ''), Number(opts.timeoutMs || 4500)));
        var ext = Unpacker.extractMediaUrls(out.html || '', out.url || target);
        return {
            html: out.html || '',
            finalUrl: out.url || target,
            cookies: {},
            cookieString: out.cookies || '',
            sniffedUrls: ext.sources.map(function(s){ return s.url; }),
            sniffedMedia: ext.sources.map(function(s){ return { url: s.url, isSubtitles: false }; }),
            sniffedSubtitles: ext.subtitles
        };
    },
    sniffMedia: async function(url, opts){
        var res = await g.Browser.resolve(url, opts);
        return (res.sniffedUrls || []).map(function(u){
            return { name: (opts && opts.name) || 'Browser', title: (opts && opts.title) || u, url: u, quality: (opts && opts.quality) || 'Auto', headers: (opts && opts.headers) || {}, subtitles: res.sniffedSubtitles || [] };
        });
    }
};
g.Cloudflare = {
    bypass: async function(url, opts){
        opts = opts || {};
        var res = await g.Browser.resolve(url, opts);
        return { ok: Boolean(res.html), status: 200, url: res.finalUrl, headers: {}, cookies: res.cookieString || '', body: res.html || '', text: function(){ return Promise.resolve(res.html || ''); }, json: function(){ try { return Promise.resolve(JSON.parse(res.html || '{}')); } catch(e) { return Promise.reject(e); } } };
    }
};

g.EmbedExtractor = {
    canHandle: function(url){
        return /filemoon\.|streamwish\.|wishembed\.|vidhide\.|dhtpre\.|voe\.|dood\.|ds2play\.|streamtape\.|strtape\.|mp4upload\.|mixdrop\.|hubcloud\.|gdflix\./i.test(String(url || ''));
    },
    resolve: async function(url, options){
        options = options || {};
        var cleanUrl = String(url || '');
        try {
            var hdrs = Object.assign({ 'Referer': cleanUrl }, options.headers || {});
            var resp = await fetch(cleanUrl, { headers: hdrs });
            var html = await resp.text();
            if (/streamtape\.|strtape\./i.test(cleanUrl)) {
                var rm = html.match(/document\.getElementById\(['"](?:no)?robotlink['"]\)\.innerHTML\s*=\s*['"]([^'"]+)['"]\s*\+\s*['"]([^'"]+)['"]/i)
                    || html.match(/['"](\/\/streamtape\.com\/get_video\?[^'"]+)['"]/i);
                if (rm) {
                    var su = rm[2] ? ('https:' + rm[1] + rm[2]) : (rm[1].indexOf('//') === 0 ? 'https:' + rm[1] : rm[1]);
                    return [{ name: options.name || 'Streamtape', title: options.title || 'Streamtape', url: su, quality: options.quality || '1080p', headers: { 'Referer': 'https://streamtape.com/' }, subtitles: [] }];
                }
            }
            var unpacked = Unpacker.isPacked(html) ? Unpacker.unpack(html) : '';
            var ext = Unpacker.extractMediaUrls(html + '\n' + unpacked, cleanUrl);
            if (ext.sources.length > 0) {
                return ext.sources.map(function(s){
                    return { name: options.name || 'Embed', title: options.title || options.name || 'Stream', url: s.url, quality: options.quality || 'Auto', headers: hdrs, subtitles: ext.subtitles || [] };
                });
            }
        } catch(_) {}
        return await g.Browser.sniffMedia(cleanUrl, options);
    },
    resolveAll: async function(urls, opts){
        var all = [];
        for (var i = 0; i < (urls || []).length; i++) {
            var r = await g.EmbedExtractor.resolve(urls[i], opts);
            if (r && r.length) all = all.concat(r);
        }
        return all;
    }
};

var nodeCryptoShim = {
    createHash: function(algo){
        var _d = '';
        return {
            update: function(d){ _d += (typeof d === 'string' ? d : (d && d.toString ? d.toString('binary') : String(d))); return this; },
            digest: function(enc){
                var hx = __bynge_crypto_hash(String(algo || 'sha256'), _d);
                if (enc === 'hex') return hx;
                if (enc === 'base64') return wrapHashResult(hx).toString(CryptoJS.enc.Base64);
                return Buffer.from(hx, 'hex');
            }
        };
    },
    createHmac: function(algo, key){
        var _d = '';
        return {
            update: function(d){ _d += (typeof d === 'string' ? d : (d && d.toString ? d.toString('binary') : String(d))); return this; },
            digest: function(enc){
                var hx = __bynge_crypto_hmac(String(algo || 'sha256'), toTaggedArg(key), _d);
                if (enc === 'hex') return hx;
                if (enc === 'base64') return wrapHashResult(hx).toString(CryptoJS.enc.Base64);
                return Buffer.from(hx, 'hex');
            }
        };
    },
    randomBytes: function(n){
        var len = (n === undefined || n === null) ? 16 : Number(n);
        if (len <= 0) return Buffer.alloc(0);
        return Buffer.from(__bynge_random_hex(len), 'hex');
    }
};

g.require = function(name){
    if (name === 'cheerio' || name === 'cheerio-without-node-native' || name === 'react-native-cheerio') return cheerio;
    if (name === 'crypto-js') return CryptoJS;
    if (name === 'url') return { URL: URL, URLSearchParams: URLSearchParams };
    if (name === 'buffer' || name === 'node:buffer') return { Buffer: Buffer };
    if (name === 'crypto' || name === 'node:crypto') return nodeCryptoShim;
    if (name === 'axios') return createAxios({});
    if (name === 'embed-extractor') return g.EmbedExtractor;
    return {};
};
})(globalThis);
"#;

pub fn default_timeout() -> Duration {
    DEFAULT_EXEC_TIMEOUT
}
