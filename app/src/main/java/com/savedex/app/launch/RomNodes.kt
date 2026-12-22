package com.savedex.app.launch

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.zip.ZipInputStream

private const val ZIP_ROM_BYTES = 0x200

/** Plain files, with full storage access. */
internal class FileNode(private val file: File, override val location: String = "") : RomNode {
    override val name: String get() = file.name
    override val isFolder: Boolean get() = file.isDirectory
    override val sizeBytes: Long get() = file.length()
    override val ref: RomRef get() = RomRef(path = file.path)

    override fun children(): List<RomNode> =
        file.listFiles().orEmpty().map { FileNode(it, if (location.isEmpty()) it.name else "$location/${it.name}") }

    override fun <T> withBytes(block: (ByteWindow) -> T): T? = runCatching {
        RandomAccessFile(file, "r").use { open ->
            block { offset, length ->
                open.seek(offset)
                ByteArray(length).let { it.copyOf(open.read(it).coerceAtLeast(0)) }
            }
        }
    }.getOrNull()

    override fun firstRomInZip(): Pair<String, ByteArray>? = runCatching { firstRom(FileInputStream(file)) }.getOrNull()
}

/** Documents of a folder the user picked. */
internal class DocumentNode private constructor(
    private val context: Context,
    private val tree: Uri,
    private val documentId: String,
    override val name: String,
    override val isFolder: Boolean,
    override val sizeBytes: Long,
    override val location: String,
) : RomNode {
    private val uri: Uri get() = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
    override val ref: RomRef get() = RomRef(documentUri = uri.toString())

    override fun children(): List<RomNode> = runCatching {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        val list = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
        context.contentResolver.query(list, columns, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val child = cursor.getString(1) ?: continue
                    add(
                        DocumentNode(
                            context, tree, cursor.getString(0), child,
                            isFolder = cursor.getString(2) == Document.MIME_TYPE_DIR,
                            sizeBytes = cursor.getLong(3),
                            location = "$location/$child",
                        ),
                    )
                }
            }
        }
    }.getOrNull().orEmpty()

    override fun <T> withBytes(block: (ByteWindow) -> T): T? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { stream ->
                block { offset, length ->
                    stream.channel.position(offset)
                    ByteArray(length).let { it.copyOf(stream.read(it).coerceAtLeast(0)) }
                }
            }
        }
    }.getOrNull()

    override fun firstRomInZip(): Pair<String, ByteArray>? =
        runCatching { context.contentResolver.openInputStream(uri)?.let(::firstRom) }.getOrNull()

    companion object {
        fun root(context: Context, tree: Uri): DocumentNode? = runCatching {
            val id = DocumentsContract.getTreeDocumentId(tree)
            DocumentNode(context, tree, id, "", isFolder = true, sizeBytes = 0, location = id.substringAfter(':'))
        }.getOrNull()
    }
}

private fun firstRom(stream: InputStream): Pair<String, ByteArray>? = ZipInputStream(stream.buffered()).use { zip ->
    // Only the first entries: reading past a big file means unpacking it.
    repeat(4) {
        val entry = zip.nextEntry ?: return null
        val extension = entry.name.substringAfterLast('.', "")
        if (RomIdentity.systemOf(extension) != null) {
            val bytes = ByteArray(ZIP_ROM_BYTES)
            var filled = 0
            while (filled < bytes.size) {
                val read = zip.read(bytes, filled, bytes.size - filled)
                if (read < 0) break
                filled += read
            }
            return entry.name.substringAfterLast('/') to bytes.copyOf(filled)
        }
        if (entry.size > 1024 * 1024) return null
    }
    null
}
