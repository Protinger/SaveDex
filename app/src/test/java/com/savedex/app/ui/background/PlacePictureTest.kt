package com.savedex.app.ui.background

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacePictureTest {

    @Test
    fun interiorsFallBackToTheTownAfterTheGenericPicture() {
        assertEquals(listOf("@centro", "Ciudad Loza"), PlaceNames.candidates("Centro Pokémon · Ciudad Loza"))
        assertEquals(listOf("@tienda", "Ciudad Loza"), PlaceNames.candidates("Tienda · Ciudad Loza"))
        assertEquals(listOf("@gimnasio:Ciudad Loza", "Ciudad Loza"), PlaceNames.candidates("Gimnasio · Ciudad Loza"))
    }

    @Test
    fun exteriorsUseTheirOwnName() {
        assertEquals(listOf("Ruta 4"), PlaceNames.candidates("Ruta 4"))
    }

    @Test
    fun numericSuffixIsDroppedAndTheFirstLetterCapitalised() {
        assertEquals("Resort Hanohano", PlaceNames.normalise("resort Hanohano (2)"))
        assertEquals("Ruta 1", PlaceNames.normalise("  Ruta 1 (02)  "))
    }

    @Test
    fun otherParentheticalsAreTriedWholeThenWithoutTheParenthetical() {
        assertEquals(
            listOf("Ruta 4 (Senda del Parterre)", "Ruta 4"),
            PlaceNames.candidates("Ruta 4 (Senda del Parterre)"),
        )
    }

    @Test
    fun emptyTownsGiveNoKeys() {
        assertEquals(listOf("@centro"), PlaceNames.candidates("Centro Pokémon · "))
    }

    @Test
    fun tableIsKeyedByGroupAndNameAndFirstRowWins() {
        val table = PlaceNames.parseTable(
            """
            G1|Calle Victoria|Calle_Victoria_P1_RAAm.png

            G1|Calle Victoria|Other.png
            XY|@centro|Centro_XY.png
            """.trimIndent(),
        )
        assertEquals("Calle_Victoria_P1_RAAm.png", table[PlaceNames.key("G1", "Calle Victoria")])
        assertEquals("Centro_XY.png", table[PlaceNames.key("XY", "@centro")])
        assertEquals(2, table.size)
    }

    @Test
    fun fileLookupUsesTheCandidatesInOrder() {
        val table = mapOf(
            PlaceNames.key("B2W2", "@centro") to "Centro.jpg",
            PlaceNames.key("B2W2", "Ciudad Loza") to "Loza.png",
        )
        assertEquals("Centro.jpg", PlacePictures.fileFor("B2W2", "Centro Pokémon · Ciudad Loza", table))
        assertEquals("Loza.png", PlacePictures.fileFor("B2W2", "Ciudad Loza (2)", table))
        assertNull(PlacePictures.fileFor("G1", "Ciudad Loza", table))
    }

    @Test
    fun unknownPlacesShowTheRegion() {
        val table = PlaceNames.parseTable(File("src/main/assets/places/wikidex.tsv").readText(Charsets.UTF_8))
        com.savedex.app.sprites.GameGroup.entries.forEach { group ->
            assertEquals(table["${group.name}|@region"], PlacePictures.fileFor(group.name, "Un sitio sin imagen", table))
            assertEquals(false, table["${group.name}|@region"].isNullOrBlank())
        }
        assertEquals("Pueblo_Par_EpEc.png", PlacePictures.fileFor("SWSH", "Galar", table))
    }

    @Test
    fun bundledTableHasOnlyWellFormedRows() {
        val text = File("src/main/assets/places/wikidex.tsv").readText(Charsets.UTF_8)
        val lines = text.lines().filter { it.isNotBlank() }
        assertTrue(lines.size > 1000)
        lines.forEach { line ->
            val cells = line.split('|')
            assertEquals(line, 3, cells.size)
            assertTrue(line, cells.all { it.isNotBlank() })
        }
        assertEquals(lines.size, PlaceNames.parseTable(text).size)
    }

    @Test
    fun serebiiAndWikiDexSources() {
        assertEquals(
            "https://www.serebii.net/pokearth/maps/unova/30.png",
            PlaceNames.urlFor("serebii:pokearth/maps/unova/30.png"),
        )
        assertEquals(
            "https://images.wikidexcdn.net/mwuploads/wikidex/3/39/Pueblo_Paleta_RfVh.png",
            PlaceNames.urlFor("Pueblo_Paleta_RfVh.png"),
        )
    }

    @org.junit.Test
    fun stackedDsShotsAtAnyWholeScale() {
        org.junit.Assert.assertTrue(isStackedDsShot(256, 384))
        org.junit.Assert.assertTrue(isStackedDsShot(512, 768))
        org.junit.Assert.assertFalse(isStackedDsShot(256, 192))
        org.junit.Assert.assertFalse(isStackedDsShot(640, 960))
    }
}
