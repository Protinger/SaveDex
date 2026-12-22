package com.savedex.core.domain.usecase

import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import java.util.concurrent.ConcurrentHashMap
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
    /** What a game's save looked like when its latest version was last checked against it, for the life of the process. */
    private data class Checked(val path: String, val stamp: String, val versionId: String)

    private val checked = ConcurrentHashMap<String, Checked>()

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
        // Before reading: a write that comes later leaves another mark and is seen next time.
        val stamp = realSaveAccess.stamp(game.realPath)
        val known = checked[gameId]
        if (stamp != null && known != null && known.stamp == stamp && known.path == game.realPath &&
            known.versionId == repository.latestVersion(slot.id)?.id
        ) {
            return false
        }
        val bytes = realSaveAccess.read(game.realPath) ?: return false
        // A file that changes between two reads is being written by the emulator right now.
        if (!realSaveAccess.read(game.realPath).contentEquals(bytes)) return false
        val version = backupBytesIfChanged(repository, backupStore, slot.id, bytes, clock)
        prune(slot.id)
        val latest = repository.latestVersion(slot.id)
        if (stamp != null && latest != null) {
            checked[gameId] = Checked(game.realPath, stamp, latest.id)
        } else {
            checked.remove(gameId)
        }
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
