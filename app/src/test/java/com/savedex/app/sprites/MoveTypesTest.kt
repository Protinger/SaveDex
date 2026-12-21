package com.savedex.app.sprites

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveTypesTest {

    private val sample = listOf(
        "id\tname\ttype\tearlier",
        "1\tDestructor\tNormal\t",
        "2\tGolpe Kárate\tLucha\t1:Normal",
        "44\tMordisco\tSiniestro\t1:Normal",
        "174\tMaldición\tFantasma\t4:???",
        "204\tEncanto\tHada\t5:Normal",
        "300\tDos tipos\tFuego\t2:Agua,4:Planta",
    ).joinToString("\n")

    private val table = MoveTypes.parse(sample)

    @Test
    fun currentTypeIsUsedWithoutAGeneration() {
        assertEquals("Normal", MoveTypes.typeOf(table, "Destructor", null))
        assertEquals("Fantasma", MoveTypes.typeOf(table, "Maldición", null))
        assertEquals("Hada", MoveTypes.typeOf(table, "Encanto", null))
    }

    @Test
    fun generationOverrideGivesTheEarlierType() {
        // Bite was Normal in Gen 1 and Dark from Gen 2.
        assertEquals("Normal", MoveTypes.typeOf(table, "Mordisco", 1))
        assertEquals("Siniestro", MoveTypes.typeOf(table, "Mordisco", 2))
        assertEquals("Siniestro", MoveTypes.typeOf(table, "Mordisco", 9))
        // Curse had no type ("???") up to Gen 4, Ghost from Gen 5.
        assertEquals("???", MoveTypes.typeOf(table, "Maldición", 2))
        assertEquals("???", MoveTypes.typeOf(table, "Maldición", 4))
        assertEquals("Fantasma", MoveTypes.typeOf(table, "Maldición", 5))
        // Charm was Normal before Gen 6 and Fairy from Gen 6.
        assertEquals("Normal", MoveTypes.typeOf(table, "Encanto", 5))
        assertEquals("Hada", MoveTypes.typeOf(table, "Encanto", 6))
    }

    @Test
    fun severalChangesPickTheRightGeneration() {
        assertEquals("Agua", MoveTypes.typeOf(table, "Dos tipos", 1))
        assertEquals("Agua", MoveTypes.typeOf(table, "Dos tipos", 2))
        assertEquals("Planta", MoveTypes.typeOf(table, "Dos tipos", 3))
        assertEquals("Planta", MoveTypes.typeOf(table, "Dos tipos", 4))
        assertEquals("Fuego", MoveTypes.typeOf(table, "Dos tipos", 5))
    }

    @Test
    fun unknownMovesHaveNoType() {
        assertNull(MoveTypes.typeOf(table, "Movimiento inventado", null))
        assertNull(MoveTypes.typeOf(table, "", 9))
    }

    @Test
    fun namesAreMatchedAfterTrimming() {
        assertEquals("Lucha", MoveTypes.typeOf(table, "  Golpe Kárate ", null))
    }

    @Test
    fun committedTableParsesWithEveryMove() {
        val file = File("src/main/assets/dex/move_types.tsv")
        assertTrue("run the tests from the app module", file.isFile)
        val rows = file.readLines(Charsets.UTF_8).drop(1).filter { it.isNotBlank() }
        assertEquals(920, rows.size)
        val full = MoveTypes.parse(file.readText(Charsets.UTF_8))
        // 18 names are shared by two move ids (Max and G-Max forms); the first one is kept.
        assertEquals(902, full.size)
        assertEquals("Normal", MoveTypes.typeOf(full, "Destructor", null))
        assertEquals("Normal", MoveTypes.typeOf(full, "Mordisco", 1))
        assertEquals("Siniestro", MoveTypes.typeOf(full, "Mordisco", 2))
        assertEquals("???", MoveTypes.typeOf(full, "Maldición", 4))
        assertEquals("Normal", MoveTypes.typeOf(full, "Encanto", 5))
        assertEquals("Hada", MoveTypes.typeOf(full, "Encanto", 6))
        assertEquals("Normal", MoveTypes.typeOf(full, "Golpe Kárate", 1))
        assertEquals("Lucha", MoveTypes.typeOf(full, "Golpe Kárate", 2))
    }
}
