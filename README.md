# GridShift

### Think. Slide. Escape.

GridShift is an Android 2D top-down car-sliding puzzle prototype. Slide vehicles through a crowded parking grid to clear a route for the target car to leave the board.

> **Project status:** playable prototype, not a production release. The current build contains one level. The asset collections are catalogued in the repository but are not yet integrated into gameplay.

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

The current level is a 6 × 6 parking grid with a horizontal target vehicle and a right-side exit. Vehicles occupy two or three cells and may slide only along their orientation: horizontal vehicles move left or right, and vertical vehicles move up or down. A move is rejected if it would leave the board or overlap another vehicle.

Drag a vehicle to slide it. A continuous drag that moves a vehicle any legal number of cells counts as one move. To finish the puzzle, align the target with an exit, clear the route, and slide the target completely off the board.

The engine and level format support configurable **square** board sizes and left, right, top, or bottom exits. Automated tests cover 6 × 6, 8 × 8, 10 × 10, and 12 × 12 boards. The included level currently uses only one right-side exit; larger boards and other exits are engine capabilities, not additional playable levels.

## Implemented Features

- Level validation for board dimensions, exit alignment, vehicle bounds, unique IDs, and overlapping placements.
- Collision- and boundary-checked vehicle sliding, with orientation-constrained movement.
- Touch-and-drag input and one-move-per-drag counting.
- Target escape through a clear, aligned exit, with completion detection.
- Basic slide and escape animations, plus blocked-move feedback.
- Restart and a level-complete overlay with replay.
- JSON level loading. Schema version 2 supports an `exits` array; the loader also accepts legacy schema version 1.
- A breadth-first search (BFS) shortest-path solver and a heuristic difficulty analyzer in the core module. The solver is not currently exposed as a player hint; its search limit is 250,000 states.
- Dimension-driven rendering and layout for square boards.

The current renderer draws the board, vehicles, HUD, and completion overlay with libGDX shapes and text. It does not yet load the extracted vehicle, environment, UI, or effects artwork.

## Planned and Partial Features

- There is one playable level and one game screen. A main menu, level selection, navigation flow, save/progression system, and broader level set are not implemented.
- Stars, coins, hints, and reward/progression logic are not implemented in gameplay; their presence in the UI art collection does not imply working game systems.
- Audio files are present and decode successfully, but audio playback is not implemented. Their intended sounds have not been audibly confirmed; see the [audio audit](assets/audio/audio-audit-report.md).
- Basic vehicle movement animation is implemented. Sprite-based animation, integrated environment art, and richer visual effects remain outstanding.
- The difficulty analyzer uses heuristic thresholds and has not been calibrated against a designed level set.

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
│   │   ├── data/       # JSON level repository
│   │   ├── engine/     # board validation, movement, move counter
│   │   ├── model/      # level, vehicle, board, exit, and move models
│   │   ├── screens/    # current gameplay screen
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

There is no `docs/` directory currently. Development notes and change history are kept in the root-level [development status](DEVELOPMENT_STATUS.md) and [changelog](CHANGELOG.md). Build output directories are generated and are not source modules.

## Assets

The `assets/` directory contains extracted, separately catalogued resources and source sheets. These files are **not currently wired into the gameplay renderer or audio system**.

| Category | Repository contents | Manifest or report |
|---|---|---|
| Vehicles | 15 car sprites | [Vehicle manifest](assets/cars/manifest.json) |
| Roads | 34 road/environment elements | [Road manifest](assets/manifest.json) |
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

The latest recorded project verification reports 34 passing core tests, successful core and Android debug builds, and a physical touch test on a Samsung Galaxy M12 running Android 13. That test solved the included level in two moves and replayed it; it does not verify every supported board size or exit direction on a device.

## Roadmap

Status reflects the code and project notes in this repository. “Partial” means some foundation exists; it does not imply an actively staffed or scheduled task.

### Completed

- Playable single-level puzzle prototype with validation, sliding, collision checks, target escape, restart, and a completion/replay overlay.
- Configurable square-board engine, four exit directions, versioned JSON loading, BFS shortest-path solving, and provisional difficulty analysis.
- Automated core tests and an initial physical Android device test.
- Extraction and cataloguing of vehicle, road, pedestrian, city, nature, UI, and effects assets.

### Partial foundations

- **Game screens and navigation:** the gameplay screen, restart control, and win overlay exist; menu, pause/resume flow, and level selection do not.
- **Animations:** basic slide and escape animations exist; extracted animation/effect assets are not integrated.
- **Assets and audio:** visual collections and audio candidates are organized, but gameplay integration is outstanding. Audio categories still require manual listening.
- **Testing:** core tests and one device gameplay flow are documented; larger boards, alternate exits, and broader device coverage still need hands-on testing.

### Planned

- Integrate 2D vehicle, road, environment, UI, and visual-effects assets.
- Build screen management, main menu, navigation, pause/resume, and level selection.
- Author and validate a level progression set; add persistence and progression/reward systems such as stars, coins, and hints.
- Integrate suitable audio and expand animation/effect feedback.
- Evaluate and implement monetization only when the game design and release plan are ready.
- Expand automated and physical-device testing, prepare Google Play closed testing against the then-current Play Console requirements, and pursue release readiness. The game is not currently documented as published or production-ready.

## Contributing

No formal contribution guide is present. Keep changes consistent with the existing Kotlin modules and run `.\gradlew.bat :core:test` for changes affecting core behavior. Do not treat extracted assets as integrated gameplay features.

## License

No project license has been specified, and no license file is present. Do not assume the project or its assets are open source.
