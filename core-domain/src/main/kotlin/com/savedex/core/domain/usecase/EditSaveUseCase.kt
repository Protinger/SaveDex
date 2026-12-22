package com.savedex.core.domain.usecase

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.tr

/**
 * Applies `edits` to the live save of `gameId`: reads fresh bytes, preserves
 * them in the active slot, writes the result and verifies it, putting the
 * original back on failure.
 */
class EditSaveUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val saveEditor: SaveEditor,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(gameId: String, edits: List<SaveEdit>): EditResult =
        writeLock.withLock {
            editOperation {
                val game = repository.getGame(gameId) ?: abort("IO", tr("No se encontró el juego."))
                val activeSlot = repository.getActiveSlot(gameId)
                    ?: abort("INTERNAL", tr("El juego no tiene ningún slot activo."))
                val fresh = requireLiveSave(realSaveAccess, game.realPath)
                val edited = if (edits.isEmpty()) fresh else applyEdits(saveEditor, fresh, edits)
                if (!edited.contentEquals(fresh)) {
                    safetyBackup(repository, backupStore, activeSlot.id, fresh, clock)
                    val outcome = writeAndVerify(realSaveAccess, game.realPath, edited, fresh)
                    if (outcome is WriteOutcome.Failed) abort(outcome.code, outcome.message)
                }
                EditResult.Success(edited)
            }
        }
}
