package com.savedex.core.data.save

import android.content.Context
import com.savedex.core.domain.SaveBackupStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Backups live under the app's private files directory — always writable,
 * never behind SAF, regardless of what storage access the user has granted
 * for real emulator save paths.
 */
class DefaultSaveBackupStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : SaveBackupStore {

    private val directory: BackupDirectory get() = BackupDirectory(File(context.filesDir, "save_backups"))

    override suspend fun write(slotId: String, bytes: ByteArray, timestampEpochMillis: Long): String =
        withContext(Dispatchers.IO) { directory.write(slotId, bytes, timestampEpochMillis) }

    override suspend fun read(backupPath: String): ByteArray? =
        withContext(Dispatchers.IO) { directory.read(backupPath) }

    override suspend fun delete(backupPath: String) {
        withContext(Dispatchers.IO) { directory.delete(backupPath) }
    }
}
