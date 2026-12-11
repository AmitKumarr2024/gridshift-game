# Changelog

## Unreleased

- Added the initial Kotlin/libGDX Android compatibility smoke-test project structure.
- Replaced the compatibility screen with a playable 6×6 parking puzzle and schema-versioned JSON level data.
- Added immutable puzzle models, board validation, collision-safe movement, move counting, target escape, BFS solver, and provisional difficulty analysis.
- Added touch dragging, vehicle/escape animation, blocked-move feedback, move HUD, restart, and win/replay UI.
- Added 25 automated core tests covering validation, movement, escape, solver, difficulty analysis, JSON loading, and portrait/landscape layout.
- Verified the two-move solution on a Samsung Galaxy M12 running Android 13 and verified replay returns to a fresh level.
- Built and installed the Android debug APK using the pinned Gradle Wrapper toolchain.
