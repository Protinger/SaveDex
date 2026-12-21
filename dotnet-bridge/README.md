# `dotnet-bridge`: PKHeX.Core behind JNI

PKHeX.Core (26.8.26, GPL-3.0-or-later) compiled with NativeAOT to a `linux-bionic` shared library and called
from Kotlin through hand-written JNI exports. No Mono, no Java Callable Wrappers, no Android SDK on the .NET side.

| Folder | What it is |
|---|---|
| `PkhexBridge.Native/` | The shipped library. `PkhexLogic.cs` (inspect, export, edit), `PkhexAdvanced.cs` (advanced mode), `NativeExports.cs` + `JniEnv.cs` (JNI). |
| `PkhexBridge.Tests/` | Desktop console tests over the same two logic files. |
| `PkhexBridge.Android/`, `PkhexBridge.Native.Poc/`, `TestSaveGen/` | Throwaway experiments kept for the record. Nothing references them. |

The Kotlin side is `core-pkhex-bridge/`: `NativeBridge` (externals), `PkhexSaveEditor : SaveEditor`,
`PkhexAdvancedTools : AdvancedTools` and their Hilt bindings. `NativeBridge` is referenced only inside `bridgeCall`
blocks, so the library (about 20 MB of memory once loaded) is never loaded by injection, the library screen,
slots, versions or backups. Calls run on `Dispatchers.Default`, one at a time (PKHeX has global state).

## Contract

All functions take bytes and return pure ASCII JSON (`\uXXXX` escapes). Nothing touches files and nothing throws
across JNI. Text is Spanish (`GameInfo.GetStrings("es")`). Box `-1` is the party.

- `inspect(data)`: `SaveContents`, or null if unrecognised. Includes `trainerGender`, `badges`, `stars`/`maxStars`
  (generations 3 and 4 only, otherwise null) and `place` (`name`, `kind`; null when unknown).
  `dex` is the Pokédex of the save as one character per national species, 1..`MaxSpeciesID`: `0` unknown, `1` seen,
  `2` caught (caught wins). Games without a Pokédex give all zeros, so an empty string only means "not read yet".
  It is read with `GetSeen`/`GetCaught` and never changes the save.
- `exportPokemon(data, box, slot)`: `{"pkm","format","info"}`, or null. `pkm` is the decrypted stored body; Game Boy
  formats travel as a single-entry list so names are kept.
- `edit(data, ops)`: `move`, `clear`, `put`, `replace`, `renameBox`, all or nothing. `{"ok":true,"save"}` or
  `{"ok":false,"error","message"}`. The output has the input's length (emulator footers included) and is reopened
  before being returned.
- `advanced(data, request)`: `{"op":"options"}`, `{"op":"species","species":n}`, `{"op":"check","box","slot"}`,
  `{"op":"build","draft":{...}}`, `{"op":"legalize","draft":{...}}`,
  `{"op":"checkBox","box"}` (one verdict per slot), `{"op":"draftOf","box","slot"}` (an existing creature as a draft),
  `{"op":"modify","box","slot","draft":{...}}` (that creature with only the changed values); null when impossible.

### Editing rules

- The party stays contiguous and never loses its last non-egg member (`LAST_IN_PARTY`). Locked and battle-team
  slots are refused (`UNSUPPORTED`). Let's Go parties are read-only.
- `put` keeps the bytes when the format matches. Otherwise it uses `EntityConverter`; no transfer route, eggs, or a
  species/form the target game lacks give `INCOMPATIBLE`. The original trainer is never changed. A creature from
  another trainer gets the receiving save as handling trainer (Gen 6+), as a real transfer would record.
- `put` also registers the creature in the Pokédex.

### Draft values

`nature`, `ability`, `heldItem` and `moves` are the ids from `options` / `species`. Ability 0, item 0 and an empty
move list mean "none chosen"; nature is PKHeX's 0..24. `form` is the position in the `forms` list.

`build` writes exactly the drafted values on top of the closest real encounter, so the legality report is
meaningful while the user edits. `legalize` walks encounters for that save and trainer, applies each drafted value
only while `LegalityAnalysis` stays valid, and returns nothing that analysis rejects (about 3 s at most). It can
change shininess, level, IVs or moves when the game cannot produce them. PKHeX.Core has no auto-legaliser, so this
search is simpler than the Auto Legality Mod and may return null where that tool would succeed. To get a result
accepted it may add one experience point and one Speed EV, a "traded and returned" record for trade evolutions,
a neutral original-trainer memory in Sword/Shield, and a consistent 3DS console region.

### Where a game was saved

PKHeX names met locations, not maps, so `Places*.cs` translates the saved map or zone id. The tables in `Data/` are
embedded; each starts with a comment describing its columns. Sword/Shield stores a 64-bit FNV-1a hash of an internal
zone code, so only listed codes resolve. An id missing from the tables gives the region's name with kind `UNKNOWN`, or
null: never a guess.

## PKHeX behaviour the bridge works around

- **Loading a HeartGold/SoulSilver save writes the game code into the saved clock** (general block `+0x1C`).
  `TryOpenSave` restores the original bytes after loading.
- The converter stamps a placeholder handling trainer (`PKHeX`) unless `RecentTrainerCache` is set.
- Emulators can pair a 3DS console region with a country outside it, which makes every new creature illegal.
  Only generated and converted creatures are corrected, never existing ones.
- Console word filters are disabled for saves older than Gen 6.

## Known limits

- HeartGold/SoulSilver writes always raise the "box changed" flags, so a no-op edit is not byte-identical.
- Creatures brought from Gen 3-7 into Sword/Shield or later are reported `ILLEGAL` ("missing HOME tracker").
  Only Pokémon HOME can issue one.
- Tested saves: Emerald, Platinum, SoulSilver, White, Black 2, Ultra Sun, Sword. Gen 1, 2, 6, Let's Go, BDSP,
  Legends and Scarlet/Violet go through the same PKHeX paths but have not been run here.

## Tests

```powershell
dotnet run -c Release --project dotnet-bridge/PkhexBridge.Tests            # .claude/swarm/saves + the Black 2 save
dotnet run -c Release --project dotnet-bridge/PkhexBridge.Tests -- <save>  # or any save file (read only)
```

To catch trimming problems without a device, publish the tests with NativeAOT (needs the MSVC build tools):
`dotnet publish dotnet-bridge/PkhexBridge.Tests -c Release -r win-x64 -p:PublishAot=true`, then run the `.exe`.

Desktop tests use Windows' own crypto, so they cannot catch Android-only failures. The instrumented
`BridgeOnDeviceTest` runs the real `.so`: it opens every save it finds, edits and reopens it, and transfers between
every pair. It works on in-memory copies and needs saves in `/data/local/tmp/savedex-saves`:

```powershell
.\gradlew :core-pkhex-bridge:assembleDebugAndroidTest
adb push <folder with save copies>/. /data/local/tmp/savedex-saves/
adb install -r -t core-pkhex-bridge/build/outputs/apk/androidTest/debug/core-pkhex-bridge-debug-androidTest.apk
adb shell am instrument -w com.savedex.core.pkhexbridge.test/androidx.test.runner.AndroidJUnitRunner
```

## Crypto on Android

.NET's crypto on `linux-bionic` expects OpenSSL, which Android does not ship: hashing aborts the whole process.
Sword/Shield saves hit it on opening. `android_crypto.c` implements the few entry points PKHeX needs
(MD5, SHA-1, SHA-256, AES-ECB/CBC), and the `ReplaceOpenSslShim` target in `BionicNativeAot.targets` links it in
place of the OpenSSL shim. If a PKHeX update starts using another algorithm, it must be added there.
Run `BridgeOnDeviceTest` after every rebuild of the libraries.

## Building the libraries

Needs the .NET 10 SDK and Android NDK 27.3.13750724. In PowerShell:

```powershell
$env:ANDROID_NDK_ROOT=(New-Object -ComObject Scripting.FileSystemObject).GetFolder("$env:LOCALAPPDATA\Android\Sdk\ndk\27.3.13750724").ShortPath
$p="$PWD\dotnet-bridge\PkhexBridge.Native"; $env:PATH="$p;$env:PATH"; cd $p
dotnet publish -c Release -r linux-bionic-arm64 -p:DisableUnsupportedError=true -p:PublishAotUsingRuntimePack=true
dotnet publish -c Release -r linux-bionic-x64   -p:DisableUnsupportedError=true -p:PublishAotUsingRuntimePack=true
```

Run them one after the other, then copy each `bin/Release/net10.0/<rid>/publish/libPkhexBridgeNative.so` to
`core-pkhex-bridge/src/main/jniLibs/{arm64-v8a,x86_64}/`. Check the exports with the NDK's `llvm-nm -D`.

- `DisableUnsupportedError`: ILCompiler otherwise refuses to cross-compile from Windows.
- The 8.3 short path for the NDK: the accented user folder breaks the toolchain.
- The project folder on `PATH`: `BionicNativeAot.targets` writes `android_clang.cmd` wrappers there.
- Libraries are linked with `-z max-page-size=16384`.

## Why not .NET for Android bindings

`PkhexBridge.Android/` tried a `net10.0-android` class library with Java Callable Wrappers. Wrapper generation,
runtime embedding, DEX and packaging only run for application projects (`AndroidApplication == 'True'` in the SDK
targets), so a library cannot produce an AAR a Kotlin app can call. Raw JNI over NativeAOT, after
[NativeAOT-AndroidHelloJniLib](https://github.com/josephmoresena/NativeAOT-AndroidHelloJniLib), is what works.
The first on-device run measured 12 ms to load the library, 130 ms to parse a 512 KB save and about +20 MB PSS.
The `JNIEnv` table offsets in `JniEnv.cs` were counted from the NDK's own `jni.h`.
