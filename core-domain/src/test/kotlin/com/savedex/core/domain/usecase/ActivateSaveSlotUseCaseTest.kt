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
    fun `an empty slot gets a blank file of the same length and keeps the previous save`() = runTest {
        val game = f.addGame(PATH, toySave(1, 2, 3))
        val first = f.activeSlot(game)
        f.real.seed(PATH, toySave(9, 9, 9)) // played since, never backed up
        val empty = f.createSlot(game.id, "Nueva", null)

        f.activate(game.id, empty.id, PATH)

        val blank = f.real.peek(PATH)!!
        assertEquals(toySave(9, 9, 9).size, blank.size)
        assertTrue(blank.all { it == 0xFF.toByte() })
        assertArrayEquals(toySave(9, 9, 9), f.latestBytes(first))
        assertEquals(empty.id, f.activeSlot(game).id)
        assertTrue(f.repository.snapshotVersions(empty.id).isEmpty())
    }

    @Test
    fun `a missing file gets the standard size of the generation`() = runTest {
        val game = f.addGame(PATH, toySave(1)) // generation 1
        val empty = f.createSlot(game.id, "Nueva", null)
        f.real.remove(PATH)

        f.activate(game.id, empty.id, PATH)

        assertEquals(32 * 1024, f.real.peek(PATH)!!.size)
    }

    @Test
    fun `a blank live file is never stored when leaving a new game`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val empty = f.createSlot(game.id, "Nueva", null)
        f.activate(game.id, empty.id, PATH)
        val other = f.createSlot(game.id, "Otra", null)

        f.activate(game.id, other.id, PATH)

        assertTrue(f.repository.snapshotVersions(empty.id).isEmpty())
        assertEquals(other.id, f.activeSlot(game).id)
    }

    @Test
    fun `activating an empty slot that is already active keeps the file`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val empty = f.createSlot(game.id, "Nueva", null)
        f.activate(game.id, empty.id, PATH)
        f.real.seed(PATH, toySave(7, 7))

        f.activate(game.id, empty.id, PATH)

        assertArrayEquals(toySave(7, 7), f.real.peek(PATH))
        assertArrayEquals(toySave(7, 7), f.latestBytes(empty))
    }

    @Test
    fun `a failed blank write restores the original and keeps the active slot`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val first = f.activeSlot(game)
        val empty = f.createSlot(game.id, "Nueva", null)
        f.real.failWrites(PATH, WriteFault.CORRUPT)

        assertThrows(SaveVerificationException::class.java) {
            runBlocking { f.activate(game.id, empty.id, PATH) }
        }

        assertArrayEquals(toySave(1), f.real.peek(PATH))
        assertEquals(first.id, f.activeSlot(game).id)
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
