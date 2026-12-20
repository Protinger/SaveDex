package com.savedex.core.domain

/**
 * Describes where a given [emulator] is known to keep its save files on
 * Android, so [EmulatorScanner]-style code (in `:core-data`) knows where to
 * look without hardcoding paths itself.
 *
 * @property packageNames Android application IDs known to belong to this
 *   emulator. Empty when there is no single official build to key off of.
 * @property saveDirectories Candidate directories, relative to the primary
 *   external storage root (e.g. `Android/data/<pkg>/files/saves`,
 *   `RetroArch/saves`), that are known or commonly documented to hold save
 *   files for this emulator. A scanner should treat every entry as
 *   "look here if it exists", not "this exists".
 * @property saveFileExtensions Case-insensitive file extensions (including
 *   the leading dot) recognized as save files for this emulator.
 * @property saveFileNames Case-insensitive exact file names (for extensionless
 *   saves such as 3DS/Switch `main` files) recognized for this emulator.
 */
data class EmulatorProfile(
    val emulator: Emulator,
    val packageNames: List<String>,
    val saveDirectories: List<String>,
    val saveFileExtensions: List<String>,
    val saveFileNames: List<String> = emptyList(),
)

/**
 * Default save layouts for supported emulators, including layouts verified
 * on the target Android console (melonDS, My Boy!, GBA ROMs, RetroArch,
 * Azahar/Lime3DS, Eden/Sudachi).
 */
object EmulatorProfiles {

    val AZAHAR = EmulatorProfile(
        emulator = Emulator.AZAHAR,
        packageNames = listOf("io.github.azahar_emu.azahar"),
        saveDirectories = listOf(
            "Azahar/sdmc/Nintendo 3DS",
            "Android/data/io.github.azahar_emu.azahar/files/sdmc/Nintendo 3DS",
            "Android/data/io.github.azahar_emu.azahar/files/userdata/saves",
        ),
        saveFileExtensions = listOf(".sav"),
        saveFileNames = listOf("main"),
    )

    val LIME3DS = EmulatorProfile(
        emulator = Emulator.LIME3DS,
        packageNames = listOf("io.github.lime3ds.android"),
        saveDirectories = listOf(
            "Android/data/io.github.lime3ds.android/files/sdmc/Nintendo 3DS",
            "Lime3DS/sdmc/Nintendo 3DS",
        ),
        saveFileExtensions = listOf(".sav"),
        saveFileNames = listOf("main"),
    )

    val MGBA = EmulatorProfile(
        emulator = Emulator.MGBA,
        packageNames = emptyList(),
        saveDirectories = listOf(
            "Android/data/com.github.mgba/files",
            "Roms/Gba",
        ),
        saveFileExtensions = listOf(".sav"),
    )

    val MYBOY = EmulatorProfile(
        emulator = Emulator.MYBOY,
        packageNames = listOf("com.fastemulator.gba", "com.fastemulator.gbafree"),
        saveDirectories = listOf(
            "Android/data/com.fastemulator.gba/files/save",
            "Android/data/com.fastemulator.gbafree/files/save",
            "Roms/Gba",
        ),
        saveFileExtensions = listOf(".sav"),
    )

    val MELONDS = EmulatorProfile(
        emulator = Emulator.MELONDS,
        packageNames = listOf(
            "me.magnum.melonds",
            "me.magnum.melondualds",
            "me.magnum.melondualds.nightly",
        ),
        saveDirectories = listOf(
            "Android/data/me.magnum.melonds/files/saves",
            "Android/data/me.magnum.melondualds/files/saves",
            "Android/data/me.magnum.melondualds.nightly/files/saves",
            "Roms/DS",
        ),
        saveFileExtensions = listOf(".sav"),
    )

    val EDEN = EmulatorProfile(
        emulator = Emulator.EDEN,
        packageNames = listOf("dev.eden.eden_emulator"),
        saveDirectories = listOf(
            "Android/data/dev.eden.eden_emulator/files/nand/user/save",
        ),
        saveFileExtensions = emptyList(),
        saveFileNames = listOf("main", "SaveData.bin"),
    )

    val SUDACHI = EmulatorProfile(
        emulator = Emulator.SUDACHI,
        packageNames = listOf("org.sudachi.sudachi_emu"),
        saveDirectories = listOf(
            "Android/data/org.sudachi.sudachi_emu/files/nand/user/save",
        ),
        saveFileExtensions = emptyList(),
        saveFileNames = listOf("main", "SaveData.bin"),
    )

    val RYUJINX = EmulatorProfile(
        emulator = Emulator.RYUJINX,
        packageNames = emptyList(),
        saveDirectories = listOf(
            "Android/data/org.ryujinx.android/files/bis/user/save",
        ),
        saveFileExtensions = emptyList(),
        saveFileNames = listOf("main", "SaveData.bin"),
    )

    val RETROARCH = EmulatorProfile(
        emulator = Emulator.RETROARCH,
        packageNames = listOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32"),
        saveDirectories = listOf(
            "RetroArch/saves",
            "Android/data/com.retroarch/files/RetroArch/saves",
        ),
        saveFileExtensions = listOf(".srm", ".sav"),
    )

    val all: List<EmulatorProfile> = listOf(
        AZAHAR,
        LIME3DS,
        MYBOY,
        MELONDS,
        EDEN,
        SUDACHI,
        RYUJINX,
        RETROARCH,
        MGBA,
    )
}
