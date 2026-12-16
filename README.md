<div align="center">

# ComponentX

**Open-source Android home screen widget maker, visual widget studio, and AI widget builder — built with 100% Kotlin & Jetpack Compose.**

[![Latest Release](https://img.shields.io/github/v/release/hydergaxi/ComponentX?style=flat-square&color=0ea5e9)](https://github.com/hydergaxi/ComponentX/releases/latest)
[![License: MIT](https://img.shields.io/github/license/hydergaxi/ComponentX?style=flat-square&color=22c55e)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/hydergaxi/ComponentX/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![APK Size](https://img.shields.io/badge/Release%20APK-1.47%20MB-f59e0b?style=flat-square)](https://github.com/hydergaxi/ComponentX/releases/latest)

[Download APK](https://github.com/hydergaxi/ComponentX/releases/latest) · [Features](#features) · [24 Layer Types](#24-native-layer-types) · [AI Widget Builder](#ai-widget-builder) · [`.cxwidget` Format](#cxwidget-format) · [Build from Source](#build-from-source)

</div>

---

**ComponentX** is a lightweight, fast, open-source custom widget engine and visual studio for Android. Design Material You, Nothing OS dot-matrix, Liquid Glass, Clay, Cyber, Neon, Retro, or minimal widgets from scratch, customize **160 built-in templates**, or generate complete widgets from a single natural-language prompt—all in a **1.47 MB** R8-minified APK with zero ads and zero subscriptions.

## Download & Install

1. Download **`ComponentX-v1.0.0-release.apk`** from the **[Latest GitHub Release](https://github.com/hydergaxi/ComponentX/releases/latest)**.
2. Install the APK on any device running **Android 8.0 (API 26) or higher**.
3. Open **ComponentX**, pick a template or generate one with AI, and add a **ComponentX** widget (`2×1`, `2×2`, `4×1`, `4×2`, or `4×4`) to your home screen.

## Features

- **160 Built-In Widget Templates** — Curated across 28 categories including *System, Clock, Nothing, Material You, Cyber, Calendar, Battery, Clay, Neon, Weather, Media, Minimal, Liquid Glass, Stoic, Quotes, Todo, Fitness, Habit, Countdown, Dashboard, Bold, Health, Photo, Retro,* and *Fun*.
- **Visual Widget Studio** — Multi-layer canvas editor with drag/resize controls, live preview, undo/redo, custom typography (Sans, Light, Serif, Mono, Condensed), gradients, translucent glass styling, expressive Material 3 shapes (`squircle`, `pill`, `circle`, `clover`, `arch`, `scallop`), and interactive tap actions.
- **AI Widget Builder** — Describe any widget layout, theme, data, or background image in plain English and generate a ready-to-place widget spec—complete with automatic background/wallpaper fetching and optional **Bring Your Own Key (BYOK)** support for any OpenAI-compatible endpoint.
- **Per-Widget Independent Data** — Configure global defaults or override each placed home screen widget individually (independent photos, weather cities, habits, checklists, countdowns, tally counters, and quotes).
- **Live Data, Telemetry & Sensors** — Real-time clocks & 4-city world clocks, high-accuracy GPS weather and sunrise/sunset via Open-Meteo, hardware step counter, live calendar month/week strips & agenda, battery level/temperature, RAM, storage, uptime, Pomodoro focus timer, hydration tracker, and media controls.
- **Dual Design Systems** — Switch between **Material 3** (with Android 12+ Material You dynamic wallpaper colors) and **Miuix** minimal surfaces across System, Dark, and Light themes.
- **Portable `.cxwidget` Files** — Export, share, and import declarative JSON widget files (`.cxwidget`, `.cwidget`, `.qwidget`, `.json`).

## 24 Native Layer Types

Every ComponentX widget is rendered natively from declarative JSON layers:

| Category | Layer Types |
| :--- | :--- |
| **Clocks & Calendars** | `clock` (analog), `flipclock`, `dotclock`, `calendar` (month grid), `weekstrip`, `horizon` (sunrise/sunset) |
| **Data & Telemetry** | `ring`, `progress`, `segments`, `dots` (dot-matrix), `sparkline`, `battery_glyph`, `compass`, `waveform` |
| **Layout & Media** | `text`, `icon`, `image`, `rect`, `circle`, `vinyl` |
| **Interactive & Fun** | `toggle_pill`, `calculator`, `tictactoe`, `dice` |

## AI Widget Builder

Prompt any widget you can imagine directly inside **Studio → AI Build**:

- *"Liquid glass clock with battery ring and weather"*
- *"Nothing dot-matrix year progress tracker"*
- *"4×4 desktop command dashboard with checklist and steps"*
- *"Clock widget with custom character/movie wallpaper background"*

Works out of the box and also supports custom **OpenAI-compatible BYOK** providers in **Settings**.

## `.cxwidget` Format

Widgets are stored as clean, human-readable JSON specs so you can hand-edit, version-control, or share them anywhere:

```json
{
  "version": 2,
  "name": "Liquid Glass Time",
  "category": "Glass",
  "recommendedSize": "4×2",
  "tap": "open_app",
  "bg": {
    "colors": ["#D91E2A3A", "#B8121A26"],
    "angle": 315,
    "radius": 0.24,
    "opacity": 0.74,
    "glass": true,
    "shape": "squircle"
  },
  "layers": [
    { "type": "text", "text": "{time}", "x": 0.07, "y": 0.30, "w": 0.62, "h": 0.42, "size": 0.36, "color": "#FFFFFF" },
    { "type": "ring", "value": "battery", "x": 0.72, "y": 0.34, "w": 0.21, "h": 0.48, "color": "#64D2FF" }
  ]
}
```

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin (JVM 17) |
| **UI Framework** | Jetpack Compose + Material 3 (Compose BOM `2024.06.00`) |
| **Serialization** | `kotlinx.serialization` JSON (`1.6.3`) |
| **Background Sync** | AndroidX WorkManager (`2.9.0`) |
| **Testing** | JUnit 4, Robolectric (`4.12.2`), Compose UI Test |
| **Min / Target SDK** | API 26 (Android 8.0) / API 34 (Android 14) |

## Build from Source

Requires **JDK 17** and **Android SDK 34**.

```bash
git clone https://github.com/hydergaxi/ComponentX.git
cd ComponentX
./gradlew testDebugUnitTest assembleRelease
```

To sign a release build with your own keystore, pass the signing environment variables (falls back to debug signing when unset):

```bash
export KEYSTORE_FILE=/path/to/release.jks
export KEYSTORE_PASSWORD=your_store_password
export KEY_ALIAS=your_key_alias
export KEY_PASSWORD=your_key_password
./gradlew assembleRelease
```

## Contributing

Contributions, new JSON widget templates, and bug reports are welcome! Fork the repo, add templates under `app/src/main/assets/templates/`, run `./gradlew testDebugUnitTest`, and open a pull request.

## Author

Built by **Hyder Gaxi** — [hydergaxi.in](https://hydergaxi.in) · [@hydergaxi](https://github.com/hydergaxi)

## License

Released under the **MIT License** — see [LICENSE](LICENSE) for details.
