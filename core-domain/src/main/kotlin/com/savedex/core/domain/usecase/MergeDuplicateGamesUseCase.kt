package com.savedex.core.domain.usecase

import com.savedex.core.domain.Game
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveRepository
import kotlinx.coroutines.flow.first

/**
 * One file registered twice, once through a picked folder and once by its plain path, becomes one game again.
 * The entry with more history stays and receives the slots and versions of the others: no backup is lost and no
 * emulator file is touched.
 */
class MergeDuplicateGamesUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    /** Returns the ids that disappeared, each with the id of the game that took its place. */
    suspend operator fun invoke(): Map<String, String> {
        if (duplicates().isEmpty()) return emptyMap()
        return writeLock.withLock {
            val replaced = mutableMapOf<String, String>()
            for (copies in duplicates()) {
                val history = copies.associateWith { slotCount(it) to versionCount(it) }
                val keeper = copies.maxWith(compareBy({ history.getValue(it).first }, { history.getValue(it).second }))
                (copies - keeper).forEach { copy ->
                    absorb(keeper, copy)
                    repository.deleteGame(copy.id)
                    replaced[copy.id] = keeper.id
                }
                // The plain path is quicker and does not depend on the folder staying linked.
                val plain = copies.map { it.realPath }.firstOrNull { !it.startsWith("content://") && isReadable(it) }
                if (plain != null && plain != keeper.realPath) repository.upsertGame(keeper.copy(realPath = plain))
            }
            replaced
        }
    }

    private suspend fun duplicates(): List<List<Game>> = repository.observeGames().first()
        .filter { it.realPath.isNotBlank() }
        .groupBy { RealPaths.identity(it.realPath) }
        .values.filter { it.size > 1 }

    private suspend fun absorb(keeper: Game, copy: Game) {
        val active = repository.getActiveSlot(keeper.id)
        repository.observeSlots(copy.id).first().forEach { slot ->
            if (slot.isActive && active != null) {
                // Both active slots are the history of the very same file.
                repository.observeVersions(slot.id).first().forEach { repository.upsertVersion(it.copy(slotId = active.id)) }
            } else {
                repository.upsertSlot(slot.copy(gameId = keeper.id))
            }
        }
    }

    private suspend fun slotCount(game: Game): Int = repository.observeSlots(game.id).first().size

    private suspend fun versionCount(game: Game): Int =
        repository.observeSlots(game.id).first().sumOf { repository.observeVersions(it.id).first().size }

    private suspend fun isReadable(path: String): Boolean =
        runCatching { realSaveAccess.read(path) != null }.getOrDefault(false)
}
