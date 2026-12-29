use futures_util::stream::{self, StreamExt};
use rusqlite::params;
use std::collections::HashMap;
use crate::db::{dao, DbPool};
use crate::net::AppHttpClient;
use super::models::{
    compute_canonical_repo_id, JsRepoManifest, PluginScraper, CURATED_DEFAULT_REPOS,
    CURATED_REPOS_VERSION,
};

const MAX_REPO_MANIFEST_BYTES: usize = 2 * 1024 * 1024;
const MAX_PLUGIN_SCRIPT_BYTES: usize = 5 * 1024 * 1024;
const MAX_REPO_REDIRECTS: usize = 5;

async fn fetch_repo_text_safe(
    http: &AppHttpClient,
    raw_url: &str,
    max_bytes: usize,
) -> Result<String, String> {
    let mut current = crate::security::url_guard::validate_public_http_url(raw_url)?;
    if current.scheme() != "https" {
        return Err("Repository URL must use https://".into());
    }
    for hop in 0..=MAX_REPO_REDIRECTS {
        let resp = http
            .no_redirect_client
            .get(current.clone())
            .send()
            .await
            .map_err(|e| format!("Failed to fetch URL: {e}"))?;
        if matches!(resp.status().as_u16(), 301 | 302 | 303 | 307 | 308) {
            if hop == MAX_REPO_REDIRECTS {
                return Err("Too many redirects".into());
            }
            let loc = resp
                .headers()
                .get(reqwest::header::LOCATION)
                .and_then(|v| v.to_str().ok())
                .ok_or_else(|| "Redirect missing Location header".to_string())?;
            let next = current
                .join(loc)
                .map_err(|e| format!("Invalid redirect URL: {e}"))?;
            let validated_next = crate::security::url_guard::validate_public_http_url(next.as_str())?;
            if validated_next.scheme() != "https" {
                return Err("Repository redirect must remain https://".into());
            }
            current = validated_next;
            continue;
        }
        if !resp.status().is_success() {
            return Err(format!("Server returned HTTP {}", resp.status()));
        }
        let bytes = super::runtime::read_response_bytes_capped(resp, max_bytes).await?;
        return Ok(String::from_utf8_lossy(&bytes).into_owned());
    }
    Err("Too many redirects".into())
}

pub fn resolve_plugin_url(manifest_url: &str, filename: &str) -> String {
    if filename.starts_with("http://") || filename.starts_with("https://") {
        return filename.to_string();
    }
    if let Ok(base) = reqwest::Url::parse(manifest_url) {
        if let Ok(joined) = base.join(filename) {
            return joined.to_string();
        }
    }
    filename.to_string()
}

pub async fn fetch_and_install_repo(
    db: &DbPool,
    http: &AppHttpClient,
    manifest_url: &str,
) -> Result<Vec<PluginScraper>, String> {
    let manifest_raw = fetch_repo_text_safe(http, manifest_url, MAX_REPO_MANIFEST_BYTES)
        .await
        .map_err(|e| format!("Failed to fetch repo manifest: {e}"))?;

    let manifest: JsRepoManifest =
        serde_json::from_str(&manifest_raw).map_err(|e| format!("Invalid manifest JSON: {e}"))?;
    let repo_id = compute_canonical_repo_id(manifest_url);

    let public_metas: Vec<_> = manifest
        .scrapers
        .into_iter()
        .filter(|m| {
            !m.supported_types
                .iter()
                .any(|t| t.eq_ignore_ascii_case("adult") || t.eq_ignore_ascii_case("vault"))
        })
        .collect();

    let expected_count = public_metas.len();
    let fetched: Vec<Option<PluginScraper>> = stream::iter(public_metas.into_iter().map(|meta| {
        let http_c = http.clone();
        let m_url = manifest_url.to_string();
        let r_id = repo_id.clone();
        async move {
            let script_url = resolve_plugin_url(&m_url, &meta.filename);
            let code = fetch_repo_text_safe(&http_c, &script_url, MAX_PLUGIN_SCRIPT_BYTES)
                .await
                .ok()?;
            let trimmed_code = code.trim();
            if trimmed_code.is_empty()
                || trimmed_code.starts_with('<')
                || trimmed_code.to_ascii_lowercase().starts_with("<!doctype")
            {
                return None;
            }
            let full_id = format!("{r_id}:{}", meta.id);
            Some(PluginScraper {
                id: full_id,
                repository_url: m_url,
                repo_id: r_id,
                name: meta.name,
                description: meta.description.unwrap_or_default(),
                version: meta.version,
                filename: meta.filename,
                supported_types: meta.supported_types,
                enabled: meta.enabled,
                has_settings: meta.has_settings,
                logo: meta.logo,
                code,
            })
        }
    }))
    .buffer_unordered(12)
    .collect()
    .await;

    let list: Vec<PluginScraper> = fetched.into_iter().flatten().collect();
    if expected_count > 0 && list.is_empty() {
        return Err("Manifest loaded, but failed to download any valid plugin scripts.".into());
    }
    save_scrapers_batch(db, &list)?;
    Ok(list)
}

fn is_curated_synced(db: &DbPool) -> bool {
    let Ok(conn) = db.conn.lock() else {
        return false;
    };
    let prefs = dao::get_all_preferences(&conn, "global").unwrap_or_default();
    let boot_ver = prefs
        .get("curated_repos_bootstrap_version")
        .and_then(|(_, v)| v.parse::<i64>().ok())
        .unwrap_or(0);
    boot_ver >= CURATED_REPOS_VERSION
}

fn mark_curated_synced(db: &DbPool) {
    if let Ok(conn) = db.conn.lock() {
        let _ = dao::set_preference(
            &conn,
            "curated_repos_bootstrap_version",
            "global",
            "INT",
            &CURATED_REPOS_VERSION.to_string(),
        );
    }
}

pub async fn sync_curated_repos(
    db: &DbPool,
    http: &AppHttpClient,
    force_refresh: bool,
) -> Result<Vec<PluginScraper>, String> {
    if !force_refresh && is_curated_synced(db) {
        return list_scrapers(db);
    }

    let futs: Vec<_> = CURATED_DEFAULT_REPOS
        .iter()
        .copied()
        .map(|url| {
            let db_c = db.clone();
            let http_c = http.clone();
            async move { fetch_and_install_repo(&db_c, &http_c, url).await }
        })
        .collect();
    let results: Vec<Result<Vec<PluginScraper>, String>> =
        futures_util::future::join_all(futs).await;

    let all_ok = results.iter().all(|r| r.is_ok());
    if all_ok {
        mark_curated_synced(db);
    } else if results.iter().all(|r| r.is_err()) {
        if let Some(Err(e)) = results.into_iter().find(|r| r.is_err()) {
            return Err(e);
        }
    }

    list_scrapers(db)
}

pub fn save_scrapers_batch(db: &DbPool, scrapers: &[PluginScraper]) -> Result<(), String> {
    if scrapers.is_empty() {
        return Ok(());
    }
    let mut conn = db.conn.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    let now = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);
    {
        let mut stmt = tx
            .prepare(
                r#"
                INSERT INTO installed_plugins (
                    id, repository_url, repo_id, name, description, version, filename,
                    supported_types_json, enabled, has_settings, logo, code, updated_at_ms
                ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)
                ON CONFLICT(id) DO UPDATE SET
                    repository_url = excluded.repository_url,
                    filename = excluded.filename,
                    name = excluded.name,
                    description = excluded.description,
                    version = excluded.version,
                    supported_types_json = excluded.supported_types_json,
                    has_settings = excluded.has_settings,
                    logo = excluded.logo,
                    code = excluded.code,
                    updated_at_ms = excluded.updated_at_ms
                "#,
            )
            .map_err(|e| e.to_string())?;
        for s in scrapers {
            let types_json =
                serde_json::to_string(&s.supported_types).unwrap_or_else(|_| "[\"movie\",\"tv\"]".into());
            stmt.execute(params![
                s.id,
                s.repository_url,
                s.repo_id,
                s.name,
                s.description,
                s.version,
                s.filename,
                types_json,
                s.enabled as i32,
                s.has_settings as i32,
                s.logo,
                s.code,
                now
            ])
            .map_err(|e| e.to_string())?;
        }
    }
    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

pub fn save_scraper(db: &DbPool, s: &PluginScraper) -> Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let types_json = serde_json::to_string(&s.supported_types).unwrap_or_else(|_| "[\"movie\",\"tv\"]".into());
    let now = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);
    conn.execute(
        r#"
        INSERT INTO installed_plugins (
            id, repository_url, repo_id, name, description, version, filename,
            supported_types_json, enabled, has_settings, logo, code, updated_at_ms
        ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)
        ON CONFLICT(id) DO UPDATE SET
            repository_url = excluded.repository_url,
            filename = excluded.filename,
            name = excluded.name,
            description = excluded.description,
            version = excluded.version,
            supported_types_json = excluded.supported_types_json,
            has_settings = excluded.has_settings,
            logo = excluded.logo,
            code = excluded.code,
            updated_at_ms = excluded.updated_at_ms
        "#,
        params![
            s.id,
            s.repository_url,
            s.repo_id,
            s.name,
            s.description,
            s.version,
            s.filename,
            types_json,
            s.enabled as i32,
            s.has_settings as i32,
            s.logo,
            s.code,
            now
        ],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

pub fn list_scrapers(db: &DbPool) -> Result<Vec<PluginScraper>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let mut stmt = conn
        .prepare(
            "SELECT id, repository_url, repo_id, name, description, version, filename, supported_types_json, enabled, has_settings, logo FROM installed_plugins ORDER BY name ASC",
        )
        .map_err(|e| e.to_string())?;
    let rows = stmt
        .query_map([], |r| {
            let types_raw: String = r.get(7)?;
            let supported_types: Vec<String> = serde_json::from_str(&types_raw).unwrap_or_default();
            Ok(PluginScraper {
                id: r.get(0)?,
                repository_url: r.get(1)?,
                repo_id: r.get(2)?,
                name: r.get(3)?,
                description: r.get(4)?,
                version: r.get(5)?,
                filename: r.get(6)?,
                supported_types,
                enabled: r.get::<_, i32>(8)? != 0,
                has_settings: r.get::<_, i32>(9)? != 0,
                logo: r.get(10)?,
                code: String::new(),
            })
        })
        .map_err(|e| e.to_string())?;
    rows.collect::<Result<Vec<_>, _>>().map_err(|e| e.to_string())
}

pub fn get_scraper_by_id(db: &DbPool, id: &str) -> Result<Option<PluginScraper>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let mut stmt = conn
        .prepare(
            "SELECT id, repository_url, repo_id, name, description, version, filename, supported_types_json, enabled, has_settings, logo, code FROM installed_plugins WHERE id = ?1 LIMIT 1",
        )
        .map_err(|e| e.to_string())?;
    let mut rows = stmt
        .query_map(params![id], |r| {
            let types_raw: String = r.get(7)?;
            let supported_types: Vec<String> = serde_json::from_str(&types_raw).unwrap_or_default();
            Ok(PluginScraper {
                id: r.get(0)?,
                repository_url: r.get(1)?,
                repo_id: r.get(2)?,
                name: r.get(3)?,
                description: r.get(4)?,
                version: r.get(5)?,
                filename: r.get(6)?,
                supported_types,
                enabled: r.get::<_, i32>(8)? != 0,
                has_settings: r.get::<_, i32>(9)? != 0,
                logo: r.get(10)?,
                code: r.get(11)?,
            })
        })
        .map_err(|e| e.to_string())?;
    match rows.next() {
        Some(r) => r.map(Some).map_err(|e| e.to_string()),
        None => Ok(None),
    }
}

pub fn set_scraper_enabled(db: &DbPool, id: &str, enabled: bool) -> Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "UPDATE installed_plugins SET enabled = ?1 WHERE id = ?2",
        params![enabled as i32, id],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

pub fn set_plugin_kv(db: &DbPool, scraper_id: &str, key: &str, val: &str) -> Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "INSERT OR REPLACE INTO plugin_kv (scraper_id, kv_key, kv_value) VALUES (?1, ?2, ?3)",
        params![scraper_id, key, val],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

pub fn remove_plugin_kv(db: &DbPool, scraper_id: &str, key: &str) -> Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "DELETE FROM plugin_kv WHERE scraper_id = ?1 AND kv_key = ?2",
        params![scraper_id, key],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

pub fn clear_plugin_kv(db: &DbPool, scraper_id: &str) -> Result<(), String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    conn.execute(
        "DELETE FROM plugin_kv WHERE scraper_id = ?1",
        params![scraper_id],
    )
    .map_err(|e| e.to_string())?;
    Ok(())
}

pub fn get_plugin_kv_all(db: &DbPool, scraper_id: &str) -> Result<HashMap<String, String>, String> {
    let conn = db.conn.lock().map_err(|e| e.to_string())?;
    let mut stmt = conn
        .prepare("SELECT kv_key, kv_value FROM plugin_kv WHERE scraper_id = ?1")
        .map_err(|e| e.to_string())?;
    let rows = stmt
        .query_map(params![scraper_id], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))
        .map_err(|e| e.to_string())?;
    let mut map = HashMap::new();
    for item in rows {
        let (k, v) = item.map_err(|e| e.to_string())?;
        map.insert(k, v);
    }
    Ok(map)
}

pub fn delete_repo_scrapers(db: &DbPool, repo_url_or_id: &str) -> Result<(), String> {
    let mut conn = db.conn.lock().map_err(|e| e.to_string())?;
    let tx = conn.transaction().map_err(|e| e.to_string())?;
    tx.execute(
        "DELETE FROM plugin_kv WHERE scraper_id IN (SELECT id FROM installed_plugins WHERE repository_url = ?1 OR repo_id = ?1)",
        params![repo_url_or_id],
    )
    .map_err(|e| e.to_string())?;
    tx.execute(
        "DELETE FROM installed_plugins WHERE repository_url = ?1 OR repo_id = ?1",
        params![repo_url_or_id],
    )
    .map_err(|e| e.to_string())?;
    tx.commit().map_err(|e| e.to_string())?;
    Ok(())
}

pub fn import_local_scraper(
    db: &DbPool,
    name: String,
    filename: String,
    code: String,
) -> Result<PluginScraper, String> {
    let clean_name = name.trim().to_string();
    let clean_file = filename.trim().to_string();
    if clean_name.is_empty() || code.trim().is_empty() {
        return Err("Plugin name and JS code must not be empty".into());
    }
    if code.len() > MAX_PLUGIN_SCRIPT_BYTES {
        return Err("Plugin script exceeds 5 MB limit".into());
    }
    let slug: String = clean_name
        .to_lowercase()
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() { c } else { '_' })
        .collect();
    let scraper = PluginScraper {
        id: format!("local_custom:{slug}"),
        repository_url: "local://custom".to_string(),
        repo_id: "local_custom".to_string(),
        name: clean_name,
        description: "Imported local JS plugin".to_string(),
        version: "1.0.0".to_string(),
        filename: if clean_file.is_empty() { format!("{slug}.js") } else { clean_file },
        supported_types: vec!["movie".to_string(), "tv".to_string()],
        enabled: true,
        has_settings: false,
        logo: None,
        code,
    };
    save_scraper(db, &scraper)?;
    Ok(scraper)
}
