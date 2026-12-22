package com.savedex.core.domain.usecase

import com.savedex.core.domain.ArchivedGame
import com.savedex.core.domain.ArchivedSlot
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.LibraryArchive
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveVersion
import kotlinx.coroutines.flow.first

/** Lists everything SaveDex keeps, to be packed in one file. Reads records only. */
class SnapshotLibraryUseCase(
    private val repository: SaveRepository,
    private val bankRepository: BankRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** [automaticPerSlot] limits the automatic versions of each slot to its latest ones; the user's own always go. */
    suspend operator fun invoke(automaticPerSlot: Int = Int.MAX_VALUE): LibraryArchive = LibraryArchive(
        createdAtEpochMillis = clock(),
        games = repository.observeGames().first().map { game ->
            ArchivedGame(
                game,
                repository.observeSlots(game.id).first().map { slot ->
                    ArchivedSlot(slot, latest(repository.observeVersions(slot.id).first(), automaticPerSlot))
                },
            )
        },
        bank = bankRepository.observeEntries().first(),
    )

    private fun latest(versions: List<SaveVersion>, automatic: Int): List<SaveVersion> {
        val newestFirst = versions.sortedByDescending { it.timestampEpochMillis }
        val kept = newestFirst.filter { it.automatic }.take(automatic).map { it.id }.toSet()
        return newestFirst.filter { !it.automatic || it.id in kept }
    }
}
