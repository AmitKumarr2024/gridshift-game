# GridShift UI Asset Extraction Report

## Summary

- **Assets extracted:** 27
- **Source:** `assets/source/ui-sprite-sheet.png` (1152 × 768)
- **Preview:** `assets/ui-preview.png` (1200 × 2268)
- **Manifest:** `assets/ui-manifest.json`
- **Processing:** Native-resolution rectangular crops; no resizing, recoloring, chroma-keying, or background removal.

The expected source file was not present in the project, and no other UI sprite sheet was found in the workspace. The supplied UI sheet was copied byte-for-byte to the expected source path. Its SHA-256 was checked against the attachment.

## Extracted Assets

Dimensions are in pixels.

### Buttons — 7

| File | Dimensions |
|---|---:|
| `play-button.png` | 297 × 140 |
| `restart-button.png` | 126 × 132 |
| `hint-button.png` | 127 × 133 |
| `pause-button.png` | 118 × 133 |
| `resume-button.png` | 120 × 131 |
| `home-button.png` | 113 × 124 |
| `back-button.png` | 112 × 119 |

### Icons — 11

| File | Dimensions |
|---|---:|
| `settings-icon.png` | 119 × 129 |
| `coin-icon.png` | 112 × 112 |
| `star-gold.png` | 96 × 94 |
| `star-silver.png` | 91 × 90 |
| `star-outline.png` | 89 × 89 |
| `trophy-icon.png` | 159 × 118 |
| `lock-icon.png` | 90 × 108 |
| `sound-on-icon.png` | 92 × 98 |
| `sound-off-icon.png` | 94 × 97 |
| `music-on-icon.png` | 92 × 98 |
| `music-off-icon.png` | 92 × 97 |

### Panels — 1

| File | Dimensions |
|---|---:|
| `level-complete-panel.png` | 430 × 488 |

### Badges — 1

| File | Dimensions |
|---|---:|
| `victory-badge.png` | 225 × 230 |

### Level cards — 3

| File | Dimensions |
|---|---:|
| `level-card-unlocked-01.png` | 158 × 202 |
| `level-card-unlocked-02.png` | 158 × 202 |
| `level-card-locked.png` | 160 × 202 |

### HUD — 1

| File | Dimensions |
|---|---:|
| `counter-bar.png` | 681 × 97 |

### Settings — 3

| File | Dimensions |
|---|---:|
| `settings-panel.png` | 400 × 144 |
| `sound-settings-row.png` | 394 × 66 |
| `music-settings-row.png` | 394 × 67 |

## Transparency and Validation

- The source is RGBA with a genuine alpha channel: alpha minimum `0`, maximum `0.996078`, mean `0.636136`.
- All 27 exported files are valid PNGs with RGBA channels and transparent pixels. Source alpha was retained; dark navy artwork, outlines, shadows, and gold details were not color-keyed or removed.
- All manifest paths exist, and recorded dimensions match the exported images.
- The preview was generated from all 27 manifest entries and visually inspected on a neutral contrasting background.
- No duplicate exported files or unintended overlapping source crops were detected. Settings rows intentionally overlap the complete settings panel.

## Source Limitations and Scaling

- The coin, star, and trophy values are embedded in one continuous counter bar. The complete bar is provided as `hud/counter-bar.png`; separate counter crops would cut shared artwork.
- The home, restart, and play controls inside the level-complete panel are baked into that panel, including its background. The distinct standalone buttons from the top row are provided separately.
- The settings gear and sound/music state icons include their original square navy button tiles; the source does not contain isolated glyph-only versions.
- The panel, cards, buttons, and rows contain baked-in text or decorative artwork. They are not suitable for direct nine-slice scaling without distorting content. Keep their aspect ratios; a nine-slice-ready background would require separate source layers, which are not present.
- No manual corrections were needed for the exported crops. Separating the embedded counter segments or panel buttons would require layered source artwork or manual redesign, so those assets were left intact rather than fabricated.
