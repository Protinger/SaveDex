package com.savedex.core.domain.usecase

import com.savedex.core.domain.BlankSave
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveVersion
import com.savedex.core.domain.tr

/** Manually snapshots whatever's currently at `realPath` as a new [SaveVersion] of `slotId`. Never pruned. */
class BackupSaveUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(slotId: String, realPath: String): SaveVersion =
        writeLock.withLock {
            val bytes = checkNotNull(realSaveAccess.read(realPath)) {
                tr("No se encontró ningún archivo de guardado en {0}", realPath)
            }
            check(!BlankSave.isBlank(bytes)) {
                tr("El archivo de guardado está vacío (partida nueva sin guardar todavía); no se ha copiado.")
            }
            storeVersion(repository, backupStore, slotId, bytes, clock, automatic = false)
        }
}
