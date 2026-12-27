use super::url_guard::{
    is_allowed_loopback_proxy_url,
    is_trusted_eight_release_url,
    is_trusted_github_asset_cdn,
    validate_playback_url,
    validate_public_http_url,
};

#[test]
fn rejects_non_public_ips_spoofed_loopback_and_bad_schemes() {
    let rejected = [
        "",
        "http://127.0.0.1.evil.com/v.mp4",
        "http://127.0.0.1.evil.com:45678/proxy",
        "http://[::ffff:127.0.0.1]/secret",
        "http://[::ffff:7f00:1]/secret",
        "http://[::1]/",
        "http://[::]/",
        "http://[fc00::1]/",
        "http://[fd12:3456::1]/",
        "http://[fe80::1]/",
        "http://169.254.169.254/latest/meta-data/",
        "http://10.0.0.1/internal",
        "http://172.16.0.1/internal",
        "http://192.168.1.1/router",
        "http://0.0.0.0/",
        "http://0.1.2.3/",
        "http://127.0.0.1:8080/admin",
        "http://localhost:8080/admin",
        "http://localhost./admin",
        "http://sub.localhost/admin",
        "http://printer.local/status",
        "http://intranet/secret",
        "file:///etc/passwd",
        "edl://test",
        "av://test",
        "javascript:alert(1)",
        "ftp://example.com/file.mp4",
    ];

    for raw in rejected {
        assert!(
            validate_public_http_url(raw).is_err(),
            "expected validate_public_http_url to reject {raw}"
        );
    }

    assert!(validate_public_http_url("https://example.com/v.mp4").is_ok());
    assert!(validate_public_http_url("http://example.com/v.mp4").is_ok());
    assert!(validate_public_http_url("https://93.184.216.34.example.com/v.mp4").is_ok());
    assert!(validate_public_http_url("http://172.15.0.1/v.mp4").is_ok());
    assert!(validate_public_http_url("http://172.32.0.1/v.mp4").is_ok());
}

#[test]
fn validates_playback_url_exact_loopback_port_only() {
    let port = 45678u16;
    assert!(validate_playback_url("https://example.com/v.mp4", port).is_ok());
    assert!(validate_playback_url("http://127.0.0.1:45678/proxy?token=abc", port).is_ok());
    assert!(validate_playback_url("http://localhost:45678/torrent/0/0?token=abc", port).is_ok());

    assert!(validate_playback_url("http://127.0.0.1:45679/proxy?token=abc", port).is_err());
    assert!(validate_playback_url("http://127.0.0.1:45678/proxy?token=abc", 0).is_err());
    assert!(validate_playback_url("https://127.0.0.1:45678/proxy?token=abc", port).is_err());
    assert!(validate_playback_url("http://127.0.0.2:45678/proxy?token=abc", port).is_err());
    assert!(validate_playback_url("http://127.0.0.1.evil.com:45678/proxy", port).is_err());
    assert!(validate_playback_url("http://user:pass@127.0.0.1:45678/proxy", port).is_err());
    assert!(validate_playback_url("file:///etc/passwd", port).is_err());
    assert!(validate_playback_url("edl://test", port).is_err());

    let spoofed_lh = reqwest::Url::parse("http://localhost.evil.com:45678/proxy").unwrap();
    assert!(!is_allowed_loopback_proxy_url(&spoofed_lh, port));
    let spoofed_ip = reqwest::Url::parse("http://127.0.0.1.evil.com:45678/proxy").unwrap();
    assert!(!is_allowed_loopback_proxy_url(&spoofed_ip, port));
}

#[test]
fn validates_exact_release_repos_and_asset_cdn_separately() {
    assert!(is_trusted_eight_release_url(
        "https://github.com/Iajahaua/EIGHT/releases/download/win-v2.0.0/EIGHT-Setup-win-v2.0.0-x64.exe"
    ));
    assert!(is_trusted_eight_release_url(
        "https://github.com/Iajahaua/BYNGE-Android/releases/download/win-v1.2.0/BYNGE-Setup-win-v1.2.0-x64.exe"
    ));
    assert!(!is_trusted_eight_release_url(
        "https://github.com/attacker/repo/releases/download/win-v9.9.9/evil.exe"
    ));
    assert!(!is_trusted_eight_release_url(
        "http://github.com/Iajahaua/EIGHT/releases/download/win-v2.0.0/EIGHT-Setup.exe"
    ));
    assert!(!is_trusted_eight_release_url(
        "https://github.com/Iajahaua/EIGHT/releases/download/win-v2.0.0/../../attacker/evil.exe"
    ));
    assert!(!is_trusted_eight_release_url(
        "https://github.com/Iajahaua/EIGHT/releases/download/win-v2.0.0/%2e%2e/evil.exe"
    ));
    assert!(!is_trusted_eight_release_url(
        "https://github.com/Iajahaua/EIGHT/releases/download/win-v2.0.0/"
    ));
    assert!(!is_trusted_eight_release_url(
        "https://objects.githubusercontent.com/github-production-release-asset/12345"
    ));
    assert!(is_trusted_github_asset_cdn(
        "https://objects.githubusercontent.com/github-production-release-asset/12345"
    ));
    assert!(is_trusted_github_asset_cdn(
        "https://release-assets.githubusercontent.com/github-production-release-asset/12345"
    ));
    assert!(!is_trusted_github_asset_cdn(
        "http://objects.githubusercontent.com/github-production-release-asset/12345"
    ));
    assert!(!is_trusted_github_asset_cdn("https://evil.example/asset.exe"));
}
