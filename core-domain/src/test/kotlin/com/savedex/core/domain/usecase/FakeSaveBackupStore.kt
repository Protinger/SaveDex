package com.savedex.core.domain.usecase

import com.savedex.core.domain.SaveBackupStore
import java.io.IOException

/** In-memory stand-in for the backup file store — no filesystem involved. */
class FakeSaveBackupStore : SaveBackupStore {
    private val backups = mutableMapOf<String, ByteArray>()
    private var counter = 0

    var failWrites = false

    val paths: Set<String> get() = backups.keys.toSet()

    fun damage(path: String) {
        backups[path] = byteArrayOf(0x55)
    }

    override suspend fun write(slotId: String, bytes: ByteArray, timestampEpochMillis: Long): String {
        if (failWrites) throw IOException("no space")
        val path = "backup/$slotId/${timestampEpochMillis}_${counter++}"
        backups[path] = bytes.copyOf()
        return path
    }

    override suspend fun read(backupPath: String): ByteArray? = backups[backupPath]?.copyOf()

    override suspend fun delete(backupPath: String) {
        backups.remove(backupPath)
    }
}
