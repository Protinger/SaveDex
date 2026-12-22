package com.savedex.core.domain.usecase

import com.savedex.core.domain.ArchivedGame
import com.savedex.core.domain.ArchivedSlot
import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.Game
import com.savedex.core.domain.Hashing
import com.savedex.core.domain.LibraryArchive
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveVersion
import com.savedex.core.domain.tr
import java.util.UUID
import kotlinx.coroutines.flow.first

/**
 * Adds what an archive holds and the library lacks. Nothing already in the library is changed or removed, and no
 * emulator file is touched: recovered versions are restored by hand, like any other.
 */
class ImportLibraryUseCase(
    private val repository: SaveRepository,
    private val backupStore: SaveBackupStore,
    private val bankRepository: BankRepository,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    data class Report(
        val games: Int = 0,
        val versions: Int = 0,
        val bank: Int = 0,
        /** Damaged or unreadable pieces of the archive, left out. */
        val failed: Int = 0,
    )

    /** [read] returns the bytes the archive holds for a version, or null when they are missing. */
    suspend operator fun invoke(archive: LibraryArchive, read: suspend (SaveVersion) -> ByteArray?): Report {
        var report = Report()
        // One lock per game, so the UI is never blocked for the whole run.
        for (archived in archive.games) report = writeLock.withLock { addGame(archived, read, report) }
        return writeLock.withLock { addBank(archive.bank, report) }
    }

    private suspend fun addGame(archived: ArchivedGame, read: suspend (SaveVersion) -> ByteArray?, before: Report): Report {
        var report = before
        // The folder permission does not travel with the archive; the plain path of the same file may still open.
        val source = archived.game.let { it.copy(realPath = RealPaths.plainPath(it.realPath) ?: it.realPath) }
        val existing = find(source)
        val game = existing ?: source.also {
            repository.upsertGame(it)
            report = report.copy(games = report.games + 1)
        }
        for (slot in archived.slots) report = addSlot(game, slot, isNew = existing == null, read = read, before = report)
        return report
    }

    private suspend fun find(game: Game): Game? {
        val games = repository.observeGames().first()
        val path = RealPaths.identity(game.realPath)
        return games.firstOrNull { game.realPath.isNotBlank() && RealPaths.identity(it.realPath) == path }
            ?: games.firstOrNull { it.id == game.id }
    }

    private suspend fun addSlot(
        game: Game,
        archived: ArchivedSlot,
        isNew: Boolean,
        read: suspend (SaveVersion) -> ByteArray?,
        before: Report,
    ): Report {
        val slots = repository.observeSlots(game.id).first()
        val hashes = archived.versions.map { it.hash }.toSet()
        // After reinstalling, the same playthrough comes back with another id: a shared save gives it away.
        val target = slots.firstOrNull { it.id == archived.slot.id }
            ?: slots.firstOrNull { slot -> !isNew && versionsOf(slot).any { it.hash in hashes } }
        val known = target?.let { versionsOf(it).map { version -> version.hash } }.orEmpty().toSet()
        val slot = target ?: newSlot(game, archived.slot, slots, active = isNew && archived.slot.isActive)
            .also { repository.upsertSlot(it) }

        var report = before
        for (version in archived.versions) {
            if (version.hash in known || repository.getVersion(version.id) != null) continue
            val added = runCatching {
                val bytes = read(version)
                if (bytes == null || Hashing.sha256(bytes) != version.hash) return@runCatching false
                val path = backupStore.write(slot.id, bytes, version.timestampEpochMillis)
                try {
                    check(backupStore.read(path).contentEquals(bytes)) { "Copy not verified" }
                    repository.upsertVersion(version.copy(slotId = slot.id, backupPath = path))
                } catch (e: Exception) {
                    runCatching { backupStore.delete(path) }
                    throw e
                }
                true
            }.getOrDefault(false)
            report = if (added) report.copy(versions = report.versions + 1) else report.copy(failed = report.failed + 1)
        }
        return report
    }

    private suspend fun newSlot(game: Game, source: SaveSlot, others: List<SaveSlot>, active: Boolean): SaveSlot {
        val names = others.map { it.name }.toSet()
        val name = if (source.name !in names) {
            source.name
        } else {
            generateSequence(2) { it + 1 }.map { "${tr(source.name)} $it" }.first { it !in names }
        }
        // An id already used by a slot of another game must not steal it.
        val id = if (repository.getSlot(source.id) == null) source.id else UUID.randomUUID().toString()
        return SaveSlot(id = id, gameId = game.id, name = name, isActive = active)
    }

    private suspend fun versionsOf(slot: SaveSlot): List<SaveVersion> = repository.observeVersions(slot.id).first()

    private suspend fun addBank(entries: List<BankEntry>, before: Report): Report {
        val taken = bankRepository.observeEntries().first().map { it.box to it.slot }.toMutableSet()
        var report = before
        for (entry in entries) {
            if (bankRepository.get(entry.id) != null) continue
            val added = runCatching {
                val (box, slot) = (entry.box to entry.slot).takeIf { it !in taken } ?: bankRepository.firstFreePosition()
                bankRepository.upsert(entry.at(box, slot))
                taken += box to slot
            }.isSuccess
            report = if (added) report.copy(bank = report.bank + 1) else report.copy(failed = report.failed + 1)
        }
        return report
    }

    private fun BankEntry.at(box: Int, slot: Int) =
        BankEntry(id, box, slot, pkm, format, info, originGame, depositedAtEpochMillis)
}
