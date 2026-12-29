# Custom Hellsing Sound Effects (`sound_src/`) — v11

All 10 sound effects are included in `sound_src/`.
During GitHub Actions CI build (`.github/workflows/build.yml`), `ffmpeg` automatically encodes every
`.wav`, `.mp3`, `.flac`, `.aac`, or `.m4a` here into **Ogg Vorbis mono 44.1 kHz** inside:
`src/main/resources/assets/hellsing_guns/sounds/*.ogg`.

## Files included in v11
- `casull_shoot.wav` (0.850s)
- `jackal_shoot.wav` (1.400s)
- `shell_casull.wav` (0.460s)
- `shell_jackal.wav` (0.540s)
- `empty_click.wav` (0.110s)
- `reload_start.wav` (0.520s)
- `reload_cross_lock.wav` (0.960s)
- `reload_pulse.wav` (0.680s)
- `reload_finish.wav` (0.760s)
- `inspect_alucard.aac` (9.985s, ADTS AAC-LC stereo — normalized & faded in CI, `"stream": true`)

## Replacing with your own clips
1. Replace any file in `sound_src/` using the exact same base name (`.wav`, `.mp3`, `.flac`, `.aac`, or `.m4a`).
2. Or place an already-encoded mono `.ogg` directly in `src/main/resources/assets/hellsing_guns/sounds/<name>.ogg`
   (the workflow keeps manually supplied `.ogg` files untouched).
