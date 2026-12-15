# Four-Side Parking — Galaxy M12 Device QA

**Date:** 2026-12-13

**Device:** Samsung Galaxy M12 (`SM-M127G`), Android 13, 720×1600, 300 dpi physical / 280 dpi override

**Package:** `com.traffic.escape.compat`, version 1.0 (code 1)

**APK:** 17,985,109 bytes; SHA-256 `82DCDF931F70E1D92A568728927A3A76814D84FE6B45A08AB4A0AD09768AF775`

## Build

Built from the current source with the existing Gradle wrapper. Configuration: Gradle 8.13, Android Gradle Plugin 8.11.1, Kotlin 2.2.21, compile SDK 36 / Build Tools 36.0.0, Java 17, min SDK 23 / target SDK 36, libGDX 1.14.2, and ABIs `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`. `:core:test` passed (125 tests, 0 failures/errors/skips); `:core:build` and `:android:assembleDebug` passed. The installed `base.apk` matched the built APK byte-for-byte and by SHA-256.

## Results

- Initial and final gameplay framing showed the tilted board, all four perimeter-road sides and boundary openings, and unobstructed HUD panels. Road outlet branches continue toward the screen edge while the connected loop remains visible.
- Level 1 already provides exits on all four sides; no temporary fixture was needed. North, south, east, and west vehicle drags each completed fully off-screen and changed Cars Cleared from 0/11 to 1/11 exactly once. Moves showed 1 for each isolated exit test.
- The bottom-left vehicle followed the south-to-west route around the southwest road bend and cleared once. The recording and close-up frame sequence showed continuous movement without a visible jump, collision, or HUD overlap; this is a visual check, not a frame-time benchmark.
- A blocked drag left the blocker and target separated, with Moves and Cars Cleared at 0 and all 3 lives remaining.
- Touch mapping worked for the final directional runs after aligning the East touch point with the visible car center. The app remained foregrounded and responsive.
- No current-run app fatal/exception diagnostics or ANR were found. `dumpsys activity lastanr` reported no ANR since boot. The retained crash buffer contains four earlier fatal entries dated Dec 11–13 (missing font asset, two route `require` failures, and an already-exited vehicle); all predate the current QA evidence capture, could not be attributed to the final APK, and were not reproduced.
- Landscape and quantitative frame-time testing were not performed. No Phase 5 work was started.

## Evidence

- Launch and framing: [initial launch](initial-launch.png), [initial gameplay](initial-gameplay.png), [final gameplay](final-gameplay.png)
- North: [motion](north-motion.png), [cleared](north-cleared.png)
- South: [motion](south-motion.png), [cleared](south-cleared.png)
- East: [motion](east-motion.png), [cleared](east-cleared.png)
- West: [motion](west-motion.png), [cleared](west-cleared.png)
- Corner route: [southwest-turn recording](southwest-turn.mp4), [motion frames](southwest-turn-corner-frames.png), [1-second frame](southwest-turn-1s.png), [2-second frame](southwest-turn-2s.png), [3-second frame](southwest-turn-3s.png), [4-second frame](southwest-turn-4s.png), [cleared](southwest-turn-cleared.png)
- Four-direction repeat pass: [recording](four-direction-turns.mp4)
- Collision prevention: [before blocked drag](before-collision.png), [after blocked drag](collision-after.png)
- Device state and filtered logs: [device state](device-state.txt), [Logcat summary](device-logcat.txt)
