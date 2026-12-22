package com.savedex.core.domain.usecase

import com.savedex.core.domain.Hashing
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.tr
import java.io.IOException

internal sealed interface WriteOutcome {
    data object Success : WriteOutcome

    /** [originalRestored] means the file is as it was before this write was attempted. */
    data class Failed(
        val code: String,
        val message: String,
        val originalRestored: Boolean,
        val cause: Throwable? = null,
    ) : WriteOutcome
}

internal fun WriteOutcome.throwIfFailed() {
    if (this !is WriteOutcome.Failed) return
    if (code == "VERIFY_FAILED") {
        throw SaveVerificationException(code, message, originalRestored, cause)
    }
    throw IOException(message, cause)
}

/**
 * Writes [newBytes] to [realPath], re-reads it and compares SHA-256 hashes.
 * Nothing is written if the file no longer holds [originalBytes] (the emulator
 * saved in the meantime, so those newer bytes are not backed up yet). On a
 * write error or mismatch the original bytes are put back.
 *
 * Must run inside [SaveWriteLock.withLock], which also shields it from cancellation.
 */
internal suspend fun writeAndVerify(
    realSaveAccess: RealSaveAccess,
    realPath: String,
    newBytes: ByteArray,
    originalBytes: ByteArray?,
): WriteOutcome {
    val current = try {
        realSaveAccess.read(realPath)
    } catch (e: Exception) {
        return WriteOutcome.Failed(
            code = "IO",
            message = tr("No se pudo leer el guardado antes de escribir: {0}. No se ha modificado.", e.reason()),
            originalRestored = true,
            cause = e,
        )
    }
    if (!current.contentEquals(originalBytes)) {
        return WriteOutcome.Failed(
            code = "IO",
            message = tr("El guardado cambió mientras se procesaba (¿está abierto el emulador?). " +
                "No se ha modificado; vuelve a intentarlo."),
            originalRestored = true,
        )
    }

    try {
        realSaveAccess.write(realPath, newBytes)
    } catch (e: Exception) {
        val restored = restoreOriginal(realSaveAccess, realPath, originalBytes)
        return WriteOutcome.Failed(
            code = "IO",
            message = tr("No se pudo escribir el archivo de guardado: {0}. ", e.reason()) +
                rollbackMessage(originalBytes != null, restored),
            originalRestored = restored,
            cause = e,
        )
    }

    val expectedHash = Hashing.sha256(newBytes)
    val readBack = try {
        realSaveAccess.read(realPath)
    } catch (e: Exception) {
        null
    }
    if (readBack == null || Hashing.sha256(readBack) != expectedHash) {
        val restored = restoreOriginal(realSaveAccess, realPath, originalBytes)
        return WriteOutcome.Failed(
            code = "VERIFY_FAILED",
            message = tr("La verificación de integridad tras escribir falló. ") +
                rollbackMessage(originalBytes != null, restored),
            originalRestored = restored,
        )
    }

    return WriteOutcome.Success
}

internal suspend fun restoreOriginal(
    realSaveAccess: RealSaveAccess,
    realPath: String,
    originalBytes: ByteArray?,
): Boolean {
    if (originalBytes == null) return true
    suspend fun matches(): Boolean =
        runCatching { realSaveAccess.read(realPath)?.contentEquals(originalBytes) == true }.getOrDefault(false)
    if (matches()) return true
    runCatching { realSaveAccess.write(realPath, originalBytes) }
    return matches()
}

private fun rollbackMessage(hadOriginal: Boolean, restored: Boolean): String = when {
    !hadOriginal -> tr("No había archivo previo que restaurar.")
    restored -> tr("El archivo original está intacto.")
    else -> tr("No se pudo restaurar el archivo original automáticamente, pero la copia previa está a salvo en SaveDex.")
}
