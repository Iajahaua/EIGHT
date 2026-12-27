use rusqlite::params;
use super::{
    dao,
    models::{PlaybackHistoryEntry, PlaylistEntry, PlaylistItemEntry, WatchlistEntry},
    DbPool,
};

fn sample_watchlist(media_id: &str, profile_id: &str, title: &str) -> WatchlistEntry {
    WatchlistEntry {
        media_id: media_id.into(),
        profile_id: profile_id.into(),
        title: title.into(),
        poster_url: None,
        backdrop_url: None,
        media_type: "MOVIE".into(),
        rating: Some(8.4),
        year: Some(1999),
        status: "TO_BE_WATCHED".into(),
        added_timestamp: 1000,
        is_dirty: true,
        is_deleted: false,
        client_updated_at_ms: 1000,
    }
}

fn sample_history(id: &str, media_id: &str, profile_id: &str) -> PlaybackHistoryEntry {
    PlaybackHistoryEntry {
        id: id.into(),
        media_id: media_id.into(),
        title: "Sample Title".into(),
        episode_title: None,
        season_number: None,
        episode_number: None,
        poster_url: None,
        backdrop_url: None,
        current_position_ms: 5000,
        duration_ms: 100_000,
        last_watched_timestamp: 2000,
        is_completed: false,
        provider: Some("default".into()),
        media_type: Some("MOVIE".into()),
        episode_data: None,
        is_dismissed_from_continue_watching: false,
        profile_id: profile_id.into(),
        is_dirty: true,
        is_deleted: false,
        client_updated_at_ms: 2000,
    }
}

#[test]
fn history_id_matches_android_contract() {
    assert_eq!(
        dao::build_history_id(Some("Netflix"), "tmdb:123", Some(1), Some(4), "default_user"),
        "default_user::netflix::tmdb:123_s1_e4"
    );
    assert_eq!(
        dao::build_history_id(None, "tmdb:999", None, None, "default_user"),
        "default_user::default::tmdb:999"
    );
}

#[test]
fn migrations_enable_foreign_keys_and_set_user_version() {
    let pool = DbPool::open_in_memory().expect("in-memory db");
    let conn = pool.conn.lock().unwrap();
    let fk: i64 = conn.query_row("PRAGMA foreign_keys", [], |r| r.get(0)).unwrap();
    let uv: i64 = conn.query_row("PRAGMA user_version", [], |r| r.get(0)).unwrap();
    assert_eq!(fk, 1);
    assert!(uv >= 1);
}

#[test]
fn sqlite_watchlist_crud_and_prefs_work() {
    let pool = DbPool::open_in_memory().expect("in-memory db");
    let conn = pool.conn.lock().unwrap();

    dao::upsert_watchlist(&conn, &sample_watchlist("tmdb:550", "default_user", "Fight Club")).unwrap();

    let items = dao::get_watchlist(&conn, "default_user").unwrap();
    assert_eq!(items.len(), 1);
    assert_eq!(items[0].title, "Fight Club");

    dao::set_preference(&conn, "accent", "global", "STRING", "gold").unwrap();
    assert_eq!(
        dao::get_preference(&conn, "accent", "global").unwrap(),
        Some(("STRING".into(), "gold".into()))
    );

    dao::remove_watchlist(&conn, "tmdb:550", "default_user").unwrap();
    assert!(dao::get_watchlist(&conn, "default_user").unwrap().is_empty());
}

#[test]
fn remove_watchlist_writes_tombstone_excludes_from_get_and_scopes_profile() {
    let pool = DbPool::open_in_memory().expect("in-memory db");
    let conn = pool.conn.lock().unwrap();

    dao::upsert_watchlist(&conn, &sample_watchlist("tmdb:550", "profile_a", "Fight Club")).unwrap();
    dao::upsert_watchlist(&conn, &sample_watchlist("tmdb:550", "profile_b", "Fight Club")).unwrap();

    dao::remove_watchlist(&conn, "tmdb:550", "profile_a").unwrap();

    // Excluded from profile_a active watchlist, intact for profile_b
    assert!(dao::get_watchlist(&conn, "profile_a").unwrap().is_empty());
    let profile_b_items = dao::get_watchlist(&conn, "profile_b").unwrap();
    assert_eq!(profile_b_items.len(), 1);
    assert!(!profile_b_items[0].is_deleted);

    // Tombstone row remains in SQLite with is_deleted = 1, is_dirty = 1, updated timestamp
    let (is_deleted, is_dirty, updated_ms): (i32, i32, i64) = conn
        .query_row(
            "SELECT is_deleted, is_dirty, client_updated_at_ms FROM watchlist WHERE media_id = ?1 AND profile_id = ?2",
            params!["tmdb:550", "profile_a"],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )
        .unwrap();
    assert_eq!(is_deleted, 1);
    assert_eq!(is_dirty, 1);
    assert!(updated_ms > 0);
}

#[test]
fn upsert_history_validates_id_and_profile_scope() {
    let pool = DbPool::open_in_memory().expect("in-memory db");
    let conn = pool.conn.lock().unwrap();

    let valid = sample_history("profile_a::default::tmdb:550", "tmdb:550", "profile_a");
    dao::upsert_history(&conn, &valid).unwrap();
    assert_eq!(dao::get_continue_watching(&conn, "profile_a").unwrap().len(), 1);
    assert!(dao::get_continue_watching(&conn, "profile_b").unwrap().is_empty());

    // Reject empty profile_id
    let empty_profile = sample_history("::default::tmdb:550", "tmdb:550", "");
    assert!(dao::upsert_history(&conn, &empty_profile).is_err());

    // Reject malformed id
    let bad_id = sample_history("arbitrary-row-id", "tmdb:550", "profile_a");
    assert!(dao::upsert_history(&conn, &bad_id).is_err());

    // Reject cross-profile id hijack
    let hijack = sample_history("profile_a::default::tmdb:550", "tmdb:550", "profile_b");
    assert!(dao::upsert_history(&conn, &hijack).is_err());
}

#[test]
fn playlist_operations_enforce_profile_ownership() {
    let pool = DbPool::open_in_memory().expect("in-memory db");
    let conn = pool.conn.lock().unwrap();

    conn.execute(
        "INSERT INTO profiles (id, name, profile_type, avatar_id, pin_hash, created_at_ms, is_active) VALUES (?1, 'A', 'ADMIN', 'default1', NULL, 1, 1)",
        params!["profile_a"],
    )
    .unwrap();
    conn.execute(
        "INSERT INTO profiles (id, name, profile_type, avatar_id, pin_hash, created_at_ms, is_active) VALUES (?1, 'B', 'STANDARD', 'default2', NULL, 2, 0)",
        params!["profile_b"],
    )
    .unwrap();

    dao::upsert_playlist(
        &conn,
        &PlaylistEntry {
            id: "pl_a".into(),
            profile_id: "profile_a".into(),
            name: "Favorites".into(),
            description: None,
            color_token: "indigo".into(),
            created_at_ms: 10,
            updated_at_ms: 10,
        },
    )
    .unwrap();

    // Cross-profile playlist overwrite must fail
    assert!(dao::upsert_playlist(
        &conn,
        &PlaylistEntry {
            id: "pl_a".into(),
            profile_id: "profile_b".into(),
            name: "Hijacked".into(),
            description: None,
            color_token: "rose".into(),
            created_at_ms: 10,
            updated_at_ms: 20,
        },
    )
    .is_err());

    // Active profile (profile_a) can add and remove items on pl_a
    let item = PlaylistItemEntry {
        playlist_id: "pl_a".into(),
        media_id: "tmdb:550".into(),
        title: "Fight Club".into(),
        poster_url: None,
        media_type: "MOVIE".into(),
        year: Some(1999),
        position_order: 0,
        added_at_ms: 15,
    };
    dao::add_playlist_item(&conn, &item).unwrap();

    // Switch active profile to profile_b; mutating profile_a's playlist items must fail
    conn.execute("UPDATE profiles SET is_active = 0", []).unwrap();
    conn.execute("UPDATE profiles SET is_active = 1 WHERE id = ?1", params!["profile_b"]).unwrap();

    assert!(dao::add_playlist_item(&conn, &item).is_err());
    assert!(dao::remove_playlist_item(&conn, "pl_a", "tmdb:550").is_err());
}
