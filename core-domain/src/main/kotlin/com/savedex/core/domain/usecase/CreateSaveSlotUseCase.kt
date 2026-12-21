package com.savedex.core.domain.usecase

import com.savedex.core.domain.BlankSave
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSlot
import java.util.UUID

/**
 * Creates a new [SaveSlot] for a game, optionally seeded with a first version
 * copied from whatever's currently at `seedFromRealPath` — the emulator's real
 * save path. Pass `null` to start the slot empty.
 */
class CreateSaveSlotUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(
        gameId: String,
        name: String,
        seedFromRealPath: String? = null,
    ): SaveSlot = writeLock.withLock {
        // Read first: a failure here must not leave an empty slot behind.
        val seedBytes = seedFromRealPath?.let { realSaveAccess.read(it) }
        val slot = SaveSlot(id = UUID.randomUUID().toString(), gameId = gameId, name = name, isActive = false)
        repository.upsertSlot(slot)

        if (seedBytes != null && !BlankSave.isBlank(seedBytes)) {
            storeVersion(repository, backupStore, slot.id, seedBytes, clock, automatic = false)
        }

        slot
    }
}
