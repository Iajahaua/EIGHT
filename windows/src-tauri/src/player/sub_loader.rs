use flate2::read::{DeflateDecoder, GzDecoder};
use std::collections::HashMap;
use std::io::Read;
use std::path::{Path, PathBuf};
use crate::net::AppHttpClient;

pub const MAX_SUBTITLE_DOWNLOAD_BYTES: usize = 5 * 1024 * 1024;
pub const MAX_SUBTITLE_DECOMPRESSED_BYTES: usize = 20 * 1024 * 1024;
const MAX_SUBTITLE_REDIRECTS: usize = 5;

fn is_subtitle_ext(name: &str) -> bool {
    let lower = name
        .trim_end_matches(|c: char| c == '.' || c == ' ')
        .to_ascii_lowercase();
    lower.ends_with(".srt")
        || lower.ends_with(".ass")
        || lower.ends_with(".ssa")
        || lower.ends_with(".vtt")
        || lower.ends_with(".sub")
}

fn sanitize_sub_ext(raw_name: &str) -> &'static str {
    let lower = raw_name
        .trim_end_matches(|c: char| c == '.' || c == ' ')
        .to_ascii_lowercase();
    if lower.ends_with(".ass") {
        "ass"
    } else if lower.ends_with(".ssa") {
        "ssa"
    } else if lower.ends_with(".vtt") {
        "vtt"
    } else if lower.ends_with(".sub") {
        "sub"
    } else {
        "srt"
    }
}

fn strip_windows_verbatim_drive(path: &Path) -> String {
    let raw = path.to_string_lossy();
    let cleaned = raw
        .strip_prefix(r"\\?\")
        .filter(|rest| {
            let b = rest.as_bytes();
            b.len() >= 3 && b[0].is_ascii_alphabetic() && b[1] == b':' && b[2] == b'\\'
        })
        .unwrap_or(&raw);
    cleaned.to_string()
}

fn path_is_within_root(candidate: &Path, root: &Path) -> bool {
    if cfg!(windows) {
        let c = strip_windows_verbatim_drive(candidate)
            .replace('/', r"\")
            .to_ascii_lowercase();
        let r = strip_windows_verbatim_drive(root)
            .replace('/', r"\")
            .to_ascii_lowercase();
        let rt = r.trim_end_matches('\\');
        !rt.is_empty() && (c == rt || c.starts_with(&format!("{rt}\\")))
    } else {
        candidate.starts_with(root)
    }
}

fn validate_local_sub_path(raw: &str, extra_allowed_roots: &[PathBuf]) -> Result<PathBuf, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.chars().any(|c| c.is_control()) {
        return Err("Invalid subtitle path".into());
    }
    if trimmed.starts_with(r"\\") || trimmed.starts_with("//") {
        return Err("Refusing UNC or network subtitle path".into());
    }
    if trimmed.contains("://") && !super::external_player::is_windows_drive_path(trimmed) {
        return Err("Unsupported subtitle URL scheme".into());
    }
    let path = Path::new(trimmed);
    if !path.is_file() {
        return Err("Subtitle file does not exist".into());
    }
    let lower_trimmed = trimmed
        .trim_end_matches(|c: char| c == '.' || c == ' ')
        .to_ascii_lowercase();
    if !is_subtitle_ext(&lower_trimmed) && !lower_trimmed.ends_with(".zip") {
        return Err("Unsupported local subtitle file extension".into());
    }
    let canon = std::fs::canonicalize(path)
        .map_err(|e| format!("Could not resolve subtitle path: {e}"))?;
    let cleaned = strip_windows_verbatim_drive(&canon);
    if cleaned.starts_with(r"\\") || cleaned.starts_with("//") {
        return Err("Refusing canonical UNC or network subtitle path".into());
    }

    let mut roots: Vec<PathBuf> = vec![
        std::env::temp_dir(),
        crate::downloads::default_download_dir(),
    ];
    roots.extend(extra_allowed_roots.iter().cloned());

    let allowed = roots.into_iter().any(|root| {
        if let Ok(canon_root) = std::fs::canonicalize(&root) {
            path_is_within_root(&canon, &canon_root)
        } else {
            false
        }
    });
    if !allowed {
        return Err("Local subtitle path must reside inside the app temp or downloads directory".into());
    }
    Ok(PathBuf::from(cleaned))
}

/// Extracts the first `.srt`/`.ass`/`.ssa`/`.vtt` file from raw PKZIP bytes using stored (0) or deflate (8).
pub fn extract_subtitle_from_zip_bytes(data: &[u8]) -> Option<(String, Vec<u8>)> {
    if data.len() < 30 || &data[0..4] != b"PK\x03\x04" {
        return None;
    }
    let mut offset: usize = 0;
    let mut best: Option<(String, Vec<u8>)> = None;

    while offset + 30 <= data.len() {
        if &data[offset..offset + 4] != b"PK\x03\x04" {
            break;
        }
        let method = u16::from_le_bytes([data[offset + 8], data[offset + 9]]);
        let comp_size = u32::from_le_bytes([
            data[offset + 18],
            data[offset + 19],
            data[offset + 20],
            data[offset + 21],
        ]) as usize;
        let fname_len = u16::from_le_bytes([data[offset + 26], data[offset + 27]]) as usize;
        let extra_len = u16::from_le_bytes([data[offset + 28], data[offset + 29]]) as usize;

        let name_start = offset + 30;
        let data_start = name_start.saturating_add(fname_len).saturating_add(extra_len);
        if data_start > data.len() {
            break;
        }
        let name = String::from_utf8_lossy(&data[name_start..name_start + fname_len]).into_owned();

        // Handle data descriptor (comp_size == 0 with bit 3 set) gracefully by scanning next signature
        let actual_end = if comp_size > 0 && data_start.saturating_add(comp_size) <= data.len() {
            data_start + comp_size
        } else {
            let mut scan = data_start;
            while scan + 4 <= data.len() {
                if &data[scan..scan + 4] == b"PK\x03\x04" || &data[scan..scan + 4] == b"PK\x01\x02" {
                    break;
                }
                scan += 1;
            }
            scan
        };

        let payload = &data[data_start..actual_end];
        if !name.ends_with('/') && is_subtitle_ext(&name) {
            let decoded_opt = match method {
                0 => {
                    if payload.len() <= MAX_SUBTITLE_DECOMPRESSED_BYTES {
                        Some(payload.to_vec())
                    } else {
                        None
                    }
                }
                8 => {
                    let decoder = DeflateDecoder::new(payload);
                    let mut limited = decoder.take((MAX_SUBTITLE_DECOMPRESSED_BYTES as u64) + 1);
                    let mut buf = Vec::new();
                    match limited.read_to_end(&mut buf) {
                        Ok(_) if buf.len() <= MAX_SUBTITLE_DECOMPRESSED_BYTES => Some(buf),
                        _ => None,
                    }
                }
                _ => None,
            };
            if let Some(decoded) = decoded_opt {
                if !decoded.is_empty() {
                    let clean_name = PathBuf::from(&name)
                        .file_name()
                        .map(|f| f.to_string_lossy().into_owned())
                        .unwrap_or_else(|| "subtitle.srt".to_string());
                    let is_eng = clean_name.to_lowercase().contains("eng") || clean_name.to_lowercase().contains(".en.");
                    if best.is_none() || is_eng {
                        best = Some((clean_name, decoded));
                        if is_eng {
                            break;
                        }
                    }
                }
            }
        }
        if actual_end <= offset {
            break;
        }
        offset = actual_end;
    }
    best
}

fn sniff_sub_ext(bytes: &[u8], hint: &str) -> &'static str {
    let head = String::from_utf8_lossy(&bytes[..bytes.len().min(256)]).to_lowercase();
    if head.contains("webvtt") {
        return "vtt";
    }
    if head.contains("[script info]") || head.contains("[v4+ styles]") {
        return "ass";
    }
    let low = hint.to_lowercase();
    if low.contains(".ass") {
        "ass"
    } else if low.contains(".vtt") {
        "vtt"
    } else if low.contains(".ssa") {
        "ssa"
    } else {
        "srt"
    }
}

pub async fn resolve_external_sub_path(
    http: &AppHttpClient,
    path_or_url: &str,
) -> Result<String, String> {
    resolve_external_sub_path_with_headers(http, path_or_url, None).await
}

pub async fn resolve_external_sub_path_with_headers(
    http: &AppHttpClient,
    path_or_url: &str,
    headers: Option<&HashMap<String, String>>,
) -> Result<String, String> {
    resolve_external_sub_path_with_headers_and_roots(http, path_or_url, headers, &[]).await
}

pub async fn resolve_external_sub_path_with_headers_and_roots(
    http: &AppHttpClient,
    path_or_url: &str,
    headers: Option<&HashMap<String, String>>,
    extra_allowed_roots: &[PathBuf],
) -> Result<String, String> {
    let sub_dir = std::env::temp_dir().join("bynge_subs");
    resolve_external_sub_path_inner(http, path_or_url, headers, extra_allowed_roots, &sub_dir).await
}

pub async fn resolve_external_sub_path_for_session(
    http: &AppHttpClient,
    path_or_url: &str,
    headers: Option<&HashMap<String, String>>,
    extra_allowed_roots: &[PathBuf],
    session_gen: u64,
) -> Result<String, String> {
    let sub_dir = std::env::temp_dir()
        .join("bynge_subs")
        .join(format!("s_{session_gen}"));
    resolve_external_sub_path_inner(http, path_or_url, headers, extra_allowed_roots, &sub_dir).await
}

async fn resolve_external_sub_path_inner(
    http: &AppHttpClient,
    path_or_url: &str,
    headers: Option<&HashMap<String, String>>,
    extra_allowed_roots: &[PathBuf],
    sub_dir: &Path,
) -> Result<String, String> {
    let trimmed = path_or_url.trim();
    if trimmed.is_empty() {
        return Err("Empty subtitle path".into());
    }

    let lower = trimmed.to_ascii_lowercase();
    let bytes_and_hint: Option<(Vec<u8>, String)> = if lower.starts_with("http://") || lower.starts_with("https://") {
        let mut current_url = crate::security::url_guard::validate_public_http_url(trimmed)?;
        let mut current_headers: HashMap<String, String> = headers.cloned().unwrap_or_default();
        if !current_headers.keys().any(|k| k.eq_ignore_ascii_case("user-agent")) {
            current_headers.insert("User-Agent".into(), "BYNGE-Desktop/1.2".into());
        }

        let resp = {
            let mut found = None;
            for hop in 0..=MAX_SUBTITLE_REDIRECTS {
                let mut req = http.stream_no_redirect_client.get(current_url.clone());
                for (k, v) in &current_headers {
                    req = req.header(k.as_str(), v.as_str());
                }
                let r = req
                    .send()
                    .await
                    .map_err(|e| format!("Failed downloading subtitle: {e}"))?;
                if matches!(r.status().as_u16(), 301 | 302 | 303 | 307 | 308) {
                    if hop == MAX_SUBTITLE_REDIRECTS {
                        return Err("Too many redirects while downloading subtitle".into());
                    }
                    let loc = r
                        .headers()
                        .get(reqwest::header::LOCATION)
                        .and_then(|v| v.to_str().ok())
                        .ok_or_else(|| "Subtitle redirect missing Location header".to_string())?;
                    let next = current_url
                        .join(loc)
                        .map_err(|e| format!("Invalid subtitle redirect URL: {e}"))?;
                    let validated_next = crate::security::url_guard::validate_public_http_url(next.as_str())?;
                    let same_host = validated_next.host_str().map(|h| h.to_ascii_lowercase())
                        == current_url.host_str().map(|h| h.to_ascii_lowercase());
                    if !same_host {
                        current_headers.retain(|k, _| {
                            !k.eq_ignore_ascii_case("authorization") && !k.eq_ignore_ascii_case("cookie")
                        });
                    }
                    current_url = validated_next;
                    continue;
                }
                found = Some(r);
                break;
            }
            found.ok_or_else(|| "Too many redirects while downloading subtitle".to_string())?
        };

        if !resp.status().is_success() {
            return Err(format!("Subtitle server returned HTTP {}", resp.status()));
        }
        let cd_hint = resp
            .headers()
            .get("content-disposition")
            .and_then(|v| v.to_str().ok())
            .unwrap_or("")
            .to_string();
        let raw = crate::plugins::runtime::read_response_bytes_capped(resp, MAX_SUBTITLE_DOWNLOAD_BYTES).await?;
        Some((raw, format!("{trimmed} {cd_hint}")))
    } else {
        let validated_local = validate_local_sub_path(trimmed, extra_allowed_roots)?;
        let lower_local = validated_local
            .to_string_lossy()
            .trim_end_matches(|c: char| c == '.' || c == ' ')
            .to_ascii_lowercase();
        if lower_local.ends_with(".zip") {
            let meta = tokio::fs::metadata(&validated_local)
                .await
                .map_err(|e| format!("Failed inspecting local zip subtitle: {e}"))?;
            if meta.len() > MAX_SUBTITLE_DOWNLOAD_BYTES as u64 {
                return Err("Local zip subtitle exceeded 5 MB limit".into());
            }
            let raw = tokio::fs::read(&validated_local)
                .await
                .map_err(|e| format!("Failed reading local zip subtitle: {e}"))?;
            Some((raw, validated_local.to_string_lossy().into_owned()))
        } else {
            return Ok(validated_local.to_string_lossy().into_owned());
        }
    };

    let Some((mut raw_bytes, hint)) = bytes_and_hint else {
        return Err("No subtitle content resolved".into());
    };

    let _ = tokio::fs::create_dir_all(sub_dir).await;
    let id = uuid::Uuid::new_v4().simple().to_string();

    if raw_bytes.len() >= 2 && raw_bytes[0] == 0x1f && raw_bytes[1] == 0x8b {
        let gz = GzDecoder::new(&raw_bytes[..]);
        let mut limited = gz.take((MAX_SUBTITLE_DECOMPRESSED_BYTES as u64) + 1);
        let mut out = Vec::new();
        match limited.read_to_end(&mut out) {
            Ok(_) if out.len() > MAX_SUBTITLE_DECOMPRESSED_BYTES => {
                return Err("Decompressed subtitle exceeded 20 MB limit".into());
            }
            Ok(_) if !out.is_empty() => {
                raw_bytes = out;
            }
            _ => {}
        }
    }

    if raw_bytes.len() >= 4 && &raw_bytes[0..4] == b"PK\x03\x04" {
        let (orig_name, extracted) = extract_subtitle_from_zip_bytes(&raw_bytes)
            .ok_or_else(|| "Zip archive contained no supported .srt/.ass/.vtt subtitle".to_string())?;
        let ext = sanitize_sub_ext(&orig_name);
        let out_path = sub_dir.join(format!("sub_{id}.{ext}"));
        tokio::fs::write(&out_path, extracted)
            .await
            .map_err(|e| e.to_string())?;
        return Ok(out_path.to_string_lossy().into_owned());
    }

    let ext = sniff_sub_ext(&raw_bytes, &hint);
    let out_path = sub_dir.join(format!("sub_{id}.{ext}"));
    tokio::fs::write(&out_path, raw_bytes)
        .await
        .map_err(|e| e.to_string())?;
    Ok(out_path.to_string_lossy().into_owned())
}

pub fn cleanup_session_subs(session_gen: u64) {
    let sub_dir = std::env::temp_dir()
        .join("bynge_subs")
        .join(format!("s_{session_gen}"));
    if sub_dir.exists() {
        let _ = std::fs::remove_dir_all(&sub_dir);
    }
}

pub fn cleanup_temp_subs() {
    let sub_dir = std::env::temp_dir().join("bynge_subs");
    if sub_dir.exists() {
        let _ = std::fs::remove_dir_all(&sub_dir);
    }
}
