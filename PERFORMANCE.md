# Performance

Unless a section says otherwise, measured on 2026-12-20 on an AYN Thor (Android 13, 1920x1080 at 120 Hz + 1240x1080, both screens in use), release
build (R8), two games in the library. Figures come from `am start -W`, `dumpsys gfxinfo`, `dumpsys meminfo` and `top`.
One device, short runs: treat them as a reference to compare against, not as guarantees.

## Low-end pass (1.3.0)

Measured on 2026-12-22. "Before" is commit c073bc0, "after" is this version; same device, same library, same script.

AYN Thor, both screens, release build:

| | Before | After |
|---|---|---|
| Library idle: CPU / GPU (100 % CPU = one core) | 28 % / 11 % | 19-24 % / 6-7 % |
| Scrolling the library: CPU / GPU | 77 % / 35 % | 62-65 % / 25-26 % |
| Scrolling, 95th / 99th percentile frame | 17 / 21 ms | 12-13 / 15-17 ms |
| Boxes idle: CPU / GPU | 20 % / 12 % | 22-23 % / 11 % (no real change) |
| Memory (PSS), library / after browsing boxes | 191 / 247 MB | 117-140 / 156-158 MB |
| Cold start | 134-142 ms | 132-143 ms (no real change) |
| Hidden | - | 0 CPU ticks in 5 s |

Emulators limited to 2 cores, with the GPU drawn by the PC's processor:

| | Before | After |
|---|---|---|
| Android 16, 2 GB: idle, median frame | 300 ms | 61 ms |
| Android 16, 2 GB: scrolling, median frame | 400 ms | 105 ms |
| Android 16, 2 GB: idle CPU / PSS | 90 % / 121 MB | 53 % / 98 MB |
| Android 9, 1.5 GB: idle / scrolling, median frame | not measured | 11 / 20 ms |

The Android 9 image must be told to use the renderer real devices ship with (`setprop debug.hwui.renderer skiagl`).
With the emulator's old default, `opengl`, both versions take 150-200 ms a frame. Android 8 still uses that renderer
on real devices and has not been tested on one.

What changed:

- **The app adapts to the device.** `RenderBudget` measures real frame times. If a device cannot keep up, the living
  background drops to half resolution and half rate, and then to a still picture. Devices with little memory start one
  step down. On a device that keeps up nothing changes.
- **Cheaper glass.** The shader takes one background sample inside a panel and three on its rim. Screenshots before and
  after look the same.
- **Nothing is drawn twice.** The background stops while a place picture covers the window, animations are read while
  drawing instead of recomposing, and one clock per window drives every ambient animation.
- **Bounded picture caches.** They are limited by bytes, live in graphics memory when possible, and are released when
  Android asks for memory.
- **Music decoded once** to a cache file and then read from it, instead of keeping the whole song in memory.
- **Less work on data.** Unchanged saves are not read again for automatic backups or summaries, and only changed rows of
  the bank are decoded.
- **Baseline profile**, so Android can compile the app's own code ahead of time instead of after several uses.

`-Psavedex.abi=arm64-v8a` builds an APK for ARM devices only: 29 MB instead of 52 MB. The PKHeX bridge has no 32-bit
version, so devices with a 32-bit-only system cannot run SaveDex.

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

Use `rememberAmbientSeconds` for any new endless
loop rather than `rememberInfiniteTransition`.

## Not measured

Battery drain over a long session, sustained temperature, libraries with dozens of games, and real low-end phones
(only emulators).

## Repeating the measurements

```bash
adb shell am force-stop com.savedex.app && adb shell am start -W -n com.savedex.app/.MainActivity
adb shell dumpsys gfxinfo com.savedex.app reset    # then use the app
adb shell dumpsys gfxinfo com.savedex.app
adb shell dumpsys meminfo com.savedex.app
```
