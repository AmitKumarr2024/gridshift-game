# Phase 3 - Step 1: Asset Inventory and Integration Readiness Audit

> **Historical inventory:** File counts and image observations below remain a record of the earlier inventory pass. Its statements about assets not being integrated are superseded by the current runtime status in [the asset provenance audit](ASSET_PROVENANCE_AUDIT.md). The present audit rechecked manifest paths but did not decode all images again or run the application.

## Scope and method

Inspected every file under `assets/` recursively. ImageMagick `identify` decoded all 317 PNGs and recorded format, pixel dimensions, channel/alpha status, transparency, and file size. SHA-256 comparisons found no byte-identical PNGs. Transparent-bound checks used ImageMagick alpha-aware trimming on extracted sprite categories; this detects artwork that meets a crop edge but does not by itself prove visible clipping. Audio metadata and decode results were cross-checked against the existing audio audit and manifest. No source assets were changed.

## Inventory summary

| Category | Files | Notes |
|---|---:|---|
| Car sprites | 15 | 15 individual vehicle sprites, uniform 192 x 288 RGBA canvases; plus a car preview. |
| Road tiles and decorations | 34 | 34 individual tiles/markings/props. Sizes vary by tile; the manifest provides connection points. |
| City environment | 39 | 39 individual buildings, furniture, signs, infrastructure, and decorations. |
| Nature and landscaping | 29 | 29 individual trees, bushes, flower beds, plants, grass, and garden sections. |
| Pedestrian frames and sheets | 136 | 128 individual frames (96 x 128) and 8 sheets (384 x 512), four directions x four frames per character. |
| UI components | 27 | 27 individual buttons, icons, panels, badges, cards, HUD, and settings assets. |
| Visual effects | 22 | 22 static effect images and atlases; individual effects are not animated frame sequences. |
| Source images | 7 | 7 original/reference PNG images; dimensions listed in full inventory below. |
| Previews and road loop test | 8 | 8 preview/test composites; not runtime game assets. |

- **PNG total:** 317; **combined PNG size:** 45,428,824 bytes (43.32 MiB).
- **Dimensions:** 6,732 to 2,721,600 pixels per image.
- **Large images:** two preview sheets exceed 2,000 pixels in height (`assets/city-preview.png`, 1200 x 2196; `assets/ui-preview.png`, 1200 x 2268). Eight PNGs exceed 2 MB; these are source sheets and large previews (see inventory table).
- **Very small images:** none have a side shorter than 32 pixels.
- **Image format / alpha:** all 317 files decoded as PNG; 315 expose alpha channels, 308 contain transparent pixels, and 9 are fully opaque. Two opaque preview images are RGB rather than RGBA.
- **Duplicate PNG content:** 0 duplicate groups.

### Alpha padding and crop-edge observations

Positive padding is not required for seamless road tiles or full-canvas effects/UI composites. A trimmed-alpha contact with an edge is a review signal, not definitive clipping evidence. No padding was added during this audit.

| Exported category | Alpha sprites checked | Alpha bounds meet a canvas edge | Finding |
|---|---:|---:|---|
| Cars | 15 | 0 | All 15 vehicle sprites retain transparent margins; minimum observed edge margin is 15 px. |
| Roads | 34 | 34 | All 34 meet at least one edge, consistent with tile/marking artwork cropped to its intended connection boundary; inspect joins in any assembled scene. |
| City | 39 | 0 | All 39 retain transparent margins; minimum observed margin is 4 px. |
| Nature | 29 | 0 | All 29 retain transparent margins; minimum observed margin is 4 px. |
| Pedestrians | 136 | 36 | 36 of 136 frames/sheets have nontransparent content meeting a canvas edge; visually inspect those poses at runtime scale before relying on padding. All individual frames are consistently 96 x 128. |
| Effects | 22 | 12 | 12 assets have content at a crop edge. This includes tight static effects/atlases; verify soft glow bounds when placing them. |
| UI | 27 | 27 | All UI crops meet a canvas edge; artwork has tight crops. Preserve original aspect ratios and do not assume there is a reusable transparent gutter. |

### Complete PNG inventory

Paths below are relative to the repository root. `Alpha` reports whether transparent pixels exist (`Yes`), the PNG has an alpha channel but no transparent pixels (`No`), or the image is RGB (`N/A`). `Padding` is the minimum transparent margin around the alpha-bounded artwork; `0` means it touches an edge; `n/a` means the image is opaque/RGB. All dimensions are native source/export dimensions.

#### Car sprites (15 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/cars/compact/cyan-compact.png` | 192 x 288 | RGBA | Yes | 18 | 53,861 B |
| `assets/cars/hatchback/orange-hatchback.png` | 192 x 288 | RGBA | Yes | 21 | 51,610 B |
| `assets/cars/hatchback/pink-hatchback.png` | 192 x 288 | RGBA | Yes | 19 | 52,294 B |
| `assets/cars/sedan/black-sedan.png` | 192 x 288 | RGBA | Yes | 19 | 52,801 B |
| `assets/cars/sedan/blue-sedan.png` | 192 x 288 | RGBA | Yes | 17 | 57,729 B |
| `assets/cars/sedan/green-sedan.png` | 192 x 288 | RGBA | Yes | 16 | 56,794 B |
| `assets/cars/sedan/red-sedan.png` | 192 x 288 | RGBA | Yes | 20 | 53,422 B |
| `assets/cars/sports/lime-sports.png` | 192 x 288 | RGBA | Yes | 16 | 59,864 B |
| `assets/cars/sports/orange-striped-sports.png` | 192 x 288 | RGBA | Yes | 20 | 59,867 B |
| `assets/cars/sports/purple-sports.png` | 192 x 288 | RGBA | Yes | 18 | 54,900 B |
| `assets/cars/suv/blue-pickup.png` | 192 x 288 | RGBA | Yes | 15 | 57,348 B |
| `assets/cars/suv/white-suv.png` | 192 x 288 | RGBA | Yes | 15 | 58,614 B |
| `assets/cars/taxi/yellow-taxi.png` | 192 x 288 | RGBA | Yes | 15 | 61,639 B |
| `assets/cars/van/white-van.png` | 192 x 288 | RGBA | Yes | 15 | 46,476 B |
| `assets/cars/van/yellow-van.png` | 192 x 288 | RGBA | Yes | 17 | 48,816 B |

#### Road tiles and decorations (34 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/roads/arrows/arrow-down.png` | 140 x 106 | RGBA | Yes | 0 | 27,921 B |
| `assets/roads/arrows/arrow-left.png` | 137 x 104 | RGBA | Yes | 0 | 27,202 B |
| `assets/roads/arrows/arrow-right.png` | 138 x 104 | RGBA | Yes | 0 | 27,635 B |
| `assets/roads/arrows/arrow-straight-right.png` | 144 x 102 | RGBA | Yes | 0 | 28,623 B |
| `assets/roads/arrows/arrow-turn-left.png` | 135 x 102 | RGBA | Yes | 0 | 27,200 B |
| `assets/roads/arrows/arrow-turn-right.png` | 138 x 103 | RGBA | Yes | 0 | 27,169 B |
| `assets/roads/arrows/arrow-u-turn.png` | 135 x 102 | RGBA | Yes | 0 | 26,684 B |
| `assets/roads/arrows/arrow-up.png` | 148 x 108 | RGBA | Yes | 0 | 29,469 B |
| `assets/roads/curves/road-corner-east-south-01.png` | 177 x 172 | RGBA | Yes | 0 | 59,832 B |
| `assets/roads/curves/road-corner-east-south-02.png` | 159 x 176 | RGBA | Yes | 0 | 54,705 B |
| `assets/roads/curves/road-corner-west-south-01.png` | 177 x 173 | RGBA | Yes | 0 | 60,580 B |
| `assets/roads/curves/road-corner-west-south-02.png` | 159 x 176 | RGBA | Yes | 0 | 55,172 B |
| `assets/roads/entrances-exits/barrier-yellow-black.png` | 170 x 145 | RGBA | Yes | 0 | 44,739 B |
| `assets/roads/entrances-exits/entrance-up.png` | 199 x 141 | RGBA | Yes | 0 | 55,125 B |
| `assets/roads/entrances-exits/exit-down.png` | 199 x 141 | RGBA | Yes | 0 | 55,263 B |
| `assets/roads/environment/curbs/curb-straight-flower.png` | 102 x 66 | RGBA | Yes | 0 | 13,239 B |
| `assets/roads/environment/curbs/curb-straight-shrub.png` | 130 x 74 | RGBA | Yes | 0 | 18,877 B |
| `assets/roads/environment/planters/planter-long.png` | 156 x 82 | RGBA | Yes | 0 | 27,094 B |
| `assets/roads/environment/planters/planter-round.png` | 118 x 88 | RGBA | Yes | 0 | 20,950 B |
| `assets/roads/environment/planters/planter-small.png` | 123 x 66 | RGBA | Yes | 0 | 17,153 B |
| `assets/roads/environment/sidewalks/sidewalk-curve-left.png` | 103 x 88 | RGBA | Yes | 0 | 18,405 B |
| `assets/roads/environment/sidewalks/sidewalk-curve-right.png` | 103 x 87 | RGBA | Yes | 0 | 18,949 B |
| `assets/roads/environment/sidewalks/sidewalk-straight-flower.png` | 130 x 87 | RGBA | Yes | 0 | 22,699 B |
| `assets/roads/environment/sidewalks/sidewalk-straight-shrub.png` | 129 x 89 | RGBA | Yes | 0 | 22,176 B |
| `assets/roads/intersections/four-way-crosswalk.png` | 180 x 158 | RGBA | Yes | 0 | 56,197 B |
| `assets/roads/intersections/four-way-wide.png` | 246 x 151 | RGBA | Yes | 0 | 69,966 B |
| `assets/roads/intersections/four-way.png` | 186 x 159 | RGBA | Yes | 0 | 55,927 B |
| `assets/roads/intersections/t-junction-south-01.png` | 195 x 160 | RGBA | Yes | 0 | 58,562 B |
| `assets/roads/intersections/t-junction-south-02.png` | 216 x 159 | RGBA | Yes | 0 | 63,730 B |
| `assets/roads/markings/crosswalk-road-horizontal.png` | 168 x 146 | RGBA | Yes | 0 | 42,854 B |
| `assets/roads/markings/crosswalk-road-vertical.png` | 169 x 145 | RGBA | Yes | 0 | 42,669 B |
| `assets/roads/markings/yellow-box-junction.png` | 174 x 145 | RGBA | Yes | 0 | 49,113 B |
| `assets/roads/straight/road-horizontal.png` | 211 x 159 | RGBA | Yes | 0 | 61,895 B |
| `assets/roads/straight/road-vertical.png` | 165 x 173 | RGBA | Yes | 0 | 54,797 B |

#### City environment (39 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/city/buildings/apartment/apartment-building.png` | 389 x 336 | RGBA | Yes | 4 | 232,024 B |
| `assets/city/buildings/cafe/cafe-building.png` | 359 x 343 | RGBA | Yes | 4 | 230,928 B |
| `assets/city/buildings/convenience-store/convenience-store.png` | 345 x 332 | RGBA | Yes | 4 | 196,645 B |
| `assets/city/buildings/office/office-building.png` | 360 x 338 | RGBA | Yes | 4 | 208,066 B |
| `assets/city/decorations/flower-planters/flower-planter-pink.png` | 158 x 105 | RGBA | Yes | 4 | 34,865 B |
| `assets/city/decorations/flower-planters/flower-planter-purple.png` | 157 x 106 | RGBA | Yes | 4 | 35,107 B |
| `assets/city/decorations/flower-planters/flower-planter-yellow.png` | 155 x 106 | RGBA | Yes | 4 | 32,831 B |
| `assets/city/decorations/flower-pots/flower-pot-pink.png` | 117 x 125 | RGBA | Yes | 4 | 30,407 B |
| `assets/city/decorations/flower-pots/flower-pot-purple.png` | 124 x 129 | RGBA | Yes | 4 | 33,027 B |
| `assets/city/decorations/flower-pots/flower-pot-yellow.png` | 120 x 126 | RGBA | Yes | 4 | 29,443 B |
| `assets/city/furniture/benches/bench-with-planters.png` | 251 x 113 | RGBA | Yes | 4 | 53,080 B |
| `assets/city/furniture/benches/bench-wooden.png` | 170 x 112 | RGBA | Yes | 4 | 32,096 B |
| `assets/city/furniture/bus-stop/bus-stop-shelter.png` | 318 x 209 | RGBA | Yes | 4 | 104,098 B |
| `assets/city/furniture/trash-bins/trash-bin-blue.png` | 95 x 135 | RGBA | Yes | 4 | 20,895 B |
| `assets/city/furniture/trash-bins/trash-bin-green.png` | 96 x 135 | RGBA | Yes | 4 | 20,660 B |
| `assets/city/furniture/trash-bins/trash-bin-red.png` | 95 x 135 | RGBA | Yes | 4 | 21,269 B |
| `assets/city/furniture/trash-bins/trash-bin-yellow.png` | 94 x 135 | RGBA | Yes | 4 | 19,592 B |
| `assets/city/infrastructure/fences/fences/fence-metal.png` | 255 x 97 | RGBA | Yes | 4 | 42,260 B |
| `assets/city/infrastructure/fences/fences/fence-stone.png` | 262 x 99 | RGBA | Yes | 4 | 47,787 B |
| `assets/city/infrastructure/fences/fences/fence-wooden.png` | 238 x 98 | RGBA | Yes | 4 | 43,708 B |
| `assets/city/infrastructure/hedges/hedge-roadside.png` | 268 x 100 | RGBA | Yes | 4 | 53,002 B |
| `assets/city/infrastructure/road-barriers/road-barriers/construction-barrier-concrete.png` | 167 x 89 | RGBA | Yes | 4 | 26,807 B |
| `assets/city/infrastructure/road-barriers/road-barriers/construction-barrier-red.png` | 164 x 90 | RGBA | Yes | 4 | 23,568 B |
| `assets/city/infrastructure/road-barriers/road-barriers/road-barrier-concrete-striped.png` | 140 x 80 | RGBA | Yes | 4 | 20,432 B |
| `assets/city/infrastructure/road-barriers/road-barriers/road-barrier-red-white.png` | 123 x 80 | RGBA | Yes | 4 | 18,172 B |
| `assets/city/infrastructure/road-barriers/road-barriers/road-barrier-yellow-black.png` | 124 x 81 | RGBA | Yes | 4 | 17,025 B |
| `assets/city/streetlights/streetlight-classic.png` | 68 x 213 | RGBA | Yes | 4 | 21,212 B |
| `assets/city/streetlights/streetlight-double-arm.png` | 172 x 214 | RGBA | Yes | 8 | 39,882 B |
| `assets/city/streetlights/streetlight-single-arm.png` | 151 x 220 | RGBA | Yes | 8 | 26,144 B |
| `assets/city/streetlights/streetlight-solar.png` | 125 x 213 | RGBA | Yes | 4 | 31,959 B |
| `assets/city/streetlights/streetlight-triple-globe.png` | 113 x 212 | RGBA | Yes | 4 | 29,314 B |
| `assets/city/traffic-signs/sign-give-way.png` | 101 x 160 | RGBA | Yes | 4 | 16,820 B |
| `assets/city/traffic-signs/sign-no-entry.png` | 96 x 162 | RGBA | Yes | 4 | 18,147 B |
| `assets/city/traffic-signs/sign-parking.png` | 90 x 160 | RGBA | Yes | 4 | 14,542 B |
| `assets/city/traffic-signs/sign-pedestrian-crossing.png` | 92 x 160 | RGBA | Yes | 4 | 18,028 B |
| `assets/city/traffic-signs/sign-red-ring.png` | 95 x 165 | RGBA | Yes | 4 | 18,956 B |
| `assets/city/traffic-signs/sign-school-crossing.png` | 106 x 168 | RGBA | Yes | 4 | 20,370 B |
| `assets/city/traffic-signs/sign-stop.png` | 94 x 162 | RGBA | Yes | 4 | 17,334 B |
| `assets/city/traffic-signs/sign-turn-right.png` | 103 x 168 | RGBA | Yes | 4 | 18,829 B |

#### Nature and landscaping (29 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/nature/bushes/bush-dense-green.png` | 172 x 128 | RGBA | Yes | 8 | 32,540 B |
| `assets/nature/bushes/bush-green-small.png` | 172 x 128 | RGBA | Yes | 6 | 31,840 B |
| `assets/nature/bushes/bush-pink-flowering.png` | 172 x 128 | RGBA | Yes | 4 | 32,404 B |
| `assets/nature/bushes/bush-white-flowering.png` | 172 x 128 | RGBA | Yes | 4 | 33,638 B |
| `assets/nature/bushes/bush-yellow-green-ornamental.png` | 172 x 128 | RGBA | Yes | 8 | 31,896 B |
| `assets/nature/bushes/bush-yellow-green.png` | 172 x 128 | RGBA | Yes | 6 | 30,930 B |
| `assets/nature/decorative-plants/plant-broad-leaf-green.png` | 158 x 152 | RGBA | Yes | 8 | 29,460 B |
| `assets/nature/decorative-plants/plant-green-pointed-leaf.png` | 158 x 152 | RGBA | Yes | 6 | 36,539 B |
| `assets/nature/decorative-plants/plant-orange-ornamental.png` | 158 x 152 | RGBA | Yes | 10 | 30,705 B |
| `assets/nature/decorative-plants/plant-red-ornamental.png` | 158 x 152 | RGBA | Yes | 10 | 31,210 B |
| `assets/nature/flower-beds/flower-bed-mixed-color.png` | 188 x 118 | RGBA | Yes | 6 | 35,350 B |
| `assets/nature/flower-beds/flower-bed-pink.png` | 188 x 118 | RGBA | Yes | 6 | 33,694 B |
| `assets/nature/flower-beds/flower-bed-purple.png` | 188 x 118 | RGBA | Yes | 7 | 33,373 B |
| `assets/nature/flower-beds/flower-bed-red.png` | 188 x 118 | RGBA | Yes | 5 | 32,792 B |
| `assets/nature/flower-beds/flower-bed-white.png` | 188 x 118 | RGBA | Yes | 5 | 35,258 B |
| `assets/nature/flower-beds/flower-bed-yellow.png` | 188 x 118 | RGBA | Yes | 6 | 31,641 B |
| `assets/nature/gardens/garden-curved.png` | 554 x 200 | RGBA | Yes | 7 | 180,583 B |
| `assets/nature/gardens/garden-rectangular.png` | 554 x 200 | RGBA | Yes | 11 | 156,485 B |
| `assets/nature/grass/grass-plain.png` | 200 x 110 | RGBA | Yes | 5 | 30,603 B |
| `assets/nature/grass/grass-with-rocks.png` | 200 x 110 | RGBA | Yes | 6 | 31,404 B |
| `assets/nature/grass/grass-with-small-flowers.png` | 200 x 110 | RGBA | Yes | 6 | 32,920 B |
| `assets/nature/trees/tree-dark-green.png` | 160 x 166 | RGBA | Yes | 6 | 37,175 B |
| `assets/nature/trees/tree-fruit-bearing.png` | 160 x 166 | RGBA | Yes | 7 | 37,785 B |
| `assets/nature/trees/tree-green-leafy.png` | 160 x 166 | RGBA | Yes | 6 | 38,841 B |
| `assets/nature/trees/tree-light-green.png` | 160 x 166 | RGBA | Yes | 7 | 35,769 B |
| `assets/nature/trees/tree-palm.png` | 160 x 166 | RGBA | Yes | 6 | 38,515 B |
| `assets/nature/trees/tree-pink-flowering.png` | 160 x 166 | RGBA | Yes | 8 | 39,547 B |
| `assets/nature/trees/tree-purple-flowering.png` | 160 x 166 | RGBA | Yes | 7 | 38,793 B |
| `assets/nature/trees/tree-yellow-flowering.png` | 160 x 166 | RGBA | Yes | 6 | 39,545 B |

#### Pedestrian frames and sheets (136 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/characters/pedestrians/backpack-person/down/frame-01.png` | 96 x 128 | RGBA | Yes | 1 | 19,300 B |
| `assets/characters/pedestrians/backpack-person/down/frame-02.png` | 96 x 128 | RGBA | Yes | 8 | 19,249 B |
| `assets/characters/pedestrians/backpack-person/down/frame-03.png` | 96 x 128 | RGBA | Yes | 10 | 18,570 B |
| `assets/characters/pedestrians/backpack-person/down/frame-04.png` | 96 x 128 | RGBA | Yes | 3 | 17,431 B |
| `assets/characters/pedestrians/backpack-person/left/frame-01.png` | 96 x 128 | RGBA | Yes | 14 | 18,846 B |
| `assets/characters/pedestrians/backpack-person/left/frame-02.png` | 96 x 128 | RGBA | Yes | 11 | 18,242 B |
| `assets/characters/pedestrians/backpack-person/left/frame-03.png` | 96 x 128 | RGBA | Yes | 0 | 18,739 B |
| `assets/characters/pedestrians/backpack-person/left/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 17,296 B |
| `assets/characters/pedestrians/backpack-person/right/frame-01.png` | 96 x 128 | RGBA | Yes | 15 | 18,098 B |
| `assets/characters/pedestrians/backpack-person/right/frame-02.png` | 96 x 128 | RGBA | Yes | 12 | 17,963 B |
| `assets/characters/pedestrians/backpack-person/right/frame-03.png` | 96 x 128 | RGBA | Yes | 5 | 18,560 B |
| `assets/characters/pedestrians/backpack-person/right/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 18,038 B |
| `assets/characters/pedestrians/backpack-person/spritesheet.png` | 384 x 512 | RGBA | Yes | 1 | 280,780 B |
| `assets/characters/pedestrians/backpack-person/up/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 17,955 B |
| `assets/characters/pedestrians/backpack-person/up/frame-02.png` | 96 x 128 | RGBA | Yes | 0 | 19,045 B |
| `assets/characters/pedestrians/backpack-person/up/frame-03.png` | 96 x 128 | RGBA | Yes | 9 | 18,080 B |
| `assets/characters/pedestrians/backpack-person/up/frame-04.png` | 96 x 128 | RGBA | Yes | 8 | 17,599 B |
| `assets/characters/pedestrians/blue-shirt-man/down/frame-01.png` | 96 x 128 | RGBA | Yes | 2 | 19,015 B |
| `assets/characters/pedestrians/blue-shirt-man/down/frame-02.png` | 96 x 128 | RGBA | Yes | 6 | 19,905 B |
| `assets/characters/pedestrians/blue-shirt-man/down/frame-03.png` | 96 x 128 | RGBA | Yes | 9 | 18,713 B |
| `assets/characters/pedestrians/blue-shirt-man/down/frame-04.png` | 96 x 128 | RGBA | Yes | 2 | 18,350 B |
| `assets/characters/pedestrians/blue-shirt-man/left/frame-01.png` | 96 x 128 | RGBA | Yes | 4 | 18,369 B |
| `assets/characters/pedestrians/blue-shirt-man/left/frame-02.png` | 96 x 128 | RGBA | Yes | 14 | 17,355 B |
| `assets/characters/pedestrians/blue-shirt-man/left/frame-03.png` | 96 x 128 | RGBA | Yes | 3 | 18,231 B |
| `assets/characters/pedestrians/blue-shirt-man/left/frame-04.png` | 96 x 128 | RGBA | Yes | 2 | 17,552 B |
| `assets/characters/pedestrians/blue-shirt-man/right/frame-01.png` | 96 x 128 | RGBA | Yes | 4 | 18,922 B |
| `assets/characters/pedestrians/blue-shirt-man/right/frame-02.png` | 96 x 128 | RGBA | Yes | 13 | 17,229 B |
| `assets/characters/pedestrians/blue-shirt-man/right/frame-03.png` | 96 x 128 | RGBA | Yes | 7 | 17,656 B |
| `assets/characters/pedestrians/blue-shirt-man/right/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 17,456 B |
| `assets/characters/pedestrians/blue-shirt-man/spritesheet.png` | 384 x 512 | RGBA | Yes | 9 | 282,061 B |
| `assets/characters/pedestrians/blue-shirt-man/up/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 16,868 B |
| `assets/characters/pedestrians/blue-shirt-man/up/frame-02.png` | 96 x 128 | RGBA | Yes | 0 | 19,948 B |
| `assets/characters/pedestrians/blue-shirt-man/up/frame-03.png` | 96 x 128 | RGBA | Yes | 2 | 19,430 B |
| `assets/characters/pedestrians/blue-shirt-man/up/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 18,433 B |
| `assets/characters/pedestrians/elderly-pedestrian/down/frame-01.png` | 96 x 128 | RGBA | Yes | 1 | 20,291 B |
| `assets/characters/pedestrians/elderly-pedestrian/down/frame-02.png` | 96 x 128 | RGBA | Yes | 11 | 20,538 B |
| `assets/characters/pedestrians/elderly-pedestrian/down/frame-03.png` | 96 x 128 | RGBA | Yes | 9 | 19,780 B |
| `assets/characters/pedestrians/elderly-pedestrian/down/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 19,213 B |
| `assets/characters/pedestrians/elderly-pedestrian/left/frame-01.png` | 96 x 128 | RGBA | Yes | 15 | 19,245 B |
| `assets/characters/pedestrians/elderly-pedestrian/left/frame-02.png` | 96 x 128 | RGBA | Yes | 15 | 19,753 B |
| `assets/characters/pedestrians/elderly-pedestrian/left/frame-03.png` | 96 x 128 | RGBA | Yes | 11 | 19,651 B |
| `assets/characters/pedestrians/elderly-pedestrian/left/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 19,218 B |
| `assets/characters/pedestrians/elderly-pedestrian/right/frame-01.png` | 96 x 128 | RGBA | Yes | 15 | 19,570 B |
| `assets/characters/pedestrians/elderly-pedestrian/right/frame-02.png` | 96 x 128 | RGBA | Yes | 5 | 19,351 B |
| `assets/characters/pedestrians/elderly-pedestrian/right/frame-03.png` | 96 x 128 | RGBA | Yes | 0 | 20,226 B |
| `assets/characters/pedestrians/elderly-pedestrian/right/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 19,468 B |
| `assets/characters/pedestrians/elderly-pedestrian/spritesheet.png` | 384 x 512 | RGBA | Yes | 7 | 298,848 B |
| `assets/characters/pedestrians/elderly-pedestrian/up/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 17,260 B |
| `assets/characters/pedestrians/elderly-pedestrian/up/frame-02.png` | 96 x 128 | RGBA | Yes | 0 | 19,920 B |
| `assets/characters/pedestrians/elderly-pedestrian/up/frame-03.png` | 96 x 128 | RGBA | Yes | 11 | 19,462 B |
| `assets/characters/pedestrians/elderly-pedestrian/up/frame-04.png` | 96 x 128 | RGBA | Yes | 7 | 19,726 B |
| `assets/characters/pedestrians/green-shirt-man/down/frame-01.png` | 96 x 128 | RGBA | Yes | 1 | 19,817 B |
| `assets/characters/pedestrians/green-shirt-man/down/frame-02.png` | 96 x 128 | RGBA | Yes | 11 | 18,951 B |
| `assets/characters/pedestrians/green-shirt-man/down/frame-03.png` | 96 x 128 | RGBA | Yes | 7 | 19,246 B |
| `assets/characters/pedestrians/green-shirt-man/down/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 18,742 B |
| `assets/characters/pedestrians/green-shirt-man/left/frame-01.png` | 96 x 128 | RGBA | Yes | 10 | 17,950 B |
| `assets/characters/pedestrians/green-shirt-man/left/frame-02.png` | 96 x 128 | RGBA | Yes | 15 | 18,063 B |
| `assets/characters/pedestrians/green-shirt-man/left/frame-03.png` | 96 x 128 | RGBA | Yes | 10 | 17,808 B |
| `assets/characters/pedestrians/green-shirt-man/left/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 18,118 B |
| `assets/characters/pedestrians/green-shirt-man/right/frame-01.png` | 96 x 128 | RGBA | Yes | 12 | 18,609 B |
| `assets/characters/pedestrians/green-shirt-man/right/frame-02.png` | 96 x 128 | RGBA | Yes | 10 | 18,751 B |
| `assets/characters/pedestrians/green-shirt-man/right/frame-03.png` | 96 x 128 | RGBA | Yes | 5 | 18,053 B |
| `assets/characters/pedestrians/green-shirt-man/right/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 18,121 B |
| `assets/characters/pedestrians/green-shirt-man/spritesheet.png` | 384 x 512 | RGBA | Yes | 0 | 285,869 B |
| `assets/characters/pedestrians/green-shirt-man/up/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 17,231 B |
| `assets/characters/pedestrians/green-shirt-man/up/frame-02.png` | 96 x 128 | RGBA | Yes | 0 | 19,595 B |
| `assets/characters/pedestrians/green-shirt-man/up/frame-03.png` | 96 x 128 | RGBA | Yes | 7 | 19,151 B |
| `assets/characters/pedestrians/green-shirt-man/up/frame-04.png` | 96 x 128 | RGBA | Yes | 6 | 19,023 B |
| `assets/characters/pedestrians/handbag-woman/down/frame-01.png` | 96 x 128 | RGBA | Yes | 2 | 20,597 B |
| `assets/characters/pedestrians/handbag-woman/down/frame-02.png` | 96 x 128 | RGBA | Yes | 9 | 19,537 B |
| `assets/characters/pedestrians/handbag-woman/down/frame-03.png` | 96 x 128 | RGBA | Yes | 7 | 20,554 B |
| `assets/characters/pedestrians/handbag-woman/down/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 19,248 B |
| `assets/characters/pedestrians/handbag-woman/left/frame-01.png` | 96 x 128 | RGBA | Yes | 2 | 21,374 B |
| `assets/characters/pedestrians/handbag-woman/left/frame-02.png` | 96 x 128 | RGBA | Yes | 9 | 20,914 B |
| `assets/characters/pedestrians/handbag-woman/left/frame-03.png` | 96 x 128 | RGBA | Yes | 7 | 20,274 B |
| `assets/characters/pedestrians/handbag-woman/left/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 20,190 B |
| `assets/characters/pedestrians/handbag-woman/right/frame-01.png` | 96 x 128 | RGBA | Yes | 6 | 20,232 B |
| `assets/characters/pedestrians/handbag-woman/right/frame-02.png` | 96 x 128 | RGBA | Yes | 12 | 19,688 B |
| `assets/characters/pedestrians/handbag-woman/right/frame-03.png` | 96 x 128 | RGBA | Yes | 0 | 21,247 B |
| `assets/characters/pedestrians/handbag-woman/right/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 19,482 B |
| `assets/characters/pedestrians/handbag-woman/spritesheet.png` | 384 x 512 | RGBA | Yes | 6 | 310,468 B |
| `assets/characters/pedestrians/handbag-woman/up/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 18,808 B |
| `assets/characters/pedestrians/handbag-woman/up/frame-02.png` | 96 x 128 | RGBA | Yes | 0 | 20,763 B |
| `assets/characters/pedestrians/handbag-woman/up/frame-03.png` | 96 x 128 | RGBA | Yes | 0 | 20,683 B |
| `assets/characters/pedestrians/handbag-woman/up/frame-04.png` | 96 x 128 | RGBA | Yes | 11 | 19,976 B |
| `assets/characters/pedestrians/office-person/down/frame-01.png` | 96 x 128 | RGBA | Yes | 1 | 20,410 B |
| `assets/characters/pedestrians/office-person/down/frame-02.png` | 96 x 128 | RGBA | Yes | 7 | 20,571 B |
| `assets/characters/pedestrians/office-person/down/frame-03.png` | 96 x 128 | RGBA | Yes | 13 | 19,162 B |
| `assets/characters/pedestrians/office-person/down/frame-04.png` | 96 x 128 | RGBA | Yes | 2 | 18,864 B |
| `assets/characters/pedestrians/office-person/left/frame-01.png` | 96 x 128 | RGBA | Yes | 9 | 19,269 B |
| `assets/characters/pedestrians/office-person/left/frame-02.png` | 96 x 128 | RGBA | Yes | 12 | 18,923 B |
| `assets/characters/pedestrians/office-person/left/frame-03.png` | 96 x 128 | RGBA | Yes | 7 | 19,059 B |
| `assets/characters/pedestrians/office-person/left/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 17,264 B |
| `assets/characters/pedestrians/office-person/right/frame-01.png` | 96 x 128 | RGBA | Yes | 10 | 19,572 B |
| `assets/characters/pedestrians/office-person/right/frame-02.png` | 96 x 128 | RGBA | Yes | 9 | 19,845 B |
| `assets/characters/pedestrians/office-person/right/frame-03.png` | 96 x 128 | RGBA | Yes | 4 | 18,721 B |
| `assets/characters/pedestrians/office-person/right/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 17,527 B |
| `assets/characters/pedestrians/office-person/spritesheet.png` | 384 x 512 | RGBA | Yes | 1 | 293,948 B |
| `assets/characters/pedestrians/office-person/up/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 17,664 B |
| `assets/characters/pedestrians/office-person/up/frame-02.png` | 96 x 128 | RGBA | Yes | 0 | 20,151 B |
| `assets/characters/pedestrians/office-person/up/frame-03.png` | 96 x 128 | RGBA | Yes | 9 | 19,934 B |
| `assets/characters/pedestrians/office-person/up/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 19,032 B |
| `assets/characters/pedestrians/pink-outfit-woman/down/frame-01.png` | 96 x 128 | RGBA | Yes | 1 | 19,994 B |
| `assets/characters/pedestrians/pink-outfit-woman/down/frame-02.png` | 96 x 128 | RGBA | Yes | 2 | 19,513 B |
| `assets/characters/pedestrians/pink-outfit-woman/down/frame-03.png` | 96 x 128 | RGBA | Yes | 0 | 18,758 B |
| `assets/characters/pedestrians/pink-outfit-woman/down/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 19,236 B |
| `assets/characters/pedestrians/pink-outfit-woman/left/frame-01.png` | 96 x 128 | RGBA | Yes | 8 | 19,167 B |
| `assets/characters/pedestrians/pink-outfit-woman/left/frame-02.png` | 96 x 128 | RGBA | Yes | 12 | 18,831 B |
| `assets/characters/pedestrians/pink-outfit-woman/left/frame-03.png` | 96 x 128 | RGBA | Yes | 8 | 19,073 B |
| `assets/characters/pedestrians/pink-outfit-woman/left/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 18,452 B |
| `assets/characters/pedestrians/pink-outfit-woman/right/frame-01.png` | 96 x 128 | RGBA | Yes | 6 | 18,931 B |
| `assets/characters/pedestrians/pink-outfit-woman/right/frame-02.png` | 96 x 128 | RGBA | Yes | 11 | 18,240 B |
| `assets/characters/pedestrians/pink-outfit-woman/right/frame-03.png` | 96 x 128 | RGBA | Yes | 0 | 19,545 B |
| `assets/characters/pedestrians/pink-outfit-woman/right/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 18,595 B |
| `assets/characters/pedestrians/pink-outfit-woman/spritesheet.png` | 384 x 512 | RGBA | Yes | 4 | 292,983 B |
| `assets/characters/pedestrians/pink-outfit-woman/up/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 18,003 B |
| `assets/characters/pedestrians/pink-outfit-woman/up/frame-02.png` | 96 x 128 | RGBA | Yes | 0 | 19,969 B |
| `assets/characters/pedestrians/pink-outfit-woman/up/frame-03.png` | 96 x 128 | RGBA | Yes | 2 | 19,574 B |
| `assets/characters/pedestrians/pink-outfit-woman/up/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 19,879 B |
| `assets/characters/pedestrians/yellow-jacket-person/down/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 20,595 B |
| `assets/characters/pedestrians/yellow-jacket-person/down/frame-02.png` | 96 x 128 | RGBA | Yes | 2 | 20,587 B |
| `assets/characters/pedestrians/yellow-jacket-person/down/frame-03.png` | 96 x 128 | RGBA | Yes | 2 | 21,262 B |
| `assets/characters/pedestrians/yellow-jacket-person/down/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 19,567 B |
| `assets/characters/pedestrians/yellow-jacket-person/left/frame-01.png` | 96 x 128 | RGBA | Yes | 4 | 19,427 B |
| `assets/characters/pedestrians/yellow-jacket-person/left/frame-02.png` | 96 x 128 | RGBA | Yes | 11 | 19,133 B |
| `assets/characters/pedestrians/yellow-jacket-person/left/frame-03.png` | 96 x 128 | RGBA | Yes | 7 | 18,978 B |
| `assets/characters/pedestrians/yellow-jacket-person/left/frame-04.png` | 96 x 128 | RGBA | Yes | 1 | 18,774 B |
| `assets/characters/pedestrians/yellow-jacket-person/right/frame-01.png` | 96 x 128 | RGBA | Yes | 10 | 18,881 B |
| `assets/characters/pedestrians/yellow-jacket-person/right/frame-02.png` | 96 x 128 | RGBA | Yes | 7 | 18,237 B |
| `assets/characters/pedestrians/yellow-jacket-person/right/frame-03.png` | 96 x 128 | RGBA | Yes | 0 | 18,508 B |
| `assets/characters/pedestrians/yellow-jacket-person/right/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 18,949 B |
| `assets/characters/pedestrians/yellow-jacket-person/spritesheet.png` | 384 x 512 | RGBA | Yes | 8 | 299,620 B |
| `assets/characters/pedestrians/yellow-jacket-person/up/frame-01.png` | 96 x 128 | RGBA | Yes | 0 | 17,715 B |
| `assets/characters/pedestrians/yellow-jacket-person/up/frame-02.png` | 96 x 128 | RGBA | Yes | 0 | 21,193 B |
| `assets/characters/pedestrians/yellow-jacket-person/up/frame-03.png` | 96 x 128 | RGBA | Yes | 1 | 20,117 B |
| `assets/characters/pedestrians/yellow-jacket-person/up/frame-04.png` | 96 x 128 | RGBA | Yes | 0 | 20,025 B |

#### UI components (27 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/ui/badges/victory-badge.png` | 225 x 230 | RGBA | Yes | 0 | 83,260 B |
| `assets/ui/buttons/back-button.png` | 112 x 119 | RGBA | Yes | 0 | 18,795 B |
| `assets/ui/buttons/hint-button.png` | 127 x 133 | RGBA | Yes | 0 | 25,078 B |
| `assets/ui/buttons/home-button.png` | 113 x 124 | RGBA | Yes | 0 | 20,147 B |
| `assets/ui/buttons/pause-button.png` | 118 x 133 | RGBA | Yes | 0 | 20,702 B |
| `assets/ui/buttons/play-button.png` | 297 x 140 | RGBA | Yes | 0 | 47,730 B |
| `assets/ui/buttons/restart-button.png` | 126 x 132 | RGBA | Yes | 0 | 24,236 B |
| `assets/ui/buttons/resume-button.png` | 120 x 131 | RGBA | Yes | 0 | 22,042 B |
| `assets/ui/hud/counter-bar.png` | 681 x 97 | RGBA | Yes | 0 | 82,310 B |
| `assets/ui/icons/coin-icon.png` | 112 x 112 | RGBA | Yes | 0 | 21,256 B |
| `assets/ui/icons/lock-icon.png` | 90 x 108 | RGBA | Yes | 0 | 13,920 B |
| `assets/ui/icons/music-off-icon.png` | 92 x 97 | RGBA | Yes | 0 | 14,656 B |
| `assets/ui/icons/music-on-icon.png` | 92 x 98 | RGBA | Yes | 0 | 14,108 B |
| `assets/ui/icons/settings-icon.png` | 119 x 129 | RGBA | Yes | 0 | 23,240 B |
| `assets/ui/icons/sound-off-icon.png` | 94 x 97 | RGBA | Yes | 0 | 14,862 B |
| `assets/ui/icons/sound-on-icon.png` | 92 x 98 | RGBA | Yes | 0 | 14,741 B |
| `assets/ui/icons/star-gold.png` | 96 x 94 | RGBA | Yes | 0 | 12,854 B |
| `assets/ui/icons/star-outline.png` | 89 x 89 | RGBA | Yes | 0 | 12,839 B |
| `assets/ui/icons/star-silver.png` | 91 x 90 | RGBA | Yes | 0 | 12,091 B |
| `assets/ui/icons/trophy-icon.png` | 159 x 118 | RGBA | Yes | 0 | 32,219 B |
| `assets/ui/level-cards/level-card-locked.png` | 160 x 202 | RGBA | Yes | 0 | 42,059 B |
| `assets/ui/level-cards/level-card-unlocked-01.png` | 158 x 202 | RGBA | Yes | 0 | 42,480 B |
| `assets/ui/level-cards/level-card-unlocked-02.png` | 158 x 202 | RGBA | Yes | 0 | 44,645 B |
| `assets/ui/panels/level-complete-panel.png` | 430 x 488 | RGBA | Yes | 0 | 281,319 B |
| `assets/ui/settings/music-settings-row.png` | 394 x 67 | RGBA | Yes | 0 | 35,432 B |
| `assets/ui/settings/settings-panel.png` | 400 x 144 | RGBA | Yes | 0 | 72,105 B |
| `assets/ui/settings/sound-settings-row.png` | 394 x 66 | RGBA | Yes | 0 | 34,541 B |

#### Visual effects (22 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/effects/celebration/confetti-burst.png` | 590 x 290 | RGBA | Yes | 0 | 146,791 B |
| `assets/effects/celebration/golden-celebration-burst.png` | 310 x 280 | RGBA | Yes | 0 | 130,987 B |
| `assets/effects/celebration/golden-star-trail.png` | 318 x 235 | RGBA | Yes | 0 | 99,556 B |
| `assets/effects/exit-glow/green-exit-energy-gate.png` | 446 x 244 | RGBA | Yes | 20 | 134,448 B |
| `assets/effects/exits/exit-arrow-green.png` | 434 x 280 | RGBA | Yes | 0 | 155,077 B |
| `assets/effects/exits/exit-bottom.png` | 233 x 238 | RGBA | Yes | 0 | 78,483 B |
| `assets/effects/exits/exit-left.png` | 230 x 233 | RGBA | Yes | 0 | 74,701 B |
| `assets/effects/exits/exit-right.png` | 231 x 234 | RGBA | Yes | 0 | 76,078 B |
| `assets/effects/exits/exit-top.png` | 233 x 235 | RGBA | Yes | 0 | 76,857 B |
| `assets/effects/motion/speed-trails/speed-trail-blue.png` | 361 x 143 | RGBA | Yes | 12 | 63,327 B |
| `assets/effects/motion/speed-trails/speed-trail-red.png` | 338 x 136 | RGBA | Yes | 12 | 61,959 B |
| `assets/effects/motion/speed-trails/speed-trail-yellow.png` | 336 x 138 | RGBA | Yes | 12 | 61,263 B |
| `assets/effects/motion/tire-skids/tire-skid-curve-01.png` | 184 x 208 | RGBA | Yes | 12 | 37,821 B |
| `assets/effects/motion/tire-skids/tire-skid-curve-02.png` | 152 x 210 | RGBA | Yes | 12 | 36,928 B |
| `assets/effects/motion/tire-skids/tire-skid-curve-03.png` | 228 x 220 | RGBA | Yes | 12 | 54,342 B |
| `assets/effects/particles/confetti/confetti-pieces.png` | 590 x 290 | RGBA | Yes | 9 | 128,918 B |
| `assets/effects/particles/confetti/curved-ribbon-particles.png` | 590 x 290 | RGBA | Yes | 12 | 131,386 B |
| `assets/effects/particles/dust/dust-cloud-large.png` | 337 x 195 | RGBA | Yes | 0 | 74,789 B |
| `assets/effects/particles/dust/dust-cloud-medium.png` | 228 x 141 | RGBA | Yes | 0 | 38,351 B |
| `assets/effects/particles/dust/dust-cloud-small.png` | 143 x 116 | RGBA | Yes | 0 | 18,030 B |
| `assets/effects/particles/dust/dust-particles.png` | 145 x 86 | RGBA | Yes | 11 | 13,754 B |
| `assets/effects/particles/stars/golden-star-cluster.png` | 267 x 244 | RGBA | Yes | 0 | 100,443 B |

#### Source images (7 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/source/city-environment-sprite-sheet.png` | 1536 x 1024 | RGBA | Yes | 0 | 2,519,749 B |
| `assets/source/game-effects-sprite-sheet.png` | 1536 x 1024 | RGBA | Yes | 0 | 2,083,267 B |
| `assets/source/nature-sprite-sheet.png` | 1152 x 768 | RGBA | Yes | 0 | 1,446,700 B |
| `assets/source/parking-board-reference.png` | 768 x 768 | RGBA | No | n/a | 1,427,589 B |
| `assets/source/pedestrian-sprite-sheet.png` | 1536 x 1024 | RGBA | Yes | 0 | 2,732,226 B |
| `assets/source/road-sprite-sheet.png` | 1152 x 768 | RGBA | Yes | 0 | 1,680,570 B |
| `assets/source/ui-sprite-sheet.png` | 1152 x 768 | RGBA | Yes | 0 | 1,407,693 B |

#### Previews and test composites (8 PNGs)

| Path | Dimensions | Channels | Transparent pixels | Min. alpha margin | Size |
|---|---:|---|---|---:|---:|
| `assets/cars/preview.png` | 1060 x 1026 | RGBA | No | n/a | 1,523,751 B |
| `assets/city-preview.png` | 1200 x 2196 | RGB | N/A | n/a | 3,140,412 B |
| `assets/effects-preview.png` | 1400 x 1806 | RGBA | No | n/a | 2,258,177 B |
| `assets/nature-preview.png` | 1200 x 1557 | RGBA | No | n/a | 3,022,581 B |
| `assets/pedestrian-preview.png` | 784 x 1768 | RGB | N/A | n/a | 1,963,775 B |
| `assets/road-loop-test.png` | 600 x 620 | RGBA | No | n/a | 396,715 B |
| `assets/road-preview.png` | 970 x 1260 | RGBA | No | n/a | 4,221,195 B |
| `assets/ui-preview.png` | 1200 x 2268 | RGBA | No | n/a | 2,589,132 B |

## Manifests, previews, and reports

| Resource | Inventory | Validation |
|---|---|---|
| `assets/cars/manifest.json` | 15 car sprites; 192 x 288 canvas each | All 15 listed paths resolve under `assets/cars/`; preview is `assets/cars/preview.png`. |
| `assets/manifest.json` | 34 road tiles/decorations | All 34 `relativePath` entries resolve; preview is `assets/road-preview.png`; loop sample is `assets/road-loop-test.png`. |
| `assets/nature-manifest.json` | 29 nature assets | All 29 paths resolve; preview is `assets/nature-preview.png`. |
| `assets/pedestrian-manifest.json` | 8 characters; 4 directions and 4 frames per direction | All 8 sheets and 128 frame paths resolve; frame size 96 x 128, sheet size 384 x 512. |
| `assets/city-manifest.json` | 39 environment assets | All 39 paths resolve; preview is `assets/city-preview.png`. |
| `assets/effects-manifest.json` | 22 static effects | All 22 paths resolve; preview is `assets/effects-preview.png`. |
| `assets/ui-manifest.json` | 27 UI assets | All 27 paths resolve; preview is `assets/ui-preview.png`; additional notes in `assets/ui-extraction-report.md`. |
| `assets/audio/audio-manifest.json` | 16 MP3 files | All entries are present; full decodes passed per the audio audit. Details below. |
| `assets/source/` | 7 source/reference PNGs | Includes car/road/city/nature/pedestrian/effects/UI source sheets and `parking-board-reference.png`. |

### Audio inventory

There are 16 MP3 files (12 SFX, 4 music files). The audio audit reports valid MP3 streams and successful full decodes for every file. Filename-to-purpose is only a candidate mapping: none have been confirmed by manual listening. `Main menu music.mp3` and `calm puzzle music loop.mp3` are byte-identical. Loop recommendations are provisional and loop seams have not been tested.

| Original filename | Candidate purpose | Duration | Format | Status |
|---|---|---:|---|---|
| `calm puzzle music loop.mp3` | Optional calm puzzle music loop | 33.515 s | MP3 | Decodes; listening confirmation required. |
| `Gameplay background music.mp3` | Gameplay background music | 36.310 s | MP3 | Decodes; listening confirmation required. |
| `Main menu music.mp3` | Main menu music | 33.515 s | MP3 | Decodes; listening confirmation required. |
| `Victory music.mp3` | Victory music | 15.647 s | MP3 | Decodes; listening confirmation required. |
| `Button click.mp3` | Button click | 0.496 s | MP3 | Decodes; listening confirmation required. |
| `car acceleration.mp3` | Car driving / acceleration | 28.560 s | MP3 | Decodes; listening confirmation required. |
| `Car collision.mp3` | Car collision (soft) | 5.068 s | MP3 | Decodes; listening confirmation required. |
| `Car engine start.mp3` | Car engine start | 46.176 s | MP3 | Decodes; listening confirmation required. |
| `Car exit.mp3` | Car exit / departure | 3.624 s | MP3 | Decodes; listening confirmation required. |
| `Car movement.mp3` | Car movement / sliding | 6.864 s | MP3 | Decodes; listening confirmation required. |
| `Coin collection.mp3` | Coin collection | 2.088 s | MP3 | Decodes; listening confirmation required. |
| `Hint activation.mp3` | Hint activation | 5.042 s | MP3 | Decodes; listening confirmation required. |
| `Invalid move.mp3` | Invalid move | 2.116 s | MP3 | Decodes; listening confirmation required. |
| `Level complete.mp3` | Level complete | 3.312 s | MP3 | Decodes; listening confirmation required. |
| `Pause.mp3` | Pause / resume | 4.049 s | MP3 | Decodes; listening confirmation required. |
| `Star reward.mp3` | Star reward | 3.344 s | MP3 | Decodes; listening confirmation required. |

See `assets/audio/audio-audit-report.md` for long-tail silence observations and remaining listening checks.

## Current rendering architecture

- `core/.../TrafficEscapeGame.kt` loads `levels/level-1.json` with `LevelRepository` and immediately installs the single `GameScreen`; there is no screen manager or menu.
- `GameScreen` owns a `ScreenViewport`, `SpriteBatch`, `ShapeRenderer`, and `BitmapFont`. `resize()` updates the viewport and `GameLayout`; animation positions are interpolated in the screen update/render loop.
- `BoardRenderer` draws the board, exits, perimeter markings, and grid with `ShapeRenderer`; `VehicleRenderer` draws colored rounded shapes. The board remains the central focus and is sized from the configured square board.
- `GameHud` uses `SpriteBatch` for `BitmapFont` text and `ShapeRenderer` for the restart and win-overlay surfaces. Touch handling is in `GameScreen`; only restart/replay and vehicle drag interactions exist.
- No `AssetManager`, `Texture`, or `TextureRegion` usage was found in runtime Kotlin sources. `SpriteBatch` exists for font drawing, not sprite textures. Existing batch, shape renderer, and font are disposed, but texture ownership/atlas loading is not yet a concern because none are loaded.
- Android packages level JSON from `android/src/main/assets/levels/`. Extracted artwork/audio currently lives at repository-root `assets/` and is not included in the Android source assets by the current module configuration. Asset-source packaging must be decided before texture/audio loading (copy assets into Android assets or explicitly configure Gradle source sets; do not duplicate large source sheets into the APK).
- `ScreenViewport` is updated on resize, and board layout adapts to viewport dimensions. Preserve this scaling model when adding sprite geometry; test portrait and landscape, safe areas, and smaller devices.

## Integration readiness and risks

- **First category ready: car sprites.** The 15 source sprites are consistently sized 192 x 288 RGBA images, have transparent padding, have a validated manifest and preview, and map directly to existing `VehicleRenderer` destination rectangles. Their textured renderer can be added without changing `PuzzleEngine` or collision rules.
- The board itself is currently procedural; `assets/source/parking-board-reference.png` is a reference image, not a processed runtime board texture. No dedicated exported parking-board background/tile set exists.
- Road tiles have connection-point metadata, but all 34 crops meet an alpha edge and tile dimensions vary. Assemble and inspect small layouts/seams before considering a larger background integration.
- Pedestrian, city, nature, UI, and effects assets are static image files in repository asset directories, not libGDX atlases/texture regions. Use atlases or `AssetManager` deliberately to control texture binds, memory, and disposal; avoid loading assets on the render path.
- Keep the grid, vehicle bounds, exit opening, target, move count, and drag affordance high-contrast. Environment art should frame the board rather than cover it; UI and effects need conservative scale/alpha and layered draw-order checks.
- Audio candidates are unusually long for several one-shot cues; verify actual content and interactive latency on Android before playback integration.

## Audit limitations

- Automated image validation establishes that files decode and records pixel-level properties; it cannot judge artistic quality, intended scale, color-fringe acceptability, or visually confirm every crop.
- Alpha-edge checks flag possible tight crops, not confirmed clipping. Tight edges are intentional for some UI/composite effects and road tiles.
- Audio signal inspection is not equivalent to listening. No filename-based audio match is treated as confirmed.
