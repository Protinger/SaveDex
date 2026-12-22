package com.savedex.core.data.archive

import android.content.Context
import android.net.Uri
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.tr
import com.savedex.core.domain.usecase.ImportLibraryUseCase
import com.savedex.core.domain.usecase.SnapshotLibraryUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Packs the library in one ZIP, takes it to wherever the user picked, and brings one back. */
@Singleton
class LibraryFiles @Inject constructor(
    @ApplicationContext private val context: Context,
    private val snapshot: SnapshotLibraryUseCase,
    private val importLibrary: ImportLibraryUseCase,
    private val backupStore: SaveBackupStore,
) {
    class Built(val file: File, val versions: Int, val skipped: Int)

    fun suggestedName(): String = "SaveDex ${SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())}.zip"

    /** Everything, in a new file ready to be copied or shared. The previous one is deleted. */
    suspend fun build(): Built = withContext(Dispatchers.IO) {
        val archive = snapshot()
        if (archive.games.isEmpty() && archive.bank.isEmpty()) {
            throw IOException(tr("Todavía no hay nada que guardar. Añade antes alguna partida."))
        }
        val folder = File(context.cacheDir, EXPORTS).apply {
            deleteRecursively()
            mkdirs()
        }
        val file = File(folder, suggestedName())
        val skipped = ArchiveFile.write(archive, file) { backupStore.read(it.backupPath) }
        Built(file, archive.versionCount - skipped, skipped)
    }

    /** Copies [file] over [target] and reads it back. Returns false when the target took it but cannot be checked yet. */
    suspend fun copy(file: File, target: Uri): Boolean = withContext(Dispatchers.IO) {
        val written = openForWriting(target).use { out -> file.inputStream().use { it.hashInto(out) } }
        val stored = runCatching { context.contentResolver.openInputStream(target)?.use { it.hashInto(null) } }.getOrNull()
        stored.contentEquals(written)
    }

    /** Not every provider accepts truncating modes; one that ignores the old length is caught when reading back. */
    private fun openForWriting(target: Uri): OutputStream {
        var refused: Exception? = null
        for (mode in listOf("wt", "rwt", "w")) {
            try {
                context.contentResolver.openOutputStream(target, mode)?.let { return it }
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                refused = refused ?: e
            }
        }
        throw refused ?: IOException("No stream for the target")
    }

    /** Brings [source] to the device and opens it. The caller closes it. */
    suspend fun open(source: Uri): ArchiveReader = withContext(Dispatchers.IO) {
        val local = File(context.cacheDir, "import.zip")
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("No stream for the source")
        input.use { from -> local.outputStream().use { from.copyTo(it) } }
        try {
            ArchiveReader(local)
        } finally {
            // An open file outlives its name, so nothing is left behind whatever happens next.
            local.delete()
        }
    }

    suspend fun import(reader: ArchiveReader): ImportLibraryUseCase.Report = withContext(Dispatchers.IO) {
        importLibrary(reader.archive) { reader.read(it) }
    }

    private fun InputStream.hashInto(out: OutputStream?): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return digest.digest()
            digest.update(buffer, 0, count)
            out?.write(buffer, 0, count)
        }
    }

    companion object {
        /** Shared through the app's FileProvider. */
        const val EXPORTS = "exports"
    }
}
