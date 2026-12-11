# GridShift Audio Asset Audit

## Summary

- **Audio files found:** 16 MP3s (12 SFX and 4 music files)
- **Filename-aligned candidates:** 16
- **Full MP3 decodes passed:** 16
- **Audibly confirmed purpose matches:** 0; manual listening is still required
- **Duplicate filenames:** None
- **Byte-identical files:** `Main menu music.mp3` and `calm puzzle music loop.mp3`
- **Unsupported or corrupted files:** None detected

The expected `assets/audio/sfx/` and `assets/audio/music/` organization already existed. Files were left in place; no audio was moved, copied, renamed, overwritten, or converted. No other audio files were found in the project search.

FFprobe verified the MP3 streams and metadata, and FFmpeg decoded every file without errors. Spectrogram and silence-envelope inspection was also performed. These checks help identify duration and broad signal characteristics, but cannot confirm the exact perceived sound or quality. Therefore, matches below remain candidates and no category is marked complete pending manual listening.

## Required Sounds

| Required sound | Matched filename | Status |
|---|---|---|
| Button click | `Button click.mp3` | Found candidate; decodes and has a short transient profile (0.496 s). Listen to confirm. |
| Car movement / sliding | `Car movement.mp3` | Found candidate; decodes, but is 6.864 s. Listen to confirm the sound and usable event timing. |
| Car collision (soft) | `Car collision.mp3` | Found candidate; decodes, but the 5.068 s file has about 2.38 s of trailing silence. “Soft” impact is unconfirmed. |
| Car engine start | `Car engine start.mp3` | Candidate only; decodes, but is 46.176 s of mostly continuous content rather than an evidently short start cue. Listen and assess trimming. |
| Car driving / acceleration | `car acceleration.mp3` | Candidate only; decodes, but is 28.560 s of sustained content. Listen to confirm suitability and whether looping is appropriate. |
| Car exit / departure | `Car exit.mp3` | Found candidate; decodes, but has separated audible regions and a long quiet gap. Listen to confirm timing. |
| Level complete | `Level complete.mp3` | Found candidate; decodes and has a 3.312 s tonal/decaying profile. Listen to confirm. |
| Star reward | `Star reward.mp3` | Found candidate; decodes, but has about 2.09 s of trailing silence. Listen to confirm. |
| Coin collection | `Coin collection.mp3` | Found candidate; decodes, but has about 0.54 s of trailing silence. Listen to confirm. |
| Hint activation | `Hint activation.mp3` | Found candidate; decodes, but has about 1.72 s of trailing silence. Listen to confirm. |
| Invalid move | `Invalid move.mp3` | Found candidate; decodes, but has about 1.36 s of trailing silence. Listen to confirm. |
| Pause / resume | `Pause.mp3` | Found pause-named candidate; no separate resume-named file. Listen to confirm whether it suits both actions. |

## Required Music

| Required music | Matched filename | Status |
|---|---|---|
| Main menu music | `Main menu music.mp3` | Found candidate; decodes and has continuous music-like content (33.515 s). Byte-identical to the calm-loop file; listen to confirm its role. |
| Gameplay background music | `Gameplay background music.mp3` | Found candidate; decodes and has continuous music-like content (36.310 s). Listen to confirm style and loop suitability. |
| Victory music | `Victory music.mp3` | Found candidate; decodes and has a 15.647 s music-like build/fade profile. Listen to confirm. |
| Optional calm puzzle music loop | `calm puzzle music loop.mp3` | File found, but byte-identical to `Main menu music.mp3`; a distinct calm loop is not confirmed. |

## File Inventory

All files are MP3 codec streams, stereo except `Level complete.mp3` (mono), and decoded successfully.

| Original filename | Category | Size (bytes) | Duration |
|---|---|---:|---:|
| `Button click.mp3` | SFX | 15,882 | 0.496 s |
| `car acceleration.mp3` | SFX | 571,200 | 28.560 s |
| `Car collision.mp3` | SFX | 162,168 | 5.068 s |
| `Car engine start.mp3` | SFX | 923,520 | 46.176 s |
| `Car exit.mp3` | SFX | 115,968 | 3.624 s |
| `Car movement.mp3` | SFX | 219,648 | 6.864 s |
| `Coin collection.mp3` | SFX | 66,816 | 2.088 s |
| `Hint activation.mp3` | SFX | 161,332 | 5.042 s |
| `Invalid move.mp3` | SFX | 67,709 | 2.116 s |
| `Level complete.mp3` | SFX | 105,984 | 3.312 s |
| `Pause.mp3` | SFX | 129,567 | 4.049 s |
| `Star reward.mp3` | SFX | 106,997 | 3.344 s |
| `calm puzzle music loop.mp3` | Music | 1,072,483 | 33.515 s |
| `Gameplay background music.mp3` | Music | 1,161,926 | 36.310 s |
| `Main menu music.mp3` | Music | 1,072,483 | 33.515 s |
| `Victory music.mp3` | Music | 500,715 | 15.647 s |

Sample rates range from 24 kHz to 48 kHz; bitrates range from 160 to 256 kbps. Exact per-file metadata and SHA-256 values are in `audio-manifest.json`.

## Outstanding Checks

- Manually listen to all 16 files before treating the candidate purpose mappings as complete.
- Review the long `Car engine start.mp3` and `car acceleration.mp3` files for trimming or sustained-loop use.
- Confirm whether the byte-identical main-menu/calm-puzzle tracks are intentionally duplicated.
- Confirm whether `Pause.mp3` should also be used for resume or whether a separate resume cue is needed.
- Music loop points have not been tested; loop recommendations in the manifest are provisional.
