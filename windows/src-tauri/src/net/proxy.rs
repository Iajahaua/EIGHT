use axum::{
    body::Body,
    extract::{Path as AxumPath, Query, State},
    http::{HeaderMap, HeaderName, HeaderValue, Method, StatusCode},
    response::Response,
    routing::get,
    Router,
};
use dashmap::DashMap;
use futures_util::StreamExt;
use serde::Deserialize;
use std::collections::{HashMap, VecDeque};
use std::io::SeekFrom;
use std::net::SocketAddr;
use std::sync::{Arc, Mutex};
use tokio::io::{AsyncReadExt, AsyncSeekExt};
use tokio::net::TcpListener;
use tokio_util::io::ReaderStream;
use crate::p2p::{parse_http_range, ByteRangeResult, P2pManager};
use super::client::AppHttpClient;

const MAX_PROXY_TARGETS: usize = 24_000;
const MAX_PROXY_REDIRECTS: usize = 5;
const MAX_MANIFEST_BYTES: usize = 8 * 1024 * 1024;

#[derive(Clone, Debug)]
pub struct ProxyTarget {
    pub url: String,
    pub headers: HashMap<String, String>,
}

#[derive(Clone)]
pub struct ProxyState {
    pub port: u16,
    pub http: AppHttpClient,
    pub targets: Arc<DashMap<String, ProxyTarget>>,
    pub token_order: Arc<Mutex<VecDeque<String>>>,
    pub p2p: Option<P2pManager>,
    pub auth_token: String,
    #[cfg(test)]
    pub(crate) allow_loopback_for_tests: bool,
}

#[derive(Clone)]
pub struct LocalServer {
    pub port: u16,
    pub state: ProxyState,
}

#[derive(Deserialize)]
struct ProxyQuery {
    token: String,
}

#[derive(Deserialize)]
struct OptionalTokenQuery {
    token: Option<String>,
}

fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
    if a.len() != b.len() {
        return false;
    }
    a.iter()
        .zip(b.iter())
        .fold(0u8, |acc, (x, y)| acc | (x ^ y))
        == 0
}

pub fn same_origin(a: &reqwest::Url, b: &reqwest::Url) -> bool {
    matches!(a.origin(), url::Origin::Tuple(..)) && a.origin() == b.origin()
}

pub fn strip_sensitive_headers(headers: &HashMap<String, String>) -> HashMap<String, String> {
    headers
        .iter()
        .filter(|(k, _)| {
            !k.eq_ignore_ascii_case("cookie") && !k.eq_ignore_ascii_case("authorization")
        })
        .map(|(k, v)| (k.clone(), v.clone()))
        .collect()
}

pub fn headers_for_target_origin(
    parent: &reqwest::Url,
    child: &reqwest::Url,
    headers: &HashMap<String, String>,
) -> HashMap<String, String> {
    if same_origin(parent, child) {
        headers.clone()
    } else {
        strip_sensitive_headers(headers)
    }
}

fn strip_bom_and_ws(bytes: &[u8]) -> &[u8] {
    let mut slice = bytes;
    if slice.starts_with(&[0xEF, 0xBB, 0xBF]) {
        slice = &slice[3..];
    }
    while let Some((&b, rest)) = slice.split_first() {
        if b.is_ascii_whitespace() {
            slice = rest;
        } else {
            break;
        }
    }
    slice
}

pub fn looks_like_hls_manifest_bytes(bytes: &[u8]) -> bool {
    strip_bom_and_ws(bytes).starts_with(b"#EXTM3U")
}

fn is_data_uri(raw: &str) -> bool {
    raw.trim()
        .get(..5)
        .map(|p| p.eq_ignore_ascii_case("data:"))
        .unwrap_or(false)
}

fn is_manifest_url(url: &reqwest::Url) -> bool {
    url.as_str().to_ascii_lowercase().contains(".m3u8")
}

pub fn should_attempt_hls_rewrite(
    status: StatusCode,
    has_content_range: bool,
    content_type: &str,
    within_manifest_size: bool,
    url_looks_m3u8: bool,
) -> bool {
    if !status.is_success() || status == StatusCode::PARTIAL_CONTENT || has_content_range {
        return false;
    }
    if !within_manifest_size {
        return false;
    }
    let is_hls_ct = content_type.contains("mpegurl");
    let is_definite_av = content_type.starts_with("video/") || content_type.starts_with("audio/");
    is_hls_ct
        || (!is_definite_av
            && (url_looks_m3u8
                || content_type.is_empty()
                || content_type.contains("octet-stream")
                || content_type.starts_with("text/")))
}

#[cfg_attr(not(test), allow(unused_variables))]
fn validate_upstream_url(state: &ProxyState, raw: &str) -> Result<reqwest::Url, (StatusCode, String)> {
    #[cfg(test)]
    if state.allow_loopback_for_tests {
        if let Ok(parsed) = reqwest::Url::parse(raw.trim()) {
            if matches!(parsed.scheme(), "http" | "https")
                && matches!(parsed.host(), Some(url::Host::Ipv4(ip)) if ip == std::net::Ipv4Addr::LOCALHOST)
            {
                return Ok(parsed);
            }
        }
    }
    crate::security::url_guard::validate_public_http_url(raw)
        .map_err(|e| (StatusCode::FORBIDDEN, format!("Blocked upstream URL: {e}")))
}

impl LocalServer {
    async fn start_inner(
        http: AppHttpClient,
        p2p: Option<P2pManager>,
        #[cfg(test)] allow_loopback_for_tests: bool,
    ) -> Result<Self, std::io::Error> {
        let listener = TcpListener::bind("127.0.0.1:0").await?;
        let addr: SocketAddr = listener.local_addr()?;
        let port = addr.port();
        let state = ProxyState {
            port,
            http,
            targets: Arc::new(DashMap::new()),
            token_order: Arc::new(Mutex::new(VecDeque::new())),
            p2p,
            auth_token: uuid::Uuid::new_v4().simple().to_string(),
            #[cfg(test)]
            allow_loopback_for_tests,
        };

        let app = Self::build_router(state.clone());
        tokio::spawn(async move {
            let _ = axum::serve(listener, app).await;
        });

        Ok(Self { port, state })
    }

    pub async fn start(http: AppHttpClient, p2p: Option<P2pManager>) -> Result<Self, std::io::Error> {
        Self::start_inner(
            http,
            p2p,
            #[cfg(test)]
            false,
        )
        .await
    }

    #[cfg(test)]
    pub async fn start_allowing_loopback_for_tests(
        http: AppHttpClient,
        p2p: Option<P2pManager>,
    ) -> Result<Self, std::io::Error> {
        Self::start_inner(http, p2p, true).await
    }

    pub fn build_router(state: ProxyState) -> Router {
        Router::new()
            .route("/proxy", get(handle_stream_proxy))
            .route("/torrent/{id}/{idx}", get(handle_torrent_stream))
            .with_state(state)
    }

    pub fn auth_token(&self) -> &str {
        &self.state.auth_token
    }

    pub fn torrent_url(&self, torrent_id: usize, file_idx: usize) -> String {
        format!(
            "http://127.0.0.1:{}/torrent/{torrent_id}/{file_idx}?token={}",
            self.port, self.state.auth_token
        )
    }

    pub fn register_target(&self, url: String, headers: HashMap<String, String>) -> String {
        register_target_inner(&self.state.targets, Some(&self.state.token_order), self.port, url, headers)
    }

    pub fn clear_targets(&self) {
        self.state.targets.clear();
        if let Ok(mut q) = self.state.token_order.lock() {
            q.clear();
        }
    }
}

fn register_target_inner(
    targets: &DashMap<String, ProxyTarget>,
    token_order: Option<&Mutex<VecDeque<String>>>,
    port: u16,
    url: String,
    headers: HashMap<String, String>,
) -> String {
    let token = uuid::Uuid::new_v4().to_string();
    targets.insert(token.clone(), ProxyTarget { url, headers });
    if let Some(order_lock) = token_order {
        if let Ok(mut order) = order_lock.lock() {
            order.push_back(token.clone());
            while order.len() > MAX_PROXY_TARGETS {
                if let Some(evicted) = order.pop_front() {
                    targets.remove(&evicted);
                }
            }
        }
    } else if targets.len() > MAX_PROXY_TARGETS {
        if let Some(first_key) = targets.iter().next().map(|r| r.key().clone()) {
            targets.remove(&first_key);
        }
    }
    format!("http://127.0.0.1:{port}/proxy?token={token}")
}

fn rewrite_hls_uri_attrs(
    line: &str,
    skip_data_uri: bool,
    resolve_uri: &dyn Fn(&str) -> String,
) -> String {
    let mut out = String::with_capacity(line.len() + 32);
    let mut rest = line;
    while let Some(pos) = rest.find("URI=\"") {
        let start = pos + 5;
        out.push_str(&rest[..start]);
        let after = &rest[start..];
        if let Some(end_rel) = after.find('"') {
            let raw_uri = &after[..end_rel];
            if raw_uri.trim().is_empty() || (skip_data_uri && is_data_uri(raw_uri)) {
                out.push_str(raw_uri);
            } else {
                out.push_str(&resolve_uri(raw_uri));
            }
            out.push('"');
            rest = &after[end_rel + 1..];
        } else {
            out.push_str(after);
            rest = "";
            break;
        }
    }
    out.push_str(rest);
    out
}

pub fn rewrite_hls_manifest(
    manifest_text: &str,
    base_url: &str,
    headers: &HashMap<String, String>,
    targets: &DashMap<String, ProxyTarget>,
    port: u16,
) -> String {
    rewrite_hls_manifest_with_order(manifest_text, base_url, headers, targets, None, port)
}

pub fn rewrite_hls_manifest_with_order(
    manifest_text: &str,
    base_url: &str,
    headers: &HashMap<String, String>,
    targets: &DashMap<String, ProxyTarget>,
    token_order: Option<&Mutex<VecDeque<String>>>,
    port: u16,
) -> String {
    let base = reqwest::Url::parse(base_url).ok();
    let resolve_uri = |raw: &str| -> String {
        let joined = if raw.starts_with("http://") || raw.starts_with("https://") {
            raw.to_string()
        } else if let Some(b) = &base {
            b.join(raw).map(|u| u.to_string()).unwrap_or_else(|_| raw.to_string())
        } else {
            raw.to_string()
        };
        let child_headers = match (&base, reqwest::Url::parse(&joined).ok()) {
            (Some(parent), Some(child)) => headers_for_target_origin(parent, &child, headers),
            _ => strip_sensitive_headers(headers),
        };
        register_target_inner(targets, token_order, port, joined, child_headers)
    };

    manifest_text
        .trim_start_matches('\u{FEFF}')
        .lines()
        .map(|line| {
            let trimmed = line.trim();
            if trimmed.is_empty() {
                return line.to_string();
            }
            if trimmed.starts_with('#') {
                if line.contains("URI=\"") {
                    let is_key_tag = trimmed.starts_with("#EXT-X-KEY")
                        || trimmed.starts_with("#EXT-X-SESSION-KEY");
                    return rewrite_hls_uri_attrs(line, is_key_tag, &resolve_uri);
                }
                return line.to_string();
            }
            resolve_uri(trimmed)
        })
        .collect::<Vec<_>>()
        .join("\n")
}

fn build_forward_response_builder(
    status: StatusCode,
    upstream_headers: &reqwest::header::HeaderMap,
    is_encoded: bool,
) -> axum::http::response::Builder {
    let mut builder = Response::builder().status(status);
    let forward_keys: &[&str] = if is_encoded {
        &["content-type", "content-range", "accept-ranges"]
    } else {
        &["content-type", "content-length", "content-range", "accept-ranges"]
    };
    for &key in forward_keys {
        if let Some(val) = upstream_headers.get(key) {
            if let (Ok(hn), Ok(hv)) = (
                HeaderName::from_bytes(key.as_bytes()),
                HeaderValue::from_bytes(val.as_bytes()),
            ) {
                builder = builder.header(hn, hv);
            }
        }
    }
    builder
}

async fn handle_stream_proxy(
    method: Method,
    State(state): State<ProxyState>,
    Query(query): Query<ProxyQuery>,
    req_headers: HeaderMap,
) -> Result<Response<Body>, (StatusCode, String)> {
    let target = state
        .state_target(&query.token)
        .ok_or((StatusCode::NOT_FOUND, "Unknown stream token".to_string()))?;

    let initial_url = validate_upstream_url(&state, &target.url)?;
    let reqwest_method = if method == Method::HEAD {
        reqwest::Method::HEAD
    } else {
        reqwest::Method::GET
    };

    let mut current_url = initial_url.clone();
    let mut current_headers = target.headers.clone();
    let upstream = {
        let mut final_resp = None;
        for hop in 0..=MAX_PROXY_REDIRECTS {
            let mut req = state
                .http
                .stream_no_redirect_client
                .request(reqwest_method.clone(), current_url.clone());
            for (k, v) in &current_headers {
                if k.eq_ignore_ascii_case("host") {
                    continue;
                }
                req = req.header(k.as_str(), v.as_str());
            }
            if !is_manifest_url(&initial_url) && !is_manifest_url(&current_url) {
                if let Some(range) = req_headers.get(axum::http::header::RANGE) {
                    if let Ok(r_str) = range.to_str() {
                        req = req.header("Range", r_str);
                    }
                }
            }

            let resp = req
                .send()
                .await
                .map_err(|e| (StatusCode::BAD_GATEWAY, format!("Upstream error: {e}")))?;

            if matches!(resp.status().as_u16(), 301 | 302 | 303 | 307 | 308) {
                if hop == MAX_PROXY_REDIRECTS {
                    return Err((StatusCode::BAD_GATEWAY, "Too many upstream redirects".to_string()));
                }
                let loc = resp
                    .headers()
                    .get(reqwest::header::LOCATION)
                    .and_then(|v| v.to_str().ok())
                    .ok_or((StatusCode::BAD_GATEWAY, "Redirect missing Location header".to_string()))?;
                let next_raw = current_url
                    .join(loc)
                    .map_err(|e| (StatusCode::BAD_GATEWAY, format!("Invalid redirect URL: {e}")))?;
                let next_url = validate_upstream_url(&state, next_raw.as_str())?;
                current_headers = headers_for_target_origin(&current_url, &next_url, &current_headers);
                current_url = next_url;
                continue;
            }
            final_resp = Some(resp);
            break;
        }
        final_resp.ok_or((StatusCode::BAD_GATEWAY, "Too many upstream redirects".to_string()))?
    };

    let status = StatusCode::from_u16(upstream.status().as_u16()).unwrap_or(StatusCode::OK);
    let final_url = current_url;
    let content_type = upstream
        .headers()
        .get("content-type")
        .and_then(|v| v.to_str().ok())
        .unwrap_or("")
        .to_lowercase();
    let is_encoded = upstream.headers().contains_key("content-encoding");
    let builder = build_forward_response_builder(status, upstream.headers(), is_encoded);

    if method == Method::HEAD {
        return builder
            .body(Body::empty())
            .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()));
    }

    let is_hls_ct = content_type.contains("mpegurl");
    let has_content_range = upstream.headers().contains_key(reqwest::header::CONTENT_RANGE);
    let within_manifest_size = upstream
        .content_length()
        .map(|len| len <= MAX_MANIFEST_BYTES as u64)
        .unwrap_or(true);
    let url_looks_m3u8 = is_manifest_url(&initial_url) || is_manifest_url(&final_url);
    let should_check_hls = should_attempt_hls_rewrite(
        status,
        has_content_range,
        &content_type,
        within_manifest_size,
        url_looks_m3u8,
    );

    if should_check_hls {
        let mut upstream_stream = upstream.bytes_stream();
        let mut peek_buf = Vec::<u8>::new();
        while let Some(chunk_res) = upstream_stream.next().await {
            let chunk = chunk_res.map_err(|e| (StatusCode::BAD_GATEWAY, e.to_string()))?;
            if peek_buf.len().saturating_add(chunk.len()) > MAX_MANIFEST_BYTES {
                return Err((StatusCode::BAD_GATEWAY, "HLS manifest exceeds 8 MiB limit".to_string()));
            }
            peek_buf.extend_from_slice(&chunk);
            if strip_bom_and_ws(&peek_buf).len() >= 7 || peek_buf.len() >= 64 {
                break;
            }
        }

        if looks_like_hls_manifest_bytes(&peek_buf) || is_hls_ct {
            while let Some(chunk_res) = upstream_stream.next().await {
                let chunk = chunk_res.map_err(|e| (StatusCode::BAD_GATEWAY, e.to_string()))?;
                if peek_buf.len().saturating_add(chunk.len()) > MAX_MANIFEST_BYTES {
                    return Err((StatusCode::BAD_GATEWAY, "HLS manifest exceeds 8 MiB limit".to_string()));
                }
                peek_buf.extend_from_slice(&chunk);
            }
            let body_text = String::from_utf8_lossy(&peek_buf);
            let rewritten = rewrite_hls_manifest_with_order(
                &body_text,
                final_url.as_str(),
                &current_headers,
                &state.targets,
                Some(&state.token_order),
                state.port,
            );
            return Response::builder()
                .status(StatusCode::OK)
                .header("Content-Type", "application/vnd.apple.mpegurl")
                .body(Body::from(rewritten))
                .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()));
        }

        let head_bytes = bytes::Bytes::from(peek_buf);
        let head_stream = futures_util::stream::once(async move {
            Ok::<bytes::Bytes, reqwest::Error>(head_bytes)
        });
        let combined = head_stream.chain(upstream_stream);
        return builder
            .body(Body::from_stream(combined))
            .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()));
    }

    let stream = upstream.bytes_stream();
    builder
        .body(Body::from_stream(stream))
        .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))
}

impl ProxyState {
    fn state_target(&self, token: &str) -> Option<ProxyTarget> {
        self.targets.get(token).map(|r| r.clone())
    }
}

async fn handle_torrent_stream(
    method: Method,
    State(state): State<ProxyState>,
    AxumPath((torrent_id, file_idx)): AxumPath<(usize, usize)>,
    Query(query): Query<OptionalTokenQuery>,
    req_headers: HeaderMap,
) -> Result<Response<Body>, (StatusCode, String)> {
    let provided = query.token.as_deref().unwrap_or("");
    if !constant_time_eq(provided.as_bytes(), state.auth_token.as_bytes()) {
        return Err((StatusCode::UNAUTHORIZED, "Invalid or missing stream token".to_string()));
    }

    let p2p = state
        .p2p
        .as_ref()
        .ok_or((StatusCode::SERVICE_UNAVAILABLE, "P2P unavailable".to_string()))?;
    let handle = p2p
        .get_handle(torrent_id)
        .ok_or((StatusCode::NOT_FOUND, "Torrent not found".to_string()))?;

    let (total_len, file_name) = handle
        .with_metadata(|meta| {
            meta.info
                .iter_file_details()
                .nth(file_idx)
                .map(|f| (f.len, f.filename.to_string()))
        })
        .map_err(|e| (StatusCode::BAD_REQUEST, e.to_string()))?
        .ok_or((StatusCode::NOT_FOUND, "Torrent file index not found".to_string()))?;

    let range_hdr = req_headers.get(axum::http::header::RANGE).and_then(|v| v.to_str().ok());
    let has_bytes_range = range_hdr.map(|r| r.trim().starts_with("bytes=")).unwrap_or(false);
    let content_type = if file_name.to_lowercase().ends_with(".mp4") || file_name.to_lowercase().ends_with(".m4v") {
        "video/mp4"
    } else if file_name.to_lowercase().ends_with(".webm") {
        "video/webm"
    } else if file_name.to_lowercase().ends_with(".avi") {
        "video/x-msvideo"
    } else {
        "video/x-matroska"
    };

    match parse_http_range(range_hdr, total_len) {
        ByteRangeResult::Unsatisfiable => Response::builder()
            .status(StatusCode::RANGE_NOT_SATISFIABLE)
            .header("Content-Range", format!("bytes */{total_len}"))
            .body(Body::empty())
            .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string())),
        ByteRangeResult::Satisfied { start, end } => {
            let chunk_len = end - start + 1;
            let mut builder = Response::builder()
                .status(if has_bytes_range { StatusCode::PARTIAL_CONTENT } else { StatusCode::OK })
                .header("Accept-Ranges", "bytes")
                .header("Content-Type", content_type)
                .header("Content-Length", chunk_len.to_string());
            if has_bytes_range {
                builder = builder.header("Content-Range", format!("bytes {start}-{end}/{total_len}"));
            }
            if method == Method::HEAD {
                return builder
                    .body(Body::empty())
                    .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()));
            }
            let mut file_stream = handle
                .stream(file_idx)
                .await
                .map_err(|e| (StatusCode::BAD_REQUEST, e.to_string()))?;
            file_stream
                .seek(SeekFrom::Start(start))
                .await
                .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))?;
            let limited = file_stream.take(chunk_len);
            let stream = ReaderStream::new(limited);
            builder
                .body(Body::from_stream(stream))
                .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))
        }
    }
}
