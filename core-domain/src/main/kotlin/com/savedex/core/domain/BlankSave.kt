package com.savedex.core.domain

/**
 * A "blank" save is what an emulator reads as "no game yet": nothing at all, or a file made of one repeated
 * erased-flash byte (0xFF) or of zeros. SaveDex writes one to start a "Nueva partida" and must never keep one
 * as a version, or the first real save would be compared against it.
 */
object BlankSave {
    private const val KIB = 1024

    /** True for an empty array, or one whose every byte is 0xFF or whose every byte is 0x00. */
    fun isBlank(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val first = bytes[0]
        if (first != 0xFF.toByte() && first != 0.toByte()) return false
        return bytes.all { it == first }
    }

    /** Standard save size for a generation, or 0 when unknown. */
    fun standardSize(generation: Int): Int = when (generation) {
        1, 2 -> 32 * KIB
        3 -> 128 * KIB
        4, 5 -> 512 * KIB
        else -> 0
    }

    /**
     * The blank file to write for a new game: as long as [current] when it exists, otherwise the standard size
     * of [generation] (an empty array when that is unknown).
     */
    fun create(current: ByteArray?, generation: Int): ByteArray {
        val size = if (current != null && current.isNotEmpty()) current.size else standardSize(generation)
        return ByteArray(size) { 0xFF.toByte() }
    }
}
