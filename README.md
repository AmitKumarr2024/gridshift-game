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

The packaged Level 1 is an 8-column × 12-row board with 33 vehicles. Drag vehicles along their orientation-constrained lanes and toward configured exits; obstructed exit attempts record collisions, and the third collision opens the Level Failed screen with Retry and Levels actions. Failure does not record completion or change saved stars and best moves. The clearance timer starts on the first vehicle move. Vehicles travel along the surrounding loop road and are removed after their exit journey; Victory is delayed until the required vehicles have cleared.

The current JSON level uses schema version 3 and records 33 optimal moves. The engine and loader also support rectangular boards and schema versions 1 and 2. Level definitions can describe exits on all four sides, but only the packaged level is playable in the app. Existing tests include alternate dimensions and exit directions.

## Implemented Features

- Splash and startup loading, home, level-selection, How to Play tutorial, gameplay, pause, settings, victory, and Level Failed flows.
- Puzzle validation, front-side exits, collision/lives tracking, exit animation, timer, and completion statistics.
- JSON parsing for schema versions 1–3, a BFS solver, and level-progress persistence through libGDX Preferences.
- Settings persist sound effects, music, vibration, UI scale, and orientation; Privacy remains in Settings, and a dedicated About screen provides Play Store rating, Android sharing, and configurable email contact actions.
- Progress records selected level, best stars, best time, and best moves. The victory screen shows run statistics and offers replay, level selection, and next-level navigation when another level is available. Only one level is currently packaged, so there is no playable next level.
- Car sprites, UI/environment assets, and visual effects are loaded through the shared `AssetManager`. Gameplay road geometry is drawn procedurally.
- Undo restores the previous non-exit move. Hint runs a BFS search for the current board and highlights its suggested move.

## Planned and Partial Features

- City decoration and pedestrian renderer classes/layouts exist but are not composed into the gameplay screen. City/environment artwork is used by menu backdrops; road tiles are not the gameplay road renderer.
- Audio management and event hooks are present, but the asset audit has not confirmed the audible purpose of the files or their device playback; see the [audio audit](assets/audio/audio-audit-report.md).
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
│   │   ├── screens/    # Splash, loading, home, levels, gameplay, pause, settings, victory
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
adb devices -l
.\scripts\deploy-phone.ps1
```

The toolkit resolves the configured device and uses explicit `adb -s <serial>` targeting. For manual ADB operations, include `-s <serial>` on every device-specific command; do not rely on ADB's implicit device selection when more than one device is connected.

### Fast phone development

The PowerShell scripts serialize their own Gradle builds and phone deployments. They use the existing Gradle 8.13 wrapper, incremental tasks, and do not run `clean`.

```powershell
# Build, install, launch, then keep Logcat and PNG/UI-config sync running
.\scripts\dev.ps1

# Independent commands
.\scripts\build-android.ps1
.\scripts\deploy-phone.ps1
.\scripts\restart-game.ps1
.\scripts\logcat.ps1 -Clear
.\scripts\sync-assets.ps1
.\scripts\cleanup-logs.ps1
```

Set `ANDROID_SDK_ROOT` or `ANDROID_HOME` if the SDK is not at `C:\Android\Sdk`. Configure the target device as described in [Wireless and device configuration](#wireless-and-device-configuration) before running toolkit commands. The resolver never picks an arbitrary device: Auto mode selects the configured Wi-Fi device first, then uses only the configured USB fallback. Press Ctrl+C to stop the long-running development, log, or sync commands. The combined workflow supervises dedicated Logcat and asset-sync processes using stop-file handoff; services verify the supervisor's PID, executable path, and start time and exit if it disappears. Logcat publishes readiness only after a live stream and a device log-buffer read both succeed. The selected serial is passed unchanged to deployment and both workers. Wireless reconnection is bounded by the configured timeout; USB retains its existing wait behavior. Shutdown checks the owned process identities and prints `DEV_SHUTDOWN_COMPLETE` only after cleanup is confirmed. A named mutex prevents a second combined workflow or duplicate Logcat/sync watcher from starting.

### Wireless and device configuration

The local [device configuration](dev-tools/device-config.json) is ignored by Git because it contains device-specific network and executable paths. Start from [device-config.example.json](dev-tools/device-config.example.json) if needed, then set:

- `connectionMode` to `auto`, `wifi`, or `usb`.
- `wireless.host` to the phone's **current** Wi-Fi IP or host name and `wireless.port` to its ADB TCP/debugging port. The phone and PC must be reachable on the same local network; DHCP may change the phone's IP.
- `wireless.connectionTimeoutSeconds` to the bounded connect/reconnect wait (1–120 seconds).
- `usb.serial` to the configured ADB USB serial. Auto is strictly Wi-Fi-first, so set `wireless.preferWireless` to `true`; if Wi-Fi is unavailable, the configured USB device is used only when `fallbackEnabled` is true. Choose `connectionMode: "usb"` to force USB.
- `scrcpy.executablePath` to the full path of `scrcpy.exe`; it is not searched for on `PATH`. `scrcpy.noAudio` controls the optional `--no-audio` flag.

```powershell
# Inspect connected transports and the configured target
.\scripts\check-devices.ps1

# Connect or disconnect the configured Wi-Fi transport
.\scripts\connect-wireless.ps1
.\scripts\disconnect-wireless.ps1

# Normal development uses the selected device (Auto by default)
.\scripts\dev.ps1
.\scripts\deploy-phone.ps1
.\scripts\restart-game.ps1
.\scripts\logcat.ps1

# Mirror the currently selected device
.\scripts\scrcpy.ps1
```

In `usb` mode, toolkit deployment, game restart, Logcat, and scrcpy use only `usb.serial`. In `wifi` mode, they use only `wireless.host:port` and fail rather than falling back to USB. In `auto` mode, Wi-Fi is checked/connected and verified with `adb devices` plus `adb -s HOST:PORT get-state`; only then is it selected. If Wi-Fi fails, Auto may use the configured USB serial when fallback is enabled. Multiple other connected devices are ignored. An explicit `-Serial` must match one of the configured devices. Once selected, the serial does not change during a deployment or active development session.

#### Explicit USB-to-Wi-Fi bootstrap

`.\scripts\wireless-bootstrap.ps1` is an explicit opt-in command. It runs `adb -s <configured-usb-serial> tcpip <configured-port>`, then connects to the configured Wi-Fi host. Normal startup never enables TCP mode. This `adb tcpip` method is distinct from Android's **Wireless debugging** pairing flow, which uses pairing codes and may use a dynamically assigned port; configure the resulting connect host/port when using that flow. Do not expose ADB TCP port 5555 to untrusted networks. Use a trusted private network and firewall, keep USB debugging enabled, and do not assume the phone's address stays permanent.

To switch back after using `adb tcpip`, change `connectionMode` to `usb`, then issue `adb -s <wireless-host>:<port> usb` while the wireless transport is reachable and run `.\scripts\disconnect-wireless.ps1`. The `usb` command returns adbd to USB mode; it does not stop or restart the PC's ADB server. Reconnect the USB cable and check the configured serial with `.\scripts\check-devices.ps1`.

If Wi-Fi fails, verify the phone's current IP, port, same-network reachability, authorization prompt, and the selected mode in `device-config.json`. For Android Wireless debugging, ensure pairing has completed and use the connect port shown by Android, not necessarily 5555. The configured ADB backend remains `ADB_USB_LEGACY=1` / Native; wireless connections do not restart a healthy ADB server or alter that backend.

On Windows with Android Platform Tools 37.0.3, the toolkit sets `ADB_USB_LEGACY=1` before any ADB command. This selects the legacy/native USB backend; `ADB_LIBUSB=0` does not disable the newer `LIBADBUSB` backend. Startup verifies the backend actually reported by `adb server-status` and refuses to continue if it still reports `LIBADBUSB`. If a running server conflicts, the toolkit restarts it only when its reported executable path matches the selected Android SDK's `adb.exe`; an unowned server is left untouched and the workflow fails safely. A verified server is reused. Restarting the SDK-owned server may briefly disconnect devices, which the development services wait to reconnect. The setting is inherited by child PowerShell and ADB processes. Toolkit scripts intentionally enforce this backend, so an inherited environment value cannot override it. For a non-toolkit experiment with the default backend, use a separate PowerShell session, remove `ADB_USB_LEGACY` there (`Remove-Item Env:ADB_USB_LEGACY -ErrorAction SilentlyContinue`), restart only a verified SDK-owned server if needed, and confirm the result with `adb server-status`; changing the environment alone does not switch a running server.

### Toolkit logs and cleanup

- **ADB server:** `%TEMP%\adb.log`, written by the ADB server. When it exceeds 5 MB, the toolkit safely stops the server, rotates the file to `.1`, shifts older rotations, and restarts the server with the configured backend. At most three rotated files (`adb.log.1`–`adb.log.3`) are retained. The long-running development, Logcat, and asset-sync processes check periodically for an oversized ADB log. A manual cleanup leaves an active ADB log alone.
- **Logcat sessions:** `%LOCALAPPDATA%\CarParkingPuzzle\logs\logcat\logcat-<UTC timestamp>-<PID>-<GUID>.log`, containing the filtered lines shown by the toolkit. Each session is capped at 10 MB; console output continues after the file reaches its cap. The three latest session logs are retained, and active/locked files are protected.
- **Development workflows:** `%LOCALAPPDATA%\CarParkingPuzzle\logs\dev\dev-<UTC timestamp>-<PID>-<GUID>.log`, written by PowerShell transcription. Logs older than seven days are removed. Automatic retention cleanup runs after deployment so it does not delay the deployment itself.

Run `.\scripts\cleanup-logs.ps1` for manual cleanup. It reports each deleted path and reclaimed bytes, skips active or locked files, and only operates on the toolkit's named logs and ADB rotations; it does not scan or delete source files, assets, Gradle data, APKs, or other user files. Cleanup is safe to run repeatedly.

The existing **Start Development Environment** and new **Android: Start Development (Auto)**, **Connect Wireless Device**, **Deploy to Selected Device**, **Launch scrcpy**, **Check Connected Devices**, **Disconnect Wireless Device**, and **Bootstrap USB to Wi-Fi (Explicit)** tasks are available from VS Code's **Terminal → Run Task** menu. The combined task runs PowerShell directly so Ctrl+C reaches the supervisor instead of an intermediate shell. Generated `.gradle`, `.kotlin`, and `build` paths are excluded from workspace watchers/search to reduce IDE contention with Gradle outputs. If `processDebugResources` still reports a locked `R.jar`, inspect the specific lock holder and restart only that owning IDE service; do not terminate all Java processes.

### Runtime UI and asset preview

The debug APK exposes a developer overlay with **F1** or three quick taps at the top-center edge. It starts hidden and is gated by Android `BuildConfig.DEBUG`. The overlay displays the active screen, FPS, viewport dimensions, and whether runtime UI configuration is enabled. Its controls toggle UI configuration on/off, reload JSON, restore defaults, reload supported textures, and close the overlay. The activation gesture is observed without consuming gameplay touches; only touches within the visible panel are handled by the overlay.

Edit [`dev-tools/ui-config.json`](dev-tools/ui-config.json); the companion [`dev-tools/ui-config.example.json`](dev-tools/ui-config.example.json) shows the supported JSON shape. The file watcher transfers config changes and requests a safe reload without rebuilding. The overlay's **Reload UI** control reloads the device's current config manually; **Reset defaults** switches to safe defaults and removes the external config. Per-screen settings support button/panel offsets and size scales, font scale, text alignment, background/button/panel colors (six-digit RGB), border-radius scale, and spacing scale. Invalid values use safe defaults with diagnostics. Screen keys are lowercase kebab-case class names without the `Screen` suffix; gameplay uses `gameplay`.

PNG creations, edits, renames, and deletions under `assets/` are watched automatically. Changed files are copied to the app-specific external `dev-tools/assets/` directory via a temporary file and published only after transfer completes; the runtime reload request is sent afterward and applied on the render thread. Runtime overrides must match the dimensions registered in the existing UI, car, environment, effect, or pedestrian catalogs. Deleted overrides fall back to packaged assets. Unsupported or dimension-mismatched files are rejected and leave the current texture intact. The overlay's **Reload assets** control reloads supported overrides already on the device; it does not copy files from the PC. Non-PNG assets and Kotlin/Gradle source changes require a rebuild and redeployment. Developer controls and external override access are gated by `BuildConfig.DEBUG`.

The core test suite currently passes with 189 tests. Android build and connected-device results are recorded after running the workflow for this change; prior device/build notes in the status and changelog files are historical.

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
