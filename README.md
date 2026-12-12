# GridShift

### Think. Slide. Escape.

GridShift is an Android puzzle game prototype built with Kotlin and libGDX. Its current packaged level uses an 8 × 12 parking board and a tap-to-exit objective.

> **Project status:** playable prototype, not a production release. One level is packaged. The implementation and verification notes below describe source and existing reports; they are not a fresh build or device test.

## Table of Contents

- [Gameplay](#gameplay)
- [Implemented Features](#implemented-features)
- [Planned and Partial Features](#planned-and-partial-features)
- [Technology Stack](#technology-stack)
- [Project Structure](#project-structure)
- [Assets](#assets)
- [Setup and Run](#setup-and-run)
- [Roadmap](#roadmap)
- [Contributing](#contributing)
- [License](#license)

## Gameplay

The packaged Level 1 is an 8-column × 12-row board with 33 vehicles. Tap a vehicle to attempt its configured front-side exit; vehicles do not move by drag in the current gameplay screen. A blocked exit attempt records a collision, and the third collision triggers Game Over with Retry. The clearance timer starts on the first vehicle tap. Vehicles travel along the surrounding loop road and are removed after their exit journey; Victory is delayed until the required vehicles have cleared.

The current JSON level uses schema version 3 and records 33 optimal moves. The engine and loader also support rectangular boards and schema versions 1 and 2. Level definitions can describe exits on all four sides, but only the packaged level is playable in the app. Existing tests include alternate dimensions and exit directions.

## Implemented Features

- Home, level-selection, gameplay, pause, settings, victory, and Game Over flows.
- Puzzle validation, front-side exits, collision/lives tracking, exit animation, timer, and completion statistics.
- JSON parsing for schema versions 1–3, a BFS solver, and level-progress persistence through libGDX Preferences.
- Progress records selected level, best stars, and best time. Only one level is currently packaged, so there is no playable next level.
- Car sprites, UI/environment assets, and visual effects are loaded through the shared `AssetManager`. Gameplay road geometry is drawn procedurally.
- The Undo button is displayed as disabled and has no gameplay action. Hint reports the first immediately available exit; it does not request a BFS next move.

## Planned and Partial Features

- City decoration and pedestrian renderer classes/layouts exist but are not composed into the gameplay screen. City/environment artwork is used by menu backdrops; road tiles are not the gameplay road renderer.
- Audio management and event hooks are present, but the asset audit has not confirmed the audible purpose of the files or their device playback; see the [audio audit](assets/audio/audio-audit-report.md).
- Hint remains a simple available-exit suggestion; Undo is not implemented. There is no in-progress board restoration.
- The level set, persistence/progression experience, and device coverage are limited by the single packaged level.

## Technology Stack

Versions below are taken from the project configuration.

| Component | Configured version or setting |
|---|---|
| Kotlin Gradle plugins | 2.2.21 |
| Java toolchain / JVM target | 17 |
| libGDX | 1.14.2 |
| Gradle Wrapper | 8.13 |
| Android Gradle Plugin | 8.11.1 |
| Android compile SDK | API 36 |
| Android target SDK | API 36 |
| Android minimum SDK | API 23 |
| Android Build Tools | 36.0.0 |
| JUnit Jupiter | 5.11.4 |

The Android application module is `android`; the reusable game and puzzle code is in `core`. The current Android application ID is `com.traffic.escape.compat`, and its launcher label is `Traffic Escape - Prototype`. The Gradle root project is still named `traffic-escape-compatibility-test`; these identifiers have not yet been changed to the GridShift brand.

## Project Structure

```text
.
├── android/
│   └── src/main/
│       ├── assets/levels/level-1.json
│       └── kotlin/.../AndroidLauncher.kt
├── core/
│   ├── src/main/kotlin/com/traffic/escape/compat/
│   │   ├── audio/      # Audio catalogs, playback, and settings
│   │   ├── data/       # JSON level and progress repositories
│   │   ├── engine/     # board validation, movement, move counter
│   │   ├── model/      # level, vehicle, board, exit, and move models
│   │   ├── screens/    # Home, levels, gameplay, pause, settings, victory
│   │   ├── solver/     # BFS solver and difficulty analyzer
│   │   └── ui/         # board rendering, HUD, and layout
│   └── src/test/kotlin/
├── assets/
│   ├── audio/
│   ├── cars/
│   ├── characters/pedestrians/
│   ├── city/
│   ├── effects/
│   ├── nature/
│   ├── roads/
│   ├── source/
│   └── ui/
├── gradle/wrapper/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── DEVELOPMENT_STATUS.md
└── CHANGELOG.md
```

Additional audit and implementation notes are in [`docs/`](docs/). Development history is recorded in [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md) and [CHANGELOG.md](CHANGELOG.md). The repository currently tracks numerous generated Gradle/build outputs; check Git status before running commands that may rewrite them.

## Assets

The `assets/` directory contains catalogued resources and source sheets. Integration is mixed: vehicle/UI/effect assets are used by runtime code, environment assets are used in menus, while road-tile artwork and the pedestrian/city gameplay renderers are not active in `GameScreen`. See the [asset provenance and renderer audit](docs/ASSET_PROVENANCE_AUDIT.md).

| Category | Repository contents | Manifest or report |
|---|---|---|
| Vehicles | 15 car sprites | [Vehicle manifest](assets/cars/manifest.json) |
| Roads | 34 road/environment elements | [Road manifest](assets/manifest.json); gameplay road is procedural |
| Pedestrians | 8 characters, 32 directional animations, and 128 individual frames | [Pedestrian manifest](assets/pedestrian-manifest.json) |
| City environment | 39 objects | [City manifest](assets/city-manifest.json) |
| Nature | 29 assets | [Nature manifest](assets/nature-manifest.json) |
| Visual effects | 22 assets | [Effects manifest](assets/effects-manifest.json) |
| UI | 27 assets | [UI manifest](assets/ui-manifest.json) and [extraction report](assets/ui-extraction-report.md) |
| Audio | 12 SFX and 4 music files; purpose matches remain unconfirmed pending listening | [Audio manifest](assets/audio/audio-manifest.json) and [audit report](assets/audio/audio-audit-report.md) |

Original or supplied source images are kept under `assets/source/`. Category previews are available alongside the relevant asset collections.

## Setup and Run

### Prerequisites

- Windows with PowerShell.
- JDK 17 configured for Gradle (`JAVA_HOME`).
- Android SDK Platform 36 and Android Build Tools 36.0.0.
- Android SDK path configured in the local `local.properties` file.
- Android Platform Tools (`adb`) on `PATH` when installing to a device.

Use the checked-in Gradle Wrapper; a global Gradle installation is not required. The first build may need network access to download the configured Gradle distribution and dependencies.

Run these commands from the repository root:

```powershell
# Run the core unit tests
.\gradlew.bat :core:test

# Build the core module
.\gradlew.bat :core:build

# Build the Android debug APK
.\gradlew.bat :android:assembleDebug
```

The debug APK is written to:

```text
android\build\outputs\apk\debug\android-debug.apk
```

To install and launch it on a connected, authorized device:

```powershell
adb devices
adb install -r android\build\outputs\apk\debug\android-debug.apk
adb shell am start -n com.traffic.escape.compat/.AndroidLauncher
```

Alternatively, install through Gradle with `.\gradlew.bat :android:installDebug`.

The existing JUnit XML reports in `core/build/test-results/test` are dated 2026-12-12 and record 79 tests, with 3 failures, 0 errors, and 0 skips. Source currently contains 80 `@Test` annotations after moving a nested test to class scope; this phase did not run tests or builds, so the added test is not represented in those reports. Historical device/build claims remain in the status and changelog files and were not repeated as part of this audit.

## Roadmap

Status reflects the code and project notes in this repository. “Partial” means some foundation exists; it does not imply an actively staffed or scheduled task.

### Implemented in the current source

- One schema-v3, 8×12 playable level; tap-to-exit gameplay, loop-road departure, collision/lives, timer, victory, and retry flows.
- Home/level-selection/pause/settings/victory screens, audio settings, and persisted selected level, stars, and best time.
- Car/UI/effect rendering and a procedural gameplay road; shared asset loading and disposal.
- Generic puzzle validation/solver and schema-v1/v2 compatibility.

### Remaining or unverified

- Add and validate more packaged levels; verify progression across multiple levels.
- Decide and implement a functional Undo and a solver-based Hint if desired; current UI disables Undo and Hint is not BFS-based.
- Resolve the three failures in the existing XML test reports, then run tests safely. Broaden automated coverage for `GameScreen` input/control integration, rendering/resource lifecycle, and persistence behavior.
- Determine whether to integrate the existing city-decoration and pedestrian renderers into gameplay; road-tile assets are not currently used by the procedural road.
- Confirm asset ownership/licensing, manually listen to audio candidates, and verify device playback.
- Repeat Android build/device testing after tracked generated-output safety is addressed. The app is not documented as published or production-ready.

## Contributing

No formal contribution guide is present. Keep changes consistent with the existing Kotlin modules. Before running Gradle commands, inspect `git status`: tracked generated outputs may be rewritten, and no repository-root `.gitignore` is present.

## License

No project license has been specified, and no license file is present. Do not assume the project or its assets are open source.
