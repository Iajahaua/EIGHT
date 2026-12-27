use pbkdf2::pbkdf2_hmac;
use rand::RngCore;
use rusqlite::{params, Connection};
use sha2::{Digest, Sha256};
use tauri::State;
use crate::db::{models::UserProfile, DbPool};

pub const DEFAULT_PROFILE_ID: &str = "default_user";
const PBKDF2_ROUNDS: u32 = 100_000;
const MIN_PBKDF2_ROUNDS: u32 = 10_000;
const MAX_PBKDF2_ROUNDS: u32 = 600_000;
const ALLOWED_PROFILE_TYPES: &[&str] = &["ADMIN", "STANDARD", "KIDS", "GUEST"];

fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
    if a.len() != b.len() {
        return false;
    }
    a.iter().zip(b.iter()).fold(0u8, |acc, (x, y)| acc | (x ^ y)) == 0
}

fn validate_pin_format(pin: &str) -> Result<(), String> {
    if pin.len() < 4 || pin.len() > 6 || !pin.chars().all(|c| c.is_ascii_digit()) {
        return Err("PIN must be 4 to 6 numeric digits".into());
    }
    Ok(())
}

pub fn normalize_profile_type(profile_type: &str) -> Result<String, String> {
    let normalized = profile_type.trim().to_ascii_uppercase();
    if ALLOWED_PROFILE_TYPES.contains(&normalized.as_str()) {
        Ok(normalized)
    } else {
        Err("Invalid profile type".into())
    }
}

pub fn hash_pin(pin: &str) -> String {
    let mut salt = [0u8; 16];
    rand::thread_rng().fill_bytes(&mut salt);
    let mut out = [0u8; 32];
    pbkdf2_hmac::<Sha256>(pin.as_bytes(), &salt, PBKDF2_ROUNDS, &mut out);
    format!("pbkdf2${}:{}${}", PBKDF2_ROUNDS, hex::encode(salt), hex::encode(out))
}

pub fn verify_pin(pin: &str, stored_hash: &str) -> bool {
    let trimmed = stored_hash.trim();
    if let Some(rest) = trimmed.strip_prefix("pbkdf2$") {
        let mut parts = rest.split('$');
        let Some(rounds_and_salt) = parts.next() else { return false };
        let Some(expected_hex) = parts.next() else { return false };
        if parts.next().is_some() || expected_hex.is_empty() {
            return false;
        }
        let mut rs = rounds_and_salt.split(':');
        let Some(rounds_str) = rs.next() else { return false };
        let Some(salt_hex) = rs.next() else { return false };
        if rs.next().is_some() || salt_hex.is_empty() {
            return false;
        }
        let Ok(rounds) = rounds_str.parse::<u32>() else { return false };
        if !(MIN_PBKDF2_ROUNDS..=MAX_PBKDF2_ROUNDS).contains(&rounds) {
            return false;
        }
        let Ok(salt) = hex::decode(salt_hex) else { return false };
        let Ok(expected) = hex::decode(expected_hex) else { return false };
        if salt.is_empty() || expected.is_empty() {
            return false;
        }

        let mut actual = vec![0u8; expected.len()];
        pbkdf2_hmac::<Sha256>(pin.as_bytes(), &salt, rounds, &mut actual);
        return constant_time_eq(&actual, &expected);
    }
    // Support legacy Android raw SHA-256 hex PIN hashes (64 hex chars) with constant-time compare
    if trimmed.len() == 64 && trimmed.chars().all(|c| c.is_ascii_hexdigit()) {
        let Ok(expected) = hex::decode(trimmed) else { return false };
        if expected.len() != 32 {
            return false;
        }
        let actual = Sha256::digest(pin.as_bytes());
        return constant_time_eq(actual.as_slice(), &expected);
    }
    false
}

pub fn ensure_default_profile(conn: &Connection) -> rusqlite::Result<()> {
    let count: i64 = conn.query_row("SELECT COUNT(*) FROM profiles", [], |r| r.get(0))?;
    if count == 0 {
        let now = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_millis() as i64)
            .unwrap_or(0);
        conn.execute(
            "INSERT INTO profiles (id, name, profile_type, avatar_id, pin_hash, created_at_ms, is_active) VALUES (?1, 'Master', 'ADMIN', 'default1', NULL, ?2, 1)",
            params![DEFAULT_PROFILE_ID, now],
        )?;
    }
    Ok(())
}

fn fetch_profile_pin_hash(db: &DbPool, profile_id: &str) -> Result<Option<Option<String>>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let res: rusqlite::Result<Option<String>> = conn.query_row(
        "SELECT pin_hash FROM profiles WHERE id = ?1",
        params![profile_id],
        |r| r.get(0),
    );
    match res {
        Ok(hash) => Ok(Some(hash)),
        Err(rusqlite::Error::QueryReturnedNoRows) => Ok(None),
        Err(e) => Err(e.to_string()),
    }
}

fn verify_profile_pin_inner(db: &DbPool, profile_id: &str, pin: &str) -> Result<bool, String> {
    match fetch_profile_pin_hash(db, profile_id)? {
        None => Ok(false),
        Some(None) => Ok(true),
        Some(Some(hash)) => Ok(verify_pin(pin, &hash)),
    }
}

fn create_profile_inner(
    db: &DbPool,
    name: &str,
    profile_type: &str,
    avatar_id: &str,
    pin: Option<&str>,
) -> Result<UserProfile, String> {
    let clean_name = name.trim().to_string();
    if clean_name.is_empty() {
        return Err("Profile name cannot be empty".into());
    }
    let clean_type = normalize_profile_type(profile_type)?;
    let clean_pin = pin.map(str::trim).filter(|p| !p.is_empty());
    if let Some(p) = clean_pin {
        validate_pin_format(p)?;
    }
    let id = uuid::Uuid::new_v4().to_string();
    let now = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);
    // Compute PBKDF2 hash outside the DB mutex
    let pin_hash = clean_pin.map(hash_pin);
    let clean_avatar = avatar_id.to_string();

    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "INSERT INTO profiles (id, name, profile_type, avatar_id, pin_hash, created_at_ms, is_active) VALUES (?1, ?2, ?3, ?4, ?5, ?6, 0)",
        params![id, clean_name, clean_type, clean_avatar, pin_hash, now],
    )
    .map_err(|e| e.to_string())?;

    Ok(UserProfile {
        id,
        name: clean_name,
        profile_type: clean_type,
        avatar_id: clean_avatar,
        pin_hash: pin_hash.map(|_| "***".to_string()),
        created_at_ms: now,
        is_active: false,
    })
}

fn switch_profile_inner(
    db: &DbPool,
    profile_id: &str,
    current_pin: Option<&str>,
) -> Result<(), String> {
    let existing_hash = fetch_profile_pin_hash(db, profile_id)?
        .ok_or_else(|| "Profile does not exist".to_string())?;
    if let Some(ref hash) = existing_hash {
        let pin = current_pin
            .map(str::trim)
            .filter(|p| !p.is_empty())
            .ok_or_else(|| "PIN required to switch to this profile".to_string())?;
        // Verify PBKDF2 hash outside the DB mutex
        if !verify_pin(pin, hash) {
            return Err("Invalid PIN".into());
        }
    }

    let mut conn = db.conn.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let current_hash: Option<String> = match tx.query_row(
        "SELECT pin_hash FROM profiles WHERE id = ?1",
        params![profile_id],
        |r| r.get(0),
    ) {
        Ok(h) => h,
        Err(rusqlite::Error::QueryReturnedNoRows) => return Err("Profile does not exist".into()),
        Err(e) => return Err(e.to_string()),
    };
    if current_hash != existing_hash {
        return Err("Profile PIN changed; please retry".into());
    }
    tx.execute("UPDATE profiles SET is_active = 0", [])
        .map_err(|e| e.to_string())?;
    tx.execute(
        "UPDATE profiles SET is_active = 1 WHERE id = ?1",
        params![profile_id],
    )
    .map_err(|e| e.to_string())?;
    tx.commit().map_err(|e| e.to_string())
}

fn update_profile_inner(
    db: &DbPool,
    profile_id: &str,
    name: &str,
    avatar_id: &str,
    pin_action: Option<&str>,
    new_pin: Option<&str>,
    current_pin: Option<&str>,
) -> Result<UserProfile, String> {
    let clean_name = name.trim();
    if clean_name.is_empty() {
        return Err("Profile name cannot be empty".into());
    }
    let existing_hash = fetch_profile_pin_hash(db, profile_id)?
        .ok_or_else(|| "Profile does not exist".to_string())?;

    let pin_update: Option<Option<String>> = match pin_action {
        Some("clear") => {
            if let Some(ref hash) = existing_hash {
                let pin = current_pin
                    .map(str::trim)
                    .filter(|p| !p.is_empty())
                    .ok_or_else(|| "Current PIN is required to remove the PIN".to_string())?;
                if !verify_pin(pin, hash) {
                    return Err("Invalid current PIN".into());
                }
            }
            Some(None)
        }
        Some("set") => {
            if let Some(ref hash) = existing_hash {
                let pin = current_pin
                    .map(str::trim)
                    .filter(|p| !p.is_empty())
                    .ok_or_else(|| "Current PIN is required to change the PIN".to_string())?;
                if !verify_pin(pin, hash) {
                    return Err("Invalid current PIN".into());
                }
            }
            let p = new_pin.map(str::trim).unwrap_or("");
            validate_pin_format(p)?;
            // Compute PBKDF2 hash outside the DB mutex
            Some(Some(hash_pin(p)))
        }
        None | Some("keep") => None,
        Some(other) => return Err(format!("Unsupported pin_action: {other}")),
    };

    let mut conn = db.conn.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    if pin_update.is_some() {
        let current_hash: Option<String> = match tx.query_row(
            "SELECT pin_hash FROM profiles WHERE id = ?1",
            params![profile_id],
            |r| r.get(0),
        ) {
            Ok(h) => h,
            Err(rusqlite::Error::QueryReturnedNoRows) => {
                return Err("Profile does not exist".into());
            }
            Err(e) => return Err(e.to_string()),
        };
        if current_hash != existing_hash {
            return Err("Profile PIN changed; please retry".into());
        }
    }

    match pin_update {
        Some(None) => {
            tx.execute(
                "UPDATE profiles SET name = ?1, avatar_id = ?2, pin_hash = NULL WHERE id = ?3",
                params![clean_name, avatar_id, profile_id],
            )
            .map_err(|e| e.to_string())?;
        }
        Some(Some(hashed)) => {
            tx.execute(
                "UPDATE profiles SET name = ?1, avatar_id = ?2, pin_hash = ?3 WHERE id = ?4",
                params![clean_name, avatar_id, hashed, profile_id],
            )
            .map_err(|e| e.to_string())?;
        }
        None => {
            tx.execute(
                "UPDATE profiles SET name = ?1, avatar_id = ?2 WHERE id = ?3",
                params![clean_name, avatar_id, profile_id],
            )
            .map_err(|e| e.to_string())?;
        }
    }

    let updated = tx
        .query_row(
            "SELECT id, name, profile_type, avatar_id, pin_hash, created_at_ms, is_active FROM profiles WHERE id = ?1",
            params![profile_id],
            |r| {
                Ok(UserProfile {
                    id: r.get(0)?,
                    name: r.get(1)?,
                    profile_type: r.get(2)?,
                    avatar_id: r.get(3)?,
                    pin_hash: r.get::<_, Option<String>>(4)?.map(|_| "***".to_string()),
                    created_at_ms: r.get(5)?,
                    is_active: r.get::<_, i32>(6)? != 0,
                })
            },
        )
        .map_err(|e| e.to_string())?;
    tx.commit().map_err(|e| e.to_string())?;
    Ok(updated)
}

fn delete_profile_inner(
    db: &DbPool,
    profile_id: &str,
    current_pin: Option<&str>,
) -> Result<(), String> {
    if profile_id == DEFAULT_PROFILE_ID {
        return Err("Primary profile cannot be deleted".into());
    }
    let existing_hash = fetch_profile_pin_hash(db, profile_id)?
        .ok_or_else(|| "Profile does not exist".to_string())?;
    if let Some(ref hash) = existing_hash {
        let pin = current_pin
            .map(str::trim)
            .filter(|p| !p.is_empty())
            .ok_or_else(|| "PIN required to delete this profile".to_string())?;
        if !verify_pin(pin, hash) {
            return Err("Invalid PIN".into());
        }
    }

    let mut conn = db.conn.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let (current_hash, is_active_int): (Option<String>, i32) = match tx.query_row(
        "SELECT pin_hash, is_active FROM profiles WHERE id = ?1",
        params![profile_id],
        |r| Ok((r.get(0)?, r.get(1)?)),
    ) {
        Ok(row) => row,
        Err(rusqlite::Error::QueryReturnedNoRows) => return Err("Profile does not exist".into()),
        Err(e) => return Err(e.to_string()),
    };
    if current_hash != existing_hash {
        return Err("Profile PIN changed; please retry".into());
    }
    let was_active = is_active_int != 0;
    tx.execute("DELETE FROM profiles WHERE id = ?1", params![profile_id])
        .map_err(|e| e.to_string())?;
    tx.execute("DELETE FROM watchlist WHERE profile_id = ?1", params![profile_id])
        .map_err(|e| e.to_string())?;
    tx.execute(
        "DELETE FROM playback_history WHERE profile_id = ?1",
        params![profile_id],
    )
    .map_err(|e| e.to_string())?;
    tx.execute(
        "DELETE FROM preferences WHERE profile_id = ?1",
        params![profile_id],
    )
    .map_err(|e| e.to_string())?;
    tx.execute("DELETE FROM downloads WHERE profile_id = ?1", params![profile_id])
        .map_err(|e| e.to_string())?;
    tx.execute("DELETE FROM playlists WHERE profile_id = ?1", params![profile_id])
        .map_err(|e| e.to_string())?;
    if was_active {
        tx.execute(
            "UPDATE profiles SET is_active = 1 WHERE id = ?1",
            params![DEFAULT_PROFILE_ID],
        )
        .map_err(|e| e.to_string())?;
    }
    tx.commit().map_err(|e| e.to_string())
}

#[tauri::command]
pub fn profiles_list(db: State<'_, DbPool>) -> Result<Vec<UserProfile>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let _ = ensure_default_profile(&conn);
    let mut stmt = conn
        .prepare("SELECT id, name, profile_type, avatar_id, pin_hash, created_at_ms, is_active FROM profiles ORDER BY created_at_ms ASC")
        .map_err(|e| e.to_string())?;
    let rows = stmt
        .query_map([], |r| {
            Ok(UserProfile {
                id: r.get(0)?,
                name: r.get(1)?,
                profile_type: r.get(2)?,
                avatar_id: r.get(3)?,
                pin_hash: r.get::<_, Option<String>>(4)?.map(|_| "***".to_string()),
                created_at_ms: r.get(5)?,
                is_active: r.get::<_, i32>(6)? != 0,
            })
        })
        .map_err(|e| e.to_string())?;
    rows.collect::<Result<Vec<_>, _>>().map_err(|e| e.to_string())
}

#[tauri::command]
pub fn profiles_verify_pin(db: State<'_, DbPool>, profile_id: String, pin: String) -> Result<bool, String> {
    verify_profile_pin_inner(&*db, &profile_id, &pin)
}

#[tauri::command]
pub fn profiles_create(
    db: State<'_, DbPool>,
    name: String,
    profile_type: String,
    avatar_id: String,
    pin: Option<String>,
) -> Result<UserProfile, String> {
    create_profile_inner(&*db, &name, &profile_type, &avatar_id, pin.as_deref())
}

#[tauri::command]
pub fn profiles_switch(
    db: State<'_, DbPool>,
    profile_id: String,
    current_pin: Option<String>,
) -> Result<(), String> {
    switch_profile_inner(&*db, &profile_id, current_pin.as_deref())
}

#[tauri::command]
pub fn profiles_update(
    db: State<'_, DbPool>,
    profile_id: String,
    name: String,
    avatar_id: String,
    pin_action: Option<String>,
    new_pin: Option<String>,
    current_pin: Option<String>,
) -> Result<UserProfile, String> {
    update_profile_inner(
        &*db,
        &profile_id,
        &name,
        &avatar_id,
        pin_action.as_deref(),
        new_pin.as_deref(),
        current_pin.as_deref(),
    )
}

#[tauri::command]
pub fn profiles_delete(
    db: State<'_, DbPool>,
    profile_id: String,
    current_pin: Option<String>,
) -> Result<(), String> {
    delete_profile_inner(&*db, &profile_id, current_pin.as_deref())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn salted_pbkdf2_pin_verifies_and_rejects_wrong_pin() {
        let h1 = hash_pin("2468");
        let h2 = hash_pin("2468");
        assert!(h1.starts_with("pbkdf2$100000:"));
        assert_ne!(h1, h2);
        assert!(verify_pin("2468", &h1));
        assert!(!verify_pin("0000", &h1));
    }

    #[test]
    fn verify_pin_rejects_empty_expected_hex_and_malformed_hashes() {
        assert!(!verify_pin("1234", "pbkdf2$10000:00112233445566778899aabbccddeeff$"));
        assert!(!verify_pin("", "pbkdf2$10000:00112233445566778899aabbccddeeff$"));
        assert!(!verify_pin("1234", "pbkdf2$10000:$001122"));
        assert!(!verify_pin("1234", "pbkdf2$10000:0011$aabb$extra"));
        assert!(!verify_pin("1234", "pbkdf2$10000:0011:extra$aabb"));
        assert!(!verify_pin("1234", "not-a-hash"));
    }

    #[test]
    fn verify_pin_enforces_pbkdf2_round_bounds() {
        assert!(!verify_pin("1234", "pbkdf2$0:00112233445566778899aabbccddeeff$00112233"));
        assert!(!verify_pin("1234", "pbkdf2$9999:00112233445566778899aabbccddeeff$00112233"));
        assert!(!verify_pin("1234", "pbkdf2$600001:00112233445566778899aabbccddeeff$00112233"));
    }

    #[test]
    fn verify_pin_supports_legacy_sha256_constant_time() {
        let legacy_lower = hex::encode(Sha256::digest(b"1357"));
        let legacy_upper = legacy_lower.to_ascii_uppercase();
        assert!(verify_pin("1357", &legacy_lower));
        assert!(verify_pin("1357", &legacy_upper));
        assert!(!verify_pin("2468", &legacy_lower));
    }

    #[test]
    fn profile_type_allowlist_accepts_known_types_only() {
        assert_eq!(normalize_profile_type("admin").unwrap(), "ADMIN");
        assert_eq!(normalize_profile_type("STANDARD").unwrap(), "STANDARD");
        assert_eq!(normalize_profile_type("kids").unwrap(), "KIDS");
        assert_eq!(normalize_profile_type("GUEST").unwrap(), "GUEST");
        assert!(normalize_profile_type("SUPERUSER").is_err());
        assert!(normalize_profile_type("").is_err());
    }

    #[test]
    fn pin_protected_switch_update_and_delete_require_current_pin() {
        let db = DbPool::open_in_memory().unwrap();
        {
            let conn = db.conn.lock().unwrap();
            ensure_default_profile(&conn).unwrap();
        }
        let open_prof = create_profile_inner(&db, "Guest", "GUEST", "default2", None).unwrap();
        let locked_prof =
            create_profile_inner(&db, "Vault", "STANDARD", "default3", Some("2468")).unwrap();

        // Unlocked profile switches without current_pin
        assert!(switch_profile_inner(&db, &open_prof.id, None).is_ok());

        // Locked profile rejects missing or wrong PIN
        assert!(switch_profile_inner(&db, &locked_prof.id, None).is_err());
        assert!(switch_profile_inner(&db, &locked_prof.id, Some("0000")).is_err());
        assert!(switch_profile_inner(&db, &locked_prof.id, Some("2468")).is_ok());

        // Updating name/avatar without changing PIN remains allowed
        assert!(update_profile_inner(
            &db,
            &locked_prof.id,
            "Vault 2",
            "default4",
            Some("keep"),
            None,
            None,
        )
        .is_ok());

        // Changing or clearing PIN requires valid current_pin
        assert!(update_profile_inner(
            &db,
            &locked_prof.id,
            "Vault 2",
            "default4",
            Some("set"),
            Some("1357"),
            None,
        )
        .is_err());
        assert!(update_profile_inner(
            &db,
            &locked_prof.id,
            "Vault 2",
            "default4",
            Some("set"),
            Some("1357"),
            Some("0000"),
        )
        .is_err());
        assert!(update_profile_inner(
            &db,
            &locked_prof.id,
            "Vault 2",
            "default4",
            Some("set"),
            Some("1357"),
            Some("2468"),
        )
        .is_ok());
        assert!(verify_profile_pin_inner(&db, &locked_prof.id, "1357").unwrap());

        assert!(update_profile_inner(
            &db,
            &locked_prof.id,
            "Vault 2",
            "default4",
            Some("clear"),
            None,
            None,
        )
        .is_err());

        // Deleting a PIN-protected profile requires valid current_pin
        assert!(delete_profile_inner(&db, &locked_prof.id, None).is_err());
        assert!(delete_profile_inner(&db, &locked_prof.id, Some("0000")).is_err());
        assert!(delete_profile_inner(&db, &locked_prof.id, Some("1357")).is_ok());
    }
}
