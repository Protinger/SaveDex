package com.savedex.core.domain.usecase

import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSlot

/** Renames an existing [SaveSlot] without touching its active state or version history. */
class RenameSaveSlotUseCase(
    private val repository: SaveRepository,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(slotId: String, name: String): SaveSlot {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "El nombre del slot no puede estar vacío." }
        // Locked: the slot is rewritten whole, so a concurrent switch must not be undone.
        return writeLock.withLock {
            val existing = checkNotNull(repository.getSlot(slotId)) { "No se encontró el slot de guardado." }
            val updated = existing.copy(name = trimmed)
            repository.upsertSlot(updated)
            updated
        }
    }
}
