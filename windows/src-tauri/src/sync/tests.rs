use super::{backup, oauth_webview, simkl};
use crate::db::{dao, DbPool};

#[test]
fn oauth_callback_parser_extracts_code_and_state() {
    let parsed = oauth_webview::parse_oauth_callback_url(
        "Euthopiar://auth/simkl?code=auth_99&state=st_1",
        "Euthopiar://auth/",
    )
    .expect("parsed");
    assert_eq!(parsed.code, "auth_99");
    assert_eq!(parsed.state.as_deref(), Some("st_1"));

    let (verifier, challenge, state) = simkl::create_pkce_challenge();
    assert!(verifier.len() >= 32);
    let url = simkl::build_authorize_url("client123", &challenge, &state);
    assert!(url.contains("Euthopiar%3A%2F%2Fauth%2Fsimkl"));
}

#[test]
fn backup_strips_snake_and_camelcase_secrets_and_roundtrips_android_schema() {
    let db = DbPool::open_in_memory().unwrap();
    {
        let conn = db.conn.lock().unwrap();
        dao::set_preference(&conn, "glass_style", "global", "STRING", "liquid").unwrap();
        dao::set_preference(&conn, "trakt_access_token", "global", "STRING", "secret_val").unwrap();
        dao::set_preference(&conn, "debridApiKey", "global", "STRING", "rd_camel_secret").unwrap();
        dao::set_preference(&conn, "customTmdbApiKey", "global", "STRING", "tmdb_camel_secret").unwrap();
        dao::set_preference(&conn, "trakt_scrobble_enabled", "global", "BOOLEAN", "true").unwrap();
        dao::set_preference(&conn, "debrid_enabled", "global", "BOOLEAN", "true").unwrap();
    }

    let exported = backup::build_backup_json(&db).unwrap();
    let json: serde_json::Value = serde_json::from_str(&exported).unwrap();
    assert_eq!(json["app"], "EIGHT");
    assert_eq!(json["schemaVersion"], 4);
    assert_eq!(json["version"], 4);
    assert_eq!(json["appVersion"], env!("CARGO_PKG_VERSION"));
    assert!(json.get("profiles").is_some());
    assert!(json.get("savedContent").is_some());
    assert!(json.get("playbackHistory").is_some());
    assert!(json.get("playlists").is_some());
    assert!(json.get("reminders").is_some());
    assert_eq!(json["preferences"]["glass_style"], "liquid");
    assert!(json["preferences"].get("trakt_access_token").is_none());
    assert!(json["preferences"].get("debridApiKey").is_none());
    assert!(json["preferences"].get("customTmdbApiKey").is_none());
    assert_eq!(json["preferences"]["trakt_scrobble_enabled"], false);
    assert_eq!(json["preferences"]["debrid_enabled"], false);
    assert!(backup::is_sensitive_key("pinHash"));
    assert!(backup::is_sensitive_key("cookie"));
    assert!(backup::is_sensitive_key("bearerToken"));

    // Legacy Euthopiar v3 remains valid while empty {} and unknown apps are rejected.
    assert!(backup::inspect_backup_bytes(br#"{"app":"Euthopiar","version":3,"preferences":{}}"#).is_valid);
    assert!(!backup::inspect_backup_bytes(br#"{}"#).is_valid);
    assert!(!backup::inspect_backup_bytes(br#"{"app":"OtherApp","preferences":{}}"#).is_valid);
    assert!(!backup::inspect_backup_bytes(b"PK\x03\x04badzip").is_valid);
    assert!(!backup::inspect_backup_bytes(b"[1,2,3]").is_valid);
    assert!(!backup::inspect_backup_bytes(b"123").is_valid);
    let too_big = vec![b' '; backup::MAX_BACKUP_SIZE_BYTES + 1];
    assert!(!backup::inspect_backup_bytes(&too_big).is_valid);
}
