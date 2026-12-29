# EIGHT Design System (`DESIGN.md`)

- **Brand:** EIGHT — Obsidian Monochrome Cinema Platform
- **Platforms:** Android (`Jetpack Compose`, `com.eight.app`) & Windows Desktop (`Tauri v2 + React`, `com.eight.desktop`)
- **Logo:** Logo #3 (`eight_brand_mark.png`), transparent, no box/border wrapper.

## Color Palette
| Token | Obsidian (Default) | AMOLED | Usage |
| :--- | :--- | :--- | :--- |
| Canvas | `#07080C` | `#000000` | Screen background |
| Surface Low | `#0E1117` | `#0A0B0E` | Cards, folder rows, bento tiles, modals |
| Surface Mid | `#161A24` | `#12141A` | Hover states, inputs, episode cards, inactive chips |
| Surface High | `#1F2432` | `#1A1D26` | Pressed states, skeleton highlights |
| Hairline Border | `rgba(255,255,255,0.08)` | `rgba(255,255,255,0.10)` | `1px`/`1dp` card & chip dividers |
| Accent Primary | `#F4F6FA` | `#FFFFFF` | Solid Play CTAs, active filter/dock pills, progress bars |
| Accent Ink | `#07080C` | `#000000` | Icon/text ink on solid `#F4F6FA` CTAs |
| Text Primary | `#EDF0F5` | `#F2F4F8` | Titles, active labels |
| Text Secondary | `#9CA3B2` | `#9EA6B6` | Synopses, subtitles, inactive nav |
| Text Tertiary | `#666E80` | `#6E7789` | Micro-meta, timestamps |
| Ready / Warn / Danger | `#22C55E` / `#EAB308` / `#EF4444` | same | Stream health, IMDb star, errors |

## Playlist Folder Tints (icon glyph & 12% chip only)
Slate `#94A3B8` · Indigo `#818CF8` · Violet `#A78BFA` · Rose `#FB7185` · Amber `#FBBF24` · Emerald `#34D399` · Sky `#38BDF8` · Teal `#2DD4BF`

## Typography
- **Display / Headings:** `Poppins` (400 / 500 / 600 / 700, bundled offline)
- **Body / UI:** `Inter` (400 / 500 / 600 / 700)
- **Timecodes / Badges / Counters:** `JetBrains Sans` (`font-feature-settings: "tnum"`)

## Radii & Spacing
- Screen padding: `16dp` (mobile), `24–32px` (desktop)
- Posters (2:3): `10dp` / `10px`
- Episode thumbnails (16:9): `8dp` / `8px`
- Bento cards & folder rows: `14dp` / `14px`
- Primary CTAs: `10dp` / `10px` (solid `#F4F6FA`, zero glass)
- Filter chips / dock pill: full pill (`999px`)

## Non-Negotiable Rules
1. Primary CTAs are ALWAYS solid high-contrast `#F4F6FA` with `#07080C` ink.
2. Glass/blur is strictly for floating overlays (scrolled header, dock, player capsule/drawer, modal scrims).
3. Zero fake badges, zero fake aspect-ratio IMAX crop/stretch, zero notification Bell, zero mock counts.
4. Every UI change must be visually inspected via live screenshot (browser for Windows; Compose Preview / `adb` / Mozark for Android) before release.
