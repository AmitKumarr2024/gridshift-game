# Changelog

## Unreleased

- Added a staged target-escape cinematic: after a short solved pause the car follows 95% of the road loop, branches onto a connected straight road extension, and triggers level completion only after fully leaving the screen. The extension repeats existing straight-road artwork without distortion. Puzzle-engine and BFS behavior remain unchanged; the animated target keeps its orientation-aligned fit. All 44 core tests and both builds pass. Verified the two-move escape on a Samsung Galaxy M12 (Android 13): screenshots show the car on the straight off-screen route and the delayed victory overlay. Evidence is saved as session screenshots; a new video was not captured because ADB reset during recording.
- Added a dedicated connection-aware road environment renderer, using the existing road tiles for the surrounding loop, markings, directional lanes, and exit junctions while drawing the parking board and vehicles above it. Gradle stages all 34 road PNGs from `assets/roads/` and excludes previews/source sheets. Fixed visible tile seams by aligning the manifest-derived 6 px transparent insets at rotated connection ports and allowing a small non-distorting overlap; linear filtering and source dimensions are unchanged. Core tests/build and Android APK assembly pass. Installed and tested the updated APK on a Samsung Galaxy M12: the portrait screenshot confirms connected road artwork, and touch successfully moved the blocker and completed the target escape in 2 moves.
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
