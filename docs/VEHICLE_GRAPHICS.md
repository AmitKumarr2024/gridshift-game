# Vehicle Graphics

Gameplay vehicles now use the original PNG sprites in `assets/cars/`. The renderer crops each sprite to its measured nontransparent bounds, preserves its aspect ratio, and rotates the same source artwork for all four configured front directions. The fit is constrained to the existing one-cell-wide, length-2 or length-3 footprint with a consistent 2.5% inset on each edge. Position offsets are applied to the sprite as a whole, keeping its built-in shadow and highlights aligned during movement.

The catalog keeps its existing stable skin IDs. Visual categories distinguish compact, sedan, hatchback, sports, taxi, SUV, pickup, and van artwork; the pickup is not categorized as a conventional SUV. Vehicle skin selection remains visual only, does not alter logical occupancy or saved progress, and has no shop or unlock flow. If an individual sprite is missing, startup logs the missing path and the renderer uses one cached neutral placeholder texture. The placeholder is generated once when a renderer is created, never in the render loop.

## Sprite inventory

All 15 vehicle sprites are RGBA PNGs at 192x288 pixels. Alpha bounds and alpha-zero pixel counts below were measured from the actual files; each has a transparent background and the catalog crop matches the nontransparent bounds. The category column records the actual vehicle type, not just its containing directory.

| Asset path | Vehicle category | Alpha-zero pixels | Nontransparent bounds (x, y, width, height) |
|---|---|---:|---|
| `assets/cars/compact/cyan-compact.png` | compact | 25,991 | (18, 31, 155, 226) |
| `assets/cars/hatchback/orange-hatchback.png` | hatchback | 26,898 | (21, 29, 149, 229) |
| `assets/cars/hatchback/pink-hatchback.png` | hatchback | 28,057 | (19, 36, 154, 216) |
| `assets/cars/sedan/black-sedan.png` | sedan | 26,163 | (19, 30, 154, 228) |
| `assets/cars/sedan/blue-sedan.png` | sedan | 23,181 | (17, 22, 158, 243) |
| `assets/cars/sedan/green-sedan.png` | sedan | 24,395 | (16, 23, 160, 242) |
| `assets/cars/sedan/red-sedan.png` | sedan | 24,878 | (20, 23, 152, 242) |
| `assets/cars/sports/lime-sports.png` | sports | 23,795 | (16, 20, 160, 248) |
| `assets/cars/sports/orange-striped-sports.png` | sports | 22,627 | (20, 21, 152, 245) |
| `assets/cars/sports/purple-sports.png` | sports | 26,272 | (18, 31, 156, 225) |
| `assets/cars/suv/blue-pickup.png` | pickup (manifest vehicle type: pickup) | 23,210 | (15, 26, 161, 236) |
| `assets/cars/suv/white-suv.png` | SUV | 22,820 | (15, 26, 161, 235) |
| `assets/cars/taxi/yellow-taxi.png` | taxi | 22,720 | (15, 20, 161, 248) |
| `assets/cars/van/white-van.png` | van | 22,938 | (15, 21, 161, 245) |
| `assets/cars/van/yellow-van.png` | van | 23,722 | (17, 20, 158, 247) |

`assets/cars/preview.png` is the existing 1060x1026 labeled preview/contact sheet showing these 15 sprites against a dark background. It was inspected directly and is retained unchanged.

## Provenance and release status

`assets/cars/manifest.json` identifies the source image as `Pasted Image.png`, but that source file is missing from the repository. The creator and redistribution rights for these sprites are therefore unresolved. They are reused as requested and remain packaged by the existing Android asset-copy task, but they must **not** be described as commercially licensed, cleared, or release-approved. Resolve source and licensing evidence before release or redistribution. No asset was renamed, overwritten, or deleted.
