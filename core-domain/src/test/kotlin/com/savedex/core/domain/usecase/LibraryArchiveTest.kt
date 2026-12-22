package com.savedex.core.domain.usecase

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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LibraryArchiveTest {
    private val lock = SaveWriteLock()
    private fun Fixture.snapshot() = SnapshotLibraryUseCase(repository, bank, clock = { 9_000L })
    private fun Fixture.import() = ImportLibraryUseCase(repository, backups, bank, lock)

    private fun bytes(n: Int) = byteArrayOf(1, 2, n.toByte())

    private val info = PokemonInfo(
        species = 1, form = 0, speciesName = "S", nickname = "", level = 1, shiny = false, egg = false, gender = 2,
        types = emptyList(), nature = "", ability = "", heldItem = "", originalTrainer = "", trainerId = "",
        moves = emptyList(), stats = emptyList(), ivs = emptyList(), evs = emptyList(), friendship = 0,
        metLocation = "", metLevel = 0,
    )

    private fun entry(id: String, slot: Int) = BankEntry(id, 0, slot, byteArrayOf(7), "PK3", info, "Juego", 5L)

    @Test
    fun aFreshInstallGetsEverythingBack() = runTest {
        val old = Fixture()
        val game = old.addGame("/storage/emulated/0/a.sav", bytes(1))
        old.addSlot(game, bytes(2))
        old.bank.upsert(entry("b1", 4))
        val archive = old.snapshot()()

        val new = Fixture()
        val report = new.import()(archive) { old.backups.read(it.backupPath) }

        assertEquals(ImportLibraryUseCase.Report(games = 1, versions = 2, bank = 1), report)
        assertEquals(old.repository.snapshotGames(), new.repository.snapshotGames())
        assertEquals(old.repository.snapshotSlots(game.id), new.repository.snapshotSlots(game.id))
        assertArrayEquals(bytes(1), new.latestBytes(new.activeSlot(game)))
        assertEquals(4, new.bank.all.single().slot)
        assertEquals("No emulator file is written", null, new.real.read(game.realPath))
    }

    @Test
    fun importingTwiceAddsNothing() = runTest {
        val f = Fixture()
        f.addSlot(f.addGame("/storage/emulated/0/a.sav", bytes(1)), bytes(2))
        f.bank.upsert(entry("b1", 0))
        val archive = f.snapshot()()
        assertEquals(ImportLibraryUseCase.Report(), f.import()(archive) { f.backups.read(it.backupPath) })
    }

    @Test
    fun aGameFoundAgainAfterReinstallingRecoversItsHistoryInTheSameSlot() = runTest {
        val old = Fixture()
        val game = old.addGame("/storage/emulated/0/a.sav", bytes(1))
        old.real.seed(game.realPath, bytes(2))
        old.autoBackup()
        val archive = old.snapshot()()

        // Reinstalled and found again: other ids, same file.
        val new = Fixture()
        val again = new.addGame("/storage/emulated/0/a.sav", bytes(2))
        assertNotEquals(game.id, again.id)
        val report = new.import()(archive) { old.backups.read(it.backupPath) }

        assertEquals(ImportLibraryUseCase.Report(versions = 1), report)
        assertEquals(1, new.repository.snapshotGames().size)
        assertEquals(1, new.repository.snapshotSlots(again.id).size)
        assertEquals(setOf(bytes(1).toList(), bytes(2).toList()), new.history(new.activeSlot(again)).toSet())
        assertArrayEquals(bytes(2), new.real.read(again.realPath))
    }

    @Test
    fun anotherPlaythroughOfTheSameFileComesInApart() = runTest {
        val old = Fixture()
        old.addGame("/storage/emulated/0/a.sav", bytes(1))
        val archive = old.snapshot()()

        val new = Fixture()
        val mine = new.addGame("/storage/emulated/0/a.sav", bytes(3))
        val active = new.activeSlot(mine)
        new.import()(archive) { old.backups.read(it.backupPath) }

        val slots = new.repository.snapshotSlots(mine.id)
        assertEquals(2, slots.size)
        assertEquals("Mine stays active", listOf(active.id), slots.filter { it.isActive }.map { it.id })
        assertEquals("Names do not clash", 2, slots.map { it.name }.toSet().size)
        assertEquals(listOf(bytes(3).toList()), new.history(active))
    }

    @Test
    fun damagedVersionsAreLeftOutAndCounted() = runTest {
        val old = Fixture()
        val game = old.addGame("/storage/emulated/0/a.sav", bytes(1))
        old.addSlot(game, bytes(2))
        val archive = old.snapshot()()
        val new = Fixture()
        val report = new.import()(archive) { version ->
            if (version.hash == Hashing.sha256(bytes(1))) byteArrayOf(0) else old.backups.read(version.backupPath)
        }
        assertEquals(ImportLibraryUseCase.Report(games = 1, versions = 1, failed = 1), report)
    }

    @Test
    fun anOccupiedBankPositionMovesTheNewcomer() = runTest {
        val f = Fixture()
        f.bank.upsert(entry("mine", 0))
        val report = f.import()(LibraryArchive(1L, emptyList(), listOf(entry("theirs", 0)))) { null }
        assertEquals(1, report.bank)
        assertEquals(mapOf("mine" to 0, "theirs" to 1), f.bank.all.associate { it.id to it.slot })
    }

    @Test
    fun theCloudCopyKeepsManualVersionsAndTheLatestAutomaticOnes() = runTest {
        val f = Fixture()
        val game = f.addGame("/storage/emulated/0/a.sav", bytes(1))
        for (n in 2..9) {
            f.real.seed(game.realPath, bytes(n))
            f.autoBackup()
        }
        val kept = f.snapshot()(automaticPerSlot = 3).games.single().slots.single().versions.map { it.hash }
        assertEquals(listOf(9, 8, 7, 1).map { Hashing.sha256(bytes(it)) }, kept)
    }

    @Test
    fun theFingerprintFollowsTheLibrary() = runTest {
        val f = Fixture()
        val game = f.addGame("/storage/emulated/0/a.sav", bytes(1))
        val before = f.snapshot()().fingerprint()
        assertEquals(before, f.snapshot()().fingerprint())
        f.real.seed(game.realPath, bytes(2))
        f.autoBackup()
        assertNotEquals(before, f.snapshot()().fingerprint())
    }

    @Test
    fun aFolderLinkBecomesAPlainPath() = runTest {
        val uri = "content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fa.sav"
        val game = Game("g", "Juego", 3, Emulator.MGBA, uri)
        val slot = SaveSlot("s", "g", "Partida", true)
        val version = SaveVersion("v", "s", 1L, Hashing.sha256(bytes(1)), "x")
        val f = Fixture()
        f.import()(LibraryArchive(1L, listOf(ArchivedGame(game, listOf(ArchivedSlot(slot, listOf(version))))), emptyList())) { bytes(1) }
        assertEquals("/storage/emulated/0/ROMs/a.sav", f.repository.snapshotGames().single().realPath)
    }
}
