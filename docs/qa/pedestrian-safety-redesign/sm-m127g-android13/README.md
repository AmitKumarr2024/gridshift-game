# Pedestrian Safety QA — Samsung Galaxy M12

## Latest source build

- Device target: Samsung Galaxy M12 (`SM-M127G`), Android 13, 720×1600.
- `:core:test`: 128 tests, 0 failures, 0 errors, 0 skipped.
- `:core:build` and `:android:assembleDebug`: passed in an isolated copy of the current source.
- Latest debug APK: 17,994,611 bytes; SHA-256 `F522A75A710B28E65EC58BB01E625F8820FA505F4C5B7C551CBDECE070AB448E`.
- [Download the latest debug APK](android-debug.apk).
- The final APK install command reported success. ADB then stopped responding before the installed package could be pulled and hash-checked. The final enlarged sprites, device-side yielding/dialogue, and final-build Logcat were not verified.

## Device evidence from the preceding build

The following captures are from the immediately preceding pedestrian build, before the sprite-size increase. That APK (17,985,111 bytes; SHA-256 `30645D677863E22AF291DDC2C5E969231AB6AEF551BF282D2F1DD7D1EB37D731`) was installed and hash-matched on the device.

- [Home menu](home-menu.png)
- [Gameplay board before sprite enlargement](gameplay-before-sprite-enlargement.png)
- [West exit in progress](exit-motion.png)
- [West exit completed; counter advanced to 1/11](exit-cleared.png)
- [App-PID crash/ANR search](app-crash-anr-findings.txt) — no matches in the captured run.

The west exit visibly left the parking board and the cleared counter incremented once. This device run did not capture a pedestrian-triggered vehicle yield or the warning dialogue. The automated tests verify the four-side crossing geometry, pedestrian/vehicle overlap detection, and holding an exit drive while the yield predicate is active; they do not replace on-device interaction QA.
