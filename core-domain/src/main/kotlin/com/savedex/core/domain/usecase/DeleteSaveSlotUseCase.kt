package com.savedex.core.domain.usecase

import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.tr
import kotlinx.coroutines.flow.first

/**
 * Removes one [com.savedex.core.domain.SaveSlot] with all its versions and their backup files.
 * The active slot cannot be removed: its latest state is what the emulator is playing, so the
 * user must switch to another slot first. Never touches the emulator's real save file.
 */
class DeleteSaveSlotUseCase(
    private val repository: SaveRepository,
    private val backupStore: SaveBackupStore,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(slotId: String) {
        writeLock.withLock {
            val slot = checkNotNull(repository.getSlot(slotId)) { tr("No se encontró la partida.") }
            check(!slot.isActive) {
                tr("No puedes borrar la partida activa. Activa otra partida primero y vuelve a intentarlo.")
            }
            val versions = repository.observeVersions(slotId).first()
            // Versions first, then the slot; backup files last (a leftover file is harmless).
            versions.forEach { repository.deleteVersion(it.id) }
            repository.deleteSlot(slotId)
            versions.forEach { runCatching { backupStore.delete(it.backupPath) } }
        }
    }
}
