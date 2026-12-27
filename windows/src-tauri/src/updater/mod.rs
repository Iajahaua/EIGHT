#[cfg(test)]
mod tests;

use futures_util::StreamExt;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use sha2::{Digest, Sha256};
use std::time::Duration;
use tauri::{AppHandle, State};
use tokio::io::AsyncWriteExt;

use crate::net::AppHttpClient;
use crate::security::url_guard::{
    is_trusted_eight_release_url,
    is_trusted_eight_update_feed_url,
    is_trusted_github_asset_cdn,
};

const STATIC_MANIFEST_URLS: &[&str] = &[
    "https://raw.githubusercontent.com/Iajahaua/EIGHT/main/updates/windows.json",
    "https://raw.githubusercontent.com/Iajahaua/BYNGE-Android/main/updates/windows.json",
];
const RELEASES_ATOM_URLS: &[(&str, &str)] = &[
    ("https://github.com/Iajahaua/EIGHT/releases.atom", "Iajahaua/EIGHT"),
    ("https://github.com/Iajahaua/BYNGE-Android/releases.atom", "Iajahaua/BYNGE-Android"),
];
const RELEASES_API_URLS: &[&str] = &[
    "https://api.github.com/repos/Iajahaua/EIGHT/releases",
    "https://api.github.com/repos/Iajahaua/BYNGE-Android/releases",
];
const MAX_UPDATE_REDIRECTS: usize = 5;
const MAX_CHECKSUM_BYTES: usize = 1_048_576;
const MAX_FEED_BYTES: usize = 1_048_576;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct WindowsUpdateInfo {
    pub tag_name: String,
    pub version_name: String,
    pub release_title: String,
    pub changelog: String,
    pub published_at: String,
    pub installer_url: Option<String>,
    pub installer_size_bytes: u64,
    pub has_update: bool,
}

pub fn is_trusted_github_release_url(url: &str) -> bool {
    is_trusted_eight_release_url(url)
}

fn parse_semver_triplet(raw: &str) -> Option<(u32, u32, u32)> {
    let clean = raw.trim().split(['-', '+']).next()?;
    let mut parts = clean.split('.');
    let major = parts.next()?.parse::<u32>().ok()?;
    let minor = parts.next().unwrap_or("0").parse::<u32>().ok()?;
    let patch = parts.next().unwrap_or("0").parse::<u32>().ok()?;
    Some((major, minor, patch))
}

pub fn parse_win_release_semver(tag: &str) -> Option<(u32, u32, u32)> {
    let trimmed = tag.trim();
    let is_win_v = trimmed
        .get(..5)
        .map(|p| p.eq_ignore_ascii_case("win-v"))
        .unwrap_or(false);
    if !is_win_v {
        return None;
    }
    parse_semver_triplet(&trimmed[5..])
}

pub fn is_windows_remote_newer(current_version: &str, remote_tag: &str) -> bool {
    let Some(remote) = parse_win_release_semver(remote_tag) else {
        return false;
    };
    let clean_current = current_version
        .trim()
        .trim_start_matches(|c: char| !c.is_ascii_digit());
    let current = parse_semver_triplet(clean_current).unwrap_or((0, 0, 0));
    remote > current
}

fn format_structured_changes(manifest: &Value) -> String {
    let mut parts: Vec<String> = Vec::new();
    if let Some(summary) = manifest.get("summary").and_then(|v| v.as_str()).map(str::trim).filter(|s| !s.is_empty()) {
        parts.push(summary.to_string());
    }
    if let Some(changes) = manifest.get("changes").and_then(|v| v.as_object()) {
        let sections = [
            ("added", "### What's New"),
            ("improved", "### Improved"),
            ("fixed", "### Fixed"),
            ("security", "### Security"),
        ];
        for (key, heading) in sections {
            if let Some(arr) = changes.get(key).and_then(|v| v.as_array()) {
                let bullets: Vec<String> = arr
                    .iter()
                    .filter_map(|x| x.as_str().map(str::trim).filter(|s| !s.is_empty()))
                    .map(|s| format!("- {s}"))
                    .collect();
                if !bullets.is_empty() {
                    parts.push(format!("{heading}\n{}", bullets.join("\n")));
                }
            }
        }
    }
    if parts.is_empty() {
        manifest
            .get("changelog")
            .and_then(|v| v.as_str())
            .unwrap_or("Bug fixes, stability improvements, and security updates.")
            .to_string()
    } else {
        parts.join("\n\n")
    }
}

pub fn parse_static_windows_manifest(raw_json: &str, current_version: &str) -> Option<WindowsUpdateInfo> {
    let obj: Value = serde_json::from_str(raw_json).ok()?;
    if let Some(plat) = obj.get("platform").and_then(|p| p.as_str()) {
        if !plat.eq_ignore_ascii_case("windows") {
            return None;
        }
    }
    if obj.get("isPrerelease").and_then(|p| p.as_bool()).unwrap_or(false) {
        return None;
    }
    let tag = obj.get("tagName").and_then(|t| t.as_str())?.trim();
    parse_win_release_semver(tag)?;
    let dl_url = obj.get("downloadUrl").and_then(|u| u.as_str())?.trim();
    if !is_trusted_eight_release_url(dl_url) {
        return None;
    }
    let version_name = obj
        .get("versionName")
        .and_then(|v| v.as_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(&tag[5..])
        .to_string();
    Some(WindowsUpdateInfo {
        tag_name: tag.to_string(),
        version_name,
        release_title: obj
            .get("releaseTitle")
            .and_then(|t| t.as_str())
            .unwrap_or(tag)
            .to_string(),
        changelog: format_structured_changes(&obj),
        published_at: obj
            .get("publishedAt")
            .and_then(|p| p.as_str())
            .unwrap_or("")
            .to_string(),
        installer_url: Some(dl_url.to_string()),
        installer_size_bytes: obj.get("sizeBytes").and_then(|s| s.as_u64()).unwrap_or(0),
        has_update: is_windows_remote_newer(current_version, tag),
    })
}

fn xml_unescape(raw: &str) -> String {
    raw.replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}

fn extract_tag_text<'a>(block: &'a str, tag: &str) -> Option<&'a str> {
    let open = format!("<{tag}");
    let start = block.find(&open)?;
    let gt = block[start..].find('>')? + start + 1;
    let close = format!("</{tag}>");
    let end = block[gt..].find(&close)? + gt;
    Some(&block[gt..end])
}

fn strip_html_tags(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    let mut in_tag = false;
    for ch in raw.chars() {
        match ch {
            '<' => {
                in_tag = true;
                out.push(' ');
            }
            '>' => in_tag = false,
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    out.split_whitespace().collect::<Vec<_>>().join(" ")
}

pub fn parse_releases_atom(raw_xml: &str, repo_slug: &str, current_version: &str) -> Option<WindowsUpdateInfo> {
    let mut candidates: Vec<((u32, u32, u32), WindowsUpdateInfo)> = Vec::new();
    let mut rest = raw_xml;
    while let Some(start) = rest.find("<entry>") {
        let after = &rest[start + 7..];
        let Some(end) = after.find("</entry>") else {
            break;
        };
        let entry = &after[..end];
        rest = &after[end + 8..];

        let id_text = extract_tag_text(entry, "id").unwrap_or("");
        let tag_candidate = id_text
            .rsplit('/')
            .next()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .or_else(|| extract_tag_text(entry, "title").map(str::trim));
        let Some(tag) = tag_candidate else {
            continue;
        };
        let Some(semver) = parse_win_release_semver(tag) else {
            continue;
        };
        let installer_url = format!(
            "https://github.com/{repo_slug}/releases/download/{tag}/EIGHT-Setup-{tag}-x64.exe"
        );
        if !is_trusted_eight_release_url(&installer_url) {
            continue;
        }
        let title = extract_tag_text(entry, "title")
            .map(|s| xml_unescape(s.trim()))
            .unwrap_or_else(|| tag.to_string());
        let updated = extract_tag_text(entry, "updated")
            .map(|s| s.trim().to_string())
            .unwrap_or_default();
        let content_raw = extract_tag_text(entry, "content").unwrap_or("");
        let cleaned_notes = xml_unescape(&strip_html_tags(&xml_unescape(content_raw)));
        let changelog = if cleaned_notes.is_empty() {
            "Performance improvements, stability enhancements, and security updates.".to_string()
        } else {
            cleaned_notes
        };
        candidates.push((
            semver,
            WindowsUpdateInfo {
                tag_name: tag.to_string(),
                version_name: tag[5..].to_string(),
                release_title: title,
                changelog,
                published_at: updated,
                installer_url: Some(installer_url),
                installer_size_bytes: 0,
                has_update: is_windows_remote_newer(current_version, tag),
            },
        ));
    }
    candidates.sort_by(|a, b| b.0.cmp(&a.0));
    candidates.into_iter().next().map(|(_, info)| info)
}

pub fn parse_windows_releases(raw_json: &str, current_version: &str) -> Option<WindowsUpdateInfo> {
    let arr: Vec<Value> = serde_json::from_str(raw_json).ok()?;
    let mut candidates: Vec<((u32, u32, u32), WindowsUpdateInfo)> = Vec::new();

    for release in arr {
        if release.get("draft").and_then(|d| d.as_bool()).unwrap_or(false)
            || release
                .get("prerelease")
                .and_then(|p| p.as_bool())
                .unwrap_or(false)
        {
            continue;
        }
        let tag = release.get("tag_name").and_then(|t| t.as_str()).unwrap_or("");
        let Some(semver) = parse_win_release_semver(tag) else {
            continue;
        };

        let assets = release.get("assets").and_then(|a| a.as_array());
        let mut exe_url: Option<String> = None;
        let mut exe_size: u64 = 0;

        if let Some(list) = assets {
            for a in list {
                let name = a.get("name").and_then(|n| n.as_str()).unwrap_or("");
                if name.to_ascii_lowercase().ends_with(".exe") {
                    let candidate_url = a.get("browser_download_url").and_then(|u| u.as_str());
                    if let Some(u) = candidate_url.filter(|u| is_trusted_eight_release_url(u)) {
                        exe_url = Some(u.to_string());
                        exe_size = a.get("size").and_then(|s| s.as_u64()).unwrap_or(0);
                        break;
                    }
                }
            }
        }
        if exe_url.is_none() {
            continue;
        }

        let version_name = tag.trim()[5..].to_string();
        candidates.push((
            semver,
            WindowsUpdateInfo {
                tag_name: tag.to_string(),
                version_name,
                release_title: release
                    .get("name")
                    .and_then(|n| n.as_str())
                    .unwrap_or(tag)
                    .to_string(),
                changelog: release
                    .get("body")
                    .and_then(|b| b.as_str())
                    .unwrap_or("")
                    .to_string(),
                published_at: release
                    .get("published_at")
                    .and_then(|p| p.as_str())
                    .unwrap_or("")
                    .to_string(),
                installer_url: exe_url,
                installer_size_bytes: exe_size,
                has_update: is_windows_remote_newer(current_version, tag),
            },
        ));
    }

    candidates.sort_by(|a, b| b.0.cmp(&a.0));
    candidates.into_iter().next().map(|(_, info)| info)
}

pub fn derive_sha256sums_url(installer_url: &str) -> Result<(String, String), String> {
    if !is_trusted_eight_release_url(installer_url) {
        return Err("Refusing checksum lookup for untrusted release URL".into());
    }
    let parsed = reqwest::Url::parse(installer_url.trim())
        .map_err(|e| format!("Invalid installer URL: {e}"))?;
    let filename = parsed
        .path_segments()
        .and_then(|mut s| s.next_back())
        .filter(|s| !s.is_empty())
        .ok_or_else(|| "Installer URL is missing filename".to_string())?
        .to_string();

    let mut sums_url = parsed;
    sums_url.set_query(None);
    sums_url.set_fragment(None);
    {
        let mut segs = sums_url
            .path_segments_mut()
            .map_err(|_| "Cannot derive SHA256SUMS.txt URL".to_string())?;
        segs.pop();
        segs.push("SHA256SUMS.txt");
    }
    Ok((sums_url.to_string(), filename))
}

pub fn lookup_sha256_in_sums(sums_text: &str, filename: &str) -> Option<String> {
    let target = filename.trim();
    if target.is_empty() {
        return None;
    }
    for raw_line in sums_text.lines() {
        let line = raw_line.trim();
        if line.is_empty() || line.starts_with('#') {
            continue;
        }
        let mut parts = line.split_whitespace();
        let Some(hash) = parts.next() else {
            continue;
        };
        let Some(entry_name) = parts.next() else {
            continue;
        };
        if hash.len() != 64 || !hash.bytes().all(|b| b.is_ascii_hexdigit()) {
            continue;
        }
        let normalized_name = entry_name.trim_start_matches('*');
        let normalized_name = normalized_name
            .strip_prefix("./")
            .unwrap_or(normalized_name);
        if normalized_name == target {
            return Some(hash.to_ascii_lowercase());
        }
    }
    None
}

fn build_updater_download_client() -> Result<reqwest::Client, String> {
    reqwest::Client::builder()
        .redirect(reqwest::redirect::Policy::none())
        .connect_timeout(Duration::from_secs(15))
        .read_timeout(Duration::from_secs(30))
        .build()
        .map_err(|e| format!("Failed creating updater HTTP client: {e}"))
}

async fn get_trusted_release_asset(
    client: &reqwest::Client,
    initial_url: &str,
) -> Result<reqwest::Response, String> {
    if !is_trusted_eight_release_url(initial_url) {
        return Err("Refusing download from untrusted release URL".into());
    }
    let mut current = reqwest::Url::parse(initial_url.trim())
        .map_err(|e| format!("Invalid release URL: {e}"))?;

    for hop in 0..=MAX_UPDATE_REDIRECTS {
        let is_allowed = if hop == 0 {
            is_trusted_eight_release_url(current.as_str())
        } else {
            is_trusted_eight_release_url(current.as_str())
                || is_trusted_github_asset_cdn(current.as_str())
        };
        if !is_allowed {
            return Err("Refusing download redirected to untrusted host".into());
        }

        let resp = client
            .get(current.clone())
            .header("User-Agent", "EIGHT-Windows")
            .send()
            .await
            .map_err(|e| format!("Failed downloading release asset: {e}"))?;

        if matches!(resp.status().as_u16(), 301 | 302 | 303 | 307 | 308) {
            if hop == MAX_UPDATE_REDIRECTS {
                return Err("Too many redirects while downloading release asset".into());
            }
            let loc = resp
                .headers()
                .get(reqwest::header::LOCATION)
                .and_then(|v| v.to_str().ok())
                .ok_or_else(|| "Redirect missing Location header".to_string())?;
            current = current
                .join(loc)
                .map_err(|e| format!("Invalid redirect Location URL: {e}"))?;
            continue;
        }

        if !resp.status().is_success() {
            return Err(format!("Release asset download HTTP {}", resp.status()));
        }
        return Ok(resp);
    }

    Err("Too many redirects while downloading release asset".into())
}

async fn create_unique_temp_installer() -> Result<(std::path::PathBuf, tokio::fs::File), String> {
    let pid = std::process::id();
    let temp_dir = std::env::temp_dir();
    for attempt in 0..4u32 {
        let nanos = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_nanos())
            .unwrap_or(0);
        let name = if attempt == 0 {
            format!("EIGHT-Setup-Update-{pid}-{nanos}.exe")
        } else {
            format!("EIGHT-Setup-Update-{pid}-{nanos}-{attempt}.exe")
        };
        let dest = temp_dir.join(name);
        match tokio::fs::OpenOptions::new()
            .write(true)
            .create_new(true)
            .open(&dest)
            .await
        {
            Ok(file) => return Ok((dest, file)),
            Err(e) if e.kind() == std::io::ErrorKind::AlreadyExists => continue,
            Err(e) => return Err(format!("Cannot create temp installer: {e}")),
        }
    }
    Err("Cannot allocate unique temp installer filename".into())
}

async fn write_and_verify_installer(
    resp: reqwest::Response,
    file: &mut tokio::fs::File,
    expected_sha256: &str,
) -> Result<(), String> {
    let mut stream = resp.bytes_stream();
    let mut hasher = Sha256::new();
    let mut total_written: u64 = 0;
    let mut magic_head = [0u8; 2];
    let mut magic_len: usize = 0;

    while let Some(chunk) = stream.next().await {
        let bytes = chunk.map_err(|e| e.to_string())?;
        for &b in &bytes {
            if magic_len < 2 {
                magic_head[magic_len] = b;
                magic_len += 1;
            } else {
                break;
            }
        }
        hasher.update(&bytes);
        total_written += bytes.len() as u64;
        file.write_all(&bytes).await.map_err(|e| e.to_string())?;
    }
    file.flush().await.map_err(|e| e.to_string())?;

    if magic_len < 2 || &magic_head != b"MZ" || total_written < 1024 {
        return Err("Downloaded file is not a valid Windows executable".into());
    }

    let actual_sha256 = hex::encode(hasher.finalize());
    if actual_sha256 != expected_sha256 {
        return Err(format!(
            "Installer SHA-256 mismatch (expected {expected_sha256}, got {actual_sha256})"
        ));
    }

    Ok(())
}

#[tauri::command]
pub async fn check_windows_update(
    http: State<'_, AppHttpClient>,
    current_version: String,
    github_token: Option<String>,
) -> Result<WindowsUpdateInfo, String> {
    // 1. Primary: API-free static CDN manifest (no token, no 60/hr REST API rate limit)
    for manifest_url in STATIC_MANIFEST_URLS {
        if !is_trusted_eight_update_feed_url(manifest_url) {
            continue;
        }
        if let Ok(resp) = http
            .client
            .get(*manifest_url)
            .header("Accept", "application/json")
            .header("User-Agent", "EIGHT-Windows")
            .send()
            .await
        {
            if resp.status().is_success() {
                if let Ok(bytes) = resp.bytes().await {
                    if bytes.len() <= MAX_FEED_BYTES {
                        if let Ok(text) = String::from_utf8(bytes.to_vec()) {
                            if let Some(info) = parse_static_windows_manifest(&text, &current_version) {
                                return Ok(info);
                            }
                        }
                    }
                }
            }
        }
    }

    // 2. Fallback 1: API-free public GitHub Releases Atom feed
    for (atom_url, repo_slug) in RELEASES_ATOM_URLS {
        if !is_trusted_eight_update_feed_url(atom_url) {
            continue;
        }
        if let Ok(resp) = http
            .client
            .get(*atom_url)
            .header("Accept", "application/atom+xml, application/xml")
            .header("User-Agent", "EIGHT-Windows")
            .send()
            .await
        {
            if resp.status().is_success() {
                if let Ok(bytes) = resp.bytes().await {
                    if bytes.len() <= MAX_FEED_BYTES {
                        if let Ok(text) = String::from_utf8(bytes.to_vec()) {
                            if let Some(info) = parse_releases_atom(&text, repo_slug, &current_version) {
                                return Ok(info);
                            }
                        }
                    }
                }
            }
        }
    }

    // 3. Fallback 2: GitHub REST API (honors optional token for private forks)
    let mut last_err = String::new();
    for api_url in RELEASES_API_URLS {
        let mut req = http
            .client
            .get(*api_url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "EIGHT-Windows");
        if let Some(tok) = github_token.as_deref().filter(|t| !t.trim().is_empty()) {
            req = req.header("Authorization", format!("Bearer {}", tok.trim()));
        }
        match req.send().await {
            Ok(ok_resp) if ok_resp.status().is_success() => {
                if let Ok(raw) = ok_resp.text().await {
                    if let Some(info) = parse_windows_releases(&raw, &current_version) {
                        return Ok(info);
                    }
                }
            }
            Ok(resp) => last_err = format!("HTTP {}", resp.status()),
            Err(e) => last_err = e.to_string(),
        }
    }

    if !last_err.is_empty() {
        return Ok(WindowsUpdateInfo {
            tag_name: format!("win-v{current_version}"),
            version_name: current_version,
            release_title: "Up to date".into(),
            changelog: String::new(),
            published_at: String::new(),
            installer_url: None,
            installer_size_bytes: 0,
            has_update: false,
        });
    }

    Ok(WindowsUpdateInfo {
        tag_name: format!("win-v{current_version}"),
        version_name: current_version,
        release_title: "Up to date".into(),
        changelog: String::new(),
        published_at: String::new(),
        installer_url: None,
        installer_size_bytes: 0,
        has_update: false,
    })
}

#[tauri::command]
pub async fn download_and_launch_installer(
    app: AppHandle,
    _http: State<'_, AppHttpClient>,
    url: String,
) -> Result<(), String> {
    let (sums_url, installer_filename) = derive_sha256sums_url(&url)?;
    let client = build_updater_download_client()?;

    let sums_resp = get_trusted_release_asset(&client, &sums_url).await?;
    if sums_resp
        .content_length()
        .map(|len| len > MAX_CHECKSUM_BYTES as u64)
        .unwrap_or(false)
    {
        return Err("SHA256SUMS.txt exceeds maximum allowed size".into());
    }
    let sums_bytes = sums_resp
        .bytes()
        .await
        .map_err(|e| format!("Failed reading SHA256SUMS.txt: {e}"))?;
    if sums_bytes.len() > MAX_CHECKSUM_BYTES {
        return Err("SHA256SUMS.txt exceeds maximum allowed size".into());
    }
    let sums_text = String::from_utf8(sums_bytes.to_vec())
        .map_err(|_| "SHA256SUMS.txt is not valid UTF-8".to_string())?;
    let expected_sha256 = lookup_sha256_in_sums(&sums_text, &installer_filename)
        .ok_or_else(|| format!("Missing SHA-256 checksum for {installer_filename} in SHA256SUMS.txt"))?;

    let resp = get_trusted_release_asset(&client, &url).await?;
    let (dest, mut file) = create_unique_temp_installer().await?;
    let verify_result = write_and_verify_installer(resp, &mut file, &expected_sha256).await;
    drop(file);
    if let Err(err) = verify_result {
        let _ = std::fs::remove_file(&dest);
        return Err(err);
    }

    match std::process::Command::new(&dest).spawn() {
        Ok(_) => {
            app.exit(0);
            Ok(())
        }
        Err(e) => {
            let _ = std::fs::remove_file(&dest);
            Err(format!("Failed launching installer: {e}"))
        }
    }
}
