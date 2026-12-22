package com.savedex.core.domain.usecase

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.Game
import com.savedex.core.domain.Hashing
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveSummaryStore
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.tr

/**
 * Moves a creature from the live save of `fromGameId` to the first free box
 * slot of `toGameId`, optionally into another slot, which is activated as part
 * of the same operation. With the same game on both sides it moves between two
 * of its slots.
 *
 * Both sides are computed in memory before anything is written, both are backed
 * up, the destination is written and verified, and only then is the origin
 * cleared. If clearing fails the destination is reverted; if the origin can't
 * even be restored the destination keeps the creature.
 *
 * With `keepOriginal` the creature is copied: the origin is neither cleared,
 * backed up nor written, and the same slot of the same game is a valid
 * destination (the copy lands in its first free box slot).
 *
 * On success the returned bytes are the destination's.
 */
class TransferPokemonUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val saveEditor: SaveEditor,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
    private val summaries: SaveSummaryStore? = null,
) {
    suspend operator fun invoke(
        fromGameId: String,
        from: SlotRef,
        toGameId: String,
        toSlotId: String? = null,
        keepOriginal: Boolean = false,
    ): EditResult = writeLock.withLock {
        editOperation { transfer(fromGameId, from, toGameId, toSlotId, keepOriginal) }
    }

    /** The destination write, so it can be undone if the origin can't be cleared. */
    private class Destination(
        val game: Game,
        val previousActive: SaveSlot,
        val activated: Boolean,
        val before: ByteArray,
        val after: ByteArray,
    )

    private suspend fun transfer(
        fromGameId: String,
        from: SlotRef,
        toGameId: String,
        toSlotId: String?,
        keepOriginal: Boolean,
    ): EditResult {
        val fromGame = repository.getGame(fromGameId) ?: abort("IO", tr("No se encontró el juego de origen."))
        val fromSlot = repository.getActiveSlot(fromGameId)
            ?: abort("INTERNAL", tr("El juego de origen no tiene ningún slot activo."))
        val toGame = repository.getGame(toGameId) ?: abort("IO", tr("No se encontró el juego de destino."))
        val toActive = repository.getActiveSlot(toGameId)
            ?: abort("INTERNAL", tr("El juego de destino no tiene ningún slot activo."))
        val target = if (toSlotId == null) {
            toActive
        } else {
            repository.getSlot(toSlotId)?.takeIf { it.gameId == toGame.id }
                ?: abort("INTERNAL", tr("El slot de destino no pertenece a ese juego."))
        }

        val sameGame = fromGame.id == toGame.id
        val activate = target.id != toActive.id
        if (sameGame && !activate && !keepOriginal) {
            abort("UNSUPPORTED", tr("El origen y el destino son la misma partida. Elige otro slot u otro juego."))
        }
        if (!sameGame && RealPaths.identity(fromGame.realPath) == RealPaths.identity(toGame.realPath)) {
            abort("UNSUPPORTED", tr("Los dos juegos usan el mismo archivo de guardado. No se puede transferir."))
        }

        val originBytes = requireLiveSave(realSaveAccess, fromGame.realPath)
        val destLive = if (sameGame) originBytes else requireLiveSave(realSaveAccess, toGame.realPath)
        val baseBytes = if (activate) {
            val version = repository.latestVersion(target.id)
                ?: abort("UNSUPPORTED", tr("El slot de destino no tiene ninguna versión guardada todavía."))
            step("IO", tr("No se pudo abrir el slot de destino")) { readVerifiedBackup(backupStore, version) }
        } else {
            destLive
        }

        val exported = step("INTERNAL", tr("No se pudo exportar la criatura")) { saveEditor.export(originBytes, from) }
            ?: abort("EMPTY_SOURCE", tr("No hay ninguna criatura en ese hueco."))
        val cleared = if (keepOriginal) {
            null
        } else {
            applyEdits(saveEditor, originBytes, listOf(SaveEdit.Clear(from))).also {
                if (it.contentEquals(originBytes)) abort("INTERNAL", tr("No se pudo vaciar el hueco de origen."))
            }
        }
        val contents = step("INTERNAL", tr("No se pudo leer la partida de destino")) { saveEditor.inspect(baseBytes) }
            ?: abort("UNRECOGNISED", tr("No se reconoce la partida de destino."))
        val free = contents.boxes.firstNotNullOfOrNull { box ->
            val index = box.slots.indexOfFirst { it == null }
            if (index < 0) null else SlotRef(box.index, index)
        } ?: abort("OCCUPIED", tr("No hay ningún hueco libre en las cajas de destino."))
        val filled = applyEdits(saveEditor, baseBytes, listOf(SaveEdit.Put(exported.pkm, exported.format, free)))
        if (filled.contentEquals(baseBytes)) abort("INTERNAL", tr("No se pudo colocar la criatura en el destino."))

        if (cleared != null && !sameGame) safetyBackup(repository, backupStore, fromSlot.id, originBytes, clock)
        safetyBackup(repository, backupStore, toActive.id, destLive, clock)

        val written = writeAndVerify(realSaveAccess, toGame.realPath, filled, destLive)
        if (written is WriteOutcome.Failed) {
            abort(written.code, tr("{0} La criatura sigue en la partida de origen.", written.message))
        }
        val destination = Destination(toGame, toActive, activate, destLive, filled)
        if (activate) {
            try {
                repository.setActiveSlot(toGame.id, target.id)
            } catch (e: Exception) {
                abortAndRevert(destination, "IO", tr("No se pudo activar el slot de destino: {0}.", e.reason()))
            }
        }

        if (cleared == null) {
            // A copy leaves the origin exactly as it was.
        } else if (sameGame) {
            clearInactiveOrigin(fromSlot, cleared, destination)
        } else {
            val outcome = writeAndVerify(realSaveAccess, fromGame.realPath, cleared, originBytes)
            if (outcome is WriteOutcome.Failed) {
                if (outcome.originalRestored) abortAndRevert(destination, outcome.code, outcome.message)
                abort(
                    outcome.code,
                    tr("{0} La criatura está a salvo en el destino; revisa la partida de origen.", outcome.message),
                )
            }
            refreshSummary(summaries, saveEditor, fromGame.id, cleared)
        }
        refreshSummary(summaries, saveEditor, toGame.id, filled)
        return EditResult.Success(filled)
    }

    /** Between two slots of one game the origin is no longer live: its history gets the cleared save. */
    private suspend fun clearInactiveOrigin(origin: SaveSlot, cleared: ByteArray, destination: Destination) {
        try {
            val version = storeVersion(repository, backupStore, origin.id, cleared, clock, automatic = false)
            val latest = repository.latestVersion(origin.id)
            if (latest?.id != version.id || latest.hash != Hashing.sha256(cleared)) {
                repository.deleteVersion(version.id)
                error(tr("la versión vaciada no quedó registrada"))
            }
        } catch (e: Exception) {
            abortAndRevert(destination, "IO", tr("No se pudo vaciar el slot de origen: {0}.", e.reason()))
        }
    }

    private suspend fun abortAndRevert(destination: Destination, code: String, message: String): Nothing {
        val outcome = writeAndVerify(realSaveAccess, destination.game.realPath, destination.before, destination.after)
        if (outcome is WriteOutcome.Success) {
            if (destination.activated) {
                runCatching { repository.setActiveSlot(destination.game.id, destination.previousActive.id) }
            }
            abort(code, tr("{0} No se ha transferido nada.", message))
        }
        abort(code, tr("{0} No se pudo deshacer el destino: la criatura puede estar en las dos partidas.", message))
    }
}
