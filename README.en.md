# SaveDex

[Español](README.md) · **English**

An offline Android app that manages Pokémon save files from emulators: it finds them, keeps versioned
backups, shows boxes and party, moves Pokémon between games and opens the emulator with the save you choose. Designed for the AYN Thor (two screens
and a gamepad) and usable on any single-screen Android 8+ device.

Copyright (C) 2026 Protinger. Licensed under the **GNU General Public License v3.0 or later**; see
[`LICENSE`](LICENSE). Derivative works must also be GPLv3, with source available.

SaveDex is not affiliated with Nintendo, Game Freak or The Pokémon Company.

![Library on two screens](docs/capturas/biblioteca.jpg)

The interface is in English, Spanish, French, German, Italian, Portuguese, Japanese, Korean and Simplified Chinese. It
follows the device; Settings can pick another. The screenshots are in Spanish.

**Download (beta):** get the APK from [Releases](https://github.com/Protinger/SaveDex/releases): `arm64-v8a` for phones
and handhelds, `universal` also for Chromebooks and Android emulators.

## What it does

- **Tutorial**: on first launch, a tour of a few minutes over two example games, deleted when it ends. It can be
  skipped, and repeated from Settings.
- **Library**: scans the usual emulator and game folders, SD cards included, or the whole of a folder you pick, or
  imports a single file.
- **Play**: opens the game in its emulator, after asking which save to use when there are several. A new game keeps the
  old ones.
- **Previews**: each game shows where it was saved, over the map of that place when it is known, its own trainer sprite (boy or girl),
  the badges and, in generations 3 and 4, the trainer card stars.
- **Slots and versions**: every save of a game under one card, whichever emulator it belongs to, one active per emulator.
  Every write first stores a verified copy.
- **Playing**: ▶ opens the game in its emulator. SaveDex looks for the ROMs across the whole device by itself.
- **Transfer or copy**: to another game or to the bank; a copy leaves the original alone. When moving, the order of writes means an
  interruption can leave a duplicate, never a loss.
- **Pokédex**: what you have seen and caught, across every save or game by game.
- **Automatic backups**: WorkManager, only while the battery is not low. The newest 30 automatic copies per slot
  are kept; copies you make yourself are never pruned.
- **Everything in a ZIP** (Settings): saves, versions and the bank in one file, saved anywhere or sent to another app.
  The saves inside are plain files that work without SaveDex. Recovering one only adds what is missing.
- **Cloud backup** (Settings): pick once where to create the file and SaveDex keeps it up to date over Wi-Fi. It goes
  through Android's file picker, so any cloud listed there works (Google Drive, for one) with no sign-in in SaveDex.
- **Advanced mode** (off by default): edit or create a Pokémon and try to make it legal. Every Pokémon in
  a box is checked on its own, with the verdict in the top-left corner of its cell.
- **Screens**: one or two, detected automatically; Settings can force either and swap them.
- **Gamepad or touch**: everything works with either. Tap to select, tap again for the options, hold and drag to move.

| The tutorial | Transfer between games |
|---|---|
| ![First step of the tutorial](docs/capturas/tutorial.jpg) | ![Transferring a Pokémon](docs/capturas/transferir.jpg) |

| Boxes, with automatic legality | Pokédex |
|---|---|
| ![An open box](docs/capturas/caja-legal.jpg) | ![Pokédex](docs/capturas/pokedex.jpg) |

| Pokémon menu | Editor |
|---|---|
| ![Pokémon menu](docs/capturas/menu.jpg) | ![Editor](docs/capturas/editar.jpg) |

On a single screen:

![Library on one screen](docs/capturas/una-pantalla.jpg)

On a phone:

<img src="docs/capturas/movil.jpg" alt="Library and box on a phone" width="440">

Nothing is uploaded unless you connect your own cloud, whose app then does the uploading. The only other network use is
downloading images the first time each is shown, and Settings can turn it
off. They come from PokeAPI and the pret projects (on GitHub), Pokémon Showdown, Pokémon Database, WikiDex, PokéWiki and Serebii,
which, as with any download, see your IP address. Without a connection original placeholders are drawn, and everything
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
| `tools/fonts/` | Cuts the Japanese, Korean and Chinese typefaces down to size |

Texts are written in Spanish in the code and translated in `app/src/main/assets/i18n/<language>.tsv`; a test reports any
that is missing. The `terms-<language>.tsv` files hold the names from the games and come from `dotnet-bridge/TermsGen`.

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
Kotlin plugin needs the classic ones. `release` is shrunk with R8.

To sign `release` with your own key, create `keystore.properties` in the root folder (ignored by git) with `storeFile`,
`storePassword`, `keyAlias` and `keyPassword`. Without it the debug key is used, which is only good for testing.
`-Psavedex.abi=arm64-v8a` builds a 29 MB APK for ARM devices only, instead of 52 MB. A 64-bit system is required: there
is no 32-bit PKHeX bridge.

On Windows, if the user folder has an accent, start the Android emulator with `ANDROID_SDK_ROOT` set to the 8.3
short path; QEMU cannot load its BIOS files otherwise.

## Storage access

- "All files" access lets SaveDex find and write saves directly. Without it, pick a folder or file instead.
- Android does not let an app read another app's `Android/data` folder, even with that permission. An emulator that
  keeps its saves there must be set to use an ordinary folder.

## Known limits

- Pokémon brought from generations 3-7 into Sword/Shield or later are reported as illegal: only Pokémon HOME can
  issue the tracking number those games expect. SaveDex warns before transferring.
- The exact place is not known for every game: X/Y, Omega Ruby/Alpha Sapphire, Sun/Moon and Let's Go show a picture of
  the region, and a few Sword/Shield interiors do too.
- Proton Drive does not let other apps write to it: send the ZIP there by hand with “Send to another app”. The cloud
  copy is a backup, not a sync, so use a different file for each device.
- Not every generation has been tried with a real save. See [the bridge notes](dotnet-bridge/README.md#known-limits).

## Assets

No game artwork, music or fonts are in the source code or in the APK; the screenshots do show the images the app
downloads, which belong to their owners. The palette, icons, fallback scenes and badges, sounds and
music are original. The typeface, SaveDex Pixel, derives from Press Start 2P under the
[SIL Open Font License 1.1](docs/licenses/OFL-SaveDexPixel.txt); for Japanese, Korean and Chinese it derives from Fusion
Pixel, under the [same licence](docs/licenses/OFL-FusionPixel.txt).
