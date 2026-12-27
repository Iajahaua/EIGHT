use super::{
    format_mpv_end_error,
    mpv_backdrop::{scaled_titlebar_px, BackdropSyncState},
    mpv_ffi::{build_mpv_header_fields, subtitle_track_mpv_value, MPV_EVENT_END_FILE},
};
use std::collections::HashMap;

#[test]
fn subtitle_off_maps_to_mpv_no_and_headers_escape_cleanly() {
    assert_eq!(subtitle_track_mpv_value(None), "no");
    assert_eq!(subtitle_track_mpv_value(Some(0)), "no");
    assert_eq!(subtitle_track_mpv_value(Some(2)), "2");

    let mut hdrs = HashMap::new();
    hdrs.insert("User-Agent".into(), "BYNGE-Desktop/1.0".into());
    hdrs.insert("Referer".into(), "https://embed.example/".into());
    hdrs.insert("Cookie".into(), "cf_clearance=xyz".into());

    let (ua, referer, fields) = build_mpv_header_fields(&hdrs);
    assert_eq!(ua.as_deref(), Some("BYNGE-Desktop/1.0"));
    assert_eq!(referer.as_deref(), Some("https://embed.example/"));
    assert_eq!(fields.as_deref(), Some("Cookie: cf_clearance=xyz"));
}

#[test]
fn mpv_backdrop_sync_respects_dpi_scaling_and_end_file_error() {
    assert_eq!(scaled_titlebar_px(1.5), 48);
    assert_eq!(scaled_titlebar_px(2.0), 64);

    let mut state = BackdropSyncState {
        player_active: true,
        main_minimized: false,
        fullscreen: false,
        outer_x: 100,
        outer_y: 50,
        outer_width: 1280,
        outer_height: 800,
        titlebar_px: scaled_titlebar_px(1.5),
    };
    let windowed = state.compute_target_rect().unwrap();
    assert_eq!(windowed.y, 98);
    assert_eq!(windowed.height, 752);

    state.fullscreen = true;
    let fs = state.compute_target_rect().unwrap();
    assert_eq!(fs.y, 50);
    assert_eq!(fs.height, 800);

    state.main_minimized = true;
    assert_eq!(state.compute_target_rect(), None);

    state.main_minimized = false;
    state.player_active = false;
    assert_eq!(state.compute_target_rect(), None);

    assert!(format_mpv_end_error(MPV_EVENT_END_FILE, -3).is_some());
    assert!(format_mpv_end_error(MPV_EVENT_END_FILE, 0).is_none());
}

#[test]
fn external_player_blocks_arg_injection_and_separates_url_with_double_dash() {
    use super::external_player::{build_external_player_args, validate_external_target};

    assert!(validate_external_target("--exec=cmd", Some(45678)).is_err());
    assert!(validate_external_target("/switch", Some(45678)).is_err());
    assert!(validate_external_target(r"\\attacker\share\video.mp4", Some(45678)).is_err());
    assert!(validate_external_target("//attacker/share/video.mp4", Some(45678)).is_err());
    assert!(validate_external_target(r"\\?\C:\Windows\System32\cmd.exe", Some(45678)).is_err());
    assert!(validate_external_target("edl://test", Some(45678)).is_err());
    assert!(validate_external_target("file:///etc/passwd", Some(45678)).is_err());
    assert!(validate_external_target("http://127.0.0.1:9999/secret", Some(45678)).is_err());
    assert!(validate_external_target("http://169.254.169.254/latest/meta-data/", Some(45678)).is_err());
    assert!(validate_external_target("http://127.0.0.1:45678/torrent/0/0?token=abc", Some(45678)).is_ok());
    assert!(validate_external_target("https://example.com/movie.mp4", Some(45678)).is_ok());

    let mpv_args = build_external_player_args("mpv", "https://example.com/movie.mp4", "My Title").unwrap();
    let mpv_sep = mpv_args.iter().position(|a| a == "--").expect("mpv must pass --");
    let mpv_url = mpv_args.iter().position(|a| a == "https://example.com/movie.mp4").unwrap();
    assert!(mpv_sep < mpv_url);

    let vlc_args = build_external_player_args("vlc", "https://example.com/movie.mp4", "--bad-title").unwrap();
    let vlc_sep = vlc_args.iter().position(|a| a == "--").expect("vlc must pass --");
    let vlc_url = vlc_args.iter().position(|a| a == "https://example.com/movie.mp4").unwrap();
    assert!(vlc_sep < vlc_url);
    assert!(vlc_args.iter().any(|a| a == "--meta-title=--bad-title"));

    assert!(build_external_player_args("mpc_hc", "/switch", "Title").is_err());
    assert!(build_external_player_args("mpc_hc", "--exec=cmd", "Title").is_err());
    let mpc_args = build_external_player_args("mpc_hc", "https://example.com/movie.mp4", "Title").unwrap();
    assert_eq!(mpc_args, vec!["https://example.com/movie.mp4", "/play"]);
}

#[test]
fn language_color_and_imax_aspect_helpers_follow_eight_contract() {
    use super::{aspect_mpv_properties, expand_lang_list, is_subtitle_off_pref, normalize_mpv_color};

    assert!(is_subtitle_off_pref("off"));
    assert!(is_subtitle_off_pref("NONE"));
    assert!(!is_subtitle_off_pref("en"));
    assert_eq!(expand_lang_list("off"), "");
    assert_eq!(expand_lang_list("none"), "");
    // English must never fall back silently to Hindi.
    assert_eq!(expand_lang_list("en"), "en,eng");
    assert_eq!(expand_lang_list("eng"), "en,eng");

    assert_eq!(normalize_mpv_color("#F4F6FA"), "#F4F6FA");
    assert_eq!(normalize_mpv_color("#80F4F6FA"), "#80F4F6FA");
    assert_eq!(normalize_mpv_color("YELLOW"), "#FFD700");
    assert_eq!(normalize_mpv_color("red;evil"), "#FFFFFF");
    assert_eq!(normalize_mpv_color("#12345"), "#FFFFFF");

    // IMAX preserves natural aspect ratio without panscan=0.45 crop/stretch.
    assert_eq!(aspect_mpv_properties("imax"), ("yes", "0.0", "-1"));
    assert_eq!(aspect_mpv_properties("fit"), ("yes", "0.0", "-1"));
    assert_eq!(aspect_mpv_properties("fill"), ("yes", "1.0", "-1"));
    assert_eq!(aspect_mpv_properties("stretch"), ("no", "0.0", "-1"));
    assert_eq!(aspect_mpv_properties("16:9"), ("yes", "0.0", "16:9"));
}
