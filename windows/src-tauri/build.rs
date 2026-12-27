fn main() {
    for key in [
        "TMDB_API_KEY",
        "SUBDL_API_KEY",
        "TRAKT_CLIENT_ID",
        "TRAKT_CLIENT_SECRET",
        "SIMKL_CLIENT_ID",
        "FREEKZ_KEY_TOKEN",
        "STATIC_CATALOG_BASE_URL",
    ] {
        println!("cargo:rerun-if-env-changed={key}");
    }
    tauri_build::build();
}
