# Development Status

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
