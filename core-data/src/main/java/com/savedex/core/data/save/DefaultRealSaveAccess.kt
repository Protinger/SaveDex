package com.savedex.core.data.save

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.tr
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads/writes the emulator's real save path, which is opaque to domain
 * code: a plain filesystem path when the app has full storage access, or a
 * `content://` SAF document URI when it only has a granted tree. Both are
 * plain local I/O — neither touches the network.
 */
class DefaultRealSaveAccess @Inject constructor(
    @ApplicationContext private val context: Context,
) : RealSaveAccess {

    override suspend fun read(path: String): ByteArray? = withContext(Dispatchers.IO) {
        when {
            path.isBlank() -> null
            path.startsWith(CONTENT_PREFIX) -> readDocument(path.toUri())
            else -> PlainSaveFiles.read(File(path))
        }
    }

    override suspend fun stamp(path: String): String? = withContext(Dispatchers.IO) {
        val file = File(RealPaths.plainPath(path) ?: path)
        val modified = file.lastModified()
        // Memory cards keep times two seconds at a time, so a fresh one proves nothing yet.
        if (modified <= 0L || System.currentTimeMillis() - modified < SETTLED_MILLIS) null else "$modified:${file.length()}"
    }

    override suspend fun write(path: String, bytes: ByteArray) {
        withContext(Dispatchers.IO) {
            when {
                path.isBlank() -> throw IOException(tr("Este juego no tiene ninguna ruta de guardado."))
                path.startsWith(CONTENT_PREFIX) -> writeDocument(path.toUri(), bytes)
                else -> PlainSaveFiles.write(File(path), bytes)
            }
        }
    }

    private fun readDocument(uri: Uri): ByteArray? =
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException(tr("No se pudo abrir el archivo de guardado."))
            stream.use { PlainSaveFiles.readLimited(it) }
        } catch (e: FileNotFoundException) {
            if (DocumentFile.fromSingleUri(context, uri)?.exists() == true) throw e
            null
        } catch (e: SecurityException) {
            throw IOException(tr("No hay permiso para leer este guardado. Vuelve a importarlo."), e)
        }

    private fun writeDocument(uri: Uri, bytes: ByteArray) {
        try {
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw IOException(tr("No se pudo abrir el guardado para escribir."))
            stream.use {
                it.write(bytes)
                it.flush()
                // Not every provider hands out a syncable descriptor; the caller re-reads anyway.
                if (it is FileOutputStream) runCatching { it.fd.sync() }
            }
        } catch (e: SecurityException) {
            throw IOException(tr("No hay permiso para escribir este guardado (solo se puede leer)."), e)
        } catch (e: IllegalArgumentException) {
            throw IOException(tr("Este proveedor de archivos no permite escribir el guardado."), e)
        } catch (e: UnsupportedOperationException) {
            throw IOException(tr("Este proveedor de archivos no permite escribir el guardado."), e)
        }
    }

    private companion object {
        const val SETTLED_MILLIS = 5_000L
        const val CONTENT_PREFIX = "content://"
    }
}
