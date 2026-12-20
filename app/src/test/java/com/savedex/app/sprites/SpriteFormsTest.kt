package com.savedex.app.sprites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteFormsTest {

    private fun candidates(species: Int, form: Int = 0, shiny: Boolean = false, female: Boolean = false) =
        SpriteForms.candidates(SpriteKey(species, form, shiny, female))

    @Test
    fun formsMapToTheirFiles() {
        assertEquals("10100", SpriteForms.formFile(26, 1))
        assertEquals("201-b", SpriteForms.formFile(201, 1))
        assertEquals("10034", SpriteForms.formFile(6, 1))
        assertEquals("666-icy-snow", SpriteForms.formFile(666, 0))
        assertEquals("666", SpriteForms.formFile(666, 6))
    }

    @Test
    fun fallsBackFromFemaleThenToBaseForm() {
        assertEquals(
            listOf("shiny/female/10235.png", "shiny/10235.png", "shiny/female/215.png", "shiny/215.png"),
            candidates(215, form = 1, shiny = true, female = true),
        )
        assertEquals(listOf("female/3.png", "3.png"), candidates(3, female = true))
        assertEquals(listOf("1.png"), candidates(1, form = 7, female = true))
    }

    @Test
    fun unknownSpeciesHaveNoImage() {
        assertTrue(candidates(0).isEmpty())
        assertTrue(candidates(SpriteForms.SPECIES_COUNT + 1).isEmpty())
    }

    @Test
    fun downloadListCoversSpeciesAndForms() {
        val paths = SpriteForms.downloadPaths()
        assertEquals(paths.size, paths.toSet().size)
        assertTrue("1025.png" in paths)
        assertTrue("10326.png" in paths)
    }
}
