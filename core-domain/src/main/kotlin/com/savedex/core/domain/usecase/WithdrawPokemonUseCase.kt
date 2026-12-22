package com.savedex.core.domain.usecase

import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.EditResult
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSummaryStore
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.tr

/**
 * Moves a banked creature into the empty slot `to` of `gameId`.
 *
 * The bank entry is deleted only after the save was written and verified. If
 * that delete fails, the save is put back so the creature isn't duplicated.
 */
class WithdrawPokemonUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val saveEditor: SaveEditor,
    private val bankRepository: BankRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
    private val summaries: SaveSummaryStore? = null,
) {
    suspend operator fun invoke(bankEntryId: String, gameId: String, to: SlotRef): EditResult =
        writeLock.withLock { editOperation { withdraw(bankEntryId, gameId, to) } }

    private suspend fun withdraw(bankEntryId: String, gameId: String, to: SlotRef): EditResult {
        val entry = bankRepository.get(bankEntryId)
            ?: abort("EMPTY_SOURCE", tr("No se encontró la criatura en el banco."))
        val game = repository.getGame(gameId) ?: abort("IO", tr("No se encontró el juego."))
        val activeSlot = repository.getActiveSlot(gameId)
            ?: abort("INTERNAL", tr("El juego no tiene ningún slot activo."))
        val fresh = requireLiveSave(realSaveAccess, game.realPath)
        val filled = applyEdits(saveEditor, fresh, listOf(SaveEdit.Put(entry.pkm, entry.format, to)))
        if (filled.contentEquals(fresh)) abort("INTERNAL", tr("No se pudo colocar la criatura en el guardado."))
        safetyBackup(repository, backupStore, activeSlot.id, fresh, clock)

        val outcome = writeAndVerify(realSaveAccess, game.realPath, filled, fresh)
        if (outcome is WriteOutcome.Failed) {
            val warning = if (outcome.originalRestored) {
                ""
            } else {
                tr(" La criatura sigue en el banco: revisa la partida antes de volver a sacarla.")
            }
            abort(outcome.code, outcome.message + warning)
        }

        val deleteError = runCatching { bankRepository.delete(entry.id) }.exceptionOrNull()
        if (deleteError != null && runCatching { bankRepository.get(entry.id) != null }.getOrDefault(true)) {
            val undone = writeAndVerify(realSaveAccess, game.realPath, fresh, filled)
            if (undone is WriteOutcome.Success) {
                abort("IO", tr("No se pudo retirar la criatura del banco ({0}). Se ha deshecho el cambio.", deleteError.reason()))
            }
            abort("INTERNAL", tr("La criatura llegó a la partida, pero sigue también en el banco: {0}", deleteError.reason()))
        }

        refreshSummary(summaries, saveEditor, game.id, filled)
        return EditResult.Success(filled)
    }
}
