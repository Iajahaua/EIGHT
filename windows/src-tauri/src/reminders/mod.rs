#[cfg(test)]
mod tests;

use rusqlite::{params, Connection, OptionalExtension};
use serde::{Deserialize, Serialize};
use tauri::State;

use crate::catalogs::tmdb;
use crate::db::DbPool;
use crate::net::AppHttpClient;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct ReminderEntry {
    pub id: String,
    pub profile_id: String,
    pub media_id: String,
    pub tmdb_id: Option<i64>,
    pub media_type: String,
    pub title: String,
    pub poster_url: Option<String>,
    pub backdrop_url: Option<String>,
    pub release_date_iso: Option<String>,
    pub next_episode_label: Option<String>,
    pub created_at_ms: i64,
    pub last_checked_ms: i64,
    #[serde(default)]
    pub bucket: String,
}

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ReminderToggleInput {
    pub profile_id: String,
    pub media_id: String,
    pub tmdb_id: Option<i64>,
    pub media_type: String,
    pub title: String,
    pub poster_url: Option<String>,
    pub backdrop_url: Option<String>,
    pub release_date_iso: Option<String>,
    pub next_episode_label: Option<String>,
}

pub fn build_reminder_id(profile_id: &str, media_type: &str, media_id: &str) -> String {
    format!(
        "{}::{}::{}",
        profile_id.trim(),
        media_type.trim().to_ascii_uppercase(),
        media_id.trim()
    )
}

/// Howard Hinnant's civil-from-days algorithm: converts UNIX epoch seconds to (YYYY, MM, DD) UTC.
fn utc_date_from_unix_secs(secs: i64) -> (i64, u32, u32) {
    let z = secs.div_euclid(86_400) + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
    let doe = (z - era * 146_097) as u64;
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe as i64 + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = doy - (153 * mp + 2) / 5 + 1;
    let m = if mp < 10 { mp + 3 } else { mp - 9 };
    let year = if m <= 2 { y + 1 } else { y };
    (year, m as u32, d as u32)
}

pub fn today_iso_utc() -> String {
    let secs = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0);
    let (y, m, d) = utc_date_from_unix_secs(secs);
    format!("{y:04}-{m:02}-{d:02}")
}

fn days_from_iso(iso: &str) -> Option<i64> {
    let mut parts = iso.trim().get(0..10)?.split('-');
    let y: i64 = parts.next()?.parse().ok()?;
    let m: i64 = parts.next()?.parse().ok()?;
    let d: i64 = parts.next()?.parse().ok()?;
    if !(1..=12).contains(&m) || !(1..=31).contains(&d) {
        return None;
    }
    let y_adj = if m <= 2 { y - 1 } else { y };
    let era = if y_adj >= 0 { y_adj } else { y_adj - 399 } / 400;
    let yoe = (y_adj - era * 400) as u64;
    let doy = (153 * (if m > 2 { m - 3 } else { m + 9 }) as u64 + 2) / 5 + d as u64 - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    Some(era * 146_097 + doe as i64 - 719_468)
}

pub fn classify_reminder_bucket(release_date_iso: Option<&str>, today_iso: &str) -> &'static str {
    let Some(date_str) = release_date_iso.map(str::trim).filter(|s| !s.is_empty()) else {
        return "TBA";
    };
    let (Some(target_days), Some(today_days)) = (days_from_iso(date_str), days_from_iso(today_iso))
    else {
        return "TBA";
    };
    let delta = target_days - today_days;
    if delta < 0 {
        "RELEASED"
    } else if delta == 0 {
        "TODAY"
    } else if delta <= 7 {
        "THIS_WEEK"
    } else {
        "UPCOMING"
    }
}

pub fn toggle_reminder_conn(
    conn: &Connection,
    input: &ReminderToggleInput,
    now_ms: i64,
) -> rusqlite::Result<bool> {
    let id = build_reminder_id(&input.profile_id, &input.media_type, &input.media_id);
    let exists: Option<String> = conn
        .query_row("SELECT id FROM reminders WHERE id = ?1", params![id], |r| r.get(0))
        .optional()?;
    if exists.is_some() {
        conn.execute("DELETE FROM reminders WHERE id = ?1", params![id])?;
        Ok(false)
    } else {
        let clean_date = input
            .release_date_iso
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        conn.execute(
            r#"
            INSERT INTO reminders (
                id, profile_id, media_id, tmdb_id, media_type, title,
                poster_url, backdrop_url, release_date_iso, next_episode_label,
                created_at_ms, last_checked_ms
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, 0)
            "#,
            params![
                id,
                input.profile_id.trim(),
                input.media_id.trim(),
                input.tmdb_id,
                input.media_type.trim().to_ascii_uppercase(),
                input.title.trim(),
                input.poster_url,
                input.backdrop_url,
                clean_date,
                input.next_episode_label,
                now_ms,
            ],
        )?;
        Ok(true)
    }
}

pub fn list_reminders_conn(
    conn: &Connection,
    profile_id: &str,
    today_iso: &str,
) -> rusqlite::Result<Vec<ReminderEntry>> {
    let mut stmt = conn.prepare(
        r#"
        SELECT id, profile_id, media_id, tmdb_id, media_type, title,
               poster_url, backdrop_url, release_date_iso, next_episode_label,
               created_at_ms, last_checked_ms
        FROM reminders
        WHERE profile_id = ?1
        "#,
    )?;
    let mut items = stmt
        .query_map(params![profile_id.trim()], |r| {
            let release_date_iso: Option<String> = r.get(8)?;
            let bucket = classify_reminder_bucket(release_date_iso.as_deref(), today_iso).to_string();
            Ok(ReminderEntry {
                id: r.get(0)?,
                profile_id: r.get(1)?,
                media_id: r.get(2)?,
                tmdb_id: r.get(3)?,
                media_type: r.get(4)?,
                title: r.get(5)?,
                poster_url: r.get(6)?,
                backdrop_url: r.get(7)?,
                release_date_iso,
                next_episode_label: r.get(9)?,
                created_at_ms: r.get(10)?,
                last_checked_ms: r.get(11)?,
                bucket,
            })
        })?
        .collect::<rusqlite::Result<Vec<_>>>()?;

    items.sort_by(|a, b| {
        let rank = |bkt: &str| match bkt {
            "TODAY" => 0,
            "THIS_WEEK" => 1,
            "UPCOMING" => 2,
            "TBA" => 3,
            _ => 4,
        };
        rank(&a.bucket)
            .cmp(&rank(&b.bucket))
            .then_with(|| a.release_date_iso.as_deref().unwrap_or("9999-99-99").cmp(b.release_date_iso.as_deref().unwrap_or("9999-99-99")))
            .then_with(|| b.created_at_ms.cmp(&a.created_at_ms))
    });
    Ok(items)
}

#[tauri::command]
pub fn reminders_toggle(
    db: State<'_, DbPool>,
    input: ReminderToggleInput,
) -> Result<bool, String> {
    if input.profile_id.trim().is_empty() || input.media_id.trim().is_empty() {
        return Err("profileId and mediaId are required".into());
    }
    let now_ms = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    toggle_reminder_conn(&conn, &input, now_ms).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn reminders_list(
    db: State<'_, DbPool>,
    profile_id: String,
) -> Result<Vec<ReminderEntry>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let today = today_iso_utc();
    list_reminders_conn(&conn, &profile_id, &today).map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn reminders_refresh_dates(
    db: State<'_, DbPool>,
    http: State<'_, AppHttpClient>,
    profile_id: String,
    custom_tmdb_key: Option<String>,
) -> Result<Vec<ReminderEntry>, String> {
    let today = today_iso_utc();
    let existing = {
        let conn = db.conn.lock().map_err(|e| e.to_string())?;
        list_reminders_conn(&conn, &profile_id, &today).map_err(|e| e.to_string())?
    };
    let secrets = crate::built_in_secrets();
    let custom_k = custom_tmdb_key.as_deref().unwrap_or("");
    let now_ms = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);

    let futs = existing.into_iter().filter_map(|entry| {
        let tmdb_id = entry.tmdb_id.filter(|&n| n > 0)?;
        let client = http.client.clone();
        let ck = custom_k.to_string();
        let bk = secrets.tmdb_api_key.clone();
        Some(async move {
            let is_tv = matches!(
                entry.media_type.to_ascii_uppercase().as_str(),
                "TV_SERIES" | "TV" | "SERIES" | "ANIME"
            );
            let kind = if is_tv { "tv" } else { "movie" };
            let url = tmdb::resolve_tmdb_url(&format!("/{kind}/{tmdb_id}?language=en-US"), &ck, &bk);
            let resp = client.get(&url).send().await.ok()?;
            if !resp.status().is_success() {
                return None;
            }
            let json = resp.json::<serde_json::Value>().await.ok()?;
            let (date_opt, ep_label_opt) = if is_tv {
                let air = json
                    .pointer("/next_episode_to_air/air_date")
                    .and_then(|v| v.as_str())
                    .filter(|s| !s.trim().is_empty())
                    .map(String::from);
                let label = json.get("next_episode_to_air").and_then(|ep| {
                    let s = ep.get("season_number")?.as_u64()?;
                    let e = ep.get("episode_number")?.as_u64()?;
                    Some(format!("S{s}E{e}"))
                });
                (air, label)
            } else {
                let rel = json
                    .get("release_date")
                    .and_then(|v| v.as_str())
                    .filter(|s| !s.trim().is_empty())
                    .map(String::from);
                (rel, None)
            };
            Some((entry.id, date_opt, ep_label_opt))
        })
    });

    let updates = futures_util::future::join_all(futs).await;
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    for item in updates.into_iter().flatten() {
        let (id, date_opt, ep_label) = item;
        if date_opt.is_some() || ep_label.is_some() {
            let _ = conn.execute(
                "UPDATE reminders SET release_date_iso = COALESCE(?1, release_date_iso), next_episode_label = COALESCE(?2, next_episode_label), last_checked_ms = ?3 WHERE id = ?4",
                params![date_opt, ep_label, now_ms, id],
            );
        } else {
            let _ = conn.execute(
                "UPDATE reminders SET last_checked_ms = ?1 WHERE id = ?2",
                params![now_ms, id],
            );
        }
    }
    list_reminders_conn(&conn, &profile_id, &today).map_err(|e| e.to_string())
}
