use std::collections::HashMap;
use rusqlite::{params, Connection, OptionalExtension, Result};
use super::models::{
    PlaybackHistoryEntry, PlaylistEntry, PlaylistItemEntry, PlaylistWithItems, WatchlistEntry,
};

pub fn build_history_id(
    provider: Option<&str>,
    media_id: &str,
    season_number: Option<i64>,
    episode_number: Option<i64>,
    profile_id: &str,
) -> String {
    let clean_prov = provider
        .map(|s| s.trim())
        .filter(|s| !s.is_empty())
        .unwrap_or("default")
        .to_lowercase();
    match (season_number, episode_number) {
        (Some(s), Some(e)) => format!("{profile_id}::{clean_prov}::{media_id}_s{s}_e{e}"),
        _ => format!("{profile_id}::{clean_prov}::{media_id}"),
    }
}

pub fn upsert_watchlist(conn: &Connection, entry: &WatchlistEntry) -> Result<()> {
    conn.execute(
        r#"
        INSERT INTO watchlist (
            media_id, profile_id, title, poster_url, backdrop_url, media_type,
            rating, year, status, added_timestamp, is_dirty, is_deleted, client_updated_at_ms
        ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)
        ON CONFLICT(media_id, profile_id) DO UPDATE SET
            title = excluded.title,
            poster_url = excluded.poster_url,
            backdrop_url = excluded.backdrop_url,
            media_type = excluded.media_type,
            rating = excluded.rating,
            year = excluded.year,
            status = excluded.status,
            added_timestamp = excluded.added_timestamp,
            is_dirty = excluded.is_dirty,
            is_deleted = excluded.is_deleted,
            client_updated_at_ms = excluded.client_updated_at_ms
        "#,
        params![
            entry.media_id,
            entry.profile_id,
            entry.title,
            entry.poster_url,
            entry.backdrop_url,
            entry.media_type,
            entry.rating,
            entry.year,
            entry.status,
            entry.added_timestamp,
            entry.is_dirty as i32,
            entry.is_deleted as i32,
            entry.client_updated_at_ms,
        ],
    )?;
    Ok(())
}

pub fn get_watchlist(conn: &Connection, profile_id: &str) -> Result<Vec<WatchlistEntry>> {
    let mut stmt = conn.prepare(
        r#"
        SELECT media_id, profile_id, title, poster_url, backdrop_url, media_type,
               rating, year, status, added_timestamp, is_dirty, is_deleted, client_updated_at_ms
        FROM watchlist
        WHERE profile_id = ?1 AND is_deleted = 0
        ORDER BY added_timestamp DESC
        "#,
    )?;
    let rows = stmt.query_map(params![profile_id], |r| {
        Ok(WatchlistEntry {
            media_id: r.get(0)?,
            profile_id: r.get(1)?,
            title: r.get(2)?,
            poster_url: r.get(3)?,
            backdrop_url: r.get(4)?,
            media_type: r.get(5)?,
            rating: r.get(6)?,
            year: r.get(7)?,
            status: r.get(8)?,
            added_timestamp: r.get(9)?,
            is_dirty: r.get::<_, i32>(10)? != 0,
            is_deleted: r.get::<_, i32>(11)? != 0,
            client_updated_at_ms: r.get(12)?,
        })
    })?;
    rows.collect()
}

fn current_time_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn invalid_input(msg: impl Into<String>) -> rusqlite::Error {
    rusqlite::Error::ToSqlConversionFailure(Box::new(std::io::Error::new(
        std::io::ErrorKind::InvalidInput,
        msg.into(),
    )))
}

fn validate_history_entry(entry: &PlaybackHistoryEntry) -> Result<()> {
    let profile_id = entry.profile_id.trim();
    if profile_id.is_empty() || profile_id != entry.profile_id {
        return Err(invalid_input("Playback history profile_id must be non-empty"));
    }
    let media_id = entry.media_id.trim();
    if media_id.is_empty() {
        return Err(invalid_input("Playback history media_id must be non-empty"));
    }
    if entry.id.trim().is_empty() {
        return Err(invalid_input("Playback history id must be non-empty"));
    }

    let mut parts = entry.id.splitn(3, "::");
    let id_profile = parts.next().unwrap_or("");
    let id_provider = parts.next().unwrap_or("");
    let id_media_part = parts.next().unwrap_or("");
    let expected_media_part = match (entry.season_number, entry.episode_number) {
        (Some(s), Some(e)) => format!("{}_s{}_e{}", entry.media_id, s, e),
        _ => entry.media_id.clone(),
    };
    if id_profile != entry.profile_id
        || id_provider.trim().is_empty()
        || id_media_part != expected_media_part.as_str()
    {
        return Err(invalid_input(
            "Playback history id must match '<profile_id>::<provider>::<media_id>[_s<season>_e<episode>]'",
        ));
    }
    Ok(())
}

fn verify_playlist_ownership(
    conn: &Connection,
    playlist_id: &str,
    expected_profile_id: Option<&str>,
) -> Result<()> {
    if playlist_id.trim().is_empty() {
        return Err(invalid_input("Playlist id must be non-empty"));
    }
    let owner_profile_id: String = conn
        .query_row(
            "SELECT profile_id FROM playlists WHERE id = ?1",
            params![playlist_id],
            |r| r.get(0),
        )
        .optional()?
        .ok_or_else(|| invalid_input("Playlist not found"))?;

    if owner_profile_id.trim().is_empty() {
        return Err(invalid_input("Playlist owner profile_id is invalid"));
    }

    if let Some(expected) = expected_profile_id {
        if expected.trim().is_empty() || owner_profile_id.as_str() != expected {
            return Err(invalid_input("Playlist belongs to a different profile"));
        }
    } else if let Some(active_profile_id) = conn
        .query_row(
            "SELECT id FROM profiles WHERE is_active = 1 LIMIT 1",
            [],
            |r| r.get::<_, String>(0),
        )
        .optional()?
    {
        if owner_profile_id != active_profile_id {
            return Err(invalid_input("Playlist belongs to a different profile"));
        }
    }
    Ok(())
}

pub fn remove_watchlist(conn: &Connection, media_id: &str, profile_id: &str) -> Result<()> {
    let now_ms = current_time_ms();
    conn.execute(
        "UPDATE watchlist SET is_deleted = 1, is_dirty = 1, client_updated_at_ms = ?3 WHERE media_id = ?1 AND profile_id = ?2",
        params![media_id, profile_id, now_ms],
    )?;
    Ok(())
}

pub fn upsert_history(conn: &Connection, entry: &PlaybackHistoryEntry) -> Result<()> {
    validate_history_entry(entry)?;
    conn.execute(
        r#"
        INSERT INTO playback_history (
            id, media_id, title, episode_title, season_number, episode_number,
            poster_url, backdrop_url, current_position_ms, duration_ms,
            last_watched_timestamp, is_completed, provider, media_type, episode_data,
            is_dismissed_from_continue_watching, profile_id, is_dirty, is_deleted, client_updated_at_ms
        ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18, ?19, ?20)
        ON CONFLICT(id) DO UPDATE SET
            title = excluded.title,
            episode_title = excluded.episode_title,
            poster_url = excluded.poster_url,
            backdrop_url = excluded.backdrop_url,
            current_position_ms = excluded.current_position_ms,
            duration_ms = excluded.duration_ms,
            last_watched_timestamp = excluded.last_watched_timestamp,
            is_completed = excluded.is_completed,
            provider = excluded.provider,
            media_type = excluded.media_type,
            episode_data = excluded.episode_data,
            is_dismissed_from_continue_watching = excluded.is_dismissed_from_continue_watching,
            is_dirty = excluded.is_dirty,
            is_deleted = excluded.is_deleted,
            client_updated_at_ms = excluded.client_updated_at_ms
        WHERE playback_history.profile_id = excluded.profile_id
        "#,
        params![
            entry.id,
            entry.media_id,
            entry.title,
            entry.episode_title,
            entry.season_number,
            entry.episode_number,
            entry.poster_url,
            entry.backdrop_url,
            entry.current_position_ms,
            entry.duration_ms,
            entry.last_watched_timestamp,
            entry.is_completed as i32,
            entry.provider,
            entry.media_type,
            entry.episode_data,
            entry.is_dismissed_from_continue_watching as i32,
            entry.profile_id,
            entry.is_dirty as i32,
            entry.is_deleted as i32,
            entry.client_updated_at_ms,
        ],
    )?;
    Ok(())
}

pub fn get_all_history(conn: &Connection, profile_id: &str) -> Result<Vec<PlaybackHistoryEntry>> {
    let mut stmt = conn.prepare(
        r#"
        SELECT id, media_id, title, episode_title, season_number, episode_number,
               poster_url, backdrop_url, current_position_ms, duration_ms,
               last_watched_timestamp, is_completed, provider, media_type, episode_data,
               is_dismissed_from_continue_watching, profile_id, is_dirty, is_deleted, client_updated_at_ms
        FROM playback_history
        WHERE profile_id = ?1 AND is_deleted = 0
        ORDER BY last_watched_timestamp DESC
        "#,
    )?;
    let rows = stmt.query_map(params![profile_id], |r| {
        Ok(PlaybackHistoryEntry {
            id: r.get(0)?,
            media_id: r.get(1)?,
            title: r.get(2)?,
            episode_title: r.get(3)?,
            season_number: r.get(4)?,
            episode_number: r.get(5)?,
            poster_url: r.get(6)?,
            backdrop_url: r.get(7)?,
            current_position_ms: r.get(8)?,
            duration_ms: r.get(9)?,
            last_watched_timestamp: r.get(10)?,
            is_completed: r.get::<_, i32>(11)? != 0,
            provider: r.get(12)?,
            media_type: r.get(13)?,
            episode_data: r.get(14)?,
            is_dismissed_from_continue_watching: r.get::<_, i32>(15)? != 0,
            profile_id: r.get(16)?,
            is_dirty: r.get::<_, i32>(17)? != 0,
            is_deleted: r.get::<_, i32>(18)? != 0,
            client_updated_at_ms: r.get(19)?,
        })
    })?;
    rows.collect()
}

pub fn get_continue_watching(conn: &Connection, profile_id: &str) -> Result<Vec<PlaybackHistoryEntry>> {
    let mut stmt = conn.prepare(
        r#"
        SELECT id, media_id, title, episode_title, season_number, episode_number,
               poster_url, backdrop_url, current_position_ms, duration_ms,
               last_watched_timestamp, is_completed, provider, media_type, episode_data,
               is_dismissed_from_continue_watching, profile_id, is_dirty, is_deleted, client_updated_at_ms
        FROM playback_history
        WHERE profile_id = ?1 AND is_deleted = 0 AND is_dismissed_from_continue_watching = 0
        ORDER BY last_watched_timestamp DESC
        LIMIT 40
        "#,
    )?;
    let rows = stmt.query_map(params![profile_id], |r| {
        Ok(PlaybackHistoryEntry {
            id: r.get(0)?,
            media_id: r.get(1)?,
            title: r.get(2)?,
            episode_title: r.get(3)?,
            season_number: r.get(4)?,
            episode_number: r.get(5)?,
            poster_url: r.get(6)?,
            backdrop_url: r.get(7)?,
            current_position_ms: r.get(8)?,
            duration_ms: r.get(9)?,
            last_watched_timestamp: r.get(10)?,
            is_completed: r.get::<_, i32>(11)? != 0,
            provider: r.get(12)?,
            media_type: r.get(13)?,
            episode_data: r.get(14)?,
            is_dismissed_from_continue_watching: r.get::<_, i32>(15)? != 0,
            profile_id: r.get(16)?,
            is_dirty: r.get::<_, i32>(17)? != 0,
            is_deleted: r.get::<_, i32>(18)? != 0,
            client_updated_at_ms: r.get(19)?,
        })
    })?;
    rows.collect()
}

pub fn set_preference(
    conn: &Connection,
    key: &str,
    profile_id: &str,
    value_type: &str,
    value_raw: &str,
) -> Result<()> {
    conn.execute(
        r#"
        INSERT INTO preferences (pref_key, profile_id, value_type, value_raw)
        VALUES (?1, ?2, ?3, ?4)
        ON CONFLICT(pref_key, profile_id) DO UPDATE SET
            value_type = excluded.value_type,
            value_raw = excluded.value_raw
        "#,
        params![key, profile_id, value_type, value_raw],
    )?;
    Ok(())
}

pub fn get_preference(
    conn: &Connection,
    key: &str,
    profile_id: &str,
) -> Result<Option<(String, String)>> {
    conn.query_row(
        "SELECT value_type, value_raw FROM preferences WHERE pref_key = ?1 AND profile_id = ?2",
        params![key, profile_id],
        |r| Ok((r.get(0)?, r.get(1)?)),
    )
    .optional()
}

pub fn get_all_preferences(
    conn: &Connection,
    profile_id: &str,
) -> Result<HashMap<String, (String, String)>> {
    let mut stmt = conn.prepare(
        "SELECT pref_key, value_type, value_raw FROM preferences WHERE profile_id = ?1",
    )?;
    let rows = stmt.query_map(params![profile_id], |r| {
        Ok((r.get::<_, String>(0)?, (r.get::<_, String>(1)?, r.get::<_, String>(2)?)))
    })?;
    let mut out = HashMap::new();
    for item in rows {
        let (k, v) = item?;
        out.insert(k, v);
    }
    Ok(out)
}

pub fn upsert_playlist(conn: &Connection, p: &PlaylistEntry) -> Result<()> {
    if p.id.trim().is_empty() || p.profile_id.trim().is_empty() {
        return Err(invalid_input("Playlist id and profile_id must be non-empty"));
    }
    let existing_owner: Option<String> = conn
        .query_row(
            "SELECT profile_id FROM playlists WHERE id = ?1",
            params![p.id],
            |r| r.get(0),
        )
        .optional()?;
    if let Some(owner) = existing_owner {
        if owner != p.profile_id {
            return Err(invalid_input("Playlist belongs to a different profile"));
        }
    }

    let safe_color = match p.color_token.trim().to_ascii_lowercase().as_str() {
        "slate" | "indigo" | "violet" | "rose" | "amber" | "emerald" | "sky" | "teal" => {
            p.color_token.trim().to_ascii_lowercase()
        }
        _ => "slate".to_string(),
    };
    conn.execute(
        r#"
        INSERT INTO playlists (id, profile_id, name, description, color_token, created_at_ms, updated_at_ms)
        VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)
        ON CONFLICT(id) DO UPDATE SET
            name = excluded.name,
            description = excluded.description,
            color_token = excluded.color_token,
            updated_at_ms = excluded.updated_at_ms
        WHERE playlists.profile_id = excluded.profile_id
        "#,
        params![p.id, p.profile_id, p.name, p.description, safe_color, p.created_at_ms, p.updated_at_ms],
    )?;
    Ok(())
}

pub fn add_playlist_item(conn: &Connection, item: &PlaylistItemEntry) -> Result<()> {
    if item.media_id.trim().is_empty() {
        return Err(invalid_input("Playlist item media_id must be non-empty"));
    }
    verify_playlist_ownership(conn, &item.playlist_id, None)?;
    conn.execute(
        r#"
        INSERT INTO playlist_items
            (playlist_id, media_id, title, poster_url, media_type, year, position_order, added_at_ms)
        VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)
        ON CONFLICT(playlist_id, media_id) DO UPDATE SET
            title = excluded.title,
            poster_url = excluded.poster_url,
            media_type = excluded.media_type,
            year = excluded.year,
            position_order = excluded.position_order,
            added_at_ms = excluded.added_at_ms
        "#,
        params![
            item.playlist_id,
            item.media_id,
            item.title,
            item.poster_url,
            item.media_type,
            item.year,
            item.position_order,
            item.added_at_ms
        ],
    )?;
    Ok(())
}

pub fn remove_playlist_item(conn: &Connection, playlist_id: &str, media_id: &str) -> Result<()> {
    if media_id.trim().is_empty() {
        return Err(invalid_input("Playlist item media_id must be non-empty"));
    }
    verify_playlist_ownership(conn, playlist_id, None)?;
    conn.execute(
        "DELETE FROM playlist_items WHERE playlist_id = ?1 AND media_id = ?2",
        params![playlist_id, media_id],
    )?;
    Ok(())
}

pub fn delete_playlist(conn: &Connection, playlist_id: &str, profile_id: &str) -> Result<()> {
    conn.execute(
        "DELETE FROM playlists WHERE id = ?1 AND profile_id = ?2",
        params![playlist_id, profile_id],
    )?;
    Ok(())
}

pub fn get_playlists_with_items(conn: &Connection, profile_id: &str) -> Result<Vec<PlaylistWithItems>> {
    let mut stmt = conn.prepare(
        "SELECT id, profile_id, name, description, color_token, created_at_ms, updated_at_ms
         FROM playlists WHERE profile_id = ?1 ORDER BY updated_at_ms DESC",
    )?;
    let pls = stmt
        .query_map(params![profile_id], |r| {
            Ok(PlaylistWithItems {
                id: r.get(0)?,
                profile_id: r.get(1)?,
                name: r.get(2)?,
                description: r.get(3)?,
                color_token: r.get(4)?,
                created_at_ms: r.get(5)?,
                updated_at_ms: r.get(6)?,
                items: Vec::new(),
            })
        })?
        .collect::<Result<Vec<_>>>()?;

    let mut item_stmt = conn.prepare(
        "SELECT playlist_id, media_id, title, poster_url, media_type, year, position_order, added_at_ms
         FROM playlist_items WHERE playlist_id = ?1 ORDER BY position_order ASC, added_at_ms DESC",
    )?;
    let mut out = Vec::with_capacity(pls.len());
    for mut pl in pls {
        let rows = item_stmt.query_map(params![pl.id], |r| {
            Ok(PlaylistItemEntry {
                playlist_id: r.get(0)?,
                media_id: r.get(1)?,
                title: r.get(2)?,
                poster_url: r.get(3)?,
                media_type: r.get(4)?,
                year: r.get(5)?,
                position_order: r.get(6)?,
                added_at_ms: r.get(7)?,
            })
        })?;
        pl.items = rows.collect::<Result<Vec<_>>>()?;
        out.push(pl);
    }
    Ok(out)
}
