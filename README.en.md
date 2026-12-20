# SaveDex

[Español](README.md) · **English**

An offline Android app that manages Pokémon save files from emulators: it finds them, keeps versioned
backups, shows boxes and party, and moves creatures between games. Designed for the AYN Thor (two screens
and a gamepad) and usable on any single-screen Android 8+ device.

Copyright (C) 2026 Protinger. Licensed under the **GNU General Public License v3.0 or later**; see
[`LICENSE`](LICENSE). Derivative works must also be GPLv3, with source available.

SaveDex is not affiliated with Nintendo, Game Freak or The Pokémon Company.

![Library on two screens](docs/capturas/biblioteca.jpg)

The interface is in Spanish.

## What it does

- **Library**: scans the usual emulator folders, or imports a file you pick.
- **Previews**: each game shows where it was saved, with a scene of that place, its own trainer sprite (boy or girl)
  walking on the spot, the badges and, in generations 3 and 4, the trainer card stars.
- **Slots and versions**: several saves per game, one active. Every write first stores a verified copy.
- **Transfer or copy**: to another game or to the bank; a copy leaves the original alone. When moving, the order of writes means an
  interruption can leave a duplicate, never a loss.
- **Automatic backups**: WorkManager, only while the battery is not low. The newest 30 automatic copies per slot
  are kept; copies you make yourself are never pruned.
- **Advanced mode** (off by default): edit or create a creature and try to make it legal. Every creature in
  a box is checked on its own, with the verdict in the top-left corner of its cell.
- **Screens**: one or two, detected automatically; Settings can force either and swap them.

| Automatic legality, with the reasons | Transfer between games |
|---|---|
| ![A box with an illegal creature flagged](docs/capturas/caja-ilegal.jpg) | ![Transferring a creature](docs/capturas/transferir.jpg) |

| Creature menu | Editor | Copy finished |
|---|---|---|
| ![Creature menu](docs/capturas/menu.jpg) | ![Editor](docs/capturas/editar.jpg) | ![Copied](docs/capturas/copiado.jpg) |

On a single screen:

![Library on one screen](docs/capturas/una-pantalla.jpg)

Nothing is uploaded. The only network use is downloading images the first time each is shown: creature icons from
PokeAPI's public sprite repository, and trainer sprites from the pret projects (generations 1-4) and Pokémon Showdown
(5 onwards, front portraits with a gentle bob). Without a connection original placeholders are drawn, and everything
else works.

## Modules

| Module | Purpose |
|---|---|
| `:app` | Compose UI, view model, dual-screen and gamepad handling, audio, sprites |
| `:core-domain` | Pure Kotlin models and use cases; no Android dependencies |
| `:core-data` | Room, file access, emulator scanner, backup worker |
| `:core-pkhex-bridge` | Kotlin side of the PKHeX.Core bridge and the prebuilt native libraries |
| [`dotnet-bridge/`](dotnet-bridge/README.md) | C# source of those libraries, with tests and build steps |
| [`tools/audio/`](tools/audio/README.md) | Synthesiser that generates the app's original music and sounds |

The native library is loaded the first time a save has to be read or edited, not at start-up.

## Building

Needs a JDK 17+ and the Android SDK (`compileSdk` 37). .NET is only needed to rebuild the native libraries.

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest :core-domain:test
```

`./gradlew :app:assembleRelease -Psavedex.idSuffix=.prueba` builds a copy that installs next to the real app with its own
data, for testing on a device without touching its library.

Versions are pinned in [`gradle/libs.versions.toml`](gradle/libs.versions.toml). Two AGP 9 defaults are switched
off in [`gradle.properties`](gradle.properties) (`android.builtInKotlin`, `android.newDsl`) because the separate
Kotlin plugin needs the classic ones. `release` is shrunk with R8 and, for now, signed with the debug key.

On Windows, if the user folder has an accent, start the Android emulator with `ANDROID_SDK_ROOT` set to the 8.3
short path; QEMU cannot load its BIOS files otherwise.

## Storage access

- "All files" access lets SaveDex find and write saves directly. Without it, pick a folder or file instead.
- Android does not let an app read another app's `Android/data` folder, even with that permission. An emulator that
  keeps its saves there must be set to use an ordinary folder.

## Known limits

- Creatures brought from generations 3-7 into Sword/Shield or later are reported as illegal: only Pokémon HOME can
  issue the tracking number those games expect. SaveDex warns before transferring.
- The exact place is not known for every game: X/Y, Omega Ruby/Alpha Sapphire, Sun/Moon and Let's Go show the region
  with a neutral scene, and a few Sword/Shield interiors do too.
- Not every generation has been tried with a real save. See [the bridge notes](dotnet-bridge/README.md#known-limits).

## Assets

No game artwork, music or fonts are in the source code or in the APK; the screenshots do show the images the app
downloads, which belong to their owners. The palette, icons, scenes, badge gems, sounds and
music are original. The typeface, SaveDex Pixel, derives from Press Start 2P under the
[SIL Open Font License 1.1](docs/licenses/OFL-SaveDexPixel.txt).
