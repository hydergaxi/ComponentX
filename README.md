# ComponentX

Custom Android home screen widgets and visual studio built with Kotlin and Jetpack Compose.

## Features

- **160 Built-In Templates**: Clocks, weather, calendar, habits, checklists, countdowns, photo frames, battery, system stats, Material You, Liquid Glass, and dot-matrix styles.
- **Visual Widget Studio**: Drag, resize, and customize 24 layer types with live previews, undo/redo, and interactive tap actions.
- **AI Widget Builder**: Generate custom widget layouts from natural-language descriptions, with optional Bring Your Own Key (BYOK) support for any OpenAI-compatible endpoint.
- **Per-Widget Independent Data**: Set global defaults or customize each placed home screen widget independently (separate photos, cities, habits, checklists, countdowns, and quotes).
- **Live Data & Sensors**: High-accuracy GPS weather and sunrise/sunset (Open-Meteo), hardware step counter, live calendar agenda, battery, RAM, and storage.
- **Dual Design Systems**: Switch between Material 3 (Android 12+ wallpaper dynamic colors) and Miuix minimal surfaces, with System, Dark, and Light themes.
- **`.cxwidget` Format**: Export, share, and import declarative JSON widget files (`.cxwidget`, `.cwidget`, `.qwidget`, `.json`).

## Building

Requires JDK 17 and Android SDK 34.

```bash
./gradlew testDebugUnitTest assembleRelease
```

## Author

**Hyder Gaxi** — [hydergaxi.in](https://hydergaxi.in)

## License

MIT — see [LICENSE](LICENSE).
