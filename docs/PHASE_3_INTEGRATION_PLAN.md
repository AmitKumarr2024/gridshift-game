# Phase 3 - Step 1: Visual Asset Integration Plan

> **Historical plan:** The roadmap below records an earlier asset-integration baseline. Statements that assets were not loaded or integrated describe that earlier state, not the current source snapshot.

## Current status reconciliation

| Area | Current source status |
|---|---|
| Vehicle sprites | Integrated through `CarSpriteCatalog` and `VehicleRenderer` in gameplay. |
| Board and roads | Board remains procedural; gameplay road loop/connectors are drawn by `RoadRenderer`. The 34 road-tile images are not the gameplay road renderer. |
| City and nature | Environment textures are loaded and used by menu backdrops. `CityDecorationRenderer` is not instantiated in `GameScreen`. |
| UI and effects | UI textures are used by screens/HUD; `VisualEffectsRenderer` is used in gameplay. |
| Pedestrians | Layout/animation/rendering classes and assets exist, but `PedestrianRenderer` is not composed into gameplay. |
| Audio | A shared audio manager and event hooks exist. Asset purpose and audible device playback remain unconfirmed. |

Any remaining integration should be planned from this table and the [asset provenance audit](ASSET_PROVENANCE_AUDIT.md), not from the historical readiness statements below.

## Historical goal and constraints

Integrate visual/audio assets incrementally without changing puzzle rules, level semantics, or the existing drag/restart behavior. The grid and vehicles must remain legible on every device. The asset audit found 317 PNGs and 16 MP3 files, but runtime currently loads no image textures or audio. Do not treat extracted files as integrated features.

## Readiness gate: package assets and establish rendering ownership

Before the first visual integration change, decide how `assets/` is made available as libGDX internal files. The Android module currently packages `android/src/main/assets/levels/level-1.json`; extracted assets are at repository root and are not configured in the Android asset source set. Choose one canonical packaging path (e.g. Gradle source-set wiring or a curated copy into Android assets), and keep large original source sheets/previews out of the APK. Avoid duplicated copies and do not load textures from disk inside `render()`.

Introduce an explicit asset owner/manager in the game lifecycle (prefer libGDX `AssetManager` with asynchronous/preloaded resources appropriate to this small catalog). Load once, make ownership clear across screens, set a deliberate filter/wrap policy, and dispose the manager exactly once. Use alpha blending already enabled by the screen; check straight-alpha assets against SpriteBatch blending. Any Atlas packing must retain the original sources and be reproducible.

## Historical ordered integration plan

### 1. Car sprites - first and ready

**Inventory:** 15 individual car sprites, all 192 x 288 RGBA with transparent padding; `assets/cars/manifest.json` and `assets/cars/preview.png` exist. The target-red sprite is available.

**Approach:** Replace the rounded-rectangle fill in `VehicleRenderer` with a `TextureRegion`/sprite draw while keeping its interface tied to the same `Vehicle`, interpolated `RenderPosition`, and board-cell geometry. Fit the source canvas inside the existing destination rectangle (contain/pad, never distort); rotate horizontal vehicles or prepare correct orientation regions without mutating source artwork. Preserve the target's visual distinction. Keep collisions, input mapping, animation interpolation, and `PuzzleEngine` untouched. Do not redesign the `BoardRenderer` shape pass to overlap an open `ShapeRenderer` batch; define an explicit draw order and begin/end boundaries.

**Acceptance:** compare a baseline and textured screenshot at portrait and landscape sizes; verify 2-cell and 3-cell horizontal/vertical placement, no transparent sprite overlaps that obscure grid lines, no crop, crisp downscaling, smooth drag animation, and stable texture memory/disposal. Keep the existing shape renderer as a fallback until the comparison passes.

### 2. Parking board

There is no dedicated production board background. `BoardRenderer` already procedurally draws the board, grid, exit roads, and yellow/black boundary marks from level dimensions. `assets/source/parking-board-reference.png` is reference artwork only. Keep the procedural board and its grid as the authoritative high-contrast layer; do not stretch the reference into a runtime background. If a board surface treatment is later approved, draw it below grid lines, vehicles, exits, and input-relevant cues.

### 3. Road environment

**Inventory:** 34 tiles, arrows, intersections, markings, entrance/exit pieces, curbs, sidewalks, and planters, described by `assets/manifest.json`; `assets/road-loop-test.png` is a layout test, not a seamless proof.

**Approach:** build one off-board/outer-environment composition using connection points and a small set of straight/corner/intersection pieces. Validate joins at native scale and screen scale. Keep road decor outside the playable cells and do not conceal exit lanes or perimeter marks. Check the existing loop sample for seams before using it as a repeating background.

### 4. City decorations

**Inventory:** 39 objects in `assets/city/`, with `assets/city-manifest.json`.

Place buildings, streetlights, benches, fences, signs, hedges, and planters around the board perimeter. Use manifest anchors where present; define safe bounds and avoid signs/decor overlapping board cells, exits, or HUD. Start with low-density static decor to protect readability and frame time. Validate screen-edge clipping across aspect ratios.

### 5. UI

**Inventory:** 27 buttons, icons, cards, HUD, settings, and panel images, with `assets/ui-manifest.json`.

Integrate only after visual scale and layout are measured. `GameHud` currently renders text and simple shapes; `GameScreen` handles only restart/replay. Replace equivalent drawing in small slices, matching hit areas to rendered bounds and keeping type readable at device density. Several UI elements contain baked-in text or composite controls; the extraction report documents assets unsuitable for flexible nine-slice scaling. Do not add a menu/level-selection flow as part of this visual-only integration step.

### 6. Visual effects

**Inventory:** 22 static effect assets and atlases in `assets/effects/`, with `assets/effects-manifest.json`; no multi-frame animation sequence is supplied.

Add effects only as optional layers driven by existing move/escape events after their core visual layer is stable. Keep glows behind or adjacent to vehicles, never over the board grid or target. Use short code-driven alpha/scale behavior where appropriate; do not imply static assets are animated sheets. Check additive-looking glow against existing straight-alpha blend settings and avoid overbright large overlays.

### 7. Pedestrians and ambient traffic

**Inventory:** 8 characters, 32 directional animations, and 128 frames at 96 x 128 in `assets/characters/pedestrians/`; manifest `assets/pedestrian-manifest.json`.

Optional ambient content comes last. Use small bounded off-board placement regions and limited concurrent animation; pedestrians must not enter or obscure the puzzle grid. Confirm frame registration and the 36 image crops whose visible alpha reaches a frame/sheet edge. Add a pause/visibility policy and test CPU/GPU cost on target Android devices.

### 8. Audio

**Inventory:** 12 SFX and 4 music files under `assets/audio/`; see `assets/audio/audio-audit-report.md` and `assets/audio/audio-manifest.json`. All decode, but none have confirmed audible-purpose matches; two music filenames are byte-identical.

Manual-listen and choose cues before integration. Distinguish one-shot sounds from music; establish loop points (and fades) by listening, not filename. Keep SFX short/non-blocking and music lifecycle tied to screen/app lifecycle. Check Android decode behavior, latency, memory, and user mute/volume preferences. Keep file originals unchanged during this asset-integration phase.

## Cross-cutting validation

1. Keep puzzle engine/solver tests and level JSON unchanged; run `.\gradlew.bat :core:test` and `.\gradlew.bat :android:assembleDebug` after renderer/resource changes.
2. Compare screenshots before/after on the same board in portrait and landscape; assert board bounds, grid contrast, exit visibility, and vehicle hit areas remain legible.
3. Test actual Android hardware, not only a desktop mock; monitor frame time, texture memory, application startup and asset disposal/recreation.
4. Check all new resource paths in the packaged APK. A successful desktop file lookup is insufficient.
5. Keep no-asset or shape-renderer fallback until the new resource path is verified, and update `DEVELOPMENT_STATUS.md`/`CHANGELOG.md` when integration work is separately approved and complete.

## Historical first-category readiness assessment

**Car sprites are the first category ready for a focused integration step.** Their count, uniform canvas dimensions, alpha margins, manifest paths, preview, and connection to `VehicleRenderer` are verified. This readiness is for a limited sprite-rendering slice only; packaging and texture lifecycle are prerequisites, and this audit itself does not integrate them.
