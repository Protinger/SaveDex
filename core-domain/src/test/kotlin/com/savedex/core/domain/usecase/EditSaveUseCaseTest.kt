package com.savedex.core.domain.usecase

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SlotRef
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PATH = "/real/save.sav"

class EditSaveUseCaseTest {

    private val f = Fixture()
    private val move = listOf(SaveEdit.Move(SlotRef(0, 0), SlotRef(0, 1)))

    private fun EditResult.code() = (this as EditResult.Failure).code

    @Test
    fun `edits the fresh bytes and backs them up first`() = runTest {
        val game = f.addGame(PATH, toySave(1, 0))
        f.real.seed(PATH, toySave(3, 0))

        val result = f.edit(game.id, move)

        assertTrue(result is EditResult.Success)
        assertArrayEquals(toySave(0, 3), f.real.peek(PATH))
        assertArrayEquals(toySave(3, 0), f.latestBytes(f.activeSlot(game)))
    }

    @Test
    fun `no write without a backup`() = runTest {
        val game = f.addGame(PATH, toySave(1, 0))
        f.real.seed(PATH, toySave(3, 0))
        f.backups.failWrites = true

        assertEquals("IO", f.edit(game.id, move).code())
        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `an interrupted write is rolled back`() = runTest {
        val game = f.addGame(PATH, toySave(1, 0))
        f.real.failWrites(PATH, WriteFault.PARTIAL)

        assertEquals("IO", f.edit(game.id, move).code())
        assertArrayEquals(toySave(1, 0), f.real.peek(PATH))
    }

    @Test
    fun `a silently corrupted write reports VERIFY_FAILED and is rolled back`() = runTest {
        val game = f.addGame(PATH, toySave(1, 0))
        f.real.failWrites(PATH, WriteFault.CORRUPT)

        assertEquals("VERIFY_FAILED", f.edit(game.id, move).code())
        assertArrayEquals(toySave(1, 0), f.real.peek(PATH))
    }

    @Test
    fun `aborts if the emulator saves while the edit is being prepared`() = runTest {
        val game = f.addGame(PATH, toySave(1, 0))
        var reads = 0
        f.real.beforeRead = { if (it == PATH && ++reads == 2) f.real.seed(PATH, toySave(8, 8)) }

        assertEquals("IO", f.edit(game.id, move).code())
        assertArrayEquals(toySave(8, 8), f.real.peek(PATH))
        assertTrue(f.real.writes.isEmpty())
    }
}
