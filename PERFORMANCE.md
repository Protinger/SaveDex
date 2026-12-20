# Performance

Measured on 2026-12-20 on an AYN Thor (Android 13, 1920x1080 at 120 Hz + 1240x1080, both screens in use), release
build (R8), two games in the library. Figures come from `am start -W`, `dumpsys gfxinfo`, `dumpsys meminfo` and `top`.
One device, short runs: treat them as a reference to compare against, not as guarantees.

## Start-up and frames

| | Result |
|---|---|
| Cold start, time to first frame (5 runs) | 147-263 ms, median 155 ms |
| Library, idle for 10 s | 0 janky frames, 99th percentile 5 ms |
| Boxes, idle for 10 s | 0 janky frames, 99th percentile 5 ms |
| Changing box 9 times and moving the cursor | 0.79 % janky frames (14 of 1777), 99th percentile 18 ms |

The boot animation follows the first frame and is not included.

## Memory (PSS)

| | Result |
|---|---|
| Library | 123 MB |
| Boxes open, PKHeX loaded | 148 MB |
| After browsing several boxes | 166 MB |

PKHeX is loaded on demand. Counting executable mappings of the APK in `/proc/<pid>/maps` gives 0 in the library and
the bank, and 1 after opening a game's boxes. Searching the maps for the library's name does not work as a check: it is
loaded from inside the APK, so only `base.apk` appears.

## After the liquid glass redesign (1.1.0)

Same device, three games in the library, advanced mode on, both screens in use.

| | Result |
|---|---|
| Cold start, time to first frame (5 runs) | 118-126 ms |
| Library, idle for 10 s | 316 frames, 35 % CPU (100 % = one core) |
| Boxes, idle for 10 s | 311 frames, 28 % CPU |
| Scrolling the library, controls screen | 120 fps for 4 of every 5 frames, longest gap 25 ms |
| Checking the legality of a full box (30) | 4 ms |
| Memory (PSS): library / after browsing boxes | 150 MB / 270-277 MB |

Every animated frame redraws the glass, so the decorative clock went from 30 to 15 updates a second, and the trainer's
steps (`BEAT_MS`) are a multiple of it to share frames. That took the idle library from 61 % to 35 % CPU. `gfxinfo`
calls many of these frames janky because both windows share one render thread and wait for each other; the frame
intervals above are what is seen. The tables that follow and precede this section are from the previous design.

## What was optimised, and why

The first measurement showed the app redrawing both screens at 120 Hz with nobody touching it, because of endless
decorative loops (background, floating creatures, focus glow). They were moved to a shared clock, then about 30 updates per second
(`rememberAmbientSeconds` in `ui/theme/Motion.kt`). Transitions and gestures still run at the full refresh rate.

| Idle in the library, both screens | Before | After |
|---|---|---|
| Frames drawn in about 10 s | 2474 | 633 |
| CPU (100 % = one core) | 38.7 % | 18.5 % |

With the app hidden, CPU use is 0.2 %.

Nothing else was changed for speed: no other measurement justified it. Use `rememberAmbientSeconds` for any new endless
loop rather than `rememberInfiniteTransition`.

## Not measured

Battery drain over a long session, sustained temperature, libraries with dozens of games, and slower devices.

## Repeating the measurements

```bash
adb shell am force-stop com.savedex.app && adb shell am start -W -n com.savedex.app/.MainActivity
adb shell dumpsys gfxinfo com.savedex.app reset    # then use the app
adb shell dumpsys gfxinfo com.savedex.app
adb shell dumpsys meminfo com.savedex.app
```
