package com.savedex.app.sprites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeSymbolsTest {

    private val spanishTypes = listOf(
        "Normal", "Lucha", "Volador", "Veneno", "Tierra", "Roca", "Bicho", "Fantasma", "Acero",
        "Fuego", "Agua", "Planta", "Eléctrico", "Psíquico", "Hielo", "Dragón", "Siniestro", "Hada",
    )

    @Test
    fun everySpanishTypeHasItsOwnSymbolFromTheSwordShieldSet() {
        val urls = spanishTypes.map { TypeSymbols.url(it) }
        urls.forEach { assertTrue(it, it!!.startsWith(BASE)) }
        assertEquals(spanishTypes.size, urls.toSet().size)
        assertEquals("$BASE" + "10.png", TypeSymbols.url("Fuego"))
        assertEquals("$BASE" + "13.png", TypeSymbols.url("Eléctrico"))
        assertEquals("$BASE" + "14.png", TypeSymbols.url("Psíquico"))
        assertEquals("$BASE" + "18.png", TypeSymbols.url("Hada"))
    }

    @Test
    fun accentsAndCaseDoNotMatter() {
        assertEquals(TypeSymbols.url("Eléctrico"), TypeSymbols.url("electrico"))
        assertEquals(TypeSymbols.url("Psíquico"), TypeSymbols.url("PSIQUICO"))
        assertEquals(TypeSymbols.url("Dragón"), TypeSymbols.url(" dragon "))
    }

    @Test
    fun unknownTypesHaveNoSymbol() {
        assertNull(TypeSymbols.url("???"))
        assertNull(TypeSymbols.url("Estelar"))
        assertNull(TypeSymbols.url(""))
    }

    private companion object {
        const val BASE =
            "https://raw.githubusercontent.com/PokeAPI/sprites/d7b009d97244ac1454f6ef44ed808ad5b9f8edab/sprites/types/generation-viii/sword-shield/small/"
    }
}
