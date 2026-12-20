package com.savedex.core.domain.usecase

import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import kotlinx.coroutines.flow.first

/**
 * Removes SaveDex's records for `gameId` (slots, versions, cached summary) and
 * its backup copies. Never modifies or deletes the emulator's real save file.
 */
class DeleteGameUseCase(
    private val repository: SaveRepository,
    private val backupStore: SaveBackupStore,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(gameId: String) {
        writeLock.withLock {
            val backupPaths = repository.observeSlots(gameId).first().flatMap { slot ->
                repository.observeVersions(slot.id).first().map { it.backupPath }
            }
            // Records first: a leftover file is harmless, a record without its file is not.
            repository.deleteGame(gameId)
            backupPaths.forEach { runCatching { backupStore.delete(it) } }
        }
    }
}
