use super::{
    derive_sha256sums_url,
    is_trusted_github_release_url,
    is_windows_remote_newer,
    lookup_sha256_in_sums,
    parse_releases_atom,
    parse_static_windows_manifest,
    parse_windows_releases,
};

#[test]
fn filters_strictly_win_v_releases_skips_prereleases_and_validates_url() {
    assert!(!is_windows_remote_newer("1.0.0", "v1.0.99"));
    assert!(is_windows_remote_newer("1.0.0", "win-v1.0.1"));
    assert!(is_windows_remote_newer("1.9.0", "win-v1.10.0"));
    assert!(!is_windows_remote_newer("1.10.0", "win-v1.9.0"));
    assert!(!is_windows_remote_newer("1.0.2", "win-v1.0.1"));

    assert!(is_trusted_github_release_url(
        "https://github.com/Iajahaua/EIGHT/releases/download/win-v2.0.0/EIGHT-Setup-win-v2.0.0-x64.exe"
    ));
    assert!(is_trusted_github_release_url(
        "https://github.com/Iajahaua/BYNGE-Android/releases/download/win-v1.0.2/BYNGE-Setup.exe"
    ));
    assert!(!is_trusted_github_release_url(
        "https://github.com/attacker/repo/releases/download/win-v9.9.9/evil.exe"
    ));
    assert!(!is_trusted_github_release_url("https://evil.example/payload.exe"));
    assert!(!is_trusted_github_release_url("http://github.com/insecure.exe"));
    assert!(!is_trusted_github_release_url(
        "https://objects.githubusercontent.com/github-production-release-asset/123"
    ));

    let raw = r#"[
        {
            "tag_name": "v1.0.99",
            "draft": false,
            "prerelease": false,
            "name": "Android APK",
            "assets": [{"name": "BYNGE-v1.0.99.apk", "browser_download_url": "https://github.com/Iajahaua/BYNGE-Android/releases/download/v1.0.99/BYNGE-v1.0.99.apk", "size": 500}]
        },
        {
            "tag_name": "win-v1.0.3-rc1",
            "draft": false,
            "prerelease": true,
            "name": "Prerelease",
            "assets": [{"name": "BYNGE-Setup.exe", "browser_download_url": "https://github.com/Iajahaua/BYNGE-Android/releases/download/win-v1.0.3-rc1/BYNGE-Setup.exe", "size": 200}]
        },
        {
            "tag_name": "win-v1.0.2",
            "draft": false,
            "prerelease": false,
            "name": "BYNGE Windows Desktop win-v1.0.2",
            "body": "Notes",
            "published_at": "2026-12-13T12:00:00Z",
            "assets": [
                {"name": "BYNGE-Portable-win-v1.0.2-x64.zip", "browser_download_url": "https://github.com/Iajahaua/BYNGE-Android/releases/download/win-v1.0.2/BYNGE-Portable-win-v1.0.2-x64.zip", "size": 100},
                {"name": "BYNGE-Setup-win-v1.0.2-x64.exe", "browser_download_url": "https://github.com/Iajahaua/BYNGE-Android/releases/download/win-v1.0.2/BYNGE-Setup-win-v1.0.2-x64.exe", "size": 200}
            ]
        }
    ]"#;

    let info = parse_windows_releases(raw, "1.0.0").expect("should pick win-v1.0.2");
    assert_eq!(info.tag_name, "win-v1.0.2");
    assert!(info.has_update);
    assert_eq!(
        info.installer_url.as_deref(),
        Some("https://github.com/Iajahaua/BYNGE-Android/releases/download/win-v1.0.2/BYNGE-Setup-win-v1.0.2-x64.exe")
    );
    assert_eq!(info.installer_size_bytes, 200);
}

#[test]
fn sorts_win_v_releases_by_semver_descending() {
    let raw = r#"[
        {
            "tag_name": "win-v1.2.0",
            "draft": false,
            "prerelease": false,
            "name": "Old",
            "assets": [{"name": "BYNGE-Setup-win-v1.2.0-x64.exe", "browser_download_url": "https://github.com/Iajahaua/BYNGE-Android/releases/download/win-v1.2.0/BYNGE-Setup-win-v1.2.0-x64.exe", "size": 10}]
        },
        {
            "tag_name": "win-v1.10.0",
            "draft": false,
            "prerelease": false,
            "name": "Newest",
            "assets": [{"name": "EIGHT-Setup-win-v1.10.0-x64.exe", "browser_download_url": "https://github.com/Iajahaua/EIGHT/releases/download/win-v1.10.0/EIGHT-Setup-win-v1.10.0-x64.exe", "size": 30}]
        },
        {
            "tag_name": "win-v1.9.0",
            "draft": false,
            "prerelease": false,
            "name": "Middle",
            "assets": [{"name": "BYNGE-Setup-win-v1.9.0-x64.exe", "browser_download_url": "https://github.com/Iajahaua/BYNGE-Android/releases/download/win-v1.9.0/BYNGE-Setup-win-v1.9.0-x64.exe", "size": 20}]
        }
    ]"#;

    let info = parse_windows_releases(raw, "1.2.0").expect("should pick win-v1.10.0");
    assert_eq!(info.tag_name, "win-v1.10.0");
    assert!(info.has_update);
    assert_eq!(info.installer_size_bytes, 30);
}

#[test]
fn derives_sha256sums_url_and_matches_checksum_entries() {
    let installer = "https://github.com/Iajahaua/EIGHT/releases/download/win-v1.10.0/EIGHT-Setup-win-v1.10.0-x64.exe";
    let (sums_url, filename) = derive_sha256sums_url(installer).expect("valid sums url");
    assert_eq!(
        sums_url,
        "https://github.com/Iajahaua/EIGHT/releases/download/win-v1.10.0/SHA256SUMS.txt"
    );
    assert_eq!(filename, "EIGHT-Setup-win-v1.10.0-x64.exe");
    assert!(derive_sha256sums_url("https://github.com/attacker/repo/releases/download/win-v1.0.0/a.exe").is_err());

    let digest = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    let sums = format!(
        "# comment\r\n{}  EIGHT-Portable-win-v1.10.0-x64.zip\r\n{}  *{}\r\nnot-a-hash  broken.exe\r\n",
        "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        digest.to_ascii_uppercase(),
        filename
    );
    assert_eq!(lookup_sha256_in_sums(&sums, &filename).as_deref(), Some(digest));
    assert_eq!(lookup_sha256_in_sums(&sums, "missing.exe"), None);
    assert_eq!(lookup_sha256_in_sums(&sums, "broken.exe"), None);
}

#[test]
fn parses_api_free_static_manifest_and_releases_atom() {
    let manifest = r#"{
        "platform": "windows",
        "tagName": "win-v2.1.0",
        "versionName": "2.1.0",
        "releaseTitle": "EIGHT Desktop v2.1.0",
        "publishedAt": "2026-12-28T00:00:00Z",
        "downloadUrl": "https://github.com/Iajahaua/EIGHT/releases/download/win-v2.1.0/EIGHT-Setup-win-v2.1.0-x64.exe",
        "sizeBytes": 42000000,
        "summary": "Performance & reliability release.",
        "changes": {
            "added": ["API-free instant updater"],
            "fixed": ["Subtitle persistence race"]
        }
    }"#;
    let info = parse_static_windows_manifest(manifest, "2.0.0").expect("manifest parsed");
    assert!(info.has_update);
    assert_eq!(info.tag_name, "win-v2.1.0");
    assert!(info.changelog.contains("### What's New"));
    assert!(info.changelog.contains("API-free instant updater"));
    assert!(info.changelog.contains("### Fixed"));

    // Reject untrusted downloadUrl
    let evil = manifest.replace("github.com/Iajahaua/EIGHT", "evil.example/repo");
    assert!(parse_static_windows_manifest(&evil, "2.0.0").is_none());

    // Atom feed fallback ignores Android v* tags and selects highest win-v*
    let atom = r#"<feed>
        <entry>
            <id>tag:github.com,2008:Repository/1/v9.9.9</id>
            <title>Android v9.9.9</title>
            <updated>2026-12-29T00:00:00Z</updated>
            <content>&lt;p&gt;Android only&lt;/p&gt;</content>
        </entry>
        <entry>
            <id>tag:github.com,2008:Repository/1/win-v2.0.5</id>
            <title>EIGHT Windows win-v2.0.5</title>
            <updated>2026-12-28T10:00:00Z</updated>
            <content>&lt;p&gt;Fixed player startup &amp;amp; audio sync.&lt;/p&gt;</content>
        </entry>
    </feed>"#;
    let from_atom = parse_releases_atom(atom, "Iajahaua/EIGHT", "2.0.0").expect("atom parsed");
    assert_eq!(from_atom.tag_name, "win-v2.0.5");
    assert!(from_atom.has_update);
    assert!(from_atom.changelog.contains("Fixed player startup & audio sync."));
}
