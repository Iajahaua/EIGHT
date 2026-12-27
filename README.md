# EIGHT

**Monochrome Blade Cinema — Android & Windows Desktop**

Private native streaming app for Android (`com.eight.app`, Kotlin + Jetpack Compose + Media3 ExoPlayer) and Windows Desktop (`com.eight.desktop`, Tauri v2 + React + `libmpv` + `QuickJS-NG` + `librqbit`).

## Highlights

- **EIGHT Obsidian Monochrome UI:** Optical White (`#F4F6FA`) on Obsidian (`#07080C`) & optional AMOLED (`#000000`) with distinct input-native players for desktop (keyboard/mouse capsule, horizontal Episodes drawer, `StatsOsd`, `PiP`) and mobile (touch/thumb `48dp` bar, `Lock`, `Cast`, `PiP`, gestures, `340dp` drawer).
- **Library & Reminders:** `2×2` live-count tiles, 8 muted colored playlist folders, and real `Remind Me` release tracking backed by live TMDB air dates.
- **Universe Tracker (`com.bynge.universe`):** Release-order franchise timelines with watched progress tracking and 1-tap streaming.
- **Native Streaming Core (`:core` & `src-tauri/`):** Nuvio/BYNGE `.js` scrapers, Stremio addons, Real-Debrid / AllDebrid / TorBox, P2P torrent loopback (`NuvioEngine` / `librqbit`), headless WebView media sniffing, subtitles, real `IMAX` / `IMAX Enhanced` / `Open Matte` edition selection (no artificial cropping/stretching), and offline downloads.
- **Cross-Platform Backup v4 (`.eight`):** Portable JSON backup compatible across Android and Windows (also imports legacy `.bynge` / v1–v3 backups) with automatic secret & PIN-hash stripping.
- **In-App OTA Updates:** Automated GitHub Releases builds via `.github/workflows/ci.yml` (`v*`) and `.github/workflows/windows.yml` (`win-v*`) from `Iajahaua/EIGHT` (SHA-256 verified on Windows).
- **Self-Hosting the TMDB Worker:** The app includes a zero-key fallback TMDB proxy URL and supports overriding both your own TMDB API key and a custom Worker URL in **Settings → Integrations**.

## Build

Android (requires env vars `KEYSTORE_BASE64`/`KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD` for release signing):

```bash
./gradlew assembleRelease
```

Windows Desktop:

```bash
cd windows
npm ci
npm run build
npx tauri build
```
