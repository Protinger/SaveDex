package com.savedex.core.domain.usecase

import com.savedex.core.domain.BlankSave
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.msg
import com.savedex.core.domain.tr
import java.util.UUID

/**
 * Switches the active `SaveSlot` for a game to `targetSlotId`, writing its
 * latest version into the emulator's real save path.
 *
 * A slot with no version yet is a "Nueva partida": the real file is replaced by a
 * blank one (see [BlankSave]) so the game offers to start from scratch, and the
 * first real in-game save becomes the slot's first version through the next
 * backup. A blank file is never stored as a version.
 *
 * Whatever is at the real path is first preserved in the currently active slot.
 * The write is verified; on failure the original bytes are put back and the
 * active slot stays unchanged. Activating the slot that is already active only
 * backs it up: writing its last version would undo progress made since.
 */
class ActivateSaveSlotUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(gameId: String, targetSlotId: String, realPath: String) {
        writeLock.withLock {
            val targetSlot = checkNotNull(repository.getSlot(targetSlotId)) {
                tr("No se encontró el slot de guardado.")
            }
            require(targetSlot.gameId == gameId) { tr("El slot indicado no pertenece a este juego.") }

            val targetVersion = repository.latestVersion(targetSlotId)
            val originalBytes = realSaveAccess.read(realPath)
            val previousActive = repository.getActiveSlot(gameId)
            if (targetVersion == null) {
                startNewGame(gameId, targetSlotId, realPath, originalBytes, previousActive)
                return@withLock
            }
            if (previousActive?.id == targetSlotId && originalBytes != null && originalBytes.isNotEmpty()) {
                backupBytesIfChanged(repository, backupStore, targetSlotId, originalBytes, clock)
            } else {
                val targetBytes = readVerifiedBackup(backupStore, targetVersion)
                if (originalBytes != null) {
                    val backupSlotId = previousActive?.id ?: targetSlotId
                    backupBytesIfChanged(repository, backupStore, backupSlotId, originalBytes, clock)
                }
                writeAndVerify(realSaveAccess, realPath, targetBytes, originalBytes).throwIfFailed()
                try {
                    repository.setActiveSlot(gameId, targetSlotId)
                } catch (e: Exception) {
                    restoreOriginal(realSaveAccess, realPath, originalBytes)
                    throw e
                }
            }
        }
    }

    /** Gives an empty slot a blank real file, after preserving whatever is there in the slot that was active. */
    private suspend fun startNewGame(
        gameId: String,
        targetSlotId: String,
        realPath: String,
        originalBytes: ByteArray?,
        previousActive: SaveSlot?,
    ) {
        if (previousActive?.id == targetSlotId) {
            // Already active: keep whatever the game wrote, never wipe it.
            if (originalBytes != null) {
                backupBytesIfChanged(repository, backupStore, targetSlotId, originalBytes, clock)
            }
            return
        }
        val generation = repository.getGame(gameId)?.generation ?: 0
        if (originalBytes != null && !BlankSave.isBlank(originalBytes)) {
            val keeper = previousActive ?: SaveSlot(
                id = UUID.randomUUID().toString(),
                gameId = gameId,
                name = msg("Partida anterior"),
                isActive = false,
            ).also { repository.upsertSlot(it) }
            backupBytesIfChanged(repository, backupStore, keeper.id, originalBytes, clock)
        }
        val blank = BlankSave.create(originalBytes, generation)
        writeAndVerify(realSaveAccess, realPath, blank, originalBytes).throwIfFailed()
        try {
            repository.setActiveSlot(gameId, targetSlotId)
        } catch (e: Exception) {
            restoreOriginal(realSaveAccess, realPath, originalBytes)
            throw e
        }
    }
}
