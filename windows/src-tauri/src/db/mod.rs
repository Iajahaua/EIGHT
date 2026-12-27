use std::path::Path;
use std::sync::{Arc, Mutex};
use rusqlite::{Connection, Result};
use tauri::State;

pub mod dao;
pub mod migrations;
pub mod models;

#[cfg(test)]
mod tests;

#[derive(Clone)]
pub struct DbPool {
    pub conn: Arc<Mutex<Connection>>,
}

impl DbPool {
    pub fn open(db_path: &Path) -> Result<Self> {
        if let Some(parent) = db_path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let conn = Connection::open(db_path)?;
        migrations::apply_migrations(&conn)?;
        Ok(Self {
            conn: Arc::new(Mutex::new(conn)),
        })
    }

    pub fn open_in_memory() -> Result<Self> {
        let conn = Connection::open_in_memory()?;
        migrations::apply_migrations(&conn)?;
        Ok(Self {
            conn: Arc::new(Mutex::new(conn)),
        })
    }
}

#[tauri::command]
pub fn db_upsert_watchlist(db: State<'_, DbPool>, entry: models::WatchlistEntry) -> std::result::Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::upsert_watchlist(&conn, &entry).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_get_watchlist(db: State<'_, DbPool>, profile_id: String) -> std::result::Result<Vec<models::WatchlistEntry>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::get_watchlist(&conn, &profile_id).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_remove_watchlist(db: State<'_, DbPool>, media_id: String, profile_id: String) -> std::result::Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::remove_watchlist(&conn, &media_id, &profile_id).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_upsert_history(db: State<'_, DbPool>, entry: models::PlaybackHistoryEntry) -> std::result::Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::upsert_history(&conn, &entry).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_get_continue_watching(db: State<'_, DbPool>, profile_id: String) -> std::result::Result<Vec<models::PlaybackHistoryEntry>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::get_continue_watching(&conn, &profile_id).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_set_preference(
    db: State<'_, DbPool>,
    key: String,
    profile_id: String,
    value_type: String,
    value_raw: String,
) -> std::result::Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::set_preference(&conn, &key, &profile_id, &value_type, &value_raw).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_get_all_preferences(
    db: State<'_, DbPool>,
    profile_id: String,
) -> std::result::Result<std::collections::HashMap<String, (String, String)>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::get_all_preferences(&conn, &profile_id).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_get_playlists(
    db: State<'_, DbPool>,
    profile_id: String,
) -> std::result::Result<Vec<models::PlaylistWithItems>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::get_playlists_with_items(&conn, &profile_id).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_upsert_playlist(db: State<'_, DbPool>, playlist: models::PlaylistEntry) -> std::result::Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::upsert_playlist(&conn, &playlist).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_delete_playlist(
    db: State<'_, DbPool>,
    playlist_id: String,
    profile_id: String,
) -> std::result::Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::delete_playlist(&conn, &playlist_id, &profile_id).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_add_playlist_item(
    db: State<'_, DbPool>,
    item: models::PlaylistItemEntry,
) -> std::result::Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::add_playlist_item(&conn, &item).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn db_remove_playlist_item(
    db: State<'_, DbPool>,
    playlist_id: String,
    media_id: String,
) -> std::result::Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    dao::remove_playlist_item(&conn, &playlist_id, &media_id).map_err(|e| e.to_string())
}
