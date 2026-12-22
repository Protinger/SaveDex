package com.savedex.core.data.archive

import com.savedex.core.domain.ArchivedGame
import com.savedex.core.domain.ArchivedSlot
import com.savedex.core.domain.Game
import com.savedex.core.domain.Hashing
import com.savedex.core.domain.LibraryArchive
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.SaveVersion
import com.savedex.core.domain.Term
import com.savedex.core.domain.tr
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

private const val INDEX = "savedex.json"
private const val MAX_INDEX_BYTES = 64 * 1024 * 1024
private const val MAX_SAVE_BYTES = 64 * 1024 * 1024

/**
 * One ZIP with a folder per game and slot, holding the saves as the emulator wrote them (they can be used without
 * SaveDex), and an index to put everything back.
 */
internal object ArchiveFile {

    /**
     * Writes [archive] to [file], taking the bytes of each version from [read], and checks the result. Returns how
     * many versions were left out because their copy is missing or damaged.
     */
    suspend fun write(archive: LibraryArchive, file: File, read: suspend (SaveVersion) -> ByteArray?): Int {
        var skipped = 0
        val names = Names()
        ZipOutputStream(file.outputStream().buffered()).use { zip ->
            val games = archive.games.map { archived ->
                val name = "${Term.GAME.of(archived.game.title)} (${archived.game.sourceEmulator.displayName})"
                val folder = names.unique("", clean(name), "")
                ArchivedGame(
                    archived.game,
                    archived.slots.map { slot ->
                        val slotFolder = names.unique("$folder/", clean(tr(slot.slot.name)), "")
                        ArchivedSlot(
                            slot.slot,
                            slot.versions.mapNotNull { version ->
                                val bytes = read(version)?.takeIf { Hashing.sha256(it) == version.hash }
                                if (bytes == null) {
                                    skipped++
                                    return@mapNotNull null
                                }
                                val date = SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.ROOT)
                                    .format(Date(version.timestampEpochMillis))
                                val name = names.unique("$slotFolder/", date, suffixOf(archived.game))
                                zip.putNextEntry(ZipEntry(name).apply { time = version.timestampEpochMillis })
                                zip.write(bytes)
                                zip.closeEntry()
                                version.copy(backupPath = name)
                            },
                        )
                    },
                )
            }
            zip.putNextEntry(ZipEntry(INDEX))
            zip.write(ArchiveJson.encode(LibraryArchive(archive.createdAtEpochMillis, games, archive.bank)).toByteArray())
            zip.closeEntry()
        }
        ArchiveReader(file).use { it.verify() }
        return skipped
    }

    /** The extension the emulator uses, or the whole name for files without one ("main"). */
    private fun suffixOf(game: Game): String {
        val name = (RealPaths.plainPath(game.realPath) ?: game.realPath).substringAfterLast('/')
        val extension = name.substringAfterLast('.', "")
        return when {
            extension.matches(Regex("[A-Za-z0-9]{1,5}")) -> ".$extension"
            name.matches(Regex("[A-Za-z0-9_-]{1,20}")) -> " $name"
            else -> ".sav"
        }
    }

    private fun clean(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|\\s\\p{Cntrl}]+"), " ").trim(' ', '.').take(60).trim(' ', '.').ifEmpty { "SaveDex" }

    /** Windows does not tell capitals apart, so neither does this. */
    private class Names {
        private val used = mutableSetOf<String>()

        fun unique(parent: String, name: String, suffix: String): String =
            generateSequence(1) { it + 1 }
                .map { if (it == 1) "$parent$name$suffix" else "$parent$name ($it)$suffix" }
                .first { used.add(it.lowercase(Locale.ROOT)) }
    }
}

/** Reads an archive. Opening one that is not valid throws an [IOException] whose message is written for the user. */
class ArchiveReader(file: File) : Closeable {
    private val zip: ZipFile = try {
        ZipFile(file)
    } catch (e: IOException) {
        throw IOException(tr("Este archivo no es una copia de SaveDex o está dañado."), e)
    }

    val archive: LibraryArchive = try {
        val index = checkNotNull(bytesOf(INDEX, MAX_INDEX_BYTES)) { "No index" }
        ArchiveJson.decode(index.decodeToString())
    } catch (e: Exception) {
        zip.close()
        throw IOException(
            if (e is NewerArchiveException) {
                tr("Esta copia es de una versión más nueva de SaveDex. Actualiza la app para abrirla.")
            } else {
                tr("Este archivo no es una copia de SaveDex o está dañado.")
            },
            e,
        )
    }

    fun read(version: SaveVersion): ByteArray? =
        runCatching { bytesOf(version.backupPath, MAX_SAVE_BYTES) }.getOrNull()

    /** Every version is there with the bytes it should have. */
    fun verify() {
        archive.games.flatMap { it.slots }.flatMap { it.versions }.forEach { version ->
            if (read(version)?.let(Hashing::sha256) != version.hash) {
                throw IOException(tr("La copia no se ha escrito bien. Vuelve a intentarlo."))
            }
        }
    }

    private fun bytesOf(name: String, limit: Int): ByteArray? {
        val entry = zip.getEntry(name) ?: return null
        return zip.getInputStream(entry).use { it.readAtMost(limit) }
    }

    /** The size a ZIP declares can lie, so what is read is counted. */
    private fun InputStream.readAtMost(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return out.toByteArray()
            if (out.size() + count > limit) throw IOException("Entry too large")
            out.write(buffer, 0, count)
        }
    }

    override fun close() = zip.close()
}
