# BYNGE Windows Desktop (`windows/`) — Architecture & 1:1 Parity Design Specification

**Date:** 2026-12-13  
**Repository:** `Iajahaua/BYNGE-Android` (`windows/` subdirectory)  
**Status:** Reviewed & Ready for User Approval  
**Target:** Windows 10/11 (x86_64) Desktop Application with 1:1 UI, Theme, Feature, and Plugin Parity with `BYNGE-Android`

---

## 1. Executive Summary & Goals

The user wants the exact BYNGE Android experience running natively on Windows laptop/desktop screens inside the existing `BYNGE-Android` repository under a dedicated `windows/` folder, with the **first `.exe` GitHub Release published only after all features and 1:1 parity are complete**.

### Primary Goals
1. **1:1 Visual & Brand Parity:** Exact Obsidian Silver / OLED Black aesthetic (`#05070B`, `#000000`, `#E8EDF6`, `#E0B451`, `#38D9FF`), Inter + JetBrains Sans typography, Frosted & Liquid Glass surfaces, Asymmetric Ambient Glow, Top-10 Poster-Tinted / Cinema Outline cards, Hero Carousel, Floating Glass Navigation, and full Settings/Profile/Universe UI parity.
2. **1:1 Playback & Codec Superiority (`libmpv`):** Native MKV, HEVC/H.265, AV1, 10-bit HDR, AC3/EAC3/DTS/TrueHD passthrough/downmix, ASS/SSA styled subtitles, embedded & external SubDL + Stremio subtitle addons + local `.srt/.ass/.vtt` files, subtitle styling presets, playback speed (`0.25x–3.0x`), aspect ratio/zoom (`Fit`, `Fill`, `16:9`, `21:9`), audio/subtitle delay sync, EQ/Night Mode/Voice Boost DSP via `mpv` audio filters (`lavfi` / `anequalizer` / `acompressor`), Skip Intro/Outro, Next Episode countdown, and Pip/Mini-player / Always-on-Top window modes.
3. **100% `.js` Provider Plugin, Debrid & P2P Parity:** Run the exact same BYNGE `.js` scraper plugins and repository manifests (`ProviderRepository` + `PluginRuntime` + `JsUniversalPlugin` + `JsBindings` globals, cheerio DOM, CryptoJS, fetch, AbortController, WebView2 challenge solver for Cloudflare/anti-bot sites), full **Debrid unrestricting (`Real-Debrid`, `AllDebrid`, `TorBox`)**, plus P2P torrent streaming (`librqbit` Rust BitTorrent engine streaming over `127.0.0.1` HTTP range server into `mpv`).
4. **Full Library, Tracker, Profile & Backup Parity:** Multi-profile PIN locks & custom avatars, Local Vault (Watchlist, History, Continue Watching, Custom Playlists, Offline Downloads, Release Calendar), Trakt + Simkl + TMDB two-way sync, Universe Tracker (`UniverseTrackerScreen`), and Android-compatible plain-JSON (`version: 3`) Configuration Backup import/export (`ConfigurationBackupManager`) so settings, profiles, plugins, playlists, watchlist, and history transfer seamlessly between Android and Windows.
5. **Monorepo Coexistence & Release Discipline:** Zero breakage to Android builds or Android in-app OTA (`AppUpdateManager.kt`). Automated CI checks for Windows run safely without publishing unfinished `.exe` builds; the first `.exe` release (`win-v1.0.0`) is created only once all milestones are complete.

### Non-Goals & Anti-Goals
- **No browser/PWA web deployment:** BYNGE relies on CORS-unrestricted scraping, DoH DNS, custom HTTP headers (`Referer`, `Origin`, `User-Agent`), native MKV/HEVC/HDR decoding, and local P2P streaming — things standard browsers cannot do cleanly.
- **No Electron bloat:** Avoid Chromium + duplicated renderer RAM overhead (>400 MB idle) in favor of Tauri v2 + Windows built-in WebView2 (~80–120 MB idle UI shell + native `libmpv`).
- **No unfinished `.exe` releases during development:** Push commits to `main` must NOT publish half-complete `.exe` releases to GitHub Releases.
- **No forked scraper ecosystem:** Do NOT invent a Windows-only plugin format; existing Android/BYNGE `.js` plugins must load and run identically.
- **Desktop adaptation instead of dead mobile stubs:** Drop Android LAN `TvCompanion` (mDNS/UDP phone-to-TV remote & casting) cleanly on desktop (`win-v1.0.0`), replacing external Android `Intent` launchers with `"Open in External Player"` (`VLC`, `mpv`, `MPC-HC`).
- **No unrequested extras outside Android scope:** Keep external subtitles aligned to **SubDL + Stremio Subtitle Addons + Local subtitle files** (no separate OpenSubtitles REST API integration in `win-v1.0.0`).

---

## 2. Constraints & Chosen Architecture

### Environment & Operational Constraints
| Constraint | Impact on Design |
| :--- | :--- |
| **Developer Laptop (3.9 GB RAM, Windows, Node v26.14.0 + npm + Git installed; no local `rustc`/`cargo`/`gh`)** | Frontend (`React + TypeScript + Vite`) builds & unit tests (`Vitest`) run locally cleanly in Node. Rust (`cargo`) and full Tauri `.exe` / NSIS installer bundling run on GitHub Actions `windows-latest` runners (and optional local Rust install later is purely additive). |
| **Single Shared GitHub Repo (`Iajahaua/BYNGE-Android`)** | Android workflow `.github/workflows/ci.yml` currently triggers on ALL pushes to `main`. Must add `paths-ignore` for `windows/**`, `docs/**`, `.github/workflows/windows.yml`. Android `AppUpdateManager.kt` reads `/releases/latest` and parses tags; Windows releases MUST use `win-v*` tags + `make_latest: false` (plus a 5-line defensive guard in `AppUpdateManager.kt` to skip non-`.apk` / `win-` releases). |
| **Embedded Secret / API Keys (`core/build.gradle.kts`)** | TMDB defaults to Android's Cloudflare Worker proxy (`https://euthopiar-vault.sehgalvansh716.workers.dev/3`) and `STATIC_CATALOG_BASE_URL` uses the shared catalog repo so Discovery/Catalogs work immediately. CI (`windows.yml`) injects `TMDB_API_KEY`, `SUBDL_API_KEY`, `TRAKT_CLIENT_ID`, `TRAKT_CLIENT_SECRET`, `SIMKL_CLIENT_ID`, and `FREEKZ_KEY_TOKEN` from GitHub Secrets (`option_env!`) when configured, **AND** `Settings -> Integrations` provides optional user override/custom API key & Client ID fields whenever built-in secrets are blank or overridden. |
| **WebView2 Availability on Windows 10/11** | Windows 11 includes Edge WebView2 Evergreen pre-installed; Windows 10 uses Tauri's bootstrapper / Evergreen check during NSIS setup. |
| **Windows SmartScreen (Unsigned `.exe`)** | First release uses an unsigned NSIS setup `.exe` (`BYNGE-Setup-win-vX.Y.Z-x64.exe`) + portable `.zip` built on CI. Documentation/About screen notes standard SmartScreen ("More info -> Run anyway") until code-signing certificates are configured. |

### Technology Stack (Option 1 — Selected)
- **App Shell & Native Core:** **Tauri v2** (Rust)
  - Window management (borderless custom Obsidian titlebar + minimize/maximize/close + fullscreen F11 + mini-player PiP always-on-top window).
  - SQLite persistence (`rusqlite` / `tauri-plugin-sql`) mirroring Android's `AppDatabase` (`watchlist`, `playback_history`, `top_ten`, `download_auth_context`, plus `profiles`, `playlists`, `plugins_meta`, `cache_kv`).
  - DoH DNS + Cookie-jar HTTP client (`reqwest` with custom Cloudflare `1.1.1.1/dns-query` & Google `8.8.8.8/dns-query` `hickory-resolver` / DoH JSON resolver matching `DohDns.kt`).
  - Local HTTP reverse proxy / range server (`axum` on `127.0.0.1:<ephemeral_port>`) serving P2P torrent byte streams (`rqbit`), custom-header proxied HTTP streams when needed, and offline downloaded media files.
  - Native Windows P2P Engine (`librqbit` crate) with clean session lifecycle, peer/seed speed telemetry, sequential piece prioritization (`first/last piece` priority for instant seek), and bandwidth/storage caps matching `P2pStreamingEngine.kt` & `StorageSettingsPage.kt`.
- **Video Playback Engine:** **Embedded `libmpv` (`mpv-2.dll`) via Owned `WS_EX_NOACTIVATE` Native Backdrop Window (`mpv_backdrop`)**
  - Rather than forcing MKV/HEVC/HDR/ASS streams through HTML5 `<video>` or spawning a second Chromium WebView2 process (which wastes RAM on 4 GB laptops), `libmpv` renders onto a lightweight native Win32 popup/tool window (`mpv_backdrop`, `WS_POPUP`, `WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE`, zero taskbar entry) positioned directly underneath the transparent Tauri `main_window` (`transparent: true` in `tauri.conf.json`).
  - **Window synchronization & compositing:**
    - When `PlayerScreen` is NOT active, React renders an opaque background (`#05070B` or `#000000` OLED) and `mpv_backdrop` stays hidden (`SW_HIDE`).
    - When `PlayerScreen` mounts, `mpv_backdrop` is shown cleanly (`SW_SHOW`) aligned to the viewport rect and locked immediately behind `main_window` via `SetWindowPos(mpv_hwnd, main_hwnd, ...)` on every move, resize, focus, minimize, restore, and fullscreen (`F11`) event.
    - All mouse clicks, scroll gestures, focus, and hardware media keys land natively on `main_window`; Desktop Window Manager (DWM) composites true CSS `backdrop-filter: blur()` Liquid Glass HUD controls (`PlayerControls`, `SkipIntroOverlay`, `NextEpisodeCountdownOverlay`, `PlayerSidePanel`, `PlayerSheets`) directly over live `--vo=gpu-next --gpu-api=d3d11` (fallback `--vo=gpu`) `mpv` frames with zero Win32 `WS_CHILD`/`WS_CLIPCHILDREN` airspace glitches.
- **UI Framework:** **React 18 + TypeScript + Vite + Tailwind CSS v4**
  - Desktop mouse/keyboard ergonomics + exact Android Compose visual fidelity.
  - Icons: `lucide-react` matching `LucideIcons.kt` + exact SVG ports of custom icons from `ByngeExtendedIcons.kt` / `res/drawable/` (`skip_back_10`, `skip_forward_10`, lock, dock, FHD, Brand badges).
- **Plugin JS Runtime:** **`rquickjs` (QuickJS-NG in Rust) + Tauri Hidden WebView2 (`BrowserBridge`)**
  - Uses QuickJS-NG inside Rust for identical JS language semantics to Android's QuickJS (`JsRuntime.kt` / `JsBindings.kt`), sub-5ms startup, bounded 64 MB per-invocation heap, direct async `reqwest` DoH HTTP bridging, native Rust HTML CSS-selector bridge (`scraper` exposing `$()` matching `DomBridge`), native Rust crypto (`CryptoBridge` for AES/MD5/SHA1/SHA256/HMAC), and a hidden Tauri `WebviewWindow` (`visible: false`) for Cloudflare/WAF challenge clearance (`browser` bridge).

---

## 3. High-Level Directory Layout (`windows/` + CI Isolation)

Nothing inside `BYNGE-Android/app` or `BYNGE-Android/core` UI/business logic is rewritten; instead:

```text
BYNGE-Android/
├── .github/workflows/
│   ├── ci.yml                  # UPDATED: paths-ignore ['windows/**', 'docs/**', '.github/workflows/windows.yml']
│   └── windows.yml             # NEW: CI build-check on windows/**; release ONLY on explicit trigger after parity complete
├── app/                        # Existing Android app (1 minimal optional OTA guard in AppUpdateManager.kt)
├── core/                       # Existing Android core library
├── docs/superpowers/specs/
│   └── 2026-12-13-bynge-windows-design.md
└── windows/                    # NEW: Dedicated Windows Desktop workspace
    ├── package.json            # React 18, Vite, TypeScript, Tailwind CSS, lucide-react, zustand, vitest
    ├── index.html
    ├── tsconfig.json
    ├── vite.config.ts
    ├── scripts/
    │   └── fetch-mpv.ps1       # Downloads/verifies pinned libmpv-2.dll x64 archive (SHA256 checked) for CI & dev
    ├── src/                    # React + TypeScript UI & State (1:1 parity with com.bynge.ui.*)
    │   ├── styles/
    │   │   ├── tokens.css      # Color.kt, Dimens.kt, Shape.kt, Type.kt, GlassTokens
    │   │   └── glass.css       # Frosted (24px blur) & Liquid (optical rim/refraction) classes
    │   ├── assets/fonts/       # Copied Inter & JetBrains Sans .ttf/.woff2 from app/src/main/res/font/
    │   ├── state/              # Zustand stores mirroring Android ViewModels & PreferencesRepository
    │   ├── bridge/             # Typed Tauri invoke() & listen() wrappers + event bus
    │   ├── components/         # Shared UI primitives matching app/ui/components/*
    │   ├── navigation/         # AppShell (Floating Pill Bottom / Adaptive Left Rail / Custom Titlebar)
    │   ├── screens/            # Splash, Onboarding, Home, Search, Details, Vault, Profile, Universe, Settings
    │   ├── player/             # PlayerScreen, MpvSurface, PlayerControls, Gestures, SidePanel, Sheets, Subtitles, Cast/External
    │   └── tests/              # Vitest suites (token parity, UI state, backup schema, shortcut map, mock bridge)
    └── src-tauri/              # Rust Tauri v2 backend
        ├── Cargo.toml
        ├── build.rs
        ├── tauri.conf.json
        ├── capabilities/
        ├── icons/              # Copied & converted BYNGE icons -> .ico / .png
        ├── libs/               # CI-populated libmpv-2.dll (gitignored)
        └── src/
            ├── main.rs / lib.rs
            ├── db/             # SQLite migrations & DAOs (Watchlist, History, Top10, Profiles, Playlists, Downloads, AuthContext)
            ├── net/            # DoH DNS resolver (1.1.1.1 + 8.8.8.8), cookie jar, HTTP proxy/range server
            ├── plugins/        # Repo manager, manifest parser, QuickJS-NG JsRuntime, JsBindings, Headless WebView2 resolver
            ├── catalogs/       # TMDB, Stremio addon, Static catalogs, Top10 aggregator, SubDL subtitles
            ├── debrid/         # DebridManager + Real-Debrid, AllDebrid & TorBox HTTP/magnet unrestrict clients
            ├── sync/           # Trakt, Simkl, in-app OAuth WebView interceptor, MediaSyncManager, Android JSON v3 backup
            ├── p2p/            # librqbit BitTorrent engine + sequential HTTP range bridge
            ├── downloads/      # Multi-connection HTTP & P2P background downloader + auth headers context
            ├── player/         # libmpv C-API FFI / child HWND manager, event loop, track/delay/DSP/aspect commands
            └── updater/        # Windows self-updater checking GitHub Releases filtered strictly to `win-v*` tags & `.exe`/`.msi` assets
```

---

## 4. 1:1 UI, Theme & Feature Parity Matrix

Every module from `app/src/main/java/com/bynge/` maps directly to its Windows counterpart:

### 4.1 Design System & Visual Tokens
- **Themes:**
  - `Obsidian Silver` (Default): `#05070B` background, `#0D111A` SurfaceLow, `#121722` SurfaceMid, `#1A2130` SurfaceHigh.
  - `AMOLED / True OLED`: `#000000` background & surface, `#0A0A0A` elevated surface.
  - `Reduce Motion`: Honors both user toggle and Windows OS `SystemParametersInfo` animation preference.
- **Accents (`ByngeAccent`):**
  - `SILVER` (Platinum Silver `#E8EDF6`)
  - `GOLD` (Cinema Gold `#E0B451`)
  - `CYAN` (Optical Cyan `#38D9FF`)
- **Glass Styles (`GlassStyle`):**
  - `FROSTED`: 24px CSS backdrop-blur with subtle hairline border (`rgba(255,255,255,0.08)`).
  - `LIQUID`: Multi-stop specular rim gradient, subtle inner highlight, optical tint refraction, hover sheen.
- **Typography:** Exact embedded `Inter` (Regular/Medium/SemiBold/Bold) & `JetBrains Sans` (`MonoTechFontFamily`) bundled from `app/src/main/res/font/`.
- **Card Scales & Labels:**
  - `CardScaleMode`: `Flagship` (default), `Balanced`, `Compact`.
  - `Top10Style`: `PosterTinted` (blurred poster color bleed + glowing etched rank number) & `CinemaOutline`.
  - `SectionLabelStyle`: `AccentBar`, `Eyebrow`, `RuleLine`.
- **Window Chrome & Adaptive Desktop Navigation:**
  - Custom frameless dark Chromium titlebar (32px height, unobtrusive BYNGE emblem, active profile pill, offline/P2P badge, minimize/maximize/close) seamlessly blending into the Hero backdrop (and auto-hidden in Player Fullscreen).
  - `FloatingNavbar` parity: On narrow/compact window widths (< 900px), displays the **Floating Obsidian Glass Pill** bottom navbar (`Home`, `Search`, `Vault`, `Profile`). On wide laptop/desktop widths (>= 900px), users can toggle between **Floating Glass Pill** (default signature BYNGE look!) or **Docked Glass Left Rail** in Appearance Settings (`NavbarLayoutMode`), with scroll-reactive subtle fade/reveal and keyboard shortcuts (`Ctrl+1..4`, `Ctrl+K` or `/` for Search, `Esc` to back).

### 4.2 Screens & User Flows
| Android Package / Screen | Windows Parity Scope |
| :--- | :--- |
| `ui/splash` (`CinematicSplashScreen`, `AppIgnitionSequence`) | Skippable obsidian obsidian-flare ignition animation (< 1.2s) warming SQLite, profiles, and plugin runtime. |
| `ui/onboarding` (`OnboardingStepHeader`, Walkthrough) | First-launch onboarding: Profile creation, Accent/Glass picker, Optional starter Repo Plugins URL import, P2P consent notice, Spotlight Walkthrough overlay (`SpotlightWalkthroughOverlay`). |
| `ui/home` (`HomeScreen`) | Full-bleed Hero Carousel with dominant poster/backdrop ambient glow (`AsymmetricAmbientGlow`), Frosted Metadata Bar, Trailer preview button, Watchlist/Play quick actions; Continue Watching row with progress bars & episode badges; Top 10 Ranked rows; Trending/Popular/Genre/Stremio Catalogs/Watchlist rows; `HomeUpdateBanner` (Windows release alerts); `MediaQuickActionsSheet` on **Right-Click or Long-Press**. |
| `ui/search` (`SearchScreen`) | Instant live search across TMDB + installed Stremio catalog addons; Media Type chips (`All`, `Movies`, `Series`, `Anime`), Genre/Year/Rating filters, Recent Searches history, Voice/Clear shortcut, `Ctrl+K` global focus. |
| `ui/details` (`MediaDetailsScreen`) | Cinemascope backdrop + logo (`TrimTransparentTransformation` PNG handling via canvas/CSS), cast/crew horizontal rail, Season selector dropdown + Episode cards with watched/progress indicators, Source Scraper Trigger ("Find Streams") streaming live results grouped/sorted by Provider / Quality (`4K`, `1080p`, `720p`) / Seeders / Debrid / Cached / Ping, **Torrent Magnet vs Direct Stream badge**, Download trigger, Trailer modal (embedded YouTube/MPV), Recommendations & Collection links, IMDb/TMDb/RT ratings. |
| `ui/library` (`LibraryScreen`) | Unified **Vault** with tabs matching Android: `Watchlist`, `Continue Watching` / `History`, `Custom Playlists` (create/rename/reorder/add/remove), `Downloads` (active progress queue, pause/resume/cancel, open folder in Explorer, play offline file with preserved auth metadata), and `Release Calendar` (upcoming episodes for tracked shows). |
| `ui/profile` (`ProfileScreen`, `QuickProfileSwitcherDialog`) | Multi-profile switcher on launch or top bar, custom uploaded avatar cropping/storage, 4-digit PIN lock (`PBKDF2`/`SHA-256` salted hash in SQLite), Kids/Filtered profile toggle, Trakt/Simkl quick profile stats card. |
| `ui/universe` (`UniverseTrackerScreen`) | Exact Universe / Franchise Watch-Order Tracker (MCU, Star Wars, DC, Anime chronological/release timelines with completion progress). |
| `ui/player` (`PlayerScreen` + sub-modules) | **Full 1:1 BYNGE Glass Player HUD over native `libmpv`:** Play/Pause (`Space`/`K`), Double-click or Left/Right (`±10s` custom configurable `seekDurationSec`, zero flash bug!), Up/Down volume + Mouse Wheel volume OSD, Left/Right edge vertical drag for App Brightness/Contrast & Volume (matching `PlayerGestures.kt`), Lock Screen mode (`LockScreenOverlay` blocks mouse hover/clicks except floating Unlock button), `EpisodeSelectorPanel` slide-over, `PlayerSidePanel` quick drawer, `PlayerSheets` (Sources/Failover switcher, Audio tracks + Audio Delay ms, Subtitle tracks + SubDL/Stremio Addon search + Local `.srt/.ass/.vtt` file load + Subtitle Delay ms + Size/Color/Font/Background/Outline presets via `mpv` ASS styling, Video Decoder/GPU Mode + Playback Speed + Aspect/Zoom + Video Stats / Nerd Info HUD, Audio DSP Night Mode/Voice Boost/Bass), `Open in External Player` (`VLC` / `mpv` / `MPC-HC` launcher with URL/title args), `SkipIntroOverlay`, `NextEpisodeCountdownOverlay` auto-play next episode, `FailoverPill` auto-trying backup stream on fatal decode/network error, Window Mini-Player (`PiP` always-on-top compact frameless window) & Fullscreen (`F`/`F11`/`Double-click`), Media Key / SMTC hardware key integration (`Windows MediaTransportControls`!). |
| `ui/settings` (`SettingsRootScreen` + all pages) | Two-pane desktop split-view (searchable sidebar `SettingsSearch` + detail pane, collapsing gracefully at narrow widths) covering: **Appearance** (Accent, OLED, Glass Frosted/Liquid, Card Scale, Top 10 Style, Section Label Style, Navbar Mode, Language), **Playback** (Default Quality Preference, Auto-Play Next, Skip Intro/Outro, Seek Step Duration, Hardware Acceleration `d3d11va`/`nvdec`/auto, Audio Passthrough AC3/EAC3, Default Audio/Sub Languages, Subtitle Presets, External Player path), **Plugins** (`RepoPluginsScreen`, `PluginManagerScreen`, `ProviderDetailSheet`, per-plugin enable/disable, custom settings schema form, repo URL import/refresh, isolated sandbox test trigger), **Catalog & Regions** (`ContentRegionPreset` ordering & visibility), **Integrations** (Section 1: **Debrid Cloud Services** toggle + active provider dropdown `Real-Debrid` / `AllDebrid` / `TorBox` + masked API key editor; Section 2: **Trakt.tv** Sign in via Device Code or in-app OAuth + Scrobbling toggle; Section 3: **Simkl** Connect via in-app PKCE OAuth interceptor + Scrobbling toggle; plus optional user override/custom API Key & Client ID inputs for **TMDB**, **SubDL**, **Trakt**, **Simkl**, **Freekz**, and GitHub OTA token), **Storage & P2P** (Download directory picker — default `Videos\BYNGE`, P2P enable/consent, Max Upload/Download KB/s, Cache limit & Clear Cache breakdown), **Backup & Restore** (Plain UTF-8 JSON `version: 3` import/export compatible two-way with Android `ConfigurationBackupManager`), **Updates** (`win-v*` GitHub Releases checker + in-app `.exe` installer launch), **Developer Options** (Plugin console logs, `mpv` stats overlay, DoH diagnostics), **About**. |

---

## 5. Deep Dive: Core Technical Challenges & Exact Solutions

### 5.1 Compositing `libmpv` Video + BYNGE Liquid Glass HTML HUD
- **Problem:** HTML5 `<video>` fails on Matroska (`.mkv`), HEVC/H.265 without paid Windows Store codecs, 10-bit Hi10P anime, AC3/EAC3 audio, styled `.ass` subtitles, and custom stream `Referer`/`Origin`/`Cookie` headers.
- **Solution (Single Transparent WebView2 + Owned `mpv_backdrop` Win32 HWND):**
  1. On app startup, Tauri initializes `main_window` with `transparent: true` in `tauri.conf.json`.
  2. When `PlayerScreen` is NOT active, HTML `<body>` paints opaque `var(--bg-app)` (`#05070B` or `#000000` OLED) and the native `mpv_backdrop` window remains hidden (`SW_HIDE`). `backdrop-filter: blur(...)` renders directly over page content with zero extra GPU overhead.
  3. When `PlayerScreen` mounts, the player canvas clears to `background: transparent` and Rust shows `mpv_backdrop` (`WS_POPUP`, `WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE`) hosted inside `--wid=<mpv_hwnd>` right behind `main_window` (`SetWindowPos(mpv_hwnd, main_hwnd, x, y, w, h, SWP_NOACTIVATE | SWP_SHOWWINDOW)`).
  4. Window events (`Moved`, `Resized`, `Minimized`, `Restored`, `Focused`, DPI scale changes) keep `mpv_backdrop` synchronized to `main_window`'s exact video viewport (minus the 32px custom titlebar when windowed; full `0,0,W,H` in F11 fullscreen), avoiding `WS_CHILD` / `WS_CLIPCHILDREN` airspace bugs across Windows 10 & 11 GPU drivers while using only **one** WebView2 process.
  5. Playback Settings offers `--vo=gpu-next --gpu-api=d3d11` (default hardware DComp) with `--vo=gpu` fallback mode.

### 5.2 Debrid Pipeline (`Real-Debrid`, `AllDebrid`, `TorBox`) & OAuth Flows
- **Debrid Stream Resolution (`src-tauri/src/debrid/`):** Mirrors `core/debrid/` (`DebridManager.kt`, `RealDebridClient.kt`, `AllDebridAndTorBoxClients.kt`). When enabled in Integrations with an API key for the active provider (`Real-Debrid`, `AllDebrid`, `TorBox`), torrent/magnet streams from scrapers or Stremio addons check instant cache availability and unrestrict into direct high-speed HTTPS URLs before falling back to `librqbit` P2P streaming.
- **In-App OAuth Interceptor (`Simkl` & `Trakt`):** `SimklClient` uses PKCE Authorization Code flow with hardcoded `REDIRECT_URI = "Euthopiar://auth/simkl"` and Trakt PKCE redirects through `https://thearcreactorguy.github.io/Euthopiar/auth/trakt/` to `Euthopiar://auth/trakt`. On Windows, clicking Sign In opens an embedded Tauri `WebviewWindow` modal and intercepts navigation to `Euthopiar://auth/...` directly in Rust (`on_navigation`), extracting `code` & `state` cleanly on both NSIS installer and portable `.zip` builds with zero Windows Registry edits or OAuth app redirect URI changes. Trakt also supports Device Code flow inside `IntegrationsSettingsPage`.

### 5.3 100% BYNGE `.js` Plugin Runtime & Challenge Bypass
- **Architecture:**
  1. `RepoManager` fetches plugin repository JSON manifests via DoH `reqwest` and caches `.js` plugin files + metadata in `%APPDATA%\com.bynge.desktop\plugins\`.
  2. `PluginSandbox` executes each plugin in an isolated **QuickJS-NG (`rquickjs`)** context per invocation (with configurable timeout e.g. 25s + `AbortController` cancellation when user navigates back or cancels search).
  3. **Exact `JsBindings` Compatibility Surface injected before plugin evaluation:**
     - Globals: `SCRAPER_ID`, `SCRAPER_SETTINGS` (per-plugin user settings persisted in SQLite), `TMDB_API_KEY`, `FREEKZ_KEY_TOKEN`, `console` (captured to Developer Log buffer).
     - `fetch(url, options)` & `AbortController`: Dispatched via Rust `reqwest` with DoH DNS (`DohResolver`), persistent per-domain cookie jar, gzip/br/zstd decompression, custom headers, and `responseType` (`text`/`json`/`arrayBuffer`).
     - `storage` (`get`, `set`, `remove`, `clear`): Scoped per `SCRAPER_ID` in SQLite (`plugin_kv` table).
     - `setTimeout` / `clearTimeout` / `setInterval` / `clearInterval`.
     - `atob` / `btoa`, `Buffer` polyfill, `URL` / `URLSearchParams`, `TextEncoder` / `TextDecoder`.
     - `CryptoJS` / `crypto` (`AES`, `CBC`/`ECB`, `MD5`, `SHA1`, `SHA256`, `HMAC-SHA256`, `Base64`, `Utf8`, `Hex`, `enc`) backed by native Rust crypto crates for instant speed.
     - `cheerio.load(html)` (`DomBridge`) supporting standard CSS selectors (`find`, `text`, `attr`, `html`, `each`, `map`, `first`, `last`, `eq`, `parent`, `children`, `next`, `siblings`, `length`).
     - `require(mod)`: Resolves `'cheerio'`, `'crypto-js'`, `'url'`, `'buffer'` cleanly to injected modules.
     - `extractorSdk`: Built-in unpackers (`unpack` Dean Edwards p.a.c.k.e.r, Filemoon, StreamTape, VidHide, etc.) matching Android's `JsBindings.kt`.
     - **`browser` (`HeadlessWebResolver`)**: Spawns a short-lived invisible Tauri `WebviewWindow` (`visible: false`, randomized realistic UA, cookie sync back to Rust `reqwest` jar) for pages requiring real JS evaluation / Cloudflare Turnstile / WAF cookie clearance, returning rendered HTML + cookies + intercepted XHR/m3u8 URLs!
  4. **Stream Header Passthrough to `mpv`:** Every `StreamSource` returned by `getStreams()` carries `url`, `headers` (`Referer`, `Origin`, `User-Agent`, `Cookie`, `Authorization`), `quality`, `subtitles`, `isTorrent`. Rust converts HTTP headers directly into `mpv` properties (`--http-header-fields=...`, `--user-agent=...`, `--referrer=...`) — ensuring streams that reject bare requests play smoothly.

### 5.4 DoH DNS & Censored ISP Bypass
- Replicates `DohDns.kt`:
  - Custom `reqwest::dns::Resolve` implementation querying `https://cloudflare-dns.com/dns-query` (`application/dns-json`) and `https://dns.google/resolve` in parallel/fallback using hardcoded bootstrap IPs (`1.1.1.1`, `1.0.0.1`, `8.8.8.8`, `8.8.4.4`), caching A/AAAA answers in memory for 15 minutes, falling back to OS system DNS only if offline/blocked.
  - Preserves TLS validation cleanly and exposes a local HTTP proxy relay (`http://127.0.0.1:<port>/proxy?id=...`) for `libmpv` whenever DoH resolution is required for a blocked video CDN domain (since `mpv`'s internal FFmpeg uses system Winsock DNS unless routed through our local DoH-enabled Rust proxy).

### 5.5 P2P Torrent Engine (`librqbit`) & Downloads
- `librqbit` runs inside Tauri async runtime:
  - Accepts `magnet:?...`, `.torrent` URLs, or `infoHash`.
  - Streams any selected video file over `http://127.0.0.1:<port>/torrent/<hash>/<file_idx>` supporting `206 Partial Content` byte ranges so `mpv` can scrub/seek anywhere in a 20 GB 4K Remux immediately.
  - Sequential / head+tail piece prioritization (`moov` atom / Matroska `Cues` index priority).
  - Live telemetry emitted to HUD (`peers`, `seeds`, `download_kbps`, `upload_kbps`, `buffer_percent`).
  - Honors user `P2P Consent` modal (`P2pConsentDialog` parity) and Storage limits (max upload/download KB/s, auto-clean cache on exit / cache cap).
- **HTTP & Torrent Downloads:**
  - Downloads stored in configurable folder (default `%USERPROFILE%\Videos\BYNGE`), tracked in SQLite with resume support, download metadata (`tmdb_id`, title, episode, poster, `DownloadAuthContext` headers/cookies), and direct offline playback in `mpv`.

### 5.6 Data Persistence & Android Backup Compatibility
- **SQLite (`%APPDATA%\com.bynge.desktop\bynge.db`):**
  - Tables: `watchlist`, `playback_history`, `top_ten`, `download_auth_context`, `downloads`, `playlists`, `playlist_items`, `profiles`, `preferences`, `installed_plugins`, `plugin_kv`.
- **Android ↔ Windows Configuration Backup Compatibility (`ConfigurationBackupManager.kt`):**
  - Strictly matches Android's plain UTF-8 JSON format (`version: 3`, 15 MB ceiling, exact `PREFERENCES_SCHEMA` keys) for two-way Android ↔ Windows compatibility.
  - Matches Android security semantics: standard configuration exports explicitly strip sensitive tokens/secrets/keys (`token`, `secret`, `api_key`, `code_verifier`, etc.) so backups remain portable and safe, while local credentials persist cleanly per Windows profile in SQLite.

---

## 6. Monorepo CI/CD & Release Policy Design

To honor **"isi BYNGE-Android repo ke andar ek alag windows/ folder me workflow, sab kuch ek saath complete hone ke baad hi pehla .exe release bane"** without touching or disrupting Android CI or OTA:

1. **Android CI Isolation (`.github/workflows/ci.yml`):**
   Add `paths-ignore` under `on.push`:
   ```yaml
   on:
     push:
       branches: [ main, master ]
       paths-ignore:
         - 'windows/**'
         - 'docs/**'
         - '.github/workflows/windows.yml'
     workflow_dispatch:
   ```
   Wait: this guarantees Android commits build Android APKs identically, while `windows/` work NEVER triggers unnecessary Android APK builds or version bumps!

2. **Windows Build-Check CI vs Final `.exe` Release (`.github/workflows/windows.yml`):**
   - **Job 1 (`verify-windows`):** Runs on `push` / `pull_request` touching `windows/**` or `.github/workflows/windows.yml`, or `workflow_dispatch`:
     - Uses `actions/checkout`, `actions/setup-node` (`npm ci`, `npm run typecheck`, `npm test`, `npm run build`), `dtolnay/rust-toolchain` + `Swatinem/rust-cache` (`cargo test --manifest-path windows/src-tauri/Cargo.toml`, `cargo check`).
     - Runs fast compile + unit-test verification (~3–4 min with Rust cache) and uploads NO public GitHub Release.
   - **Job 2 (`build-and-release-windows`):** Runs **ONLY** when:
     - Tag matches `win-v*` (e.g., `win-v1.0.0`), **OR**
     - Manual `workflow_dispatch` with input `build_installer: true` (and `publish_release: true` to create a GitHub Release).
     - Fetches pinned `libmpv-2.dll` x64 via `windows/scripts/fetch-mpv.ps1` (verified against pinned SHA-256 hash).
     - Injects API secrets (`TMDB_API_KEY`, `SUBDL_API_KEY`, `TRAKT_CLIENT_ID`, `TRAKT_CLIENT_SECRET`, `SIMKL_CLIENT_ID`, `FREEKZ_KEY_TOKEN`, `STATIC_CATALOG_BASE_URL`) from GitHub Secrets (`secrets.*`) when configured.
     - Builds `BYNGE-Setup-win-vX.Y.Z-x64.exe` (NSIS installer) + portable `.zip` + SHA-256 checksums.
     - Publishes GitHub Release via `softprops/action-gh-release@v2` with:
       - `tag_name: win-v...`
       - `name: "BYNGE Windows Desktop v..."`
       - `make_latest: "false"` (CRITICAL: so Android's `GITHUB_LATEST_API_URL` is never hijacked by Windows releases!)
   - **Defensive Guard in `AppUpdateManager.kt`:** Update `AppUpdateManager.kt` to skip releases whose `tag_name` starts with `win-` or whose `assets` contain no `.apk` file. That makes Android OTA 100% immune even when a Windows release is listed in `/releases`.

---

## 7. Resilience, Testing & Verification Strategy

### Error Handling
- **Missing/Corrupt `libmpv-2.dll`:** Graceful in-app diagnostic modal + fallback check, never silent crash on launch.
- **Unresponsive/Bad `.js` Plugin:** Per-plugin 25s timeout + QuickJS memory cap (`64 MB` heap limit) + isolated error badge on source sheet (`FailoverPill` auto-tries next working stream if primary fails to buffer within timeout).
- **WebView2 Missing (Legacy Win 10):** Tauri NSIS installer bundles Evergreen Bootstrapper check.
- **Corrupt SQLite / Crash Recovery:** Write-Ahead Logging (`PRAGMA journal_mode=WAL`) + transactional migrations + automatic backup snapshot before schema migration.

### Testing Strategy
1. **Frontend Unit & Parity Tests (`Vitest`):** Theme/color/token parity assertions against Android values, store state transitions (player controls, seek math, lock screen, subtitle presets, profile PIN validation, backup schema import/export round-trip).
2. **Rust Core & Plugin Runtime Tests (`cargo test`):**
   - SQLite schema & migration tests.
   - DoH DNS parser & cache TTL tests.
   - `JsRuntime` integration tests running real JS plugin fixtures (`fetch` mocked, `cheerio` DOM selectors, `CryptoJS` AES/MD5/HMAC, `storage`, `AbortController`, `extractorSdk`).
   - `librqbit` magnet parsing & HTTP range server byte-offset verification.
3. **CI Full Build Verification (`windows-latest`):** Compiles complete Tauri + `libmpv` + WebView2 application end-to-end on clean Windows runner and validates generated `.exe` binary & resource bundling before the first final release tag is pushed.

---

## 8. Resolved Architectural Decisions

1. **Tauri v2 (Rust + WebView2) + `rquickjs` (QuickJS-NG)** over Electron + Node: Keeps idle RAM low (~90–140 MB), avoids shipping Chromium twice, and executes BYNGE `.js` plugins in QuickJS just like Android.
2. **Single Transparent WebView2 + Owned `WS_EX_NOACTIVATE` Native `libmpv` Backdrop Window (`mpv_backdrop`):** Avoids Win32 `WS_CHILD` z-order/airspace glitches and avoids spawning a second WebView2 process, while preserving real CSS `backdrop-filter` Liquid Glass HUD controls on top of live HDR/MKV/ASS video.
3. **`librqbit` in-process Rust BitTorrent Engine + Debrid Unrestricting:** Eliminates Go/Nuvio `.aar` dependency with native Windows sequential HTTP range streaming to `mpv`, paired with full `Real-Debrid` / `AllDebrid` / `TorBox` resolution parity.
4. **In-App OAuth WebView Interceptor:** Keeps existing `Euthopiar://auth/simkl` and `Euthopiar://auth/trakt` redirect URIs working out of the box on Windows (both NSIS installer and portable `.zip`) without touching OAuth app dashboards or Windows Registry schemes.
5. **Android Parity Boundaries (API Keys, Subtitles, Backups, TV Companion):** Supports CI GitHub Secrets + optional user keys in Integrations; uses `SubDL` + Stremio addons + local subtitle files (no extra OpenSubtitles REST client); uses Android's plain UTF-8 JSON `version: 3` backup format stripping tokens; drops `TvCompanion` LAN remote in favor of `Open in External Player` (`VLC`/`mpv`/`MPC-HC`).
6. **Monorepo Release Safety:** `.github/workflows/ci.yml` gets `paths-ignore` for `windows/**` & `docs/**`; `.github/workflows/windows.yml` gates public `.exe` GitHub Releases behind `win-v*` tag / explicit `workflow_dispatch` release input (`make_latest: "false"`), plus a defensive non-APK filter in Android `AppUpdateManager.kt`.
