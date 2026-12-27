use rusqlite::{Connection, Result};

pub const BASELINE_SCHEMA_VERSION: i64 = 1;
pub const CURRENT_SCHEMA_VERSION: i64 = 2;

pub fn apply_migrations(conn: &Connection) -> Result<()> {
    conn.execute_batch(
        r#"
        PRAGMA journal_mode = WAL;
        PRAGMA foreign_keys = ON;
        PRAGMA synchronous = NORMAL;
        PRAGMA busy_timeout = 5000;
        "#,
    )?;

    let current_version: i64 = conn.query_row("PRAGMA user_version", [], |r| r.get(0))?;
    if current_version < BASELINE_SCHEMA_VERSION {
        conn.execute_batch(
            r#"
        CREATE TABLE IF NOT EXISTS watchlist (
            media_id TEXT NOT NULL,
            profile_id TEXT NOT NULL DEFAULT 'default_user',
            title TEXT NOT NULL,
            poster_url TEXT,
            backdrop_url TEXT,
            media_type TEXT NOT NULL,
            rating REAL,
            year INTEGER,
            status TEXT NOT NULL DEFAULT 'TO_BE_WATCHED',
            added_timestamp INTEGER NOT NULL,
            is_dirty INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            client_updated_at_ms INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY (media_id, profile_id)
        );
        CREATE INDEX IF NOT EXISTS idx_watchlist_profile_added
            ON watchlist(profile_id, added_timestamp DESC);

        CREATE TABLE IF NOT EXISTS playback_history (
            id TEXT PRIMARY KEY,
            media_id TEXT NOT NULL,
            title TEXT NOT NULL,
            episode_title TEXT,
            season_number INTEGER,
            episode_number INTEGER,
            poster_url TEXT,
            backdrop_url TEXT,
            current_position_ms INTEGER NOT NULL DEFAULT 0,
            duration_ms INTEGER NOT NULL DEFAULT 0,
            last_watched_timestamp INTEGER NOT NULL,
            is_completed INTEGER NOT NULL DEFAULT 0,
            provider TEXT,
            media_type TEXT,
            episode_data TEXT,
            is_dismissed_from_continue_watching INTEGER NOT NULL DEFAULT 0,
            profile_id TEXT NOT NULL DEFAULT 'default_user',
            is_dirty INTEGER NOT NULL DEFAULT 1,
            is_deleted INTEGER NOT NULL DEFAULT 0,
            client_updated_at_ms INTEGER NOT NULL DEFAULT 0
        );
        CREATE INDEX IF NOT EXISTS idx_history_profile_watched
            ON playback_history(profile_id, last_watched_timestamp DESC);

        CREATE TABLE IF NOT EXISTS top_ten (
            id TEXT PRIMARY KEY,
            category TEXT NOT NULL,
            rank_index INTEGER NOT NULL,
            payload_json TEXT NOT NULL,
            updated_at_ms INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS download_auth_context (
            download_id TEXT PRIMARY KEY,
            url TEXT NOT NULL,
            headers_json TEXT NOT NULL DEFAULT '{}',
            cookies TEXT,
            updated_at_ms INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS downloads (
            id TEXT PRIMARY KEY,
            profile_id TEXT NOT NULL DEFAULT 'default_user',
            media_id TEXT NOT NULL,
            title TEXT NOT NULL,
            episode_label TEXT,
            poster_url TEXT,
            source_url TEXT NOT NULL,
            local_path TEXT NOT NULL,
            total_bytes INTEGER NOT NULL DEFAULT 0,
            downloaded_bytes INTEGER NOT NULL DEFAULT 0,
            status TEXT NOT NULL DEFAULT 'QUEUED',
            error_message TEXT,
            created_at_ms INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS profiles (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            profile_type TEXT NOT NULL DEFAULT 'ADMIN',
            avatar_id TEXT NOT NULL DEFAULT 'default1',
            pin_hash TEXT,
            created_at_ms INTEGER NOT NULL,
            is_active INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE IF NOT EXISTS preferences (
            pref_key TEXT NOT NULL,
            profile_id TEXT NOT NULL DEFAULT 'global',
            value_type TEXT NOT NULL,
            value_raw TEXT NOT NULL,
            PRIMARY KEY (pref_key, profile_id)
        );

        CREATE TABLE IF NOT EXISTS playlists (
            id TEXT PRIMARY KEY,
            profile_id TEXT NOT NULL DEFAULT 'default_user',
            name TEXT NOT NULL,
            description TEXT,
            created_at_ms INTEGER NOT NULL,
            updated_at_ms INTEGER NOT NULL
        );

        CREATE TABLE IF NOT EXISTS playlist_items (
            playlist_id TEXT NOT NULL,
            media_id TEXT NOT NULL,
            title TEXT NOT NULL,
            poster_url TEXT,
            media_type TEXT NOT NULL,
            year INTEGER,
            position_order INTEGER NOT NULL DEFAULT 0,
            added_at_ms INTEGER NOT NULL,
            PRIMARY KEY (playlist_id, media_id),
            FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
        );

        CREATE TABLE IF NOT EXISTS installed_plugins (
            id TEXT PRIMARY KEY,
            repository_url TEXT NOT NULL DEFAULT '',
            repo_id TEXT NOT NULL DEFAULT 'local',
            name TEXT NOT NULL,
            description TEXT NOT NULL DEFAULT '',
            version TEXT NOT NULL DEFAULT '1.0.0',
            filename TEXT NOT NULL DEFAULT '',
            supported_types_json TEXT NOT NULL DEFAULT '["movie","tv"]',
            enabled INTEGER NOT NULL DEFAULT 1,
            has_settings INTEGER NOT NULL DEFAULT 0,
            logo TEXT,
            code TEXT NOT NULL DEFAULT '',
            updated_at_ms INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE IF NOT EXISTS plugin_kv (
            scraper_id TEXT NOT NULL,
            kv_key TEXT NOT NULL,
            kv_value TEXT NOT NULL,
            PRIMARY KEY (scraper_id, kv_key)
        );

        PRAGMA user_version = 1;
        "#,
        )?;
    }

    let version_after_v1: i64 = conn.query_row("PRAGMA user_version", [], |r| r.get(0))?;
    if version_after_v1 < CURRENT_SCHEMA_VERSION {
        conn.execute_batch(
            r#"
        CREATE TABLE IF NOT EXISTS reminders (
            id TEXT PRIMARY KEY,
            profile_id TEXT NOT NULL,
            media_id TEXT NOT NULL,
            tmdb_id INTEGER,
            media_type TEXT NOT NULL,
            title TEXT NOT NULL,
            poster_url TEXT,
            backdrop_url TEXT,
            release_date_iso TEXT,
            next_episode_label TEXT,
            created_at_ms INTEGER NOT NULL,
            last_checked_ms INTEGER NOT NULL DEFAULT 0
        );
        CREATE INDEX IF NOT EXISTS idx_reminders_profile_date
            ON reminders(profile_id, release_date_iso ASC);
        "#,
        )?;
        let has_color_token: bool = conn
            .prepare("PRAGMA table_info(playlists)")?
            .query_map([], |r| r.get::<_, String>(1))?
            .filter_map(|res| res.ok())
            .any(|col| col == "color_token");
        if !has_color_token {
            conn.execute(
                "ALTER TABLE playlists ADD COLUMN color_token TEXT NOT NULL DEFAULT 'slate'",
                [],
            )?;
        }
        conn.execute_batch("PRAGMA user_version = 2;")?;
    }
    Ok(())
}
