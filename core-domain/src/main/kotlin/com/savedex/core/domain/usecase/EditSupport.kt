package com.savedex.core.domain.usecase

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSummaryStore
import com.savedex.core.domain.tr
import kotlinx.coroutines.CancellationException

// Shared by the operations that report an EditResult.

internal class EditAbort(val code: String, override val message: String) : Exception(message)

internal fun abort(code: String, message: String): Nothing = throw EditAbort(code, message)

internal suspend fun editOperation(block: suspend () -> EditResult): EditResult =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: EditAbort) {
        EditResult.Failure(e.code, e.message)
    } catch (e: Exception) {
        EditResult.Failure("INTERNAL", tr("Error inesperado: {0}", e.reason()))
    }

internal suspend fun <T> step(code: String, what: String, block: suspend () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: EditAbort) {
        throw e
    } catch (e: Exception) {
        abort(code, "$what: ${e.reason()}")
    }

internal suspend fun requireLiveSave(realSaveAccess: RealSaveAccess, realPath: String): ByteArray =
    step("IO", tr("No se pudo leer el archivo de guardado")) { realSaveAccess.read(realPath) }
        ?: abort("IO", tr("No se encontró el archivo de guardado."))

internal suspend fun applyEdits(saveEditor: SaveEditor, save: ByteArray, edits: List<SaveEdit>): ByteArray =
    when (val result = step("INTERNAL", tr("Error al editar el guardado")) { saveEditor.edit(save, edits) }) {
        is EditResult.Success -> result.save
        is EditResult.Failure -> abort(result.code, result.message)
    }

internal suspend fun safetyBackup(
    repository: SaveRepository,
    backupStore: SaveBackupStore,
    slotId: String,
    bytes: ByteArray,
    clock: () -> Long,
) {
    step("IO", tr("No se pudo crear la copia de seguridad previa; no se ha modificado nada")) {
        backupBytesIfChanged(repository, backupStore, slotId, bytes, clock)
    }
}

/** Keeps the library's cached data current. Never fails the operation that called it. */
internal suspend fun refreshSummary(
    summaries: SaveSummaryStore?,
    saveEditor: SaveEditor,
    gameId: String,
    save: ByteArray,
) {
    if (summaries == null) return
    runCatching { saveEditor.inspect(save)?.let { summaries.put(gameId, it) } }
}
