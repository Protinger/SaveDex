package com.savedex.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking

private const val PATH = "/real/save.sav"

class ActivateSaveSlotUseCaseTest {

    private val f = Fixture()

    @Test
    fun `switching preserves the outgoing state and writes the target`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val first = f.activeSlot(game)
        val other = f.addSlot(game, toySave(2))
        f.real.seed(PATH, toySave(9)) // played since, never backed up

        f.activate(game.id, other.id, PATH)

        assertArrayEquals(toySave(2), f.real.peek(PATH))
        assertArrayEquals(toySave(9), f.latestBytes(first))
        assertEquals(other.id, f.activeSlot(game).id)
    }

    @Test
    fun `no duplicate backup when the live file already matches`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val first = f.activeSlot(game)
        val other = f.addSlot(game, toySave(2))

        f.activate(game.id, other.id, PATH)

        assertEquals(1, f.repository.snapshotVersions(first.id).size)
    }

    @Test
    fun `activating the active slot never rolls back newer progress`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val slot = f.activeSlot(game)
        f.real.seed(PATH, toySave(9))

        f.activate(game.id, slot.id, PATH)

        assertArrayEquals(toySave(9), f.real.peek(PATH))
        assertArrayEquals(toySave(9), f.latestBytes(slot))
    }

    @Test
    fun `an empty slot is refused with a Spanish message`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val empty = f.createSlot(game.id, "Vacío", null)

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { f.activate(game.id, empty.id, PATH) }
        }

        assertTrue(error.message!!.contains("ninguna versión"))
        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `a corrupted write restores the original and keeps the active slot`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val first = f.activeSlot(game)
        val other = f.addSlot(game, toySave(2))
        f.real.failWrites(PATH, WriteFault.CORRUPT)

        val error = assertThrows(SaveVerificationException::class.java) {
            runBlocking { f.activate(game.id, other.id, PATH) }
        }

        assertEquals("VERIFY_FAILED", error.code)
        assertTrue(error.originalRestored)
        assertArrayEquals(toySave(1), f.real.peek(PATH))
        assertEquals(first.id, f.activeSlot(game).id)
    }

    @Test
    fun `nothing is written when the safety backup fails`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val other = f.addSlot(game, toySave(2))
        f.real.seed(PATH, toySave(9))
        f.backups.failWrites = true

        assertThrows(Exception::class.java) { runBlocking { f.activate(game.id, other.id, PATH) } }

        assertArrayEquals(toySave(9), f.real.peek(PATH))
    }

    @Test
    fun `nothing is written when the live file cannot be read`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val other = f.addSlot(game, toySave(2))
        f.real.unreadable += PATH

        assertThrows(Exception::class.java) { runBlocking { f.activate(game.id, other.id, PATH) } }

        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `the live file is put back when the active flag cannot be stored`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val other = f.addSlot(game, toySave(2))
        f.repository.failing += "setActiveSlot"

        assertThrows(Exception::class.java) { runBlocking { f.activate(game.id, other.id, PATH) } }

        assertArrayEquals(toySave(1), f.real.peek(PATH))
    }
}
