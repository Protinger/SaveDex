package com.savedex.core.data.scan

import com.savedex.core.domain.Emulator

/** Recognises saves outside the folders of [com.savedex.core.domain.EmulatorProfiles], by name, place and size. */
internal object LooseSaves {

    /** Folders of shared storage, or of an SD card, where games are usually kept. */
    val COMMON_DIRECTORIES = listOf(
        "Roms", "Rom", "Emulation", "Emulators", "Emuladores", "Games", "Juegos", "Pokemon", "Pok\u00e9mon", "Saves",
        "melonDS", "mGBA", "Citra", "citra-emu", "Azahar", "Lime3DS",
    )

    private val EXTENSIONS = listOf(".sav", ".srm")
    private val NAMES = listOf("main", "SaveData.bin")
    private val OTHER_FILE = Regex("""\.(?=[0-9]*[A-Za-z])[A-Za-z0-9]{2,4}$""")

    /** First match wins; checked against every folder of the path, the innermost first. */
    private val FOLDER_HINTS = listOf(
        "retroarch" to Emulator.RETROARCH,
        "melon" to Emulator.MELONDS,
        "lime3ds" to Emulator.LIME3DS,
        "azahar" to Emulator.AZAHAR,
        "citra" to Emulator.AZAHAR,
        "nintendo 3ds" to Emulator.AZAHAR,
        "sudachi" to Emulator.SUDACHI,
        "ryujinx" to Emulator.RYUJINX,
        "eden" to Emulator.EDEN,
        "myboy" to Emulator.MYBOY,
        "mgba" to Emulator.MGBA,
    )

    private const val DS_SAVE_BYTES = 256L * 1024
    private const val SWITCH_SAVE_BYTES = 768L * 1024

    fun looksLikeSave(name: String): Boolean =
        EXTENSIONS.any { name.endsWith(it, ignoreCase = true) } || NAMES.any { name.equals(it, ignoreCase = true) }

    /** An extension with a letter in it; "v1.2" may well be a folder. */
    fun looksLikeOtherFile(name: String): Boolean = OTHER_FILE.containsMatchIn(name)

    /** The emulator named by a folder of the path or, failing that, the usual one for a save of that kind. */
    fun guessEmulator(treeRoot: SavePath, path: SavePath, sizeBytes: Long): Emulator {
        val folders = (treeRoot.segments + path.segments.dropLast(1)).asReversed()
        folders.forEach { folder ->
            FOLDER_HINTS.firstOrNull { (hint, _) -> folder.contains(hint, ignoreCase = true) }?.let { return it.second }
        }
        val name = path.name
        return when {
            name.endsWith(".srm", ignoreCase = true) -> Emulator.RETROARCH
            name.endsWith(".sav", ignoreCase = true) ->
                if (sizeBytes >= DS_SAVE_BYTES) Emulator.MELONDS else Emulator.MGBA
            name.equals("SaveData.bin", ignoreCase = true) || sizeBytes >= SWITCH_SAVE_BYTES -> Emulator.EDEN
            else -> Emulator.AZAHAR
        }
    }
}
