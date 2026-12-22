package com.savedex.app.launch

import java.util.Locale

/** A folder or file being searched, whatever gives access to it. */
interface RomNode {
    val name: String
    val isFolder: Boolean
    val sizeBytes: Long
    /** Path under the searched root, for ranking and to break ties the same way every time. */
    val location: String
    val ref: RomRef

    fun children(): List<RomNode>
    fun <T> withBytes(block: (ByteWindow) -> T): T?

    /** For a ZIP: the name of its first ROM and the first bytes of it. */
    fun firstRomInZip(): Pair<String, ByteArray>?
}

/** A ROM found on the device. [score] orders several copies of one game: the lowest is the one to open. */
data class FoundRom(val gameCode: String, val ref: RomRef, val score: Int, val location: String)

/** Walks whole storage volumes looking for the ROMs of every supported game. */
object RomSearch {
    private const val MAX_DEPTH = 8

    /** Never ROMs, or thousands of tiny files: emulator systems, console SD cards and media. */
    private val SKIPPED = setOf(
        "android", "dcim", "pictures", "movies", "music", "alarms", "notifications", "ringtones", "podcasts",
        "recordings", "audiobooks", "nand", "sysnand", "emunand", "title", "shaders", "shader", "textures", "load", "dump", "screenshots",
        "saves", "states", "cheats", "bios", "system", "luma", "gm9", "themes", "_nds", "threesd", "cias",
    )

    fun search(roots: List<RomNode>): List<FoundRom> = roots.flatMap { walk(it, 0) }

    private fun walk(folder: RomNode, depth: Int): List<FoundRom> = folder.children().flatMap { child ->
        val extension = child.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        when {
            extension == "zip" || extension == "7z" || RomIdentity.systemOf(extension) != null -> listOfNotNull(identify(child, extension))
            depth < MAX_DEPTH && !child.name.startsWith('.') && child.name.lowercase(Locale.ROOT) !in SKIPPED &&
                child.isFolder -> walk(child, depth + 1)
            else -> emptyList()
        }
    }

    private fun identify(file: RomNode, extension: String): FoundRom? {
        if (RomIdentity.looksLikeExtra(file.name)) return null
        val plain = RomIdentity.systemOf(extension)
        val system: RomSystem
        val code: String?
        if (plain != null) {
            system = plain
            if (system == RomSystem.SWITCH && file.sizeBytes < MIN_SWITCH_BYTES) return null
            code = file.withBytes { RomIdentity.codeOf(file.name, it) }
                ?: RomIdentity.codeFromName(file.name, system).takeIf { system == RomSystem.SWITCH }
        } else {
            if (extension != "zip") return null
            val (innerName, bytes) = file.firstRomInZip() ?: return null
            system = RomIdentity.systemOf(innerName.substringAfterLast('.', "")) ?: return null
            // No emulator opens a zipped 3DS or Switch game.
            if (system == RomSystem.N3DS || system == RomSystem.SWITCH) return null
            code = RomIdentity.codeOf(innerName) { offset, _ -> bytes.takeIf { offset == 0L } }
        }
        if (code == null) return null
        val nameAgrees = RomIdentity.codeFromName(file.name, system) == code
        return FoundRom(code, file.ref, score(file, archive = plain == null, nameAgrees), file.location)
    }

    /** Hacks keep the header of the game they come from, so a name that says the same is a better sign. */
    private fun score(file: RomNode, archive: Boolean, nameAgrees: Boolean): Int {
        val folders = file.location.lowercase(Locale.ROOT).split('/').dropLast(1)
        return (if (archive) 8 else 0) +
            (if (folders.any { it.startsWith("download") || it == "nintendo 3ds" }) 4 else 0) +
            (if (nameAgrees) 0 else 2) +
            (if (folders.any { it == "roms" || it == "rom" }) 0 else 1)
    }

    private const val MIN_SWITCH_BYTES = 500L * 1024 * 1024

    /** The best copy of each game. */
    fun best(found: List<FoundRom>): Map<String, FoundRom> = found.groupBy { it.gameCode }
        .mapValues { (_, copies) -> copies.minWith(compareBy({ it.score }, { it.location.count { c -> c == '/' } }, { it.location })) }
}
