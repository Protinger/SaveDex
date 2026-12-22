package com.savedex.core.data.save

import com.savedex.core.domain.tr
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Plain-file save I/O, free of Android types so it can be tested on the JVM. */
internal object PlainSaveFiles {

    /** Far above any real save; stops a wrongly picked video from exhausting memory. */
    const val MAX_BYTES = 64 * 1024 * 1024

    fun read(file: File): ByteArray? {
        if (!file.exists()) return null
        if (!file.isFile) throw IOException(tr("La ruta del guardado no es un archivo."))
        return file.inputStream().use { readLimited(it) }
    }

    fun readLimited(stream: InputStream, limit: Int = MAX_BYTES): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            if (output.size() + count > limit) {
                throw IOException(tr("El archivo es demasiado grande para ser un guardado."))
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    /**
     * Writes a temporary file next to [file], syncs it and renames it over the
     * original, so a crash leaves either the old or the new save. Where that
     * isn't possible, overwrites in place keeping the original in memory.
     */
    fun write(
        file: File,
        bytes: ByteArray,
        replace: (File, File) -> Unit = { source, target -> atomicReplace(source, target) },
    ) {
        val target = file.canonicalFile
        val parent = target.parentFile ?: throw IOException(tr("Ruta de guardado no válida."))
        if (!parent.isDirectory && !parent.mkdirs()) {
            throw IOException(tr("No se pudo acceder a la carpeta del guardado."))
        }
        if (!writeThroughTemporary(target, parent, bytes, replace)) writeInPlace(target, bytes)
    }

    private fun writeThroughTemporary(
        target: File,
        parent: File,
        bytes: ByteArray,
        replace: (File, File) -> Unit,
    ): Boolean {
        var temporary: File? = null
        return try {
            val created = File.createTempFile(".savedex-", ".tmp", parent)
            temporary = created
            writeSynced(created, bytes)
            replace(created, target)
            true
        } catch (e: IOException) {
            false
        } catch (e: UnsupportedOperationException) {
            false
        } catch (e: SecurityException) {
            false
        } finally {
            temporary?.delete()
        }
    }

    private fun writeInPlace(target: File, bytes: ByteArray) {
        val original = if (target.isFile) target.readBytes() else null
        try {
            writeSynced(target, bytes)
        } catch (e: IOException) {
            if (original != null) runCatching { writeSynced(target, original) }
            throw e
        }
    }

    private fun writeSynced(file: File, bytes: ByteArray) {
        FileOutputStream(file).use { stream ->
            stream.write(bytes)
            stream.flush()
            stream.fd.sync()
        }
    }

    private fun atomicReplace(source: File, target: File) {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }
}
