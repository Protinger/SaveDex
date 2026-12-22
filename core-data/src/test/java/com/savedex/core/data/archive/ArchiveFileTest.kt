package com.savedex.core.data.archive

import com.savedex.core.domain.ArchivedGame
import com.savedex.core.domain.ArchivedSlot
import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.Hashing
import com.savedex.core.domain.LibraryArchive
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveVersion
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveFileTest {
    @get:Rule val folder = TemporaryFolder()

    private val info = PokemonInfo(
        species = 25, form = 0, speciesName = "Pikachu", nickname = "Ñu \"1\"", level = 9, shiny = true, egg = false,
        gender = 1, types = listOf("a"), nature = "n", ability = "b", heldItem = "", originalTrainer = "T", trainerId = "1",
        moves = listOf("m"), stats = List(6) { it }, ivs = List(6) { 31 }, evs = List(6) { 0 }, friendship = 70,
        metLocation = "x", metLevel = 5,
    )
    private val saves = listOf(ByteArray(5000) { it.toByte() }, ByteArray(3) { 9 }, ByteArray(1) { 4 })

    private fun game(id: String, title: String, path: String) = Game(id, title, 8, Emulator.SUDACHI, path)

    private fun version(id: String, slot: String, at: Long, bytes: ByteArray) =
        SaveVersion(id, slot, at, Hashing.sha256(bytes), "/private/$id", automatic = id == "v2")

    private val archive = LibraryArchive(
        createdAtEpochMillis = 77L,
        games = listOf(
            ArchivedGame(
                game("g1", "Pokémon Espada", "/storage/emulated/0/x/main"),
                listOf(
                    ArchivedSlot(
                        SaveSlot("s1", "g1", "A/B: ¿?..", true),
                        listOf(version("v1", "s1", 1_000L, saves[0]), version("v2", "s1", 1_000L, saves[1])),
                    ),
                    ArchivedSlot(SaveSlot("s2", "g1", "Vacía", false), emptyList()),
                ),
            ),
            ArchivedGame(
                game("g2", "Pokémon Espada", "/storage/emulated/0/y/Espada.sav"),
                listOf(ArchivedSlot(SaveSlot("s3", "g2", "Partida", true), listOf(version("v3", "s3", 2_000L, saves[2])))),
            ),
        ),
        bank = listOf(BankEntry("b1", 2, 3, byteArrayOf(-1, 0, 5), "PK8", info, "Espada", 9L)),
    )
    private val stored = mapOf("/private/v1" to saves[0], "/private/v2" to saves[1], "/private/v3" to saves[2])

    @Test
    fun everythingComesBackAsItWas() = runTest {
        val file = folder.newFile()
        assertEquals(0, ArchiveFile.write(archive, file) { stored[it.backupPath] })
        ArchiveReader(file).use { reader ->
            val back = reader.archive
            assertEquals(77L, back.createdAtEpochMillis)
            assertEquals(archive.games.map { it.game }, back.games.map { it.game })
            assertEquals(archive.games.flatMap { it.slots }.map { it.slot }, back.games.flatMap { it.slots }.map { it.slot })
            val versions = back.games.flatMap { it.slots }.flatMap { it.versions }
            assertEquals(listOf("v1", "v2", "v3"), versions.map { it.id })
            assertEquals(listOf(false, true, false), versions.map { it.automatic })
            versions.forEachIndexed { index, version -> assertArrayEquals(saves[index], reader.read(version)) }
            assertEquals(info, back.bank.single().info)
            assertArrayEquals(byteArrayOf(-1, 0, 5), back.bank.single().pkm)
        }
    }

    @Test
    fun filesHaveNamesAnySystemAccepts() = runTest {
        val file = folder.newFile()
        ArchiveFile.write(archive, file) { stored[it.backupPath] }
        val names = ZipFile(file).use { zip -> zip.entries().asSequence().map { it.name }.toList() } - "savedex.json"
        assertEquals("No two alike: $names", 3, names.map { it.lowercase() }.toSet().size)
        assertTrue("$names", names.none { it.contains(Regex("[\\\\:*?\"<>|]")) || "./" in it || it.startsWith("/") })
        assertTrue("$names", names[0].startsWith("Pokémon Espada (Sudachi)/A B ¿/") && names[0].endsWith(" main"))
        assertTrue("$names", names[2].startsWith("Pokémon Espada (Sudachi) (2)/Partida/") && names[2].endsWith(".sav"))
    }

    @Test
    fun missingOrDamagedCopiesAreLeftOut() = runTest {
        val file = folder.newFile()
        assertEquals(2, ArchiveFile.write(archive, file) { if (it.id == "v1") saves[0] else if (it.id == "v2") saves[0] else null })
        ArchiveReader(file).use { assertEquals(1, it.archive.versionCount) }
    }

    @Test
    fun whateverIsNotAnArchiveIsRefused() {
        val notZip = folder.newFile().apply { writeText("hola") }
        val foreign = zipOf("nota.txt" to "hola")
        listOf(notZip, folder.newFile(), foreign, zipOf("savedex.json" to "{")).forEach { file ->
            assertThrows(IOException::class.java) { ArchiveReader(file) }
        }
    }

    @Test
    fun aHandMadeIndexCannotLeaveItsPlace() {
        val good = ArchiveJson.encode(archive)
        ArchiveJson.decode(good)
        listOf(
            "\"s1\"" to "\"../../databases\"",
            "/storage/emulated/0/x/main" to "/data/user/0/com.savedex.app/databases/x",
            "/storage/emulated/0/x/main" to "/storage/emulated/0/../../../data/x",
            "\"box\": 2" to "\"box\": 900",
        ).forEach { (from, to) ->
            val escaped = from.replace("/", "\\/").takeIf { it in good } ?: from
            assertTrue(from, escaped in good)
            assertThrows(to, IllegalArgumentException::class.java) { ArchiveJson.decode(good.replace(escaped, to)) }
        }
    }

    @Test
    fun aLaterFormatAsksToUpdate() {
        val later = ArchiveJson.encode(archive).replace("\"format\": 1", "\"format\": 2")
        assertThrows(NewerArchiveException::class.java) { ArchiveJson.decode(later) }
    }

    private fun zipOf(entry: Pair<String, String>): File = folder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry(entry.first))
            it.write(entry.second.toByteArray())
        }
    }
}
