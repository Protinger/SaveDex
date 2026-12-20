package com.savedex.core.domain.usecase

import com.savedex.core.domain.Emulator
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PATH = "/real/save.sav"

class LibraryUseCasesTest {

    private val f = Fixture()

    @Test
    fun `registering the same path twice keeps one game`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        f.real.seed(PATH, toySave(2))

        val again = f.createGame("Otro", 1, Emulator.MGBA, PATH, contents = f.editor.inspect(toySave(2)))

        assertEquals(game.id, again.id)
        assertEquals(1, f.repository.snapshotGames().size)
        assertTrue(game.id in f.summaries.all.value)
    }

    @Test
    fun `an identical copy elsewhere does not take over the existing game`() = runTest {
        val game = f.addGame(PATH, toySave(1))

        val copy = f.addGame("/real/copy.sav", toySave(1))

        assertNotEquals(game.id, copy.id)
        assertEquals(PATH, f.repository.getGame(game.id)?.realPath)
    }

    @Test
    fun `a failed registration leaves nothing behind`() = runTest {
        f.repository.failing += "upsertVersion"

        assertThrows(Exception::class.java) { runBlocking { f.addGame(PATH, toySave(1)) } }

        assertTrue(f.repository.snapshotGames().isEmpty())
        assertTrue(f.backups.paths.isEmpty())
    }

    @Test
    fun `deleting a game removes its backups but not the live file`() = runTest {
        val game = f.addGame(PATH, toySave(1))

        f.delete(game.id)

        assertTrue(f.repository.snapshotGames().isEmpty())
        assertTrue(f.backups.paths.isEmpty())
        assertArrayEquals(toySave(1), f.real.peek(PATH))
    }

    @Test
    fun `auto backup only stores changes`() = runTest {
        val game = f.addGame(PATH, toySave(1))

        assertEquals(0, f.autoBackup().backedUp)
        f.real.seed(PATH, toySave(2))
        assertEquals(1, f.autoBackup().backedUp)

        assertArrayEquals(toySave(2), f.latestBytes(f.activeSlot(game)))
        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `auto backup survives an unreadable save and continues`() = runTest {
        f.addGame("/real/broken.sav", toySave(1))
        f.addGame(PATH, toySave(2))
        f.real.unreadable += "/real/broken.sav"
        f.real.seed(PATH, toySave(3))

        val report = f.autoBackup()

        assertEquals(1, report.backedUp)
        assertEquals(1, report.failed)
    }

    @Test
    fun `pruning keeps the newest automatic versions and every manual one`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val slot = f.activeSlot(game)
        val manual = f.backup(slot.id, PATH)

        repeat(40) {
            f.real.seed(PATH, toySave(1, tag = it + 1))
            f.autoBackup()
        }

        val versions = f.repository.snapshotVersions(slot.id)
        assertEquals(30, versions.count { it.automatic })
        assertEquals(2, versions.count { !it.automatic })
        assertTrue(manual in versions)
        assertEquals(32, f.backups.paths.size)
        assertArrayEquals(toySave(1, tag = 40), f.latestBytes(slot))
    }
}
