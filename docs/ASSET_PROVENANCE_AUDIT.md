# Asset Provenance and Runtime Integration Audit

## Scope and evidence

This is a source/metadata audit, not a new image decode, audio decode, build, or device run. The audit recursively checked path fields in the eight asset manifests against files in the repository and inspected the asset catalogs, startup/lifecycle code, active gameplay renderers, existing audio audit, and font-license file.

The checker found **318 manifest output-file references; all 318 resolve**. It found seven declared source-file references: six resolve, and the car manifest's `Pasted Image.png` source is missing from its expected `assets/cars/` location. The `assets/source/` directory contains seven PNGs, including one parking-board reference image not declared as a source sheet by the asset manifests.

## Category inventory and runtime use

| Category | Manifest inventory | Runtime status |
|---|---:|---|
| Cars | 15 sprites | `CarSpriteCatalog` loads car textures; `BoardRenderer` delegates to `VehicleRenderer` for gameplay and animated departures. |
| Roads | 34 tiles | `RoadTileCatalog`/road-layout metadata exist, but `TrafficEscapeGame` does not queue the road tile images. `RoadRenderer` draws the gameplay loop and exit connectors with `ShapeRenderer`. |
| City | 39 objects | Environment textures are loaded and used by menu backdrops. `CityDecorationRenderer` exists but is not instantiated by `GameScreen`. |
| Nature | 29 objects | Environment textures are available to screens; nature assets are not composed into the gameplay board. |
| Pedestrians | 8 sheets and 128 frames | `PedestrianLayout`, `PedestrianSystem`, and `PedestrianRenderer` exist, but gameplay does not instantiate the renderer or queue its frame assets. |
| UI | 27 assets | `UiAssetCatalog` loads the collection; screens and `GameHud` render UI textures. |
| Effects | 22 assets | `EffectAssetCatalog` is queued; `VisualEffectsRenderer` is instantiated by `GameScreen` and uses effect textures. |
| Audio | 16 MP3 files | `AudioAssetCatalog` and `GameAudioManager` are wired into the game lifecycle and event flow. No audible-purpose match or current device playback was verified in this audit. |

The menu's environment backdrop is not evidence that the city-decoration layer is active around the gameplay board. Likewise, the existence of pedestrian and road-tile layout/catalog code is not evidence those sprite renderers are running in gameplay.

## Provenance and licensing evidence

- The car manifest declares its source as `Pasted Image.png`; that file does not exist in the manifest's expected directory. The source of the car artwork therefore cannot be traced from the current manifest.
- The road, city, nature, pedestrian, effects, and UI manifests point to source sheets under `assets/source/`, and those six references resolve. Their manifests document crop geometry and/or alpha handling, but do not establish creator identity, acquisition terms, or redistribution rights.
- The UI manifest records a SHA-256 for its source sheet. The audio manifest records file hashes. These integrity values do not establish copyright ownership or permission.
- No asset manifest provides a license or copyright grant for the image or audio collections. This is an evidence gap, not a determination that the assets are unlicensed or infringing.
- `assets/fonts/OFL.txt` supplies the Open Font License for the included Noto Sans font. This license evidence does not extend to other assets.
- The audio audit reports 16 decodable candidate files and zero audibly confirmed purpose matches. `Main menu music.mp3` and `calm puzzle music loop.mp3` are byte-identical with SHA-256 `220db3cca8487f8c87e79130f98510c42f6dd11df084005b8f3299fb38336043`.

## Startup, ownership, performance, and architecture

- `TrafficEscapeGame.create()` creates a shared libGDX `AssetManager`, queues the audio, car, effects, environment, and UI catalogs, calls `finishLoading()`, and passes loaded resources to screens. This is synchronous startup loading; startup latency and peak texture/audio memory were not measured.
- `TrafficEscapeGame.dispose()` disposes the current screens, audio manager, and shared `AssetManager`. Gameplay creates and disposes its screen-owned `SpriteBatch`, `ShapeRenderer`, and font; shared textures remain owned by the game-level manager.
- `GameScreen` composes `RoadRenderer`, `BoardRenderer`, and `VisualEffectsRenderer`. `CityDecorationRenderer` and `PedestrianRenderer` are separate renderer paths with associated layout/system code but are not part of that composition. `RoadTileCatalog` describes sprite assets while the gameplay road is independently drawn procedurally. Decide explicitly whether these inactive paths are to be integrated or retained before expanding the renderer architecture.
- `BoardRenderer` has both sprite and procedural vehicle-rendering paths. The procedural path is a fallback; avoid making asset ownership or draw-order changes without checking both paths.
- No dependency or Gradle configuration change was made. The project configuration specifies Kotlin Gradle plugins 2.2.21, libGDX 1.14.2, Gradle Wrapper 8.13, Android Gradle Plugin 8.11.1, and Java 17.
- Frame time, GPU/texture memory, startup cost, screen-transition resource retention, and hardware audio behavior were not measured during this audit.

## Risks and follow-up

1. Establish asset ownership/licensing evidence before release or redistribution; first resolve the missing car source reference.
2. Keep the existing gameplay rendering paths explicit. A future road-tile/city/pedestrian integration should define draw order, asset selection, screen lifecycle ownership, and performance bounds before wiring renderers into `GameScreen`.
3. If Gradle validation is approved, first agree on how to preserve the tracked generated outputs. This audit deliberately did not run Gradle.
4. No Phase 2 implementation was started.

## Dependency-aware follow-up sequence

This is a candidate sequence only; no later phase is approved or started.

1. **Make validation safe first.** Agree how to preserve the tracked Gradle/build outputs without cleanup or Git repair. No source file needs to change for this prerequisite.
2. **Triage the recorded test failures.** Start with `core/src/test/kotlin/com/traffic/escape/compat/ExitDrivePathTest.kt`, `NavigationAndLayoutTest.kt`, and `PedestrianAndTrafficTest.kt`. Change production code only when a failure's root cause is established; likely implementation touchpoints are `core/src/main/kotlin/com/traffic/escape/compat/ui/ExitDrivePath.kt`, `GameLayout.kt`, or `PedestrianSystem.kt`, respectively.
3. **Resolve asset rights/source gaps before adding packaged art.** Obtain provenance for car artwork and licensing evidence for the image/audio collections. This is a prerequisite to expanding redistribution, not a reason to modify assets now.
4. **If renderer integration is separately approved,** define the target scene and resource ownership before editing `core/src/main/kotlin/com/traffic/escape/compat/TrafficEscapeGame.kt`, `screens/GameScreen.kt`, `ui/RoadRenderer.kt`, `ui/CityDecorationRenderer.kt`, or `ui/PedestrianSystem.kt`; update the relevant asset catalog/Gradle staging only where the chosen renderer requires it. Add focused tests for the accepted integration behavior.
5. **If Undo or BFS-based Hint is separately approved,** scope its behavior first; likely touchpoints are `screens/GameScreen.kt`, `ui/GameHud.kt`, the appropriate engine/progress API, and focused input/control tests. Neither feature is implemented by this audit.
