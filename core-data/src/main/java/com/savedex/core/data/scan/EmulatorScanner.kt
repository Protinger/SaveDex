package com.savedex.core.data.scan

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.EmulatorProfile
import com.savedex.core.domain.EmulatorProfiles
import com.savedex.core.domain.SaveFile

/**
 * Walks [fileSystem] looking for files matching each [profiles] entry's
 * known save directories, extensions and file names.
 *
 * [treeRoot] is where the file system's root sits inside shared storage: empty
 * for the storage root itself, or the folder the user picked through SAF.
 *
 * [looseDirectories] are folders of [fileSystem] searched whole, whatever emulator uses them: people keep their
 * ROMs, and the saves next to them, in all sorts of places.
 */
class EmulatorScanner(
    private val fileSystem: EmulatorFileSystem,
    private val profiles: List<EmulatorProfile> = EmulatorProfiles.all,
    private val treeRoot: SavePath = SavePath(emptyList()),
    private val looseDirectories: List<String> = emptyList(),
) {

    /** A file reachable from two profiles is reported once, for the first of them. */
    fun scan(): List<SaveFile> = (profiles.flatMap(::scanProfile) + looseDirectories.flatMap(::scanLoose)).distinctBy { it.path }

    private fun scanLoose(directory: String): List<SaveFile> {
        var current = listOf(SavePath(emptyList()))
        for (segment in SavePath.parse(directory).segments) {
            current = current.flatMap { parent ->
                fileSystem.children(parent).filter { it.name.equals(segment, ignoreCase = true) }
            }
        }
        return current.flatMap { walkLoose(it, depth = 0) }
    }

    private fun walkLoose(directory: SavePath, depth: Int): List<SaveFile> =
        fileSystem.children(directory).flatMap { child ->
            when {
                LooseSaves.looksLikeSave(child.name) ->
                    listOfNotNull(toSaveFile(child) { size -> LooseSaves.guessEmulator(treeRoot, child, size) })
                // Told by name: asking a document provider about every ROM of a big collection takes minutes.
                LooseSaves.looksLikeOtherFile(child.name) -> emptyList()
                depth < MAX_DEPTH && !isIgnoredDirectory(child.name) && fileSystem.isDirectory(child) ->
                    walkLoose(child, depth + 1)
                else -> emptyList()
            }
        }

    private fun scanProfile(profile: EmulatorProfile): List<SaveFile> =
        profile.saveDirectories.flatMap { directory ->
            directoriesMatching(SavePath.parse(directory)).flatMap { walk(it, profile, depth = 0) }
        }

    /** The folders of the file system that are [directory], ignoring case. */
    private fun directoriesMatching(directory: SavePath): List<SavePath> {
        val segments = directory.segments
        val insideTree = treeRoot.segments.zip(segments).all { (a, b) -> a.equals(b, ignoreCase = true) }
        if (!insideTree) return emptyList()
        // A tree picked deeper than the profile folder leaves nothing to descend: scan all of it.
        var current = listOf(SavePath(emptyList()))
        for (segment in segments.drop(treeRoot.segments.size)) {
            current = current.flatMap { childrenNamed(it, segment) }
        }
        return current.filter { fileSystem.isDirectory(it) }
    }

    private fun childrenNamed(parent: SavePath, name: String): List<SavePath> =
        fileSystem.children(parent)
            .filter { it.name.equals(name, ignoreCase = true) }
            // Android/data may not be listable while a folder inside it is still reachable.
            .ifEmpty { listOf(parent.child(name)).filter { fileSystem.isDirectory(it) } }

    private fun walk(directory: SavePath, profile: EmulatorProfile, depth: Int): List<SaveFile> =
        fileSystem.children(directory).flatMap { child ->
            when {
                fileSystem.isDirectory(child) ->
                    if (depth < MAX_DEPTH && !isIgnoredDirectory(child.name)) {
                        walk(child, profile, depth + 1)
                    } else {
                        emptyList()
                    }
                isSaveFile(child, profile) -> listOfNotNull(toSaveFile(child) { profile.emulator })
                else -> emptyList()
            }
        }

    private fun isIgnoredDirectory(name: String): Boolean =
        IGNORED_DIRECTORIES.any { it.equals(name, ignoreCase = true) }

    private fun isSaveFile(path: SavePath, profile: EmulatorProfile): Boolean =
        !path.name.substringBeforeLast('.').equals("backup", ignoreCase = true) &&
            (
                profile.saveFileExtensions.any { path.name.endsWith(it, ignoreCase = true) } ||
                    profile.saveFileNames.any { path.name.equals(it, ignoreCase = true) }
                )

    private fun toSaveFile(path: SavePath, emulator: (sizeBytes: Long) -> Emulator): SaveFile? {
        val metadata = fileSystem.metadata(path) ?: return null
        return SaveFile(
            id = path.toString(),
            emulator = emulator(metadata.sizeBytes),
            path = path.toString(),
            fileName = path.name,
            sizeBytes = metadata.sizeBytes,
            lastModifiedEpochMillis = metadata.lastModifiedEpochMillis,
        )
    }

    private companion object {
        const val MAX_DEPTH = 12

        /** Other tools' own backup and system folders, full of copies of real saves. */
        val IGNORED_DIRECTORIES = listOf("PKSM", "backups", "fbi", "CTGP-7", "su")
    }
}
