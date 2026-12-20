package com.savedex.core.domain.usecase

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.SlotRef
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PATH = "/real/save.sav"

class EditPokemonUseCaseTest {

    private val f = Fixture()
    private val first = SlotRef(0, 0)

    private fun EditResult.code() = (this as EditResult.Failure).code

    @Test
    fun `replaces the creature, backing the save up first`() = runTest {
        val game = f.addGame(PATH, toySave(7, 3))
        f.real.seed(PATH, toySave(7, 3, tag = 1))

        val result = f.editPokemon(game.id, first, PokemonDraft(species = 9))

        assertTrue(result is EditResult.Success)
        assertArrayEquals(toySave(9, 3, tag = 1), f.real.peek(PATH))
        assertArrayEquals(toySave(7, 3, tag = 1), f.latestBytes(f.activeSlot(game)))
        assertEquals(setOf(game.id), f.summaries.all.value.keys)
    }

    @Test
    fun `a draft that changes nothing writes nothing`() = runTest {
        val game = f.addGame(PATH, toySave(7, 3))
        val versions = f.history(f.activeSlot(game)).size

        val result = f.editPokemon(game.id, first, PokemonDraft(species = 7))

        assertTrue(result is EditResult.Success)
        assertTrue(f.real.writes.isEmpty())
        assertEquals(versions, f.history(f.activeSlot(game)).size)
    }

    @Test
    fun `an empty slot or a failed bridge changes nothing`() = runTest {
        val game = f.addGame(PATH, toySave(0, 3))

        assertEquals("INCOMPATIBLE", f.editPokemon(game.id, first, PokemonDraft(species = 9)).code())
        f.advanced.failModify = true
        assertEquals("INTERNAL", f.editPokemon(game.id, SlotRef(0, 1), PokemonDraft(species = 9)).code())

        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `a rejected replace is reported and nothing is written`() = runTest {
        val game = f.addGame(PATH, toySave(7, 3))
        f.editor.rejectReplace = "INCOMPATIBLE"

        assertEquals("INCOMPATIBLE", f.editPokemon(game.id, first, PokemonDraft(species = 9)).code())
        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `no write without a backup`() = runTest {
        val game = f.addGame(PATH, toySave(7, 3))
        f.real.seed(PATH, toySave(7, 3, tag = 4))
        f.backups.failWrites = true

        assertEquals("IO", f.editPokemon(game.id, first, PokemonDraft(species = 9)).code())
        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `a corrupted write is rolled back`() = runTest {
        val game = f.addGame(PATH, toySave(7, 3))
        f.real.failWrites(PATH, WriteFault.CORRUPT)

        assertEquals("VERIFY_FAILED", f.editPokemon(game.id, first, PokemonDraft(species = 9)).code())
        assertArrayEquals(toySave(7, 3), f.real.peek(PATH))
    }

    @Test
    fun `aborts if the emulator saves while the edit is being prepared`() = runTest {
        val game = f.addGame(PATH, toySave(7, 3))
        var reads = 0
        f.real.beforeRead = { if (it == PATH && ++reads == 2) f.real.seed(PATH, toySave(8, 8)) }

        assertEquals("IO", f.editPokemon(game.id, first, PokemonDraft(species = 9)).code())
        assertArrayEquals(toySave(8, 8), f.real.peek(PATH))
        assertTrue(f.real.writes.isEmpty())
    }
}
