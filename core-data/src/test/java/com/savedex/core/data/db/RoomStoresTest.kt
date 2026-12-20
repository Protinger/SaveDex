package com.savedex.core.data.db

import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.PokemonBox
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private val info = PokemonInfo(
    species = 1, form = 0, speciesName = "S", nickname = "", level = 1, shiny = false, egg = false, gender = 2,
    types = emptyList(), nature = "", ability = "", heldItem = "", originalTrainer = "", trainerId = "",
    moves = emptyList(), stats = emptyList(), ivs = emptyList(), evs = emptyList(), friendship = 0,
    metLocation = "", metLevel = 0,
)

/** JSON itself is covered on device: org.json is only a stub here. */
class RoomStoresTest {

    private class FakeBankDao : BankEntryDao {
        val rows = MutableStateFlow<Map<String, BankEntryEntity>>(emptyMap())
        override fun observeAll() = MutableStateFlow(rows.value.values.toList())
        override suspend fun get(id: String) = rows.value[id]
        override suspend fun getByPosition(box: Int, slot: Int) =
            rows.value.values.firstOrNull { it.box == box && it.slot == slot }
        override suspend fun getOccupiedPositions() = rows.value.values.map { BoxSlot(it.box, it.slot) }
        override suspend fun upsert(entry: BankEntryEntity) {
            rows.value = rows.value + (entry.id to entry)
        }
        override suspend fun updatePosition(id: String, box: Int, slot: Int) {
            rows.value = rows.value + (id to rows.value.getValue(id).copy(box = box, slot = slot))
        }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
    }

    private fun entry(id: String, slot: Int) =
        BankEntry(id, 0, slot, byteArrayOf(1), "PK5", info, "Juego", 0L)

    private val dao = FakeBankDao()
    private val bank = RoomBankRepository(dao, encodeInfo = { "info" }, decodeInfo = { info })

    @Test
    fun `finds the first free position and never overwrites an occupied one`() = runTest {
        bank.upsert(entry("a", 0))
        bank.upsert(entry("b", 2))

        assertEquals(0 to 1, bank.firstFreePosition())
        assertThrows(IllegalStateException::class.java) { runBlocking { bank.upsert(entry("c", 0)) } }
        assertEquals(setOf("a", "b"), dao.rows.value.keys)
    }

    @Test
    fun `moving onto an occupied position swaps`() = runTest {
        bank.upsert(entry("a", 0))
        bank.upsert(entry("b", 1))

        bank.move("a", 0, 1)

        assertEquals(1, bank.get("a")?.slot)
        assertEquals(0, bank.get("b")?.slot)
    }

    @Test
    fun `summaries are stored without boxes and only for existing games`() = runTest {
        val rows = MutableStateFlow<List<GameSummaryEntity>>(emptyList())
        val summaryDao = object : GameSummaryDao {
            override fun observeAll() = rows
            override suspend fun countGames(gameId: String) = if (gameId == "known") 1 else 0
            override suspend fun upsert(summary: GameSummaryEntity) {
                rows.value = rows.value + summary
            }
        }
        val contents = SaveContents(
            "T", "Toy", 1, "FK1", "Ana", "1", "0:00", 0L, 0, 0, listOf(info),
            listOf(PokemonBox(0, "Caja 1", listOf(info))),
        )
        var encodedBoxes = -1
        val store = RoomSaveSummaryStore(
            summaryDao,
            encode = { encodedBoxes = it.boxes.size; "json" },
            decode = { contents.copy(boxes = emptyList()) },
        )

        store.put("unknown", contents)
        store.put("known", contents)

        assertEquals(0, encodedBoxes)
        assertEquals(listOf("known"), rows.value.map { it.gameId })
        assertTrue("known" in store.observeAll().first())
    }
}
