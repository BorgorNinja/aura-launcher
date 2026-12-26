# Aura Launcher

Aura is an offline-first Android launcher built with Kotlin, Jetpack Compose and Material 3. Its Quiet Canvas layout uses a left-side widget shelf, a focused Home workspace, an upward app drawer, a label-free dock and one bottom-anchored app search.

[![Build](https://github.com/BorgorNinja/aura-launcher/actions/workflows/build-apk.yml/badge.svg)](https://github.com/BorgorNinja/aura-launcher/actions/workflows/build-apk.yml)
[![Android](https://img.shields.io/badge/Android-8.0%2B-brightgreen)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-blue)](https://kotlinlang.org)
[![Material 3](https://img.shields.io/badge/Material-3%20Expressive-purple)](https://m3.material.io)
[![License](https://img.shields.io/badge/License-MIT-yellow)](LICENSE)

## Interface

- **Aura Shelf** — swipe left from Home for Android app widgets. Widget order and selected heights are saved locally.
- **Home** — configurable 3–6 column app grid, folders, long-press placement and a 4/5-column dock. Layout locking prevents Home and dock edits.
- **App drawer** — swipe up for ranked offline app search, shortcuts, settings deep-links, calculator/unit conversion, A–Z navigation and optional suggestions.
- **Aura Glance** — local time/date, next alarm, battery and audio indicators using Android platform APIs.
- **Wallpaper continuity** — the Home, shelf, dock and drawer can remain visually connected through transparent surfaces and a contrast scrim.
- **Themes and settings** — palette, light/dark/system appearance, grid dimensions, dock behavior and search behavior are stored in DataStore.

## Distribution flavors

The project deliberately separates the public build from optional special-access features.

| Flavor | Included | Not included |
|---|---|---|
| `public` | Home, drawer, local search, widgets, themes and standard launcher behavior | Internet/updater, Accessibility Service, Notification Listener and media-session controls |
| `full` | Public features plus updater, optional lock-screen/notification services, Now Playing and count-only notification summary | No notification message content is saved by the summary |

The public flavor is designed to keep the updater and special-access service implementations out of its source set and merged manifest. The full flavor requests the additional manifest surface it needs. Users must explicitly grant Android's relevant special access before those features work.

## Build

Requirements: JDK 17 and Android SDK 35.

```bash
./gradlew assemblePublicDebug
./gradlew assembleFullDebug
```

Optional lint checks:

```bash
./gradlew lintPublicDebug lintFullDebug
```

The GitHub Actions build compiles both debug flavors and runs lint for both. A signed public release is produced only when the repository's signing-keystore secrets are configured.

## Architecture

- **UI:** Jetpack Compose, Material 3, Activity Compose
- **State:** ViewModel, StateFlow and SharedFlow
- **Local persistence:** Room for the installed-app index and time/audio context buckets (explicit 1→2 migration); DataStore Preferences for launcher settings, Home layout, dock slots and widget layout
- **Platform APIs:** PackageManager/LauncherApps, AppWidgetHost, RoleManager, MediaSessionManager and public Android intents
- **Performance:** density-aware icon caching, lazy drawer content and Baseline Profile support


## Performance measurements

The repository includes Android Macrobenchmark coverage for cold startup and
opening/closing the app drawer. Run it on a connected Android 9+ device:

```bash
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
```

For a 120 Hz assessment, use a device with a 120 Hz display, keep its refresh-rate
setting fixed during the run, and record the device model, Android version, and
selected refresh rate alongside the benchmark output. The test reports startup and
frame-timing metrics. CI compiles the macrobenchmark APK with
`:baselineprofile:assembleBenchmarkRelease`; it does not run device benchmarks or
claim a 120 Hz measurement. Baseline-profile generation is a separate device-backed
workflow and is not implied by these Macrobenchmark results.

## Privacy notes

- The `public` flavor does not declare `INTERNET`, `REQUEST_INSTALL_PACKAGES`, Accessibility Service or Notification Listener components.
- The `full` flavor adds internet access for its updater and includes optional special-access features.
- Search ranking, calculator/unit conversion, and time-of-day/headset-aware suggestions run locally.
- The notification summary exposes a count of active notifications only; notification text and titles are not saved.
- App lists, widget order, dock positions and launcher settings are stored on-device.

## License

MIT — see [LICENSE](LICENSE).
