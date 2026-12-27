use std::path::{Path, PathBuf};

pub(crate) fn is_windows_drive_path(s: &str) -> bool {
    let b = s.as_bytes();
    b.len() >= 3 && b[0].is_ascii_alphabetic() && b[1] == b':' && (b[2] == b'\\' || b[2] == b'/')
}

fn find_in_path_abs(exe_name: &str) -> Option<PathBuf> {
    let path_var = std::env::var_os("PATH")?;
    for dir in std::env::split_paths(&path_var) {
        if !dir.is_absolute() {
            continue;
        }
        let candidate = dir.join(exe_name);
        if candidate.is_file() {
            return std::fs::canonicalize(&candidate).ok().or(Some(candidate));
        }
    }
    None
}

pub fn find_external_player_binary(kind: &str) -> Option<PathBuf> {
    let local_app = std::env::var("LOCALAPPDATA").unwrap_or_default();
    let user_prof = std::env::var("USERPROFILE").unwrap_or_default();
    let mut dynamic: Vec<PathBuf> = Vec::new();
    let exe_name = match kind {
        "mpv" => {
            dynamic.push(PathBuf::from(r"C:\Program Files\mpv\mpv.exe"));
            dynamic.push(PathBuf::from(r"C:\Program Files (x86)\mpv\mpv.exe"));
            dynamic.push(PathBuf::from(r"C:\ProgramData\chocolatey\bin\mpv.exe"));
            if !user_prof.is_empty() {
                dynamic.push(PathBuf::from(&user_prof).join(r"scoop\shims\mpv.exe"));
            }
            if !local_app.is_empty() {
                dynamic.push(PathBuf::from(&local_app).join(r"Programs\mpv\mpv.exe"));
            }
            "mpv.exe"
        }
        "mpc_hc" => {
            dynamic.push(PathBuf::from(r"C:\Program Files\MPC-HC\mpc-hc64.exe"));
            dynamic.push(PathBuf::from(r"C:\Program Files (x86)\MPC-HC\mpc-hc.exe"));
            dynamic.push(PathBuf::from(r"C:\Program Files (x86)\K-Lite Codec Pack\MPC-HC64\mpc-hc64.exe"));
            "mpc-hc64.exe"
        }
        _ => {
            dynamic.push(PathBuf::from(r"C:\Program Files\VideoLAN\VLC\vlc.exe"));
            dynamic.push(PathBuf::from(r"C:\Program Files (x86)\VideoLAN\VLC\vlc.exe"));
            "vlc.exe"
        }
    };
    dynamic
        .into_iter()
        .find(|p| p.is_absolute() && p.is_file())
        .or_else(|| find_in_path_abs(exe_name))
}

fn strip_windows_verbatim_prefix(path: &Path) -> String {
    let raw = path.to_string_lossy();
    let cleaned = raw
        .strip_prefix(r"\\?\")
        .filter(|rest| {
            let b = rest.as_bytes();
            b.len() >= 3 && b[0].is_ascii_alphabetic() && b[1] == b':' && b[2] == b'\\'
        })
        .unwrap_or(&raw);
    cleaned.to_string()
}

pub fn validate_external_target(raw: &str, allowed_proxy_port: Option<u16>) -> Result<String, String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err("No active stream URL available".into());
    }
    if trimmed.chars().any(|c| c.is_control()) {
        return Err("Refusing target containing control characters".into());
    }
    if trimmed.starts_with('-') {
        return Err("Refusing switch-like target argument".into());
    }
    if trimmed.starts_with(r"\\") || trimmed.starts_with("//") {
        return Err("Refusing UNC or network path target".into());
    }

    if !is_windows_drive_path(trimmed) && (trimmed.contains("://") || trimmed.contains(':')) {
        let parsed = match allowed_proxy_port {
            Some(port) => crate::security::url_guard::validate_playback_url(trimmed, port)?,
            None => crate::security::url_guard::validate_public_http_url(trimmed)?,
        };
        return Ok(parsed.to_string());
    }

    #[cfg(windows)]
    if !is_windows_drive_path(trimmed) {
        return Err("Refusing non-drive local media path on Windows".into());
    }

    let path = Path::new(trimmed);
    if !path.is_absolute() || !path.is_file() {
        return Err("Refusing invalid or non-existent local media path".into());
    }
    let canon = std::fs::canonicalize(path)
        .map_err(|e| format!("Could not resolve local media path: {e}"))?;
    let cleaned = strip_windows_verbatim_prefix(&canon);
    if cleaned.starts_with('-') || cleaned.starts_with(r"\\") || cleaned.starts_with("//") {
        return Err("Refusing switch-like or UNC canonical media path".into());
    }
    Ok(cleaned)
}

pub fn build_external_player_args(
    kind: &str,
    validated_target: &str,
    title: &str,
) -> Result<Vec<String>, String> {
    if validated_target.is_empty() || validated_target.starts_with('-') {
        return Err("Refusing switch-like target argument".into());
    }
    if kind == "mpc_hc" && validated_target.starts_with('/') {
        return Err("Refusing switch-like target argument for MPC-HC".into());
    }
    let clean_title: String = title.chars().filter(|c| !c.is_control()).collect();

    let args = match kind {
        "mpv" => vec![
            format!("--force-media-title={clean_title}"),
            "--".to_string(),
            validated_target.to_string(),
        ],
        "mpc_hc" => vec![validated_target.to_string(), "/play".to_string()],
        _ => vec![
            format!("--meta-title={clean_title}"),
            "--".to_string(),
            validated_target.to_string(),
        ],
    };
    Ok(args)
}

pub fn launch_external(kind: &str, url: &str, title: &str) -> Result<(), String> {
    launch_external_with_port(kind, url, title, None)
}

pub fn launch_external_with_port(
    kind: &str,
    url: &str,
    title: &str,
    allowed_proxy_port: Option<u16>,
) -> Result<(), String> {
    let validated_target = validate_external_target(url, allowed_proxy_port)?;
    let args = build_external_player_args(kind, &validated_target, title)?;
    let bin = find_external_player_binary(kind).ok_or_else(|| {
        format!(
            "Could not locate {} executable in standard install directories or absolute PATH entries.",
            kind.to_uppercase()
        )
    })?;

    std::process::Command::new(&bin)
        .args(&args)
        .spawn()
        .map_err(|e| {
            format!(
                "Could not launch {} ({}): {e}. Is it installed?",
                kind.to_uppercase(),
                bin.display()
            )
        })?;
    Ok(())
}
