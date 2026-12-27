# BYNGE Windows Desktop (`windows/`) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the complete 1:1 Windows Desktop version of BYNGE inside `windows/` of `BYNGE-Android`, passing automated Vitest, Cargo, and CI verification before tagging the first `win-v1.0.0` `.exe` GitHub Release.

**Architecture:** Tauri v2 (Rust backend + Windows WebView2 transparent shell) hosts a React 18 / TypeScript / Tailwind CSS Obsidian Silver Glass UI. Native MKV/HEVC/HDR/ASS playback runs through `libmpv` (`mpv-2.dll`) rendering onto an owned `WS_EX_NOACTIVATE` Win32 backdrop window (`mpv_backdrop`) synchronized directly behind `main_window` so CSS `backdrop-filter` Liquid Glass HUD overlays composite over live video. Existing BYNGE `.js` plugins execute in `rquickjs` (QuickJS-NG) bridged to DoH `reqwest`, native DOM/crypto shims, hidden WebView2 Cloudflare bypass, `librqbit` P2P range streaming, Debrid (`Real-Debrid`, `AllDebrid`, `TorBox`), and SQLite.

**Tech Stack:** Tauri v2, Rust (2021 edition), `rquickjs`, `librqbit`, `reqwest`, `axum`, `rusqlite`, `scraper`, `windows` crate, `libloading`, React 18, TypeScript, Vite, Tailwind CSS v4, Zustand, `lucide-react`, Vitest.

**Spec:** [docs/superpowers/specs/2026-12-13-bynge-windows-design.md](../specs/2026-12-13-bynge-windows-design.md)

---

## Global Constraints

- **Monorepo isolation:** Windows code lives strictly under `windows/` and `.github/workflows/windows.yml`; `.github/workflows/ci.yml` ignores `windows/**`, `docs/**`, `.github/workflows/windows.yml`.
- **Release gate:** Pushes to `windows/**` run `verify-windows` only (`typecheck`, `vitest`, `vite build`, `cargo check`, `cargo test`) and MUST NOT publish any GitHub Release until all tasks are complete and `win-v*` / manual `publish_release: true` is triggered with `make_latest: "false"`.
- **Android OTA immunity:** `app/src/main/java/com/bynge/data/update/AppUpdateManager.kt` must skip releases whose `tag_name` starts with `win-` or whose `assets` contain no `.apk` asset.
- **UI & Token parity:** Colors (`#05070B`, `#000000`, `#0D111A`, `#121722`, `#1A2130`, `#E8EDF6`, `#E0B451`, `#38D9FF`, `#34C759`, `#FF9F0A`, `#FF453A`), fonts (`Inter`, `JetBrains Sans` copied from `app/src/main/res/font/`), Frosted (`24px` blur) & Liquid Glass tokens, Card Scales (`Flagship`, `Balanced`, `Compact`), Top10 styles (`PosterTinted`, `CinemaOutline`), Section Label styles (`AccentBar`, `Eyebrow`, `RuleLine`).
- **Scope exclusions (`win-v1.0.0`):** No Android LAN `TvCompanion` (replaced by `"Open in External Player"`), no separate OpenSubtitles REST integration (only `SubDL` + Stremio addons + local `.srt/.ass/.vtt`), backup strictly plain UTF-8 JSON `version: 3` (`MAX_BACKUP_SIZE_BYTES = 15 MB`, sensitive keys stripped on export).
- **Local vs CI tooling:** Developer host has Node `v26.14.0`, `npm 11.21.3`, and Git (no local `rustc`/`cargo`); run `npm test`/`npm run build` locally and run `cargo test`/`tauri build` via GitHub Actions `windows-latest` (or locally if Rust is installed).

---

## Review Focus

1. **Android OTA & CI collision:** `AppUpdateManager.kt` encountering a `win-v1.0.0` release containing `.exe` without `.apk` (and `ci.yml` triggered by `windows/` commits) -> tested in Task 1.
2. **DWM `mpv_backdrop` z-order / stale frame leak:** Leaving `PlayerScreen` back to `Details`, minimizing/restoring, or toggling `F11` fullscreen must hide `mpv_backdrop` (`SW_HIDE`) cleanly and resize `mpv_backdrop` in exact sync -> tested in Task 11 & Task 12.
3. **Misbehaving `.js` plugin:** Infinite loop, >64 MB allocation, or >25s network hang inside `rquickjs` must terminate cleanly via `AbortController`/heap limit without crashing Tauri -> tested in Task 5.
4. **Malformed or token-leaking backup JSON:** Importing >15 MB, invalid JSON, or `.zip` bytes must fail safely without corrupting SQLite; exporting must strip every `token`, `secret`, `api_key`, and `code_verifier` key -> tested in Task 8.
5. **Stream HTTP header forwarding & P2P EOF range seeking:** `libmpv` playback of `Referer`/`Cookie`-gated or DoH-blocked CDNs via local `axum` proxy, plus P2P HTTP `Range: bytes=...` past end-of-file for `.mkv` Cues probing -> tested in Task 4 & Task 7.

---

## Task 1: Monorepo CI Isolation, Android OTA Guard & Tauri v2 Workspace Scaffold

**Files:**
- Modify: `.github/workflows/ci.yml`
- Modify: `app/src/main/java/com/bynge/data/update/AppUpdateManager.kt`
- Test: `app/src/test/java/com/bynge/data/update/AppUpdateManagerFilterTest.kt`
- Create: `.github/workflows/windows.yml`
- Create: `windows/package.json`, `windows/tsconfig.json`, `windows/vite.config.ts`, `windows/index.html`, `windows/vitest.config.ts`
- Create: `windows/scripts/fetch-mpv.ps1`
- Create: `windows/src-tauri/Cargo.toml`, `windows/src-tauri/build.rs`, `windows/src-tauri/tauri.conf.json`, `windows/src-tauri/capabilities/default.json`, `windows/src-tauri/src/main.rs`, `windows/src-tauri/src/lib.rs`

**Interfaces:**
- Produces (Kotlin helper in `AppUpdateManager.kt`): `fun isAndroidApkReleaseEligible(tagName: String, hasApkAsset: Boolean): Boolean`
- Produces (Tauri IPC health check): `#[tauri::command] fn ping_backend() -> String` (returns `"bynge-windows-ok"`)
- Produces (`windows/package.json` scripts): `dev`, `build`, `typecheck`, `test`

- [ ] **Step 1: Write failing Kotlin unit test for Android OTA Windows-release filtering**

```kotlin
// app/src/test/java/com/bynge/data/update/AppUpdateManagerFilterTest.kt
@Test fun rejects_windows_tagged_or_apkless_releases() {
    assertFalse(AppUpdateConfig.isAndroidApkReleaseEligible("win-v1.0.0", hasApkAsset = false))
    assertFalse(AppUpdateConfig.isAndroidApkReleaseEligible("WIN-V1.0.2", hasApkAsset = true))
    assertFalse(AppUpdateConfig.isAndroidApkReleaseEligible("v1.0.27", hasApkAsset = false))
    assertTrue(AppUpdateConfig.isAndroidApkReleaseEligible("v1.0.27", hasApkAsset = true))
}
```

- [ ] **Step 2: Run Android filter unit test (or CI gradle check if offline) to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.bynge.data.update.AppUpdateManagerFilterTest"`
Expected: FAIL — `isAndroidApkReleaseEligible` unresolved reference.

- [ ] **Step 3: Add `isAndroidApkReleaseEligible` guard in `AppUpdateManager.kt` and `paths-ignore` in `.github/workflows/ci.yml`**

Update `AppUpdateManager.kt`: expose `isAndroidApkReleaseEligible(tagName, hasApkAsset)` in `AppUpdateConfig`, skip releases in `checkForUpdates()` when `!tagName.startsWith("win-", true)` is false or no `.apk` asset exists. Update `.github/workflows/ci.yml` `on.push` with `paths-ignore: ['windows/**', 'docs/**', '.github/workflows/windows.yml']`.

- [ ] **Step 4: Re-run `AppUpdateManagerFilterTest` and verify PASS**

- [ ] **Step 5: Scaffold `windows/` Tauri v2 + React + Vite + Vitest skeleton & `fetch-mpv.ps1` + `.github/workflows/windows.yml`**

  - `windows/package.json` pins React 18, Vite 6, TypeScript 5, Tailwind v4, `zustand`, `lucide-react`, `@tauri-apps/api`, `vitest`, `@testing-library/react`.
  - `windows/src-tauri/tauri.conf.json` configures `identifier: "com.bynge.desktop"`, `main` window `decorations: false`, `transparent: true`, `minWidth: 960`, `minHeight: 620`.
  - `windows/src-tauri/build.rs` reads optional compile-time secrets (`TMDB_API_KEY`, `SUBDL_API_KEY`, `TRAKT_CLIENT_ID`, `TRAKT_CLIENT_SECRET`, `SIMKL_CLIENT_ID`, `FREEKZ_KEY_TOKEN`, `STATIC_CATALOG_BASE_URL`) via `option_env!`.
  - `windows/scripts/fetch-mpv.ps1` downloads a pinned `mpv-dev-x86_64` 7z/zip release and verifies its SHA-256 checksum into `windows/src-tauri/libs/mpv-2.dll`.
  - Copy fonts from `app/src/main/res/font/inter_*.ttf` & `jetbrains_sans_*.ttf` into `windows/src/assets/fonts/` and app icons into `windows/src-tauri/icons/`.
  - `.github/workflows/windows.yml` defines:
    - `verify-windows` on `push`/`pull_request` touching `windows/**` or `.github/workflows/windows.yml`: runs `npm ci`, `npm run typecheck`, `npm test`, `npm run build`, `cargo check`, `cargo test` (`Swatinem/rust-cache`).
    - `build-and-release-windows` ONLY on tag `win-v*` OR `workflow_dispatch` with `publish_release == true`: builds NSIS `.exe` + portable `.zip` and creates GitHub release with `make_latest: "false"`.

- [ ] **Step 6: Verify local frontend toolchain (`cd windows; npm install; npm run typecheck; npm test`)**

Expected: Exit 0, green smoke test.

- [ ] **Step 7: Commit**

```bash
git add .github/workflows/ci.yml .github/workflows/windows.yml app/src/main/java/com/bynge/data/update/AppUpdateManager.kt app/src/test/java/com/bynge/data/update/AppUpdateManagerFilterTest.kt windows/
git commit -m "chore(windows): scaffold Tauri v2 workspace, gated CI, and Android OTA guard"
```

---

## Task 2: Obsidian Silver Design Tokens, Liquid/Frosted Glass UI & Adaptive Desktop Navigation

**Files:**
- Create: `windows/src/styles/tokens.css`, `windows/src/styles/glass.css`, `windows/src/styles/fonts.css`
- Create: `windows/src/theme/themeTokens.ts`
- Create: `windows/src/components/ByngeIcons.tsx` (re-exports `lucide-react` + SVG ports of `ByngeExtendedIcons.kt` & `res/drawable/*.xml`: `SkipBack10Icon`, `SkipForward10Icon`, `LockIcon`, `DockIcon`, `FhdBadgeIcon`)
- Create: `windows/src/components/GlassPrimitives.tsx` (`GlassSurface`, `PrimaryButton`, `SecondaryButton`, `AppSwitch`, `FilterChip`, `SectionHeader`, `PosterCard`, `BackdropCard`, `AsymmetricAmbientGlow`, `ProgressBarThin`, `ByngeModal`)
- Create: `windows/src/navigation/Titlebar.tsx`, `windows/src/navigation/FloatingNavbar.tsx`, `windows/src/navigation/AppShell.tsx`
- Test: `windows/src/tests/themeTokens.test.ts`

**Interfaces:**
- Consumes: Tauri window API (`getCurrentWindow().minimize()`, `toggleMaximize()`, `close()`)
- Produces (`themeTokens.ts`): `ByngeAccent` (`'silver' | 'gold' | 'cyan'`), `GlassStyle` (`'frosted' | 'liquid'`), `CardScaleMode`, `Top10Style`, `SectionLabelStyle`, `NavbarLayoutMode`, `ACCENT_HEX`, `applyThemeAttributes(opts: ThemeConfig): void`
- Produces (`AppShell.tsx`): `<AppShell activeTab onNavigateTab isPlayerActive titlebarExtra children />`

- [ ] **Step 1: Write failing Vitest assertions for 1:1 color & accent token fidelity (`windows/src/tests/themeTokens.test.ts`)**

```ts
expect(ACCENT_HEX.silver).toBe('#E8EDF6');
expect(ACCENT_HEX.gold).toBe('#E0B451');
expect(ACCENT_HEX.cyan).toBe('#38D9FF');
expect(THEME_SURFACE_TOKENS.obsidian.background).toBe('#05070B');
expect(THEME_SURFACE_TOKENS.amoled.background).toBe('#000000');
```

- [ ] **Step 2: Run `npm test -- themeTokens` to verify FAIL**
- [ ] **Step 3: Implement `tokens.css`, `glass.css`, `fonts.css`, `themeTokens.ts`, `ByngeIcons.tsx`, `GlassPrimitives.tsx`, `AppShell.tsx`**

Ensure `[data-amoled="true"]` sets `--bg-app: #000000; --surface-low: #0A0A0A`, `[data-glass="frosted"]` applies `backdrop-filter: blur(24px)`, `[data-glass="liquid"]` applies specular rim highlights, and `AppShell` renders the 32px Obsidian titlebar + Floating Pill bottom bar (or Left Rail when `navbarMode === 'rail'` and width >= 900px), setting root `data-player-active="true"` to clear background to `transparent` during playback.

- [ ] **Step 4: Run `npm test` & `npm run typecheck` and verify PASS**
- [ ] **Step 5: Commit**

```bash
git add windows/src/styles windows/src/theme windows/src/components windows/src/navigation windows/src/tests/themeTokens.test.ts
git commit -m "feat(windows): implement Obsidian Silver design system, Glass HUD primitives, and desktop AppShell"
```

---

## Task 3: SQLite Schema, Profiles (Salted PIN Hash), Preferences & Typed Tauri Bridge

**Files:**
- Create: `windows/src-tauri/src/db/mod.rs`, `windows/src-tauri/src/db/migrations.rs`, `windows/src-tauri/src/db/models.rs`, `windows/src-tauri/src/db/dao.rs`
- Create: `windows/src-tauri/src/profiles/mod.rs`
- Create: `windows/src/bridge/tauriBridge.ts`, `windows/src/state/usePreferencesStore.ts`, `windows/src/state/useProfileStore.ts`, `windows/src/state/useLibraryStore.ts`
- Test: `windows/src-tauri/src/db/tests.rs` (Cargo unit tests)
- Test: `windows/src/tests/stores.test.ts` (Vitest)

**Interfaces:**
- Produces (Rust DB/Profile commands):
  - `init_database(app_data_dir: &Path) -> Result<DbPool>`
  - `upsert_watchlist`, `get_watchlist`, `upsert_history`, `get_continue_watching`, `build_history_id(provider, media_id, season, episode, profile_id) -> String`
  - `create_profile`, `verify_profile_pin`, `switch_profile`, `get_preference`, `set_preference`
- Produces (TS bridge): typed `bridge.db.*`, `bridge.profiles.*`, `bridge.prefs.*`

- [ ] **Step 1: Write failing Rust & Vitest tests for `build_history_id`, SQLite WAL migration, Watchlist CRUD, and PBKDF2/SHA-256 PIN verification**

Assert `build_history_id(Some("Netflix"), "tmdb:123", Some(1), Some(4), "default_user") == "default_user::netflix::tmdb:123_s1_e4"`, wrong PIN fails verification cleanly, and deleting a profile cascades or cleans orphan preferences cleanly.

- [ ] **Step 2: Run Vitest (`npm test -- stores`) to verify JS side fails**
- [ ] **Step 3: Implement SQLite schema (`watchlist`, `playback_history`, `top_ten`, `download_auth_context`, `downloads`, `playlists`, `playlist_items`, `profiles`, `preferences`, `installed_plugins`, `plugin_kv`) with `PRAGMA journal_mode=WAL` + Tauri IPC commands + Zustand stores**
- [ ] **Step 4: Run `npm test` & `npm run typecheck` (and Rust tests on CI) to verify PASS**
- [ ] **Step 5: Commit**

```bash
git add windows/src-tauri/src/db windows/src-tauri/src/profiles windows/src/bridge windows/src/state windows/src/tests/stores.test.ts
git commit -m "feat(windows): add SQLite WAL persistence, profile PIN security, and Zustand stores"
```

---

## Task 4: DoH DNS Resolver (`1.1.1.1` / `8.8.8.8`), Persistent Cookie Jar & Axum Local Stream Proxy

**Files:**
- Create: `windows/src-tauri/src/net/mod.rs`, `windows/src-tauri/src/net/doh.rs`, `windows/src-tauri/src/net/client.rs`, `windows/src-tauri/src/net/proxy.rs`
- Test: `windows/src-tauri/src/net/tests.rs`

**Interfaces:**
- Produces (`doh.rs`): `DohDnsResolver` implementing `reqwest::dns::Resolve` with 15-minute TTL cache + bootstrap `1.1.1.1`, `1.0.0.1`, `8.8.8.8`, `8.8.4.4` endpoints (`cloudflare-dns.com/dns-query`, `dns.google/resolve`)
- Produces (`client.rs`): `AppHttpClient` (shared `reqwest::Client` using `DohDnsResolver` + shared cookie jar)
- Produces (`proxy.rs`): `LocalServer::start(db, p2p_manager)` listening on `127.0.0.1:<port>`, exposing:
  - `GET /proxy?token=<stream_id>` (forwards upstream with `Referer`/`Origin`/`User-Agent`/`Cookie` via DoH `reqwest` and preserves `Range`/`206` headers for `libmpv`)
  - `GET /torrent/<info_hash>/<file_idx>` (registered with `P2pManager` in Task 7)

- [ ] **Step 1: Write failing Rust unit tests in `windows/src-tauri/src/net/tests.rs`**

Test Cloudflare/Google DNS JSON response parsing, 15-minute TTL cache expiration/hit behavior, invalid/nxdomain response handling, and local `/proxy` route forwarding `Range: bytes=0-10` + injected `Referer`/`Cookie` headers cleanly to a local `axum` mock upstream.

- [ ] **Step 2: Implement `doh.rs`, `client.rs`, `proxy.rs` in `windows/src-tauri/src/net/`**
- [ ] **Step 3: Run `npm run typecheck` locally and validate Rust module via `cargo test net::` (on CI / Rust toolchain)**
- [ ] **Step 4: Commit**

```bash
git add windows/src-tauri/src/net
git commit -m "feat(windows): add DoH DNS resolver and Axum custom-header stream proxy"
```

---

## Task 5: QuickJS-NG (`rquickjs`) Plugin Runtime, `JsBindings` Polyfills & Hidden WebView2 Resolver

**Files:**
- Create: `windows/src-tauri/src/plugins/mod.rs`, `plugins/models.rs`, `plugins/repo_manager.rs`, `plugins/runtime.rs`, `plugins/bindings.rs`, `plugins/dom_bridge.rs`, `plugins/crypto_bridge.rs`, `plugins/extractor_sdk.rs`, `plugins/browser_bridge.rs`
- Test: `windows/src-tauri/src/plugins/tests.rs` (including real `.js` scraper fixture tests + Review Focus #3 misbehaving-plugin tests)

**Interfaces:**
- Consumes: `AppHttpClient`, `DbPool` (`installed_plugins`, `plugin_kv`)
- Produces (`repo_manager.rs`): `fetch_manifest(url: &str) -> Result<JsRepoManifest>`, `install_repo(url)`, `list_scrapers()`, `set_scraper_enabled(id, bool)`, `set_scraper_setting(id, key, val)` (default repo constant `OFFICIAL_EUTHOPIAR_REPO_URL = "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json"`)
- Produces (`runtime.rs`): `execute_get_streams(scraper_id, tmdb_id, media_type, season, episode, args) -> Result<Vec<StreamSource>>`, `cancel_all_in_flight()`

- [ ] **Step 1: Write failing Rust tests in `plugins/tests.rs`**

Cover:
  1. Parsing `JsRepoManifest` JSON and computing `computeCanonicalRepoId`.
  2. Executing a `.js` fixture plugin calling `cheerio.load(html)`, `CryptoJS.AES.decrypt`, `atob`/`btoa`, `Buffer.from`, `fetch()` (mock server), `storage.set/get`, and `extractorSdk.unpack(...)` (Dean Edwards p.a.c.k.e.r).
  3. **Review Focus #3 pinned test:** Infinite `while(true){}` loop and >64 MB buffer allocation terminate within timeout/OOM guard (`JsRuntimeError::Interrupted` / memory cap) without panicking.

- [ ] **Step 2: Implement `rquickjs` sandbox + all `JsBindings` modules + `browser_bridge.rs` (hidden Tauri `WebviewWindow` with 20s challenge wait + cookie transfer into `AppHttpClient`)**
- [ ] **Step 3: Verify via CI `cargo test plugins::` / local check**
- [ ] **Step 4: Commit**

```bash
git add windows/src-tauri/src/plugins
git commit -m "feat(windows): implement QuickJS-NG BYNGE plugin sandbox, bridges, and repo manager"
```

---

## Task 6: Catalogs, TMDB Bridge, Stremio Addons, Top 10 Aggregator & SubDL Client

**Files:**
- Create: `windows/src-tauri/src/catalogs/mod.rs`, `catalogs/models.rs`, `catalogs/tmdb.rs`, `catalogs/stremio.rs`, `catalogs/static_catalogs.rs`, `catalogs/top_ten.rs`, `catalogs/subdl.rs`, `catalogs/aniskip.rs`
- Test: `windows/src-tauri/src/catalogs/tests.rs`

**Interfaces:**
- Consumes: `AppHttpClient`, `DbPool`
- Produces: Tauri commands `get_home_feed`, `search_media`, `get_media_details`, `get_episode_list`, `get_stremio_streams`, `search_subdl_subtitles`, `get_skip_intervals` (`AniSkip`)
- Default URLs & fallbacks: `TMDB` defaults to `https://euthopiar-vault.sehgalvansh716.workers.dev/3` unless `TMDB_API_KEY` secret or custom user override is set; `STATIC_CATALOG_BASE_URL` defaults to `"https://thearcreactorguy.github.io/Euthopiar-Catalogs"`.

- [ ] **Step 1: Write failing Rust tests for `TmdbBridge` URL fallback/override, `Stremio` addon manifest/stream parsing, `SubDlClient` subtitle mapping, and `AniSkip` intro/outro interval parsing**
- [ ] **Step 2: Implement `tmdb.rs`, `stremio.rs`, `static_catalogs.rs`, `top_ten.rs`, `subdl.rs`, `aniskip.rs` + expose Tauri commands**
- [ ] **Step 3: Verify via `cargo test catalogs::`**
- [ ] **Step 4: Commit**

```bash
git add windows/src-tauri/src/catalogs
git commit -m "feat(windows): add TMDB bridge, Stremio addons, Top 10, AniSkip, and SubDL clients"
```

---

## Task 7: Debrid Unrestricting (`Real-Debrid`, `AllDebrid`, `TorBox`), `librqbit` P2P Range Streamer & Downloader

**Files:**
- Create: `windows/src-tauri/src/debrid/mod.rs`, `debrid/real_debrid.rs`, `debrid/all_debrid.rs`, `debrid/torbox.rs`
- Create: `windows/src-tauri/src/p2p/mod.rs` (`librqbit` session, sequential piece prioritization, `/torrent/<hash>/<idx>` range stream handler)
- Create: `windows/src-tauri/src/downloads/mod.rs` (queue manager, pause/resume/cancel, auth header context, `%USERPROFILE%\Videos\BYNGE` default)
- Test: `windows/src-tauri/src/debrid/tests.rs`, `windows/src-tauri/src/p2p/tests.rs`

**Interfaces:**
- Consumes: `AppHttpClient`, `DbPool`, `LocalServer` router
- Produces (`debrid/mod.rs`): `resolve_debrid_stream(provider, api_key, magnet_or_hash) -> Result<ResolvedStream>`
- Produces (`p2p/mod.rs`): `P2pManager::start_stream(magnet_or_url) -> Result<P2pStreamHandle>`, `get_p2p_stats()`, `stop_stream(hash)`, `set_limits(dl_kbps, ul_kbps)`
- Produces (`downloads/mod.rs`): `enqueue_download(req)`, `pause_download(id)`, `resume_download(id)`, `remove_download(id)`, `reveal_in_explorer(id)`

- [ ] **Step 1: Write failing tests for Real-Debrid/AllDebrid/TorBox response parsing, magnet `info_hash` extraction, and Review Focus #5 `/torrent/<hash>/<idx>` `206 Partial Content` & out-of-bounds EOF range handling (`416 Range Not Satisfiable`)**
- [ ] **Step 2: Implement `debrid/*`, `p2p/mod.rs`, `downloads/mod.rs` + wire `/torrent/...` into `axum` `LocalServer`**
- [ ] **Step 3: Verify via `cargo test debrid:: p2p:: downloads::`**
- [ ] **Step 4: Commit**

```bash
git add windows/src-tauri/src/debrid windows/src-tauri/src/p2p windows/src-tauri/src/downloads
git commit -m "feat(windows): add Real-Debrid/AllDebrid/TorBox unrestrict, librqbit P2P streaming, and downloader"
```

---

## Task 8: Trakt + Simkl Sync, In-App OAuth Interceptor & Android JSON v3 Backup Parity

**Files:**
- Create: `windows/src-tauri/src/sync/mod.rs`, `sync/trakt.rs`, `sync/simkl.rs`, `sync/oauth_webview.rs`, `sync/backup.rs`
- Test: `windows/src-tauri/src/sync/tests.rs` (including Review Focus #4 corrupt/15MB/sensitive-key backup tests)
- Test: `windows/src/tests/backupSchema.test.ts`

**Interfaces:**
- Consumes: `AppHttpClient`, `DbPool`, optional built-in keys or user custom `trakt_client_id`/`trakt_client_secret`/`simkl_client_id`
- Produces (`oauth_webview.rs`): `open_oauth_interceptor(app, auth_url, expected_prefix: "Euthopiar://auth/") -> Result<OAuthCallbackParams>` (intercepts redirect URL via Tauri `WebviewWindow` `on_navigation` with zero Windows Registry mutation)
- Produces (`backup.rs`): `export_configuration_json(path) -> Result<BackupSummary>`, `inspect_configuration_json(path) -> Result<BackupInspectionResult>`, `import_configuration_json(path) -> Result<BackupSummary>` strictly matching `ConfigurationBackupManager.kt` (`version: 3`, `MAX_BACKUP_SIZE_BYTES = 15 * 1024 * 1024`, strips keys containing `token`, `secret`, `api_key`, `code_verifier`)

- [ ] **Step 1: Write failing tests for OAuth callback query parser (`Euthopiar://auth/simkl?code=abc&state=xyz`), JSON v3 backup round-trip, and Review Focus #4 (>15 MB rejection, `.zip` magic-byte rejection, sensitive token stripping, and orphaned `debrid_enabled`/`trakt_scrobble_enabled` reset)**
- [ ] **Step 2: Implement `trakt.rs`, `simkl.rs`, `oauth_webview.rs`, `backup.rs` + Tauri commands**
- [ ] **Step 3: Run `npm test -- backupSchema` & CI `cargo test sync::` to verify PASS**
- [ ] **Step 4: Commit**

```bash
git add windows/src-tauri/src/sync windows/src/tests/backupSchema.test.ts
git commit -m "feat(windows): add Trakt/Simkl OAuth WebView interceptor, two-way sync, and Android v3 JSON backup"
```

---

## Task 9: Core Screens Part A — Splash Ignition, Onboarding, Walkthrough, Home & Search

**Files:**
- Create: `windows/src/screens/SplashScreen.tsx`
- Create: `windows/src/screens/OnboardingScreen.tsx`, `windows/src/components/SpotlightWalkthrough.tsx`
- Create: `windows/src/screens/HomeScreen.tsx`, `windows/src/components/HeroCarousel.tsx`, `windows/src/components/ContentRow.tsx`, `windows/src/components/ContinueWatchingRow.tsx`, `windows/src/components/Top10Row.tsx`, `windows/src/components/MediaQuickActionsSheet.tsx`, `windows/src/components/HomeUpdateBanner.tsx`
- Create: `windows/src/screens/SearchScreen.tsx`
- Test: `windows/src/tests/homeSearch.test.tsx`

**Interfaces:**
- Consumes: `bridge.catalogs.*`, `bridge.updater.*`, `usePreferencesStore`, `useLibraryStore`, `GlassPrimitives`
- Produces: Route state transitions into `Details`, `Player`, `Settings` (Plugins onboarding CTA); `Home` Top-10 styles (`poster_tinted` / `cinema_outline`), `MediaQuickActionsSheet` triggered on right-click (`onContextMenu`) or long-press; `Search` global `Ctrl+K` / `/` focus.

- [ ] **Step 1: Write failing React Testing Library tests in `windows/src/tests/homeSearch.test.tsx`**

Verify Hero Carousel slide switch updates `AsymmetricAmbientGlow`, `Top10Row` respects `top10Style` (`poster_tinted` vs `cinema_outline`), right-clicking a card opens `MediaQuickActionsSheet`, and pressing `Ctrl+K` focuses `SearchScreen` input.

- [ ] **Step 2: Run `npm test -- homeSearch` to verify FAIL**
- [ ] **Step 3: Implement Splash (<1.2s skippable), Onboarding + Walkthrough, HomeScreen (with Hero Carousel, Continue Watching, Top 10, Catalog Rows, Update Banner), and SearchScreen**
- [ ] **Step 4: Run `npm test` & `npm run typecheck` and verify PASS**
- [ ] **Step 5: Commit**

```bash
git add windows/src/screens/SplashScreen.tsx windows/src/screens/OnboardingScreen.tsx windows/src/screens/HomeScreen.tsx windows/src/screens/SearchScreen.tsx windows/src/components windows/src/tests/homeSearch.test.tsx
git commit -m "feat(windows): implement Splash, Onboarding, Home Hero/Top10, and Search screens"
```

---

## Task 10: Core Screens Part B — Media Details, Stream Finder, Vault, Profiles & Universe Tracker

**Files:**
- Create: `windows/src/screens/MediaDetailsScreen.tsx`, `windows/src/components/StreamsFinderSheet.tsx`, `windows/src/components/TrailerModal.tsx`
- Create: `windows/src/screens/VaultScreen.tsx` (Watchlist, History, Custom Playlists, Downloads Queue + Reveal in Explorer, Release Calendar tabs)
- Create: `windows/src/screens/ProfileScreen.tsx`, `windows/src/components/ProfilePinModal.tsx`, `windows/src/components/QuickProfileSwitcher.tsx`
- Create: `windows/src/screens/UniverseTrackerScreen.tsx`
- Test: `windows/src/tests/detailsVaultProfile.test.tsx`

**Interfaces:**
- Consumes: `bridge.catalogs.*`, `bridge.plugins.execute_get_streams`, `bridge.debrid.*`, `bridge.p2p.*`, `bridge.downloads.*`, `useProfileStore`
- Produces: Stream selection handoff `onPlayStream(StreamPlaybackPayload)` into `PlayerScreen`; Download enqueue with preserved headers; Vault playlist CRUD; Profile PIN gate.

- [ ] **Step 1: Write failing Vitest tests for stream source grouping/sorting (`4K` > `1080p`, Debrid Cached badge, Torrent P2P badge, Direct badge), Vault tab switching (`Watchlist`, `Playlists`, `Downloads`, `Calendar`), and PIN modal lockout on bad PIN**
- [ ] **Step 2: Run `npm test -- detailsVaultProfile` to verify FAIL**
- [ ] **Step 3: Implement `MediaDetailsScreen`, `StreamsFinderSheet`, `TrailerModal`, `VaultScreen`, `ProfileScreen`, `UniverseTrackerScreen`**
- [ ] **Step 4: Run `npm test` & `npm run typecheck` and verify PASS**
- [ ] **Step 5: Commit**

```bash
git add windows/src/screens/MediaDetailsScreen.tsx windows/src/screens/VaultScreen.tsx windows/src/screens/ProfileScreen.tsx windows/src/screens/UniverseTrackerScreen.tsx windows/src/components/StreamsFinderSheet.tsx windows/src/components/TrailerModal.tsx windows/src/components/ProfilePinModal.tsx windows/src/components/QuickProfileSwitcher.tsx windows/src/tests/detailsVaultProfile.test.tsx
git commit -m "feat(windows): add Media Details, Stream Finder, Vault, Profiles, and Universe Tracker screens"
```

---

## Task 11: Native `libmpv` FFI Engine, `mpv_backdrop` HWND Sync, SMTC Media Keys & External Player

**Files:**
- Create: `windows/src-tauri/src/player/mod.rs`, `player/mpv_ffi.rs`, `player/mpv_backdrop.rs`, `player/smtc.rs`, `player/external_player.rs`
- Test: `windows/src-tauri/src/player/tests.rs` (including Review Focus #2 HWND state transitions & Review Focus #5 header arg serialization)

**Interfaces:**
- Consumes: `LocalServer` proxy URL, Windows `win32`/`DWM` APIs
- Produces (Tauri IPC commands + events):
  - `player_open(payload: MpvOpenRequest)` (sets `--http-header-fields`, `--user-agent`, `--referrer`, `--vo=gpu-next`/`--vo=gpu`, `--hwdec=auto-safe`, creates/shows `mpv_backdrop` behind `main_window`)
  - `player_set_paused(bool)`, `player_seek(seconds_f64, exact: bool)`, `player_set_volume(0..150)`, `player_set_speed(0.25..3.0)`
  - `player_set_audio_track(id)`, `player_set_sub_track(Option<i64>)` (`None` maps strictly to `"no"` to disable subs!), `player_add_external_sub(path_or_url)`
  - `player_set_delays(audio_ms, sub_ms)`, `player_set_aspect(mode)`, `player_set_dsp(preset)` (`"night" | "voice" | "bass" | "off"`), `player_set_sub_style(style)`
  - `player_stop_and_hide()` (stops playback + `ShowWindow(mpv_hwnd, SW_HIDE)`)
  - `open_in_external_player(player_kind, url, title)` (`VLC`, `mpv`, `MPC-HC`)
  - Event stream `mpv://state` (`positionSec`, `durationSec`, `paused`, `buffering`, `tracks`, `eofReached`, `error`)

- [ ] **Step 1: Write failing Rust tests in `player/tests.rs`**

Assert:
  1. `build_mpv_header_args` correctly escapes custom `Referer`, `Origin`, `Cookie`, and `User-Agent`.
  2. Setting subtitle track `None` sends `"no"` (not empty or invalid index) to mpv `sid` property.
  3. **Review Focus #2 pinned test:** `BackdropSyncState` transitions compute exact clipped viewport rect in windowed (minus 32px titlebar) vs fullscreen `(0,0,W,H)` and issue `hide = true` when `player_active == false` or `main_minimized == true`.

- [ ] **Step 2: Implement `mpv_ffi.rs`, `mpv_backdrop.rs` (owned `WS_EX_NOACTIVATE` Win32 window + Tauri `Moved/Resized/Focused` hook), `smtc.rs` (Windows hardware Play/Pause/Next/Previous integration), `external_player.rs`**
- [ ] **Step 3: Verify via `cargo test player::` (on CI / Rust toolchain)**
- [ ] **Step 4: Commit**

```bash
git add windows/src-tauri/src/player
git commit -m "feat(windows): embed libmpv FFI engine, mpv_backdrop HWND sync, SMTC, and external player"
```

---

## Task 12: Full 1:1 BYNGE Glass Player HUD, Shortcuts, Gestures, DSP/Subtitles, Failover & PiP

**Files:**
- Create: `windows/src/player/PlayerScreen.tsx`, `windows/src/player/PlayerControls.tsx`, `windows/src/player/PlayerGestures.ts`, `windows/src/player/PlayerSheets.tsx`, `windows/src/player/PlayerSidePanel.tsx`, `windows/src/player/EpisodeSelectorPanel.tsx`, `windows/src/player/SkipIntroOverlay.tsx`, `windows/src/player/NextEpisodeCountdownOverlay.tsx`, `windows/src/player/FailoverPill.tsx`
- Create: `windows/src/state/usePlayerStore.ts`
- Test: `windows/src/tests/playerHud.test.tsx`

**Interfaces:**
- Consumes: `bridge.player.*` (`mpv://state` events), `bridge.catalogs.get_skip_intervals`, `bridge.catalogs.search_subdl_subtitles`, `usePreferencesStore`
- Produces: `<PlayerScreen />` toggling `data-player-active="true"` on mount and cleanly restoring `"false"` + `bridge.player.stopAndHide()` on unmount/Esc-exit; always-on-top Mini-Player (`PiP`) window mode toggle.

- [ ] **Step 1: Write failing Vitest tests in `windows/src/tests/playerHud.test.tsx`**

Verify:
  1. Selecting **"Off"** in Subtitle sheet calls `bridge.player.setSubTrack(null)` cleanly and updates active subtitle badge to `"Off"`.
  2. Double-click left/right trigger localized seek pill (`-10s` / `+10s`) with zero full-screen flash overlay.
  3. Lock Screen mode (`isLocked: true`) suppresses HUD clicks/keyboard shortcuts (`Space`/`Left`/`Right`) until Unlock button clicked.
  4. Playback error on primary stream triggers `FailoverPill` auto-switch to next stream candidate.
  5. Unmounting `PlayerScreen` guarantees `bridge.player.stopAndHide()` is invoked.

- [ ] **Step 2: Run `npm test -- playerHud` to verify FAIL**
- [ ] **Step 3: Implement `usePlayerStore.ts` + all Player HUD React components matching Android `PlayerScreen.kt` & `PlayerControls.kt` plus desktop mouse/wheel/keyboard shortcuts (`Space`, `K`, `F`, `F11`, `M`, `Left/Right`, `Up/Down`) and PiP always-on-top mode**
- [ ] **Step 4: Run `npm test` & `npm run typecheck` and verify PASS**
- [ ] **Step 5: Commit**

```bash
git add windows/src/player windows/src/state/usePlayerStore.ts windows/src/tests/playerHud.test.tsx
git commit -m "feat(windows): build 1:1 BYNGE Glass Player HUD, gestures, subtitles, failover, and PiP"
```

---

## Task 13: Two-Pane Settings Hub & All 9 Settings Pages (`SettingsSearch` -> `About`)

**Files:**
- Create: `windows/src/screens/settings/SettingsRootScreen.tsx` (two-pane searchable sidebar + detail pane)
- Create: `windows/src/screens/settings/pages/AppearanceSettingsPage.tsx`, `PlaybackSettingsPage.tsx`, `PluginsSettingsPage.tsx`, `CatalogRegionsSettingsPage.tsx`, `IntegrationsSettingsPage.tsx`, `StorageSettingsPage.tsx`, `BackupSettingsPage.tsx`, `UpdateSettingsPage.tsx`, `DeveloperOptionsPage.tsx`, `AboutSettingsPage.tsx`
- Create: `windows/src/screens/settings/components/ProviderDetailSheet.tsx`
- Test: `windows/src/tests/settingsPages.test.tsx`

**Interfaces:**
- Consumes: `usePreferencesStore`, `bridge.plugins.*`, `bridge.debrid.*`, `bridge.sync.*`, `bridge.downloads.*`, `bridge.updater.*`
- Produces: Complete settings management, Debrid Section 1 + Trakt/Simkl OAuth + optional BYO API Key inputs (`TMDB`, `SubDL`, `Trakt`, `Simkl`, `Freekz`), JSON v3 Export/Import UI, Repo Plugin URL manager, Developer DoH/plugin log inspector, About SmartScreen guidance.

- [ ] **Step 1: Write failing Vitest tests in `windows/src/tests/settingsPages.test.tsx`**

Verify `SettingsSearch` filters pages across all sections, toggling Debrid reveals `Real-Debrid`/`AllDebrid`/`TorBox` key editor, custom API key override fields persist through `usePreferencesStore`, and Accent/AMOLED/Glass switches call `applyThemeAttributes`.

- [ ] **Step 2: Run `npm test -- settingsPages` to verify FAIL**
- [ ] **Step 3: Implement `SettingsRootScreen` and all Settings subpages & sheets**
- [ ] **Step 4: Run `npm test` & `npm run typecheck` and verify PASS**
- [ ] **Step 5: Commit**

```bash
git add windows/src/screens/settings windows/src/tests/settingsPages.test.tsx
git commit -m "feat(windows): implement split-pane Settings Hub, Debrid/API key UI, Plugins UI, and Backup UI"
```

---

## Task 14: Windows Self-Updater (`win-v*`), Installer Polish & First Complete `.exe` Release Verification

**Files:**
- Create: `windows/src-tauri/src/updater/mod.rs`
- Test: `windows/src-tauri/src/updater/tests.rs`
- Verify/Tune: `.github/workflows/windows.yml`, `windows/src-tauri/tauri.conf.json` (NSIS installer branding, desktop shortcut, Evergreen WebView2 bootstrapper, file association `.bynge`)

**Interfaces:**
- Consumes: `AppHttpClient` querying GitHub Releases API `/repos/Iajahaua/BYNGE-Android/releases`
- Produces: `check_windows_update(current_version) -> Result<WindowsUpdateInfo>` (filters strictly `tag_name.starts_with("win-v")` and picks `.exe` setup asset), `download_and_launch_installer(url) -> Result<()>` (downloads to `%TEMP%`, verifies size/hash, spawns installer cleanly and exits app).

- [ ] **Step 1: Write failing Rust tests in `updater/tests.rs` verifying `win-v*` tag comparison (`win-v1.0.1 > win-v1.0.0`) ignores Android `v1.0.99` releases and selects `.exe` asset over portable `.zip`**
- [ ] **Step 2: Implement `updater/mod.rs` + wire into `UpdateSettingsPage.tsx` & `HomeUpdateBanner.tsx`**
- [ ] **Step 3: Run full local verification suite (`npm run typecheck; npm test; npm run build`) and push feature branch / run CI `verify-windows` (`windows-latest` compiles Rust + bundles `.exe` dry-run artifact without publishing a public release)**
- [ ] **Step 4: Commit & verify green CI `verify-windows` workflow, then tag `win-v1.0.0` (only when user confirms final release!)**

```bash
git add windows/src-tauri/src/updater windows/src-tauri/tauri.conf.json .github/workflows/windows.yml
git commit -m "feat(windows): add win-v* OTA self-updater and finalize NSIS installer bundling"
```

---

## Self-Review Check (Against `2026-12-13-bynge-windows-design.md`)
- **Spec Coverage:** Every section (Goals/Exclusions, Toolchain/Secrets, CI/OTA isolation, Obsidian/AMOLED/Glass Design System, Adaptive AppShell, Splash/Onboarding/Home/Search/Details/Vault/Profiles/Universe, `libmpv` + `mpv_backdrop` + Full Glass HUD/SMTC/External Player/PiP, `rquickjs` Plugin Sandbox + WebView2 `BrowserBridge`, DoH DNS + Axum Proxy, Debrid + `librqbit` P2P + Downloader, Trakt/Simkl OAuth WebView + JSON v3 Backup, Split-Pane Settings + All 9 Pages, `win-v*` Updater) maps 1:1 to Tasks 1–14.
- **Type & Interface Consistency:** `AppShell`, `applyThemeAttributes`, `build_history_id`, `LocalServer`, `execute_get_streams`, `resolve_debrid_stream`, `P2pManager`, `open_oauth_interceptor`, `export_configuration_json`, `player_open`/`player_set_sub_track(None -> "no")`/`player_stop_and_hide`, `check_windows_update` match across Rust IPC, Zustand stores, and test tasks.
- **Review Focus Pinned:** All 5 failure modes (`AppUpdateManagerFilterTest` in Task 1, `BackdropSyncState` & unmount test in Tasks 11–12, plugin OOM/timeout test in Task 5, corrupt/token-stripped backup tests in Task 8, header forwarding & EOF P2P range tests in Tasks 4 & 7) are explicitly pinned to tests.
