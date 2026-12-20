package com.savedex.core.domain.usecase

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.Game
import com.savedex.core.domain.SlotRef
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val A = "/real/a.sav"
private const val B = "/real/b.sav"

class TransferPokemonUseCaseTest {

    private val f = Fixture()
    private val from = SlotRef(0, 0)

    private fun EditResult.code() = (this as EditResult.Failure).code

    private suspend fun games(): Pair<Game, Game> =
        f.addGame(A, toySave(7, 0, tag = 1)) to f.addGame(B, toySave(3, 0, tag = 2))

    private fun assertNothingChanged() {
        assertArrayEquals(toySave(7, 0, tag = 1), f.real.peek(A))
        assertArrayEquals(toySave(3, 0, tag = 2), f.real.peek(B))
    }

    @Test
    fun `moves between two games and backs up both`() = runTest {
        val (a, b) = games()

        assertTrue(f.transfer(a.id, from, b.id) is EditResult.Success)

        assertArrayEquals(toySave(0, 0, tag = 1), f.real.peek(A))
        assertArrayEquals(toySave(3, 7, tag = 2), f.real.peek(B))
        assertTrue(f.history(f.activeSlot(a)).contains(toySave(7, 0, tag = 1).toList()))
        assertTrue(f.history(f.activeSlot(b)).contains(toySave(3, 0, tag = 2).toList()))
        assertEquals(setOf(a.id, b.id), f.summaries.all.value.keys)
    }

    @Test
    fun `an inactive destination slot is activated`() = runTest {
        val (a, b) = games()
        val previous = f.activeSlot(b)
        val target = f.addSlot(b, toySave(0, 0, tag = 5))

        f.transfer(a.id, from, b.id, target.id)

        assertEquals(target.id, f.activeSlot(b).id)
        assertArrayEquals(toySave(7, 0, tag = 5), f.real.peek(B))
        assertArrayEquals(toySave(3, 0, tag = 2), f.latestBytes(previous))
    }

    @Test
    fun `moves between two slots of the same game`() = runTest {
        val game = f.addGame(A, toySave(7, 0, tag = 1))
        val origin = f.activeSlot(game)
        val target = f.addSlot(game, toySave(0, 0, tag = 5))

        assertTrue(f.transfer(game.id, from, game.id, target.id) is EditResult.Success)

        assertArrayEquals(toySave(7, 0, tag = 5), f.real.peek(A))
        assertArrayEquals(toySave(0, 0, tag = 1), f.latestBytes(origin))
        assertEquals(target.id, f.activeSlot(game).id)
    }

    @Test
    fun `refuses to transfer onto itself`() = runTest {
        val game = f.addGame(A, toySave(7, 0))

        assertEquals("UNSUPPORTED", f.transfer(game.id, from, game.id).code())
        assertEquals("UNSUPPORTED", f.transfer(game.id, from, game.id, f.activeSlot(game).id).code())
        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `refuses two games that share one file`() = runTest {
        val (a, b) = games()
        f.repository.upsertGame(b.copy(realPath = a.realPath))

        assertEquals("UNSUPPORTED", f.transfer(a.id, from, b.id).code())
        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `nothing is written when the destination cannot take the creature`() = runTest {
        val (a, b) = games()

        f.editor.rejectPut = "INCOMPATIBLE"
        assertEquals("INCOMPATIBLE", f.transfer(a.id, from, b.id).code())
        f.editor.rejectPut = null
        f.real.seed(B, toySave(3, 4, tag = 2))
        assertEquals("OCCUPIED", f.transfer(a.id, from, b.id).code())

        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `nothing is written when a backup fails`() = runTest {
        val (a, b) = games()
        f.real.seed(A, toySave(7, 0, tag = 8))
        f.backups.failWrites = true

        assertEquals("IO", f.transfer(a.id, from, b.id).code())
        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `a failed destination write changes nothing`() = runTest {
        val (a, b) = games()
        f.real.failWrites(B, WriteFault.CORRUPT)

        assertEquals("VERIFY_FAILED", f.transfer(a.id, from, b.id).code())
        assertNothingChanged()
    }

    @Test
    fun `a failed origin clear reverts the destination`() = runTest {
        val (a, b) = games()
        val previous = f.activeSlot(b)
        val target = f.addSlot(b, toySave(0, 0, tag = 5))
        f.real.failWrites(A, WriteFault.PARTIAL)

        assertEquals("IO", f.transfer(a.id, from, b.id, target.id).code())

        assertNothingChanged()
        assertEquals(previous.id, f.activeSlot(b).id)
    }

    @Test
    fun `the destination keeps the creature if the origin cannot be restored`() = runTest {
        val (a, b) = games()
        f.real.failWrites(A, WriteFault.CORRUPT, WriteFault.FAIL)

        f.transfer(a.id, from, b.id)

        assertArrayEquals(toySave(3, 7, tag = 2), f.real.peek(B))
    }

    @Test
    fun `an activation that cannot be stored is reverted`() = runTest {
        val (a, b) = games()
        val target = f.addSlot(b, toySave(0, 0, tag = 5))
        f.repository.failing += "setActiveSlot"

        assertEquals("IO", f.transfer(a.id, from, b.id, target.id).code())
        assertNothingChanged()
    }

    @Test
    fun `same game reverts when the origin slot cannot be updated`() = runTest {
        val game = f.addGame(A, toySave(7, 0, tag = 1))
        val origin = f.activeSlot(game)
        val target = f.addSlot(game, toySave(0, 0, tag = 5))
        f.repository.failing += "upsertVersion" // the origin's backup already exists

        assertEquals("IO", f.transfer(game.id, from, game.id, target.id).code())

        assertArrayEquals(toySave(7, 0, tag = 1), f.real.peek(A))
        assertEquals(origin.id, f.activeSlot(game).id)
        assertArrayEquals(toySave(7, 0, tag = 1), f.latestBytes(origin))
    }

    @Test
    fun `a copy leaves the origin untouched and unsaved`() = runTest {
        val (a, b) = games()
        val originHistory = f.history(f.activeSlot(a))
        f.editor.rejectClear = "LAST_IN_PARTY"

        assertTrue(f.transfer(a.id, from, b.id, keepOriginal = true) is EditResult.Success)

        assertArrayEquals(toySave(7, 0, tag = 1), f.real.peek(A))
        assertArrayEquals(toySave(3, 7, tag = 2), f.real.peek(B))
        assertEquals(listOf(B), f.real.writes)
        assertEquals(originHistory, f.history(f.activeSlot(a)))
        assertTrue(f.history(f.activeSlot(b)).contains(toySave(3, 0, tag = 2).toList()))
        assertEquals(setOf(b.id), f.summaries.all.value.keys)
    }

    @Test
    fun `a copy may land in the same slot of the same game`() = runTest {
        val game = f.addGame(A, toySave(7, 0, tag = 1))

        assertTrue(f.transfer(game.id, from, game.id, keepOriginal = true) is EditResult.Success)

        assertArrayEquals(toySave(7, 7, tag = 1), f.real.peek(A))
        assertEquals(1, f.history(f.activeSlot(game)).size)
    }

    @Test
    fun `a copy into another slot of the same game keeps the origin slot as it was`() = runTest {
        val game = f.addGame(A, toySave(7, 0, tag = 1))
        val origin = f.activeSlot(game)
        val target = f.addSlot(game, toySave(0, 0, tag = 5))

        assertTrue(f.transfer(game.id, from, game.id, target.id, keepOriginal = true) is EditResult.Success)

        assertArrayEquals(toySave(7, 0, tag = 5), f.real.peek(A))
        assertArrayEquals(toySave(7, 0, tag = 1), f.latestBytes(origin))
        assertEquals(target.id, f.activeSlot(game).id)
    }

    @Test
    fun `a failed copy changes nothing`() = runTest {
        val (a, b) = games()
        f.real.failWrites(B, WriteFault.CORRUPT)

        assertEquals("VERIFY_FAILED", f.transfer(a.id, from, b.id, keepOriginal = true).code())

        assertNothingChanged()
    }
}
