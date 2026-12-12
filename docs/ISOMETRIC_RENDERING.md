# Isometric-Style Rendering

## Projection strategy

Gameplay remains a two-dimensional, orthographic world. A shared affine dimetric projection gives the board and surrounding city an elevated, isometric-style view without changing puzzle coordinates or introducing a 3D engine.

For world point `(x, y)`, the projection is:

```text
screenX = offsetX + fitScale * 0.8660254 * (x - y)
screenY = offsetY + fitScale * 0.75 * (x + y)
```

The unequal vertical basis is intentional: this is an isometric-style dimetric view, not a strict 30-degree isometric projection. `IsometricProjection` owns the transform, inverse, matrix, scene fit, and depth key. The fixed gameplay camera composes its matrix with this shared transform; the HUD and other screen-space controls retain the unprojected UI camera.

## Input, fit, and depth

Touch coordinates are first unprojected by the gameplay viewport, then inverse-projected into the original board coordinate system before logical cell lookup. Solver, occupancy, vehicle footprints, exits, and saved level coordinates are unchanged.

The scene fit includes the board shadow, sidewalk envelope, city placements, and entrance paths, then maps their projected bounds into a portrait-safe viewport. Automated tests cover cell-center touch round trips at portrait, landscape, and 720×1600 dimensions, and verify projected exit destinations clear the visible viewport with the whole vehicle outside.

World renderers share the same matrix. Vehicles, city placements, walkers, and active exits are drawn in depth order using descending `x + y` world anchors (with a deterministic X tie-break). UI composition remains screen-space.

Exit paths retain their existing logical route geometry and minimum departure distance. When gameplay creates a route, its endpoint is extended as needed so the projected car clears the actual viewport; the rendered departure road uses that same projection-aware route.

## Constraints

- The camera stays fixed; there is no pan or zoom.
- Pavement, road and city geometry remain decorative world-space geometry; they do not participate in board occupancy or collision calculations.
- Projection-aware departure distances are computed when a route is created, not per frame.
- Automated aspect-ratio tests do not replace device checks on other screen sizes or landscape devices.
