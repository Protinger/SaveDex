package com.savedex.core.domain.usecase

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.SlotRef
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PATH = "/real/save.sav"

class BankUseCasesTest {

    private val f = Fixture()
    private val first = SlotRef(0, 0)

    private fun EditResult.code() = (this as EditResult.Failure).code

    @Test
    fun `deposit moves the creature into the bank`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))

        assertTrue(f.deposit(game.id, first) is EditResult.Success)

        assertArrayEquals(toySave(0, 0), f.real.peek(PATH))
        assertArrayEquals(byteArrayOf(7), f.bank.all.single().pkm)
    }

    @Test
    fun `deposit of an empty slot does nothing`() = runTest {
        val game = f.addGame(PATH, toySave(0, 7))

        assertEquals("EMPTY_SOURCE", f.deposit(game.id, first).code())
        assertTrue(f.bank.all.isEmpty())
    }

    @Test
    fun `the save is untouched when the bank fails or loses the entry`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))

        f.bank.failUpsert = true
        assertEquals("IO", f.deposit(game.id, first).code())
        f.bank.failUpsert = false
        f.bank.dropUpserts = true
        assertEquals("IO", f.deposit(game.id, first).code())

        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `nothing is stored when the slot cannot be cleared`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))
        f.editor.rejectClear = "LAST_IN_PARTY"

        assertEquals("LAST_IN_PARTY", f.deposit(game.id, first).code())
        assertTrue(f.bank.all.isEmpty())
    }

    @Test
    fun `a failed clear removes the bank copy`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))
        f.real.failWrites(PATH, WriteFault.CORRUPT)

        assertEquals("VERIFY_FAILED", f.deposit(game.id, first).code())
        assertArrayEquals(toySave(7, 0), f.real.peek(PATH))
        assertTrue(f.bank.all.isEmpty())
    }

    @Test
    fun `the bank copy is kept when the save cannot be restored`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))
        f.real.failWrites(PATH, WriteFault.CORRUPT, WriteFault.FAIL)

        f.deposit(game.id, first)

        assertEquals(1, f.bank.all.size)
    }

    @Test
    fun `withdraw puts the creature back and removes the entry`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))
        f.deposit(game.id, first)

        val result = f.withdraw(f.bank.all.single().id, game.id, SlotRef(0, 1))

        assertTrue(result is EditResult.Success)
        assertArrayEquals(toySave(0, 7), f.real.peek(PATH))
        assertTrue(f.bank.all.isEmpty())
    }

    @Test
    fun `a failed withdraw keeps the entry and the save`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))
        f.deposit(game.id, first)
        val id = f.bank.all.single().id

        f.real.failWrites(PATH, WriteFault.PARTIAL)
        assertEquals("IO", f.withdraw(id, game.id, first).code())
        f.backups.failWrites = true
        f.real.seed(PATH, toySave(0, 5))
        assertEquals("IO", f.withdraw(id, game.id, first).code())

        assertEquals(1, f.bank.all.size)
        assertArrayEquals(toySave(0, 5), f.real.peek(PATH))
    }

    @Test
    fun `the save is reverted when the bank entry cannot be deleted`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))
        f.deposit(game.id, first)
        f.bank.failDelete = true

        assertEquals("IO", f.withdraw(f.bank.all.single().id, game.id, first).code())

        assertArrayEquals(toySave(0, 0), f.real.peek(PATH))
        assertEquals(1, f.bank.all.size)
    }

    @Test
    fun `a deposit copy leaves the save untouched and unsaved`() = runTest {
        val game = f.addGame(PATH, toySave(7, 0))
        val versions = f.history(f.activeSlot(game))
        f.editor.rejectClear = "LAST_IN_PARTY"

        assertTrue(f.deposit(game.id, first, keepOriginal = true) is EditResult.Success)

        assertTrue(f.real.writes.isEmpty())
        assertArrayEquals(toySave(7, 0), f.real.peek(PATH))
        assertEquals(versions, f.history(f.activeSlot(game)))
        assertArrayEquals(byteArrayOf(7), f.bank.all.single().pkm)
    }

    @Test
    fun `a deposit copy still checks the bank and the slot`() = runTest {
        val game = f.addGame(PATH, toySave(0, 7))

        assertEquals("EMPTY_SOURCE", f.deposit(game.id, first, keepOriginal = true).code())
        f.bank.dropUpserts = true
        assertEquals("IO", f.deposit(game.id, SlotRef(0, 1), keepOriginal = true).code())
        assertTrue(f.bank.all.isEmpty())
    }
}
