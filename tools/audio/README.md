# SaveDex audio

Every sound and both music loops are synthesised from code by `synth.py`. It uses
no samples, recordings, MIDI files or third-party melodies: the compositions and
sound designs were written for SaveDex and are released under the GPLv3 with the
rest of the project.

## Regenerate

Needs Python 3 and an `ffmpeg` build with `libvorbis` on the `PATH`.

```
python tools/audio/synth.py
```

This overwrites the files in `app/src/main/res/raw/` and then decodes them again
to print their peak, loudness, clipping, start latency and loop boundary.

| Files | Purpose | Target level |
| --- | --- | --- |
| `sfx_*.ogg` (13) | Interface feedback | -6 dBFS peak |
| `music_home.ogg`, `music_boxes.ogg` | Seamless background loops | -18 LUFS |

Check the report after a change: `clips` must be 0, and for music `loopJump` must
stay within the normal sample-to-sample difference (`p95`), or the loop will click.
