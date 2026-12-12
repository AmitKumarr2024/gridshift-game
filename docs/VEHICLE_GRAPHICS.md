# Vehicle Graphics

Gameplay and menu vehicles are drawn from original procedural shapes, so the renderer does not depend on third-party or unverified car artwork. The selected style is a compact, sedan, SUV, or van; predeclared skin IDs provide a stable body/accent palette. Unknown skin IDs resolve to the deterministic vehicle-ID skin rather than leaving a blank sprite.

The renderer preserves the vehicle's modeled length and orientation. It fits the stylized body inside the existing length-2 or length-3 cell footprint, points front details toward the configured exit, and rotates the same local geometry during departure animation. Shadows, wheels, windows, roof accents, grille, and front/rear lights are drawn from cached color and matrix state; no image loading or temporary collection creation occurs in the draw loop.

Level JSON may optionally specify a vehicle `skinId`. Existing levels default to the vehicle's stable ID and use the catalog's deterministic mapping. Skin selection is visual only: it does not change board occupancy, solver behavior, or saved progress. There is no shop or skin-unlock system.

The pre-existing 15 PNG car sprites remain in `assets/cars/` but are not loaded or included in Android packages because their source/redistribution rights cannot be verified from the current manifest. That manifest points to a source image missing from the repository. See the [asset provenance audit](ASSET_PROVENANCE_AUDIT.md).
