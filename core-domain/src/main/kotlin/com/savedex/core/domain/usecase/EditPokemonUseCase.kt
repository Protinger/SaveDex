package com.savedex.core.domain.usecase

import com.savedex.core.domain.AdvancedTools
import com.savedex.core.domain.EditResult
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSummaryStore
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.tr

/**
 * Changes the creature at `slot` of the live save of `gameId` to match `draft`, keeping everything the draft
 * leaves alone, and writes it over itself. Nothing is made legal on the way.
 *
 * Reads fresh bytes, backs them up in the active slot, writes the result and verifies it, putting the original
 * back on failure. A draft that changes nothing writes nothing.
 */
class EditPokemonUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val saveEditor: SaveEditor,
    private val advancedTools: AdvancedTools,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
    private val summaries: SaveSummaryStore? = null,
) {
    suspend operator fun invoke(gameId: String, slot: SlotRef, draft: PokemonDraft): EditResult =
        writeLock.withLock { editOperation { edit(gameId, slot, draft) } }

    private suspend fun edit(gameId: String, slot: SlotRef, draft: PokemonDraft): EditResult {
        val game = repository.getGame(gameId) ?: abort("IO", tr("No se encontró el juego."))
        val activeSlot = repository.getActiveSlot(gameId)
            ?: abort("INTERNAL", tr("El juego no tiene ningún slot activo."))
        val fresh = requireLiveSave(realSaveAccess, game.realPath)
        val modified = step("INTERNAL", tr("No se pudo preparar el cambio")) { advancedTools.modify(fresh, slot, draft) }
            ?: abort("INCOMPATIBLE", tr("No se puede aplicar ese cambio: el hueco está vacío o los datos no valen para este juego."))
        val edited = applyEdits(
            saveEditor,
            fresh,
            listOf(SaveEdit.Replace(modified.pokemon.pkm, modified.pokemon.format, slot)),
        )
        if (edited.contentEquals(fresh)) return EditResult.Success(fresh)

        safetyBackup(repository, backupStore, activeSlot.id, fresh, clock)
        val outcome = writeAndVerify(realSaveAccess, game.realPath, edited, fresh)
        if (outcome is WriteOutcome.Failed) abort(outcome.code, outcome.message)
        refreshSummary(summaries, saveEditor, game.id, edited)
        return EditResult.Success(edited)
    }
}
