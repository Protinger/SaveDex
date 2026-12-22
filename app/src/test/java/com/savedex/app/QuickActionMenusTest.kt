package com.savedex.app

import com.savedex.core.domain.SaveContents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickActionMenusTest {
    private val calls = mutableListOf<String>()

    private fun handlers() = GameMenuHandlers(
        details = { calls += "details" },
        move = { calls += "move" },
        transfer = { calls += "transfer" },
        copyToGame = { calls += "copyToGame" },
        sendToBank = { calls += "sendToBank" },
        copyToBank = { calls += "copyToBank" },
        edit = { calls += "edit" },
        create = { calls += "create" },
        reload = { calls += "reload" },
        goToBank = { calls += "goToBank" },
        removeGame = { calls += "removeGame" },
    )

    private val standard = listOf(
        "Ver detalles",
        "Mover",
        "Transferir a otra partida",
        "Copiar a otra partida",
        "Enviar al banco",
        "Copiar al banco",
    )

    @Test
    fun creatureMenuInNormalModeHasNoEditAndNoGameActions() {
        val labels = creatureMenu(advancedMode = false, canMove = true, handlers = handlers()).map { it.label }
        assertEquals(standard, labels)
    }

    @Test
    fun creatureMenuInAdvancedModeEndsWithEdit() {
        val labels = creatureMenu(advancedMode = true, canMove = true, handlers = handlers()).map { it.label }
        assertEquals(standard + "Editar Pokémon", labels)
        listOf("Renombrar caja", "Recargar partida", "Ir al banco", "Crear Pokémon aquí").forEach {
            assertFalse(it in labels)
        }
    }

    @Test
    fun creatureMenuActionsCallTheirHandlers() {
        val items = creatureMenu(advancedMode = true, canMove = true, handlers = handlers())
        items.forEach { it.onSelect() }
        assertEquals(
            listOf("details", "move", "transfer", "copyToGame", "sendToBank", "copyToBank", "edit"),
            calls,
        )
    }

    @Test
    fun emptySlotMenuKeepsGameLevelActions() {
        val labels = emptySlotMenu(advancedMode = false, canReload = true, handlers = handlers()).map { it.label }
        assertEquals(listOf("Recargar partida", "Ir al banco", "Quitar de SaveDex"), labels)
    }

    @Test
    fun emptySlotMenuOffersCreationInAdvancedModeOnly() {
        val advanced = emptySlotMenu(advancedMode = true, canReload = true, handlers = handlers())
        assertEquals("Crear Pokémon aquí", advanced.first().label)
        assertTrue(advanced.last().destructive)
        val elsewhere = emptySlotMenu(advancedMode = true, canReload = true, handlers = handlers(), onEmptySlot = false)
        assertEquals("Crear Pokémon", elsewhere.first().label)
        val onSlotsTab = emptySlotMenu(advancedMode = false, canReload = false, handlers = handlers())
        assertEquals(listOf("Ir al banco", "Quitar de SaveDex"), onSlotsTab.map { it.label })
    }

    @Test
    fun summariesFromEarlierVersionsAreStale() {
        val old = contents()
        assertTrue(old.lacksNewFields())
        assertFalse(old.copy(badges = listOf(true, false), dex = "0").lacksNewFields())
        assertFalse(old.copy(trainerGender = 1, dex = "0").lacksNewFields())
    }

    @Test
    fun summariesWithoutPokedexFlagsAreStale() {
        val current = contents().copy(trainerGender = 1)
        assertTrue(current.lacksNewFields())
        assertFalse(current.copy(dex = "0120").lacksNewFields())
    }

    private fun contents() = SaveContents(
        gameCode = "E", gameName = "Esmeralda", generation = 3, format = "PK3", trainerName = "A",
        trainerId = "1", playTime = "0:00", money = 0, seenCount = 0, caughtCount = 0,
        party = emptyList(), boxes = emptyList(),
    )
}
