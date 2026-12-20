package com.savedex.core.domain.usecase

import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

/**
 * Backs up the active slot of every game whose live save changed, then trims
 * old automatic versions. Deliberately has no access to the save editor, so a
 * background run never loads the native bridge.
 */
class AutoBackupUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    data class Report(val backedUp: Int, val failed: Int)

    suspend operator fun invoke(): Report {
        var backedUp = 0
        var failed = 0
        for (listed in repository.observeGames().first()) {
            currentCoroutineContext().ensureActive()
            // One lock per game, so the UI is never blocked for the whole run.
            writeLock.withLock {
                try {
                    if (backUp(listed.id)) backedUp++
                } catch (e: Exception) {
                    failed++
                }
                Unit
            }
        }
        return Report(backedUp, failed)
    }

    private suspend fun backUp(gameId: String): Boolean {
        val game = repository.getGame(gameId) ?: return false
        val slot = repository.getActiveSlot(gameId) ?: return false
        val bytes = realSaveAccess.read(game.realPath) ?: return false
        // A file that changes between two reads is being written by the emulator right now.
        if (!realSaveAccess.read(game.realPath).contentEquals(bytes)) return false
        val version = backupBytesIfChanged(repository, backupStore, slot.id, bytes, clock)
        prune(slot.id)
        return version != null
    }

    private suspend fun prune(slotId: String) {
        repository.observeVersions(slotId).first()
            .filter { it.automatic }
            .sortedByDescending { it.timestampEpochMillis }
            .drop(KEPT_AUTOMATIC_VERSIONS)
            .forEach { old ->
                repository.deleteVersion(old.id)
                runCatching { backupStore.delete(old.backupPath) }
            }
    }

    companion object {
        const val KEPT_AUTOMATIC_VERSIONS = 30
    }
}
