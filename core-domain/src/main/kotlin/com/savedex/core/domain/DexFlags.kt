package com.savedex.core.domain

/** What a save knows about one species. Ordered so the larger value wins when saves are merged. */
enum class DexState { UNKNOWN, SEEN, CAUGHT }

/**
 * Pokédex flags of one save, as stored in [SaveContents.dex]: one character per national species starting at 1.
 * Anything unreadable counts as [DexState.UNKNOWN], so a damaged cache row never breaks the Pokédex.
 */
@JvmInline
value class DexFlags(val raw: String) {

    /** Highest species number this save can hold. */
    val size: Int get() = raw.length

    operator fun get(species: Int): DexState = when (raw.getOrNull(species - 1)) {
        '2' -> DexState.CAUGHT
        '1' -> DexState.SEEN
        else -> DexState.UNKNOWN
    }

    /** Species seen or caught. */
    val seenCount: Int get() = raw.count { it == '1' || it == '2' }

    val caughtCount: Int get() = raw.count { it == '2' }

    companion object {
        val EMPTY = DexFlags("")

        /** Per species, the best state any of [all] reached. The result is as long as the longest input. */
        fun merge(all: Collection<DexFlags>): DexFlags {
            val length = all.maxOfOrNull { it.size } ?: return EMPTY
            val merged = CharArray(length) { '0' }
            for (flags in all) {
                for (i in 0 until flags.size) {
                    val c = flags.raw[i]
                    if ((c == '1' || c == '2') && c > merged[i]) merged[i] = c
                }
            }
            return DexFlags(String(merged))
        }
    }
}
