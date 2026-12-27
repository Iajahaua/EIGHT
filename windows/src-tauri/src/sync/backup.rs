use serde::{Deserialize, Serialize};
use serde_json::{Map, Value};
use std::path::Path;
use crate::db::{dao, DbPool};

pub const BACKUP_VERSION: u32 = 4;
pub const MAX_BACKUP_SIZE_BYTES: usize = 15 * 1024 * 1024;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BackupSummary {
    pub exported_at: i64,
    pub preferences_count: usize,
    pub profiles_count: usize,
    pub saved_content_count: usize,
    pub history_count: usize,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BackupInspectionResult {
    pub is_valid: bool,
    pub summary: Option<BackupSummary>,
    pub error_message: Option<String>,
}

/// Matches both snake_case and camelCase secrets, PINs, cookies, and bearer credentials.
pub fn is_sensitive_key(key: &str) -> bool {
    let lower = key.to_lowercase();
    lower.contains("token")
        || lower.contains("secret")
        || lower.contains("api_key")
        || lower.contains("apikey")
        || lower.contains("code_verifier")
        || lower.contains("codeverifier")
        || lower.contains("password")
        || lower.contains("pin_hash")
        || lower.contains("pinhash")
        || lower == "pin"
        || lower.contains("cookie")
        || lower.contains("bearer")
        || lower.contains("authorization")
}

pub fn build_backup_json(db: &DbPool) -> Result<String, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let prefs_map = dao::get_all_preferences(&conn, "global").map_err(|e| e.to_string())?;

    let mut json_prefs = Map::new();
    for (k, (vtype, vraw)) in prefs_map {
        if is_sensitive_key(&k) || k == "trakt_username" || k == "traktUsername" {
            continue;
        }
        if k == "trakt_scrobble_enabled" || k == "traktScrobbleEnabled" {
            json_prefs.insert("trakt_scrobble_enabled".into(), Value::Bool(false));
            continue;
        }
        if k == "simkl_scrobble_enabled" || k == "simklScrobbleEnabled" {
            json_prefs.insert("simkl_scrobble_enabled".into(), Value::Bool(false));
            continue;
        }
        if k == "debrid_enabled" || k == "debridEnabled" {
            json_prefs.insert("debrid_enabled".into(), Value::Bool(false));
            continue;
        }
        let val = match vtype.as_str() {
            "BOOLEAN" => Value::Bool(vraw == "true"),
            "INT" | "LONG" => vraw.parse::<i64>().map(Value::from).unwrap_or(Value::String(vraw)),
            _ => Value::String(vraw),
        };
        json_prefs.insert(k, val);
    }

    // Export all profiles (strictly omitting pin_hash)
    let mut prof_stmt = conn
        .prepare("SELECT id, name, profile_type, avatar_id, created_at_ms, is_active FROM profiles ORDER BY created_at_ms ASC")
        .map_err(|e| e.to_string())?;
    let profiles: Vec<(String, String, String, String, i64, bool)> = prof_stmt
        .query_map([], |r| {
            Ok((
                r.get(0)?,
                r.get(1)?,
                r.get(2)?,
                r.get(3)?,
                r.get(4)?,
                r.get::<_, i32>(5)? != 0,
            ))
        })
        .map_err(|e| e.to_string())?
        .collect::<rusqlite::Result<Vec<_>>>()
        .map_err(|e| e.to_string())?;

    let active_profile_id = profiles
        .iter()
        .find(|p| p.5)
        .or_else(|| profiles.first())
        .map(|p| p.0.clone())
        .unwrap_or_else(|| "default_user".to_string());

    let profile_ids: Vec<String> = if profiles.is_empty() {
        vec!["default_user".to_string()]
    } else {
        profiles.iter().map(|p| p.0.clone()).collect()
    };

    let json_profiles: Vec<Value> = profiles
        .iter()
        .map(|(id, name, ptype, avatar, created_ms, _)| {
            serde_json::json!({
                "id": id,
                "name": name,
                "profileType": ptype,
                "avatarId": avatar,
                "createdAtMs": created_ms,
            })
        })
        .collect();

    let mut all_watchlist = Vec::new();
    let mut all_history = Vec::new();
    let mut all_playlists = Vec::new();
    let mut all_reminders = Vec::new();
    let today = crate::reminders::today_iso_utc();
    for pid in &profile_ids {
        all_watchlist.extend(dao::get_watchlist(&conn, pid).map_err(|e| e.to_string())?);
        all_history.extend(dao::get_all_history(&conn, pid).map_err(|e| e.to_string())?);
        all_playlists.extend(dao::get_playlists_with_items(&conn, pid).map_err(|e| e.to_string())?);
        all_reminders.extend(
            crate::reminders::list_reminders_conn(&conn, pid, &today).map_err(|e| e.to_string())?,
        );
    }

    let now = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);

    // Backup v4 contract (app: "EIGHT", schemaVersion: 4, version: 4 for legacy v1-v3 readers)
    let root = serde_json::json!({
        "app": "EIGHT",
        "schemaVersion": BACKUP_VERSION,
        "version": BACKUP_VERSION,
        "exportedAt": now,
        "deviceModel": "EIGHT-Windows",
        "appVersion": env!("CARGO_PKG_VERSION"),
        "activeProfileId": active_profile_id,
        "profiles": json_profiles,
        "preferences": json_prefs,
        "savedContent": all_watchlist,
        "playbackHistory": all_history,
        "playlists": all_playlists,
        "reminders": all_reminders,
    });
    serde_json::to_string_pretty(&root).map_err(|e| e.to_string())
}

pub fn inspect_backup_bytes(bytes: &[u8]) -> BackupInspectionResult {
    if bytes.len() > MAX_BACKUP_SIZE_BYTES {
        return BackupInspectionResult {
            is_valid: false,
            summary: None,
            error_message: Some("Backup file exceeds 15 MB ceiling".into()),
        };
    }
    if bytes.starts_with(b"PK\x03\x04") {
        return BackupInspectionResult {
            is_valid: false,
            summary: None,
            error_message: Some("Invalid JSON syntax: ZIP archive is not supported".into()),
        };
    }
    let Ok(text) = std::str::from_utf8(bytes) else {
        return BackupInspectionResult {
            is_valid: false,
            summary: None,
            error_message: Some("Invalid UTF-8 JSON file".into()),
        };
    };
    let Ok(root) = serde_json::from_str::<Value>(text) else {
        return BackupInspectionResult {
            is_valid: false,
            summary: None,
            error_message: Some("Invalid JSON syntax".into()),
        };
    };
    let Some(obj) = root.as_object() else {
        return BackupInspectionResult {
            is_valid: false,
            summary: None,
            error_message: Some("Backup root must be a JSON object".into()),
        };
    };
    if let Some(app_val) = obj.get("app").and_then(|v| v.as_str()) {
        if !matches!(app_val, "EIGHT" | "Euthopiar" | "BYNGE") {
            return BackupInspectionResult {
                is_valid: false,
                summary: None,
                error_message: Some(format!("Unsupported backup app identifier: {app_val}")),
            };
        }
    }
    let has_known_section = [
        "app",
        "preferences",
        "profiles",
        "savedContent",
        "watchlist",
        "playbackHistory",
        "history",
        "playlists",
        "reminders",
        "addons",
        "repositories",
    ]
    .iter()
    .any(|k| obj.contains_key(*k));
    if obj.is_empty() || !has_known_section {
        return BackupInspectionResult {
            is_valid: false,
            summary: None,
            error_message: Some("Backup file is empty or missing recognized EIGHT/Euthopiar sections".into()),
        };
    }

    let prefs_count = root.get("preferences").and_then(|p| p.as_object()).map(|o| o.len()).unwrap_or(0);
    let profiles_count = root.get("profiles").and_then(|p| p.as_array()).map(|a| a.len()).unwrap_or(0);
    let saved_count = root
        .get("savedContent")
        .or_else(|| root.get("watchlist"))
        .and_then(|w| w.as_array())
        .map(|a| a.len())
        .unwrap_or(0);
    let history_count = root
        .get("playbackHistory")
        .or_else(|| root.get("history"))
        .and_then(|h| h.as_array())
        .map(|a| a.len())
        .unwrap_or(0);

    BackupInspectionResult {
        is_valid: true,
        summary: Some(BackupSummary {
            exported_at: root.get("exportedAt").and_then(|e| e.as_i64()).unwrap_or(0),
            preferences_count: prefs_count,
            profiles_count,
            saved_content_count: saved_count,
            history_count,
        }),
        error_message: None,
    }
}

pub fn import_backup_file(db: &DbPool, path: &Path) -> Result<BackupSummary, String> {
    let meta = std::fs::metadata(path).map_err(|e| e.to_string())?;
    if meta.len() as usize > MAX_BACKUP_SIZE_BYTES {
        return Err("Backup exceeds 15 MB ceiling".into());
    }
    let bytes = std::fs::read(path).map_err(|e| e.to_string())?;
    let inspected = inspect_backup_bytes(&bytes);
    if !inspected.is_valid {
        return Err(inspected.error_message.unwrap_or_else(|| "Invalid backup".into()));
    }
    let root: Value = serde_json::from_slice(&bytes).map_err(|e| e.to_string())?;
    let mut conn = db.conn.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;

    if let Some(prefs) = root.get("preferences").and_then(|p| p.as_object()) {
        for (k, v) in prefs {
            if is_sensitive_key(k) {
                continue;
            }
            let (vtype, vraw) = if matches!(
                k.as_str(),
                "trakt_scrobble_enabled"
                    | "traktScrobbleEnabled"
                    | "simkl_scrobble_enabled"
                    | "simklScrobbleEnabled"
                    | "debrid_enabled"
                    | "debridEnabled"
            ) {
                ("BOOLEAN", "false".to_string())
            } else {
                match v {
                    Value::Bool(b) => ("BOOLEAN", b.to_string()),
                    Value::Number(n) => {
                        if n.is_i64() || n.is_u64() {
                            ("INT", n.to_string())
                        } else {
                            ("FLOAT", n.to_string())
                        }
                    }
                    Value::String(s) => ("STRING", s.clone()),
                    _ => ("STRING", v.to_string()),
                }
            };
            dao::set_preference(&tx, k, "global", vtype, &vraw).map_err(|e| e.to_string())?;
        }
    }

    if let Some(profs) = root.get("profiles").and_then(|p| p.as_array()) {
        for item in profs {
            let Some(pid) = item.get("id").and_then(|v| v.as_str()).filter(|s| !s.trim().is_empty()) else {
                continue;
            };
            let name = item.get("name").and_then(|v| v.as_str()).unwrap_or("Profile");
            let raw_type = item.get("profileType").and_then(|v| v.as_str()).unwrap_or("STANDARD");
            let ptype = match raw_type.to_ascii_uppercase().as_str() {
                "ADMIN" | "STANDARD" | "KIDS" | "GUEST" => raw_type.to_ascii_uppercase(),
                _ => "STANDARD".to_string(),
            };
            let avatar = item.get("avatarId").and_then(|v| v.as_str()).unwrap_or("default1");
            let created = item.get("createdAtMs").and_then(|v| v.as_i64()).unwrap_or(0);
            // Never import PIN hashes from backups.
            tx.execute(
                "INSERT OR IGNORE INTO profiles (id, name, profile_type, avatar_id, pin_hash, created_at_ms, is_active) VALUES (?1, ?2, ?3, ?4, NULL, ?5, 0)",
                rusqlite::params![pid, name, ptype, avatar, created],
            )
            .map_err(|e| e.to_string())?;
        }
    }

    if let Some(addons) = root.get("addons").and_then(|a| a.as_array()) {
        let urls: Vec<String> = addons
            .iter()
            .filter_map(|item| {
                let enabled = item.get("enabled").and_then(|v| v.as_bool()).unwrap_or(true);
                if !enabled {
                    return None;
                }
                item.get("manifestUrl")
                    .or_else(|| item.get("url"))
                    .and_then(|u| u.as_str())
                    .map(|s| s.trim().to_string())
                    .filter(|s| !s.is_empty())
            })
            .collect();
        if !urls.is_empty() {
            if let Ok(serialized) = serde_json::to_string(&urls) {
                dao::set_preference(&tx, "stremioAddonUrls", "global", "STRING", &serialized)
                    .map_err(|e| e.to_string())?;
            }
        }
    }

    if let Some(repos) = root.get("repositories").and_then(|r| r.as_array()) {
        let repo_urls: Vec<String> = repos
            .iter()
            .filter_map(|u| u.as_str().map(|s| s.trim().to_string()))
            .filter(|s| !s.is_empty())
            .collect();
        if !repo_urls.is_empty() {
            if let Ok(serialized) = serde_json::to_string(&repo_urls) {
                dao::set_preference(&tx, "repository_urls", "global", "STRING", &serialized)
                    .map_err(|e| e.to_string())?;
            }
        }
    }

    if let Some(wl) = root.get("savedContent").or_else(|| root.get("watchlist")).and_then(|w| w.as_array()) {
        for item in wl {
            if let Ok(entry) = serde_json::from_value(item.clone()) {
                dao::upsert_watchlist(&tx, &entry).map_err(|e| e.to_string())?;
            }
        }
    }
    if let Some(hist) = root.get("playbackHistory").or_else(|| root.get("history")).and_then(|h| h.as_array()) {
        for item in hist {
            if let Ok(entry) = serde_json::from_value(item.clone()) {
                dao::upsert_history(&tx, &entry).map_err(|e| e.to_string())?;
            }
        }
    }

    if let Some(playlists) = root.get("playlists").and_then(|p| p.as_array()) {
        for item in playlists {
            if let Ok(pl) = serde_json::from_value::<crate::db::models::PlaylistWithItems>(item.clone()) {
                let meta = crate::db::models::PlaylistEntry {
                    id: pl.id.clone(),
                    profile_id: pl.profile_id.clone(),
                    name: pl.name.clone(),
                    description: pl.description.clone(),
                    color_token: pl.color_token.clone(),
                    created_at_ms: pl.created_at_ms,
                    updated_at_ms: pl.updated_at_ms,
                };
                if dao::upsert_playlist(&tx, &meta).is_ok() {
                    for pi in pl.items {
                        if pi.media_id.trim().is_empty() {
                            continue;
                        }
                        tx.execute(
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
                            rusqlite::params![
                                pl.id,
                                pi.media_id,
                                pi.title,
                                pi.poster_url,
                                pi.media_type,
                                pi.year,
                                pi.position_order,
                                pi.added_at_ms
                            ],
                        )
                        .map_err(|e| e.to_string())?;
                    }
                }
            }
        }
    }

    if let Some(rems) = root.get("reminders").and_then(|r| r.as_array()) {
        for item in rems {
            if let Ok(rem) = serde_json::from_value::<crate::reminders::ReminderEntry>(item.clone()) {
                if rem.profile_id.trim().is_empty() || rem.media_id.trim().is_empty() {
                    continue;
                }
                let rem_id = crate::reminders::build_reminder_id(
                    &rem.profile_id,
                    &rem.media_type,
                    &rem.media_id,
                );
                tx.execute(
                    r#"
                    INSERT INTO reminders (
                        id, profile_id, media_id, tmdb_id, media_type, title,
                        poster_url, backdrop_url, release_date_iso, next_episode_label,
                        created_at_ms, last_checked_ms
                    ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12)
                    ON CONFLICT(id) DO UPDATE SET
                        title = excluded.title,
                        poster_url = excluded.poster_url,
                        backdrop_url = excluded.backdrop_url,
                        release_date_iso = excluded.release_date_iso,
                        next_episode_label = excluded.next_episode_label,
                        last_checked_ms = excluded.last_checked_ms
                    "#,
                    rusqlite::params![
                        rem_id,
                        rem.profile_id.trim(),
                        rem.media_id.trim(),
                        rem.tmdb_id,
                        rem.media_type.trim().to_ascii_uppercase(),
                        rem.title.trim(),
                        rem.poster_url,
                        rem.backdrop_url,
                        rem.release_date_iso,
                        rem.next_episode_label,
                        rem.created_at_ms,
                        rem.last_checked_ms
                    ],
                )
                .map_err(|e| e.to_string())?;
            }
        }
    }

    tx.commit().map_err(|e| e.to_string())?;
    inspected
        .summary
        .ok_or_else(|| "Missing backup summary after import".to_string())
}
