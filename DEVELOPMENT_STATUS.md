# Development Status

## Phase 3 - Step 2: Car Sprite Rendering

- Status: Implemented and verified on a Samsung Galaxy M12 (SM_M127G, Android 13). Device verification covered the configured Level 1, which contains two-cell vehicles; three-cell fit remains covered by automated geometry tests only.
- Packaging: Gradle stages only the 15 PNGs from the canonical `assets/cars/` source into generated Android assets. The car manifest and preview are excluded; source sprites remain unchanged.
- Rendering: All 15 textures are queued once with `AssetManager` during game creation, checked after loading, and owned/disposed by `TrafficEscapeGame`. Linear filtering and clamp-to-edge wrapping are configured.
- Vehicles: `VehicleRenderer` draws the selected sprite inside the existing inset footprint without changing its aspect ratio; horizontal cars are rotated. The target uses the red sedan and the current blocker uses the blue sedan. Other vehicle IDs select deterministically from the remaining catalog. Procedural shape rendering remains as a fallback.
- Draw order: Board/background and grid/exit shapes finish before the vehicle `SpriteBatch` pass; HUD and overlays render afterward. Puzzle engine, solver, level data, and drag/move logic were not changed.
- Automated checks: `.\gradlew.bat :core:test` passed, including new sprite catalog and fit-geometry tests; `.\gradlew.bat :core:build` and `.\gradlew.bat :android:assembleDebug` passed. APK inspection confirmed exactly 15 car PNGs and no car preview or manifest.
- Device verification: Installed and launched the debug APK on `SM_M127G`. Confirmed horizontal red target and vertical blue blocker sprites render; dragged the blocker and target, completed the escape with the overlay reporting 3 moves, used Play Again to reset to 0 moves, then moved a vehicle and used Restart to reset again. The app process remained alive and the checked logcat window contained no fatal, missing-texture, or GL errors. Shutdown/disposal was not explicitly exercised. The available level has no three-cell vehicle, so that case was not physically exercised.

## Phase 3 — Step 3: Configurable Parking Board

- Status: Implemented; 34 core tests pass, core and Android debug builds pass, and the updated APK was installed and launched on the connected Samsung Galaxy M12 (Android 13).
- Grid: Board rows and columns come from level configuration. Square boards of 6x6, 8x8, 10x10, and 12x12 are covered by tests; there is no hardcoded maximum size. Portrait and landscape layouts derive cell size from the configured board dimensions.
- Exits: Left, right, top, and bottom exits are validated by side and edge position. Only the target vehicle may escape; horizontal targets use left/right exits and vertical targets use top/bottom exits. Escape routes are collision-checked, and BFS/difficulty analysis use the same engine rules.
- Level data: Schema version 2 stores an `exits` array in `board`, using `position`. Schema version 1 remains supported with the legacy root-level `exit.index` object. The included level is now schema version 2 with its original single right-side exit.
- Rendering: Board/grid lines are drawn from configured dimensions, with a charcoal surface, white cell lines, yellow/black perimeter markings, and road openings for configured exits. No fixed-size background texture was introduced.
- Tests: `.\gradlew.bat :core:test` passed (34 tests), including board sizes, all four exit directions, obstruction, invalid exit positions, solver, JSON compatibility, and portrait/landscape cell mapping.
- Build: `.\gradlew.bat :core:build` passed; `.\gradlew.bat :android:assembleDebug` passed. APK: `android/build/outputs/apk/debug/android-debug.apk` (4,386,828 bytes).
- Device: ADB detected authorized `SM_M127G` (`RZ8R30MA6AW`). `.\gradlew.bat :android:installDebug` installed successfully. The fresh 6x6 board rendered on-device; physical touch testing moved the blocker and escaped the target, showing “LEVEL COMPLETE!” / “Solved in 2 moves.” Larger boards and non-right exits were verified by automated tests, not by changing the shipped level for device testing.
- Reference: The supplied board image was absent from `assets/source`; its attached copy is preserved at `assets/source/parking-board-reference.png`.
- Remaining limitations: The visible app level remains 6×6. Larger board sizes and exit directions are supported by the model/engine and tests but need dedicated authored levels and additional hands-on device playtesting. Large boards may reach the BFS safety limit.

## Phase 2 — Step 2: Playable Prototype

- Status: Implemented, tests/builds passing, installed and exercised on a physical Android phone.
- Scope: One playable 6×6 Rush Hour-style level. No menus, progression, monetization, or production assets.
- Toolchain: JDK 17.0.21.1; libGDX 1.14.2; Kotlin Gradle Plugin 2.2.21; Gradle Wrapper 8.13; Android Gradle Plugin 8.11.1; SDK API 36; Build Tools 36.0.0.
- Architecture: Immutable vehicle/level/state/move models; separate board validation and pure puzzle engine; BFS shortest-path solver and provisional difficulty analyzer; schema-versioned JSON level repository; libGDX screen, board/vehicle rendering and HUD.
- Gameplay: Orientation-constrained touch drags, collision/bounds checking, single-move-per-drag counting, terminal target escape, slide/escape animation, blocked feedback, restart and win/replay overlay. The board remains square and centered in portrait and landscape layouts.
- Initial level: `android/src/main/assets/levels/level-1.json`, schema version 1. Solver test confirms the shortest solution is exactly two moves: blocker down 2 cells to row 4, then target completely off-board through the right exit.
- Automated tests: `.\gradlew.bat :core:test` passed; 25 tests across engine/validation/move counter/escape/BFS/difficulty/JSON/layout.
- Build validation, in requested order:
  1. `.\gradlew.bat :core:test` — passed.
  2. `.\gradlew.bat :core:build` — passed.
  3. `.\gradlew.bat :android:assembleDebug` — passed.
  4. ADB check reported authorized Samsung Galaxy M12 (`SM_M127G`, Android 13); `.\gradlew.bat :android:installDebug` — installed successfully.
  5. Cold launch of `com.traffic.escape.compat/.AndroidLauncher` — foreground activity and app process confirmed; no package-specific fatal errors in logcat.
  6. Physical touch test — restarted, dragged blocker down, dragged target through exit, observed “LEVEL COMPLETE!” / “Solved in 2 moves,” and tapped “PLAY AGAIN”; the game returned to Level 1 with move count 0.
- APK: `android/build/outputs/apk/debug/android-debug.apk` (4,380,147 bytes).
- Build issues and fixes:
  - Initial test compilation had unresolved `RenderPosition` references; moved the render-position model to top-level scope.
  - Initial test run exposed incorrect fixture expectations and an allegedly unsolvable board that was actually solvable; corrected vehicle ordering/fixtures and kept difficulty assertions provisional.
  - Gradle could not replace `core/build/libs/core.jar`; Windows Restart Manager identified the Kotlin Language Server (PID 11916) as holding it. No process was terminated. The project JAR output was given the distinct name `traffic-escape-core.jar`; subsequent tests and builds passed.
- Non-fatal warnings observed: Gradle reports native configurations are resolved during configuration; an earlier build also reported SDK XML version mismatch and inability to strip `libgdx.so`. APK assembly and device launch succeeded. No Android SDK components or Windows settings were changed.
- Remaining work: Only the one prototype level exists. Difficulty labels are heuristic and require level-design/playtest calibration. Landscape geometry is unit-tested but has not been manually exercised on a landscape device.
