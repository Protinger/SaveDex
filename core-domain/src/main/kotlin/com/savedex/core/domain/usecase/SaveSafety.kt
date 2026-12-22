package com.savedex.core.domain.usecase

import com.savedex.core.domain.BlankSave
import com.savedex.core.domain.Hashing
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveVersion
import com.savedex.core.domain.tr
import java.io.IOException
import java.util.UUID

/** Thrown by Unit-returning save operations when post-write verification fails. */
class SaveVerificationException(
    val code: String = "VERIFY_FAILED",
    message: String,
    val originalRestored: Boolean,
    cause: Throwable? = null,
) : IOException(message, cause)

internal fun Throwable.reason(): String = message ?: this::class.simpleName ?: tr("error desconocido")

/**
 * Stores [bytes] as a new version of [slotId] and checks the copy can be read
 * back. Timestamps are kept strictly increasing per slot, so "latest" stays
 * the last one stored even if the device clock moves backwards.
 */
internal suspend fun storeVersion(
    repository: SaveRepository,
    backupStore: SaveBackupStore,
    slotId: String,
    bytes: ByteArray,
    clock: () -> Long,
    automatic: Boolean,
): SaveVersion {
    val latest = repository.latestVersion(slotId)
    val now = clock()
    val timestamp = if (latest == null) now else maxOf(now, latest.timestampEpochMillis + 1)
    val hash = Hashing.sha256(bytes)
    val backupPath = backupStore.write(slotId, bytes, timestamp)
    try {
        val stored = backupStore.read(backupPath)
        if (stored == null || Hashing.sha256(stored) != hash) {
            throw IOException(tr("La copia de seguridad no se pudo verificar."))
        }
        val version = SaveVersion(
            id = UUID.randomUUID().toString(),
            slotId = slotId,
            timestampEpochMillis = timestamp,
            hash = hash,
            backupPath = backupPath,
            automatic = automatic,
        )
        repository.upsertVersion(version)
        return version
    } catch (e: Exception) {
        runCatching { backupStore.delete(backupPath) }
        throw e
    }
}

/**
 * Makes sure [bytes] is preserved in [slotId]. Skipped (returns null) when the
 * slot's latest version already holds exactly those bytes and its copy is
 * intact, or when there is nothing to preserve (empty or blank file, see [BlankSave]).
 */
internal suspend fun backupBytesIfChanged(
    repository: SaveRepository,
    backupStore: SaveBackupStore,
    slotId: String,
    bytes: ByteArray,
    clock: () -> Long,
): SaveVersion? {
    if (BlankSave.isBlank(bytes)) return null
    val hash = Hashing.sha256(bytes)
    val latest = repository.latestVersion(slotId)
    if (latest != null && latest.hash == hash) {
        val stored = backupStore.read(latest.backupPath)
        if (stored != null && Hashing.sha256(stored) == hash) return null
    }
    return storeVersion(repository, backupStore, slotId, bytes, clock, automatic = true)
}

/** Bytes of [version], refusing a missing or altered backup file. */
internal suspend fun readVerifiedBackup(backupStore: SaveBackupStore, version: SaveVersion): ByteArray {
    val bytes = checkNotNull(backupStore.read(version.backupPath)) {
        tr("Falta el archivo de copia de seguridad de esta versión. No se ha modificado el guardado real.")
    }
    check(Hashing.sha256(bytes) == version.hash) {
        tr("La copia de seguridad está dañada (el hash no coincide). No se ha modificado el guardado real.")
    }
    return bytes
}
