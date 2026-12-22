package com.savedex.core.domain

/**
 * The whole library at one moment: every game with its slots and versions, plus the bank. The [SaveVersion.backupPath]
 * of each version says where its bytes are, in the backup store or inside the archive file.
 */
class LibraryArchive(
    val createdAtEpochMillis: Long,
    val games: List<ArchivedGame>,
    val bank: List<BankEntry>,
) {
    val versionCount: Int get() = games.sumOf { game -> game.slots.sumOf { it.versions.size } }

    /** Changes whenever the library does, and only then. */
    fun fingerprint(): String {
        val lines = games.flatMap { archived ->
            listOf("g|${archived.game}") + archived.slots.flatMap { slot ->
                listOf("s|${slot.slot}") + slot.versions.map { "v|${it.id}|${it.slotId}|${it.hash}" }
            }
        } + bank.map { "b|${it.id}|${it.box}|${it.slot}|${Hashing.sha256(it.pkm)}" }
        return Hashing.sha256(lines.sorted().joinToString("\n").toByteArray())
    }
}

class ArchivedGame(val game: Game, val slots: List<ArchivedSlot>)

class ArchivedSlot(val slot: SaveSlot, val versions: List<SaveVersion>)
