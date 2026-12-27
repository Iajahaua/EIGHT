use std::net::{IpAddr, Ipv4Addr, Ipv6Addr};

fn is_forbidden_ipv4(ip: Ipv4Addr) -> bool {
    let [a, b, _, _] = ip.octets();
    a == 0 // 0.0.0.0/8 ("this network" / unspecified)
        || a == 10 // 10.0.0.0/8 (RFC1918)
        || a == 127 // 127.0.0.0/8 (loopback)
        || (a == 169 && b == 254) // 169.254.0.0/16 (link-local)
        || (a == 172 && (16..=31).contains(&b)) // 172.16.0.0/12 (RFC1918)
        || (a == 192 && b == 168) // 192.168.0.0/16 (RFC1918)
        || (a == 100 && (64..=127).contains(&b)) // 100.64.0.0/10 (RFC6598 CGNAT)
        || ip.is_multicast()
        || ip.is_broadcast()
}

fn is_forbidden_ipv6(ip: Ipv6Addr) -> bool {
    if ip.is_loopback() || ip.is_unspecified() || ip.is_multicast() {
        return true;
    }
    let segs = ip.segments();
    // ULA fc00::/7
    if (segs[0] & 0xfe00) == 0xfc00 {
        return true;
    }
    // Link-local fe80::/10
    if (segs[0] & 0xffc0) == 0xfe80 {
        return true;
    }
    // IPv4-mapped ::ffff:0:0/96 or IPv4-compatible ::/96
    if segs[0] == 0
        && segs[1] == 0
        && segs[2] == 0
        && segs[3] == 0
        && segs[4] == 0
        && (segs[5] == 0xffff || segs[5] == 0)
    {
        let embedded = Ipv4Addr::new(
            (segs[6] >> 8) as u8,
            segs[6] as u8,
            (segs[7] >> 8) as u8,
            segs[7] as u8,
        );
        return is_forbidden_ipv4(embedded);
    }
    // NAT64 well-known prefix 64:ff9b::/96
    if segs[0] == 0x0064
        && segs[1] == 0xff9b
        && segs[2] == 0
        && segs[3] == 0
        && segs[4] == 0
        && segs[5] == 0
    {
        let embedded = Ipv4Addr::new(
            (segs[6] >> 8) as u8,
            segs[6] as u8,
            (segs[7] >> 8) as u8,
            segs[7] as u8,
        );
        return is_forbidden_ipv4(embedded);
    }
    false
}

pub(crate) fn is_forbidden_ip(ip: IpAddr) -> bool {
    match ip {
        IpAddr::V4(v4) => is_forbidden_ipv4(v4),
        IpAddr::V6(v6) => is_forbidden_ipv6(v6),
    }
}

fn leading_ipv4_prefix(normalized: &str) -> Option<Ipv4Addr> {
    let mut iter = normalized.split('.');
    let a: u8 = iter.next()?.parse().ok()?;
    let b: u8 = iter.next()?.parse().ok()?;
    let c: u8 = iter.next()?.parse().ok()?;
    let d: u8 = iter.next()?.parse().ok()?;
    Some(Ipv4Addr::new(a, b, c, d))
}

/// Validates that `raw` is an HTTP or HTTPS URL targeting a public host/IP.
/// Rejects non-HTTP schemes, loopback/private/link-local/unspecified/ULA/multicast IPs,
/// IPv4-mapped IPv6 variants, localhost/`.local`/single-label hosts, and domains whose
/// leading dotted-quad prefix is non-public (e.g. `127.0.0.1.evil.com`).
pub fn validate_public_http_url(raw: &str) -> Result<reqwest::Url, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("Empty URL".into());
    }
    let parsed = reqwest::Url::parse(trimmed).map_err(|e| format!("Invalid URL: {e}"))?;
    if !matches!(parsed.scheme(), "http" | "https") {
        return Err(format!("Disallowed URL scheme: {}", parsed.scheme()));
    }
    match parsed.host() {
        Some(url::Host::Ipv4(ip)) => {
            if is_forbidden_ipv4(ip) {
                return Err(format!("Refusing non-public IPv4 address: {ip}"));
            }
        }
        Some(url::Host::Ipv6(ip)) => {
            if is_forbidden_ipv6(ip) {
                return Err(format!("Refusing non-public IPv6 address: {ip}"));
            }
        }
        Some(url::Host::Domain(domain)) => {
            let normalized = domain.trim_end_matches('.').to_ascii_lowercase();
            if normalized.is_empty()
                || normalized == "localhost"
                || normalized.ends_with(".localhost")
                || normalized.ends_with(".local")
                || !normalized.contains('.')
            {
                return Err(format!("Refusing local or single-label host: {domain}"));
            }
            if let Ok(ip) = normalized.parse::<IpAddr>() {
                if is_forbidden_ip(ip) {
                    return Err(format!("Refusing non-public IP host: {ip}"));
                }
            }
            if let Some(embedded) = leading_ipv4_prefix(&normalized) {
                if is_forbidden_ipv4(embedded) {
                    return Err(format!(
                        "Refusing host with non-public IPv4 prefix: {domain}"
                    ));
                }
            }
        }
        None => return Err("URL is missing a host".into()),
    }
    Ok(parsed)
}

/// Returns true only for exact `http://127.0.0.1:<allowed_proxy_port>/...` or
/// `http://localhost:<allowed_proxy_port>/...` with no credentials.
pub fn is_allowed_loopback_proxy_url(url: &reqwest::Url, allowed_proxy_port: u16) -> bool {
    if allowed_proxy_port == 0 || url.scheme() != "http" {
        return false;
    }
    if !url.username().is_empty() || url.password().is_some() {
        return false;
    }
    if url.port_or_known_default() != Some(allowed_proxy_port) {
        return false;
    }
    match url.host() {
        Some(url::Host::Ipv4(ip)) => ip == Ipv4Addr::LOCALHOST,
        Some(url::Host::Domain(domain)) => domain.eq_ignore_ascii_case("localhost"),
        _ => false,
    }
}

/// Allows either the app's exact local loopback proxy port (`http://127.0.0.1:<port>` or
/// `http://localhost:<port>`) or a validated public HTTP/HTTPS URL.
pub fn validate_playback_url(raw: &str, allowed_proxy_port: u16) -> Result<reqwest::Url, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("Empty URL".into());
    }
    let parsed = reqwest::Url::parse(trimmed).map_err(|e| format!("Invalid URL: {e}"))?;
    if is_allowed_loopback_proxy_url(&parsed, allowed_proxy_port) {
        return Ok(parsed);
    }
    validate_public_http_url(trimmed)
}

/// Validates initial GitHub release asset download URLs against the exact repository allowlist:
/// `Iajahaua/EIGHT` and transitional `Iajahaua/BYNGE-Android`.
pub fn is_trusted_eight_release_url(raw: &str) -> bool {
    let Ok(parsed) = reqwest::Url::parse(raw.trim()) else {
        return false;
    };
    if parsed.scheme() != "https" {
        return false;
    }
    if !parsed.username().is_empty() || parsed.password().is_some() {
        return false;
    }
    if parsed.port().is_some() && parsed.port() != Some(443) {
        return false;
    }
    let Some(host) = parsed.host_str() else {
        return false;
    };
    if !host.eq_ignore_ascii_case("github.com") {
        return false;
    }
    let path = parsed.path();
    let lower_path = path.to_ascii_lowercase();
    if path.contains('\\')
        || lower_path.contains("%2e%2e")
        || lower_path.contains("%5c")
        || lower_path.contains("%2f")
        || path.split('/').any(|seg| seg == "..")
    {
        return false;
    }
    let rest = path
        .strip_prefix("/Iajahaua/EIGHT/releases/download/")
        .or_else(|| path.strip_prefix("/Iajahaua/BYNGE-Android/releases/download/"));
    let Some(rest) = rest else {
        return false;
    };
    let mut parts = rest.split('/');
    let (Some(tag), Some(file), None) = (parts.next(), parts.next(), parts.next()) else {
        return false;
    };
    !tag.is_empty() && !file.is_empty()
}

/// Validates static API-free update manifest and Atom feed URLs against exact EIGHT repos
/// (with transitional `BYNGE-Android` support until the remote rename completes).
pub fn is_trusted_eight_update_feed_url(raw: &str) -> bool {
    let Ok(parsed) = reqwest::Url::parse(raw.trim()) else {
        return false;
    };
    if parsed.scheme() != "https" || !parsed.username().is_empty() || parsed.password().is_some() {
        return false;
    }
    if parsed.port().is_some() && parsed.port() != Some(443) {
        return false;
    }
    let Some(host) = parsed.host_str() else {
        return false;
    };
    let path = parsed.path();
    let lower_path = path.to_ascii_lowercase();
    if path.contains('\\') || lower_path.contains("%2e%2e") || path.split('/').any(|s| s == "..") {
        return false;
    }
    if host.eq_ignore_ascii_case("raw.githubusercontent.com") {
        return path == "/Iajahaua/EIGHT/main/updates/windows.json"
            || path == "/Iajahaua/BYNGE-Android/main/updates/windows.json";
    }
    if host.eq_ignore_ascii_case("github.com") {
        return path == "/Iajahaua/EIGHT/releases.atom"
            || path == "/Iajahaua/BYNGE-Android/releases.atom";
    }
    false
}

/// Validates GitHub release asset CDN redirect targets. Only allow these on redirect hops
/// originating from a URL already approved by `is_trusted_eight_release_url`.
pub fn is_trusted_github_asset_cdn(raw: &str) -> bool {
    let Ok(parsed) = reqwest::Url::parse(raw.trim()) else {
        return false;
    };
    if parsed.scheme() != "https" {
        return false;
    }
    if !parsed.username().is_empty() || parsed.password().is_some() {
        return false;
    }
    if parsed.port().is_some() && parsed.port() != Some(443) {
        return false;
    }
    let Some(host) = parsed.host_str() else {
        return false;
    };
    host.eq_ignore_ascii_case("objects.githubusercontent.com")
        || host.eq_ignore_ascii_case("release-assets.githubusercontent.com")
}
