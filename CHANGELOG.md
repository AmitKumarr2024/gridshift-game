# Changelog

## Unreleased

- Added AssetManager-backed loading and SpriteBatch rendering for the 15 car sprites, with aspect-preserving orientation handling and the procedural vehicle renderer retained as a fallback.
- Configured Android builds to stage only car PNGs from the root `assets/cars/` directory; confirmed the debug APK contains all 15 car textures and excludes the preview and manifest.
- Added catalog and two-/three-cell sprite-fit tests. Installed and launched the APK on a Samsung Galaxy M12 (SM_M127G, Android 13); verified horizontal and vertical sprite rendering, vehicle dragging, target escape and the completion overlay, Play Again, and Restart. Completion reported 3 moves; both replay and restart reset the counter. No fatal, missing-texture, or GL errors appeared in the checked logcat window; shutdown/disposal was not explicitly exercised. The configured level contains only two-cell vehicles, so three-cell rendering remains unit-tested rather than device-tested.
- Added dimension-driven square parking boards with dynamic cell sizing for configured level dimensions.
- Added schema version 2 board exit arrays for left, right, top, and bottom exits; retained schema version 1 parsing.
- Generalized target alignment, escape route collision checks, terminal escape moves, BFS moves, and difficulty analysis to all exit directions.
- Updated board rendering for charcoal asphalt, dynamically drawn crisp grid lines, yellow/black perimeter markings, and configured road openings.
- Added tests for 6×6, 8×8, 10×10, and 12×12 boards, all exit directions, blocked/invalid exits, solver behavior, JSON compatibility, and responsive cell mapping.
- Installed and launched the debug APK on a Samsung Galaxy M12 running Android 13.
- Verified the on-device two-move solution by touch: moved the blocker, escaped the target, and confirmed the completion overlay reported 2 moves.
- Added the initial Kotlin/libGDX Android compatibility smoke-test project structure.
- Replaced the compatibility screen with a playable 6×6 parking puzzle and schema-versioned JSON level data.
- Added immutable puzzle models, board validation, collision-safe movement, move counting, target escape, BFS solver, and provisional difficulty analysis.
- Added touch dragging, vehicle/escape animation, blocked-move feedback, move HUD, restart, and win/replay UI.
- Added 25 automated core tests covering validation, movement, escape, solver, difficulty analysis, JSON loading, and portrait/landscape layout.
- Verified the two-move solution on a Samsung Galaxy M12 running Android 13 and verified replay returns to a fresh level.
- Built and installed the Android debug APK using the pinned Gradle Wrapper toolchain.
