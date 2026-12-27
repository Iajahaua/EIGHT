use futures_util::StreamExt;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::time::{Duration, Instant};
use tauri::State;

use super::AppHttpClient;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StreamProbeResult {
    pub latency_ms: u64,
    pub probed_speed_bps: u64,
    pub health_category: String, // EXCELLENT | AVERAGE | POOR | UNWATCHABLE
    pub status_code: u16,
    pub content_type: String,
    pub final_url: String,
    pub looks_html: bool,
    pub detected_hls: bool,
}

pub fn classify_probe_health(status: u16, latency_ms: u64, looks_html: bool) -> &'static str {
    if looks_html || status == 404 || status == 410 || status == 451 || status >= 500 {
        return "UNWATCHABLE";
    }
    if status == 0 || status >= 400 {
        return "POOR";
    }
    if latency_ms <= 180 {
        "EXCELLENT"
    } else if latency_ms <= 450 {
        "AVERAGE"
    } else {
        "POOR"
    }
}

pub async fn probe_http_stream(
    http: &AppHttpClient,
    url: &str,
    headers: &HashMap<String, String>,
) -> StreamProbeResult {
    let trimmed = url.trim();
    if trimmed.is_empty() || trimmed.starts_with("magnet:") {
        return StreamProbeResult {
            latency_ms: 250,
            probed_speed_bps: 0,
            health_category: "AVERAGE".into(),
            status_code: 0,
            content_type: String::new(),
            final_url: trimmed.to_string(),
            looks_html: false,
            detected_hls: false,
        };
    }
    if !trimmed.starts_with("http://") && !trimmed.starts_with("https://") {
        return StreamProbeResult {
            latency_ms: 0,
            probed_speed_bps: 0,
            health_category: "EXCELLENT".into(),
            status_code: 200,
            content_type: String::new(),
            final_url: trimmed.to_string(),
            looks_html: false,
            detected_hls: trimmed.to_lowercase().contains(".m3u8"),
        };
    }

    let started = Instant::now();
    let mut head_req = http.stream_client.head(trimmed).timeout(Duration::from_millis(4500));
    for (k, v) in headers {
        if !k.eq_ignore_ascii_case("host") {
            head_req = head_req.header(k.as_str(), v.as_str());
        }
    }

    let try_range = match head_req.send().await {
        Ok(resp) => {
            let st = resp.status().as_u16();
            let ctype = resp
                .headers()
                .get("content-type")
                .and_then(|v| v.to_str().ok())
                .unwrap_or("")
                .to_lowercase();
            let final_url = resp.url().to_string();
            let elapsed = started.elapsed().as_millis() as u64;
            let looks_html = ctype.contains("text/html") || ctype.contains("application/xhtml");
            let detected_hls = ctype.contains("mpegurl") || final_url.to_lowercase().contains(".m3u8");

            // Fall back to 48 KB Range GET when HEAD fails method check or looks ambiguous without size
            if st == 403 || st == 405 || st == 501 {
                true
            } else if resp.status().is_success() {
                return StreamProbeResult {
                    latency_ms: elapsed,
                    probed_speed_bps: 0,
                    health_category: classify_probe_health(st, elapsed, looks_html).into(),
                    status_code: st,
                    content_type: ctype,
                    final_url,
                    looks_html,
                    detected_hls,
                };
            } else {
                return StreamProbeResult {
                    latency_ms: if st == 404 || st == 410 || st == 451 || st >= 500 { 9999 } else { 999 },
                    probed_speed_bps: 0,
                    health_category: classify_probe_health(st, elapsed, looks_html).into(),
                    status_code: st,
                    content_type: ctype,
                    final_url,
                    looks_html,
                    detected_hls,
                };
            }
        }
        Err(_) => true,
    };

    if !try_range {
        return StreamProbeResult {
            latency_ms: 850,
            probed_speed_bps: 0,
            health_category: "POOR".into(),
            status_code: 0,
            content_type: String::new(),
            final_url: trimmed.to_string(),
            looks_html: false,
            detected_hls: false,
        };
    }

    let range_start = Instant::now();
    let mut get_req = http
        .stream_client
        .get(trimmed)
        .header("Range", "bytes=0-49151")
        .timeout(Duration::from_millis(5500));
    for (k, v) in headers {
        if !k.eq_ignore_ascii_case("host") {
            get_req = get_req.header(k.as_str(), v.as_str());
        }
    }

    match get_req.send().await {
        Ok(resp) => {
            let st = resp.status().as_u16();
            let ctype = resp
                .headers()
                .get("content-type")
                .and_then(|v| v.to_str().ok())
                .unwrap_or("")
                .to_lowercase();
            let final_url = resp.url().to_string();
            let ttfb = range_start.elapsed().as_millis() as u64;

            let dl_start = Instant::now();
            let mut stream = resp.bytes_stream();
            let mut buf: Vec<u8> = Vec::with_capacity(49152);
            while let Some(chunk_res) = stream.next().await {
                let Ok(chunk) = chunk_res else { break };
                buf.extend_from_slice(&chunk);
                if buf.len() >= 49152 {
                    break;
                }
            }
            let dl_ms = (dl_start.elapsed().as_millis() as u64).max(1);
            let bps = if buf.len() >= 16384 && dl_ms >= 10 {
                (buf.len() as u64 * 1000) / dl_ms
            } else {
                0
            };

            let sample_lower = String::from_utf8_lossy(&buf[..buf.len().min(256)]).to_lowercase();
            let looks_html = ctype.contains("text/html")
                || sample_lower.trim_start().starts_with("<!doctype html")
                || sample_lower.trim_start().starts_with("<html");
            let detected_hls = ctype.contains("mpegurl")
                || final_url.to_lowercase().contains(".m3u8")
                || sample_lower.contains("#extm3u");

            let health = classify_probe_health(st, ttfb, looks_html);
            StreamProbeResult {
                latency_ms: if health == "UNWATCHABLE" { 9999 } else { ttfb },
                probed_speed_bps: bps,
                health_category: health.into(),
                status_code: st,
                content_type: ctype,
                final_url,
                looks_html,
                detected_hls,
            }
        }
        Err(_) => StreamProbeResult {
            latency_ms: 850,
            probed_speed_bps: 0,
            health_category: "POOR".into(),
            status_code: 0,
            content_type: String::new(),
            final_url: trimmed.to_string(),
            looks_html: false,
            detected_hls: false,
        },
    }
}

#[tauri::command]
pub async fn net_probe_stream(
    http: State<'_, AppHttpClient>,
    url: String,
    headers: HashMap<String, String>,
) -> Result<StreamProbeResult, String> {
    Ok(probe_http_stream(&http, &url, &headers).await)
}
