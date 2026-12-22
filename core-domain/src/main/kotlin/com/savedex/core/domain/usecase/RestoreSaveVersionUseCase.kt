package com.savedex.core.domain.usecase

import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.tr

/**
 * Overwrites `realPath` with the exact bytes backed up for `versionId`.
 *
 * The backup's hash is verified before touching the real file, whatever is
 * there now is preserved in the active slot, and the write is verified. The
 * slot the version belongs to becomes the active one, because the live file
 * now holds its data.
 */
class RestoreSaveVersionUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(versionId: String, realPath: String) {
        writeLock.withLock {
            val version = checkNotNull(repository.getVersion(versionId)) {
                tr("No se encontró la versión de guardado.")
            }
            val targetBytes = readVerifiedBackup(backupStore, version)

            val slot = repository.getSlot(version.slotId)
            val active = slot?.let { repository.getActiveSlot(it.gameId) }

            val originalBytes = realSaveAccess.read(realPath)
            if (originalBytes != null) {
                val backupSlotId = active?.id ?: version.slotId
                backupBytesIfChanged(repository, backupStore, backupSlotId, originalBytes, clock)
            }

            writeAndVerify(realSaveAccess, realPath, targetBytes, originalBytes).throwIfFailed()

            if (slot != null && active?.id != slot.id) {
                try {
                    repository.setActiveSlot(slot.gameId, slot.id)
                } catch (e: Exception) {
                    restoreOriginal(realSaveAccess, realPath, originalBytes)
                    throw e
                }
            }
        }
    }
}
