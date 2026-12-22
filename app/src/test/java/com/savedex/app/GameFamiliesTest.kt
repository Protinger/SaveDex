package com.savedex.app

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import org.junit.Assert.assertEquals
import org.junit.Test

class GameFamiliesTest {
    private fun game(id: String, title: String, emulator: Emulator, path: String = "/storage/emulated/0/Roms/DS/$id.sav", generation: Int = 5) =
        Game(id, title, generation, emulator, path)

    private val games = listOf(
        game("card", "Negra 2", Emulator.AZAHAR),
        game("white", "Blanca", Emulator.MELONDS),
        game("old", "Negra 2", Emulator.MELONDS),
        game("recent", "Negra 2", Emulator.MELONDS),
    )
    private val played = mapOf("card" to 9L, "white" to 1L, "old" to 2L, "recent" to 3L)

    @Test
    fun oneEntryPerTitleLedByTheLastPlayedAnEmulatorReads() {
        val families = familiesOf(games, emptySet()) { played.getValue(it.id) }
        assertEquals(listOf("recent", "white"), families.map { it.lead.id })
        assertEquals(listOf("recent", "old", "card"), families.first().members.map { it.id })
    }

    @Test
    fun theChosenSaveLeads() {
        assertEquals("card", familiesOf(games, setOf("card")) { played.getValue(it.id) }.first().lead.id)
    }

    @Test
    fun labelsTellTheSavesOfATitleApart() {
        assertEquals("melonDS · Roms/DS", games[2].whereLabel())
        val linked = "content://com.android.externalstorage.documents/tree/primary%3ARoms/document/primary%3ARoms%2FGba%2Fa.sav"
        assertEquals("My Boy! · Roms/Gba", game("a", "Esmeralda", Emulator.MYBOY, linked, 3).whereLabel())
        val eden = "/storage/emulated/0/Android/data/dev.eden.eden_emulator/files/nand/user/save/0000000000000000/869C257F2E192DFA/0100ABF008968000/main"
        assertEquals("Eden", game("s", "Espada", Emulator.EDEN, eden, 8).whereLabel())
    }
}
