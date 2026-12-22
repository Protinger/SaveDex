package com.savedex.core.domain.usecase

import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.EditResult
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.tr
import java.util.UUID

/**
 * Moves the creature at `from` in the live save of `gameId` into the bank.
 *
 * Loss-averse order: export, compute the cleared save, back up, store in the
 * bank and read it back, and only then clear the slot in the save. If the
 * clear fails and the save is intact, the bank entry is rolled back; if the
 * save could not be restored, the entry is kept so the creature can't be lost.
 *
 * With `keepOriginal` the creature is only copied to the bank: the save is
 * neither backed up nor written.
 */
class DepositPokemonUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val saveEditor: SaveEditor,
    private val bankRepository: BankRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
) {
    suspend operator fun invoke(gameId: String, from: SlotRef, keepOriginal: Boolean = false): EditResult =
        writeLock.withLock { editOperation { deposit(gameId, from, keepOriginal) } }

    private suspend fun deposit(gameId: String, from: SlotRef, keepOriginal: Boolean): EditResult {
        val game = repository.getGame(gameId) ?: abort("IO", tr("No se encontró el juego."))
        val activeSlot = repository.getActiveSlot(gameId)
            ?: abort("INTERNAL", tr("El juego no tiene ningún slot activo."))
        val fresh = requireLiveSave(realSaveAccess, game.realPath)
        val exported = step("INTERNAL", tr("No se pudo exportar la criatura")) { saveEditor.export(fresh, from) }
            ?: abort("EMPTY_SOURCE", tr("No hay ninguna criatura en ese hueco."))
        val cleared = if (keepOriginal) {
            null
        } else {
            applyEdits(saveEditor, fresh, listOf(SaveEdit.Clear(from))).also {
                if (it.contentEquals(fresh)) abort("INTERNAL", tr("No se pudo vaciar el hueco del guardado."))
            }
        }
        val (box, slot) = step("OUT_OF_RANGE", tr("No hay espacio en el banco")) { bankRepository.firstFreePosition() }
        if (cleared != null) safetyBackup(repository, backupStore, activeSlot.id, fresh, clock)

        val entry = BankEntry(
            id = UUID.randomUUID().toString(),
            box = box,
            slot = slot,
            pkm = exported.pkm,
            format = exported.format,
            info = exported.info,
            originGame = game.title,
            depositedAtEpochMillis = clock(),
        )
        val stored = runCatching {
            bankRepository.upsert(entry)
            bankRepository.get(entry.id)
        }.getOrNull()
        if (stored == null || !stored.pkm.contentEquals(exported.pkm) || stored.format != exported.format) {
            runCatching { bankRepository.delete(entry.id) }
            abort("IO", tr("No se pudo verificar la copia en el banco. No se ha modificado el guardado."))
        }
        if (cleared == null) return EditResult.Success(fresh)

        val outcome = writeAndVerify(realSaveAccess, game.realPath, cleared, fresh)
        if (outcome is WriteOutcome.Failed) {
            if (!outcome.originalRestored) {
                abort(outcome.code, tr("{0} La criatura se mantiene a salvo en el banco.", outcome.message))
            }
            val rolledBack = runCatching { bankRepository.delete(entry.id) }.isSuccess
            val warning = if (rolledBack) "" else tr(" Ha quedado una copia de la criatura en el banco.")
            abort(outcome.code, outcome.message + warning)
        }
        return EditResult.Success(cleared)
    }
}
