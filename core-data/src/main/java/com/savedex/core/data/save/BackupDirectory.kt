package com.savedex.core.data.save

import java.io.File
import java.util.UUID

/** Backup files under one private [root], one folder per slot. */
internal class BackupDirectory(private val root: File) {

    fun write(slotId: String, bytes: ByteArray, timestampEpochMillis: Long): String {
        val file = File(File(root, slotId), "${timestampEpochMillis}_${UUID.randomUUID()}.sav")
        PlainSaveFiles.write(file, bytes)
        return file.absolutePath
    }

    fun read(backupPath: String): ByteArray? = PlainSaveFiles.read(File(backupPath))

    fun delete(backupPath: String) {
        val base = root.canonicalFile
        val file = File(backupPath).canonicalFile
        // Anything outside the backup folder (above all an emulator's save) is left alone.
        if (!file.path.startsWith(base.path + File.separator)) return
        file.delete()
        val folder = file.parentFile ?: return
        if (folder != base && folder.list()?.isEmpty() == true) folder.delete()
    }
}
