package com.savedex.core.domain.usecase

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val P = "/real/save.sav"

class BlankAndDeleteSlotTest {
    private val f = Fixture()

    @Test
    fun `auto backup ignores a blank live file`() = runTest {
        val game = f.addGame(P, toySave(1))
        val empty = f.createSlot(game.id, "Nueva", null)
        f.activate(game.id, empty.id, P)

        f.autoBackup()

        assertTrue(f.repository.snapshotVersions(empty.id).isEmpty())
    }

    @Test
    fun `auto backup stores the first real save into the empty active slot`() = runTest {
        val game = f.addGame(P, toySave(1))
        val empty = f.createSlot(game.id, "Nueva", null)
        f.activate(game.id, empty.id, P)
        f.real.seed(P, toySave(4, 4))

        val report = f.autoBackup()

        assertEquals(1, report.backedUp)
        assertArrayEquals(toySave(4, 4), f.latestBytes(empty))
    }

    @Test
    fun `manual backup refuses a blank file`() = runTest {
        val game = f.addGame(P, toySave(1))
        val empty = f.createSlot(game.id, "Nueva", null)
        f.activate(game.id, empty.id, P)

        assertThrows(IllegalStateException::class.java) { runBlocking { f.backup(empty.id, P) } }
    }

    @Test
    fun `delete removes slot, versions and backup files`() = runTest {
        val game = f.addGame(P, toySave(1))
        val other = f.addSlot(game, toySave(2))
        val path = f.repository.snapshotVersions(other.id).single().backupPath

        f.deleteSlot(other.id)

        assertNull(f.repository.getSlot(other.id))
        assertTrue(f.repository.snapshotVersions(other.id).isEmpty())
        assertNull(f.backups.read(path))
        assertEquals(1, f.repository.snapshotSlots(game.id).size)
    }

    @Test
    fun `delete refuses the active slot`() = runTest {
        val game = f.addGame(P, toySave(1))
        val active = f.activeSlot(game)

        val error = assertThrows(IllegalStateException::class.java) { runBlocking { f.deleteSlot(active.id) } }

        assertTrue(error.message!!.contains("activa"))
        assertEquals(1, f.repository.snapshotVersions(active.id).size)
    }
}
