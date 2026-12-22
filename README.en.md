# SaveDex

[Español](README.md) · **English**

A Pokémon save manager for Android. It finds the saves from your emulators, backs them up, shows your boxes and party,
moves or copies Pokémon between games, and opens the emulator with the save you choose.

It is designed for the **AYN Thor**, with its two screens and gamepad, and also runs on any phone or handheld with
Android 8 or later. It speaks nine [languages](#languages), needs no account and works offline.

**[Download SaveDex](https://github.com/Protinger/SaveDex/releases)** (beta) · [How to install it](#installation)

![Library on two screens: the game showcase above and the list of games below](docs/capturas/biblioteca.jpg)

*The screenshots are in Spanish; the app follows your device's language.*

## Contents

- [Installation](#installation) · [First steps](#first-steps)
- [Features](#features) · [Controls](#controls) · [Languages](#languages)
- [Games and emulators](#games-and-emulators) · [Known limits](#known-limits)
- [Privacy](#privacy) · [Licence and credits](#licence-and-credits)

## Installation

1. Download the APK from [Releases](https://github.com/Protinger/SaveDex/releases):
   - **`arm64-v8a`** for phones and handhelds, such as the AYN Thor.
   - **`universal`** for a Chromebook or an Android emulator on a PC.
2. Open it on the device. If Android asks, allow installing apps from that source.

It needs Android 8 or later on a 64-bit system. SaveDex is a **beta**: if something goes wrong, please report it in
[Issues](https://github.com/Protinger/SaveDex/issues).

## First steps

1. Tap **Add** and allow access to your files, or pick just your emulator's folder or a single file.
2. Choose among the saves it finds. They are now in your library.
3. **Close the emulator before changing a save.** If the game is still open, it can overwrite the changes.

Android does not let an app read another app's `Android/data` folder, even with access to all files. If your emulator
keeps its saves there, set it to use an ordinary folder.

## Features

- **Tutorial**: a tour of a few minutes with two example games, which are deleted at the end. You can skip it, and repeat
  it from Settings.
- **Library**: each game shows where you saved, over the map of that place when it is known, with your character, badges,
  party and play time. All the saves of a game share one card, even from different emulators.
- **Play**: ▶ opens the game in its emulator with the save you choose. **New game** starts from scratch and keeps the
  ones you had. SaveDex finds your ROMs by itself.
- **Boxes and party**: browse them, see the details of every Pokémon and move it around.
- **Transfer or copy** to another game or to the **bank**, which holds Pokémon outside any save: 50 boxes of 30. SaveDex
  converts the Pokémon to the other game's format and tells you beforehand what will happen. If something is cut short,
  at worst a Pokémon is duplicated, never lost.
- **Pokédex**: what you have seen and caught, across all your saves or game by game.
- **Backups**: SaveDex keeps a copy before every change, and also makes automatic ones in the background. Any of them can
  be restored. The newest 30 automatic copies of each save are kept; yours are never deleted on their own.
- **Everything in a ZIP** (Settings): saves, versions and the bank in one file. The saves inside also work without
  SaveDex. Recovering a ZIP only adds what is missing.
- **Cloud backup** (Settings): choose once where to create the file and SaveDex keeps it up to date over Wi-Fi. It works
  with Google Drive and any other cloud that appears in Android's file picker.
- **Advanced mode** (off by default): checks whether each Pokémon is legal and explains why, and lets you edit, create
  and legalise Pokémon.

| The tutorial | Transfer between games |
|---|---|
| ![First step of the tutorial](docs/capturas/tutorial.jpg) | ![Transferring a Pokémon](docs/capturas/transferir.jpg) |

| Boxes, with legality marks | Pokédex |
|---|---|
| ![An open box](docs/capturas/caja-legal.jpg) | ![Pokédex](docs/capturas/pokedex.jpg) |

| Pokémon menu | Editor |
|---|---|
| ![Pokémon menu](docs/capturas/menu.jpg) | ![Editor](docs/capturas/editar.jpg) |

## Controls

SaveDex detects whether there are one or two screens. In Settings you can force either, or swap them.

| Button | Action |
|---|---|
| D-pad | Move |
| A | Select |
| B | Back |
| X | Play in the library; pick up and drop a Pokémon in the boxes |
| Y | Open the options |
| L / R | Previous / next box |
| Select | See the badges |
| Start | Continue in the tutorial |

**Everything works by touch too.** Tap to select and tap again for the options. To move a Pokémon, hold and drag it, or
use the **Move** button. Swipe to change box, and hold a library card to open its menu.

| One screen | Phone |
|---|---|
| ![Library on one screen](docs/capturas/una-pantalla.jpg) | <img src="docs/capturas/movil.jpg" alt="Library and box on a phone" width="440"> |

## Languages

English, Spanish, French, German, Italian, Portuguese, Japanese, Korean and Simplified Chinese. SaveDex follows the
device, and **Settings → Language** can pick another.

## Games and emulators

SaveDex uses [PKHeX.Core](https://github.com/kwsch/PKHeX), which covers the main games of every generation.

| | Games |
|---|---|
| Tested with real saves | Emerald, Platinum, SoulSilver, White, Black 2, Ultra Sun, Sword |
| Supported, less tested | Generations 1, 2 and 6, Let's Go, Brilliant Diamond/Shining Pearl, Legends, Scarlet/Violet |

**Emulators whose folders are recognised:** Azahar, Lime3DS, melonDS, mGBA, My Boy!, RetroArch, Eden, Sudachi and
Ryujinx. It also looks in the usual game folders (`Roms`, `Emulation`, `Games`...), in internal storage, on the SD card
and in any folder you pick. If a save is still missing, add its file by hand.

## Known limits

- **Place:** in X/Y, Omega Ruby/Alpha Sapphire, Sun/Moon and Let's Go only the region is known. The original Gold and
  Silver, and a few separate maps, show no place.
- **Transfers:** only the paths the games allow. A generation 4 Pokémon cannot go to generation 3, for example.
- **Pokémon HOME:** Pokémon taken from generations 3-7 to Sword/Shield or later are reported as illegal, because only
  HOME can give them the tracking number those games expect. SaveDex warns you first.
- **Cloud:** Proton Drive does not let other apps write to it, so send the ZIP there by hand with **Send to another
  app**. It is a backup, not a sync: use a different file for each device.
- Created or modified Pokémon may be rejected online or in trades.

## Privacy

There are no accounts, ads or usage statistics. Your saves never leave the device unless you connect your own cloud or
send them yourself. The only other connection downloads images the first time they are shown, and Settings can turn it
off. They come from PokeAPI and the pret projects (on GitHub), Pokémon Showdown, Pokémon Database, WikiDex, PokéWiki and
Serebii; as with any download, those sites see your IP address. Without a connection SaveDex uses its own drawings and
everything else works the same.

## Licence and credits

Copyright (C) 2026 Protinger. Licensed under the **GNU GPL v3.0 or later**; see [`LICENSE`](LICENSE). Derivative works
must also be GPLv3, with their source available.

- [PKHeX.Core](https://github.com/kwsch/PKHeX), by kwsch (GPLv3).
- The SaveDex Pixel typeface derives from Press Start 2P ([SIL OFL 1.1](docs/licenses/OFL-SaveDexPixel.txt)); for
  Japanese, Korean and Chinese, from Fusion Pixel ([SIL OFL 1.1](docs/licenses/OFL-FusionPixel.txt)).
- SaveDex's music, sounds, icons and own backgrounds are original.

SaveDex includes no graphics, music or typefaces from the games: it downloads the images as they are needed. Those in the
screenshots belong to their owners.

Want to build it or contribute? See the [development guide](docs/DESARROLLO.md) (in Spanish).

SaveDex is not an official tool. It is not affiliated with, endorsed or sponsored by Nintendo, The Pokémon Company, Game
Freak or Creatures.
