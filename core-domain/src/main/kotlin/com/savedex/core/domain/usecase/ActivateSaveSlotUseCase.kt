package com.savedex.core.domain.usecase

import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository

/**
 * Switches the active `SaveSlot` for a game to `targetSlotId`, writing its
 * latest version into the emulator's real save path.
 *
 * Refuses a slot with no version yet, so SaveDex never pretends the emulator's
 * current file belongs to an empty slot.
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
                "No se encontró el slot de guardado."
            }
            require(targetSlot.gameId == gameId) { "El slot indicado no pertenece a este juego." }

            // Refuse empty slots before touching the real file or active flag.
            val targetVersion = checkNotNull(repository.latestVersion(targetSlotId)) {
                "Este slot no tiene ninguna versión guardada todavía. Crea una copia de seguridad " +
                    "o importa una partida antes de activarlo."
            }

            val originalBytes = realSaveAccess.read(realPath)
            val previousActive = repository.getActiveSlot(gameId)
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
}
