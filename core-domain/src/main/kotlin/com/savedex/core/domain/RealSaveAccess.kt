package com.savedex.core.domain

/**
 * Reads and writes the emulator's real, live save file — the one the
 * emulator itself loads from and writes to during play. `path` is whatever
 * a [SaveFile] resolved to: a plain filesystem path or a SAF document URI,
 * opaque to domain code. Callers (not the domain model) are responsible for
 * knowing which real path corresponds to a given [Game]/[SaveSlot], since it
 * can shift across scans (a granted SAF tree changing, a reinstalled
 * emulator) independently of the slot history tracked here.
 */
interface RealSaveAccess {
    /**
     * Null only if nothing exists at [path]. A file that exists but can't be
     * read throws, so callers never mistake it for "nothing to back up".
     */
    suspend fun read(path: String): ByteArray?

    /**
     * Changes whenever the file at [path] does, without opening it. Null when that cannot be told: it is missing, its
     * provider says nothing, or it was written so recently that another write could leave the same mark.
     */
    suspend fun stamp(path: String): String? = null

    /** Throws if the bytes could not be written. */
    suspend fun write(path: String, bytes: ByteArray)
}
