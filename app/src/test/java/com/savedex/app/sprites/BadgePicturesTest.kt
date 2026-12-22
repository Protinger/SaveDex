package com.savedex.app.sprites

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BadgePicturesTest {

    @Test
    fun parsesGroupIndexNameAndFile() {
        val table = BadgeNames.parse("G1|0|Medalla Roca|Medalla_Roca_RA.png\nC|8|Medalla Roca|Medalla_Roca_RA.png\n")
        assertEquals(BadgeEntry("Medalla Roca", "Medalla_Roca_RA.png"), table[BadgeNames.key("G1", 0)])
        assertEquals(BadgeEntry("Medalla Roca", "Medalla_Roca_RA.png"), table[BadgeNames.key("C", 8)])
        assertNull(table[BadgeNames.key("G1", 1)])
    }

    @Test
    fun wikiDexUrlMatchesTheResearchUrls() {
        // Known URL from the research table (WikiDex serves files at an MD5-derived path).
        assertEquals(
            "https://images.wikidexcdn.net/mwuploads/wikidex/c/c4/Medalla_Roca_RA.png",
            WikiDex.url("Medalla_Roca_RA.png"),
        )
        assertEquals(WikiDex.url("Medalla_Roca_RA.png"), WikiDex.url("Medalla Roca RA.png"))
    }

    @Test
    fun stampsComeFromPokeWiki() {
        assertEquals(
            "https://www.pokewiki.de/images/9/99/SoMo_Stempel_%28Akala-Pr%C3%BCfungen_bestanden%29.png",
            BadgeNames.urlFor("pokewiki:SoMo_Stempel_(Akala-Prüfungen_bestanden).png"),
        )
        assertEquals(WikiDex.url("Medalla_Roca_RA.png"), BadgeNames.urlFor("Medalla_Roca_RA.png"))
    }

    @Test
    fun bundledBadgeTableHasOneRowPerSlot() {
        val text = File("src/main/assets/badges/wikidex.tsv").readText(Charsets.UTF_8)
        val table = BadgeNames.parse(text)
        assertEquals(168, table.size)
        assertEquals(16, table.keys.count { it.startsWith("C|") })
        assertEquals(16, table.keys.count { it.startsWith("HGSS|") })
        listOf("SM", "USUM").forEach { group -> assertEquals(15, table.keys.count { it.startsWith("$group|") }) }
        assertEquals("pokewiki:So_Stempel_(Alola-Pokédex).png", BadgeNames.find(table, "SN", 10)?.file)
        assertEquals("pokewiki:Mo_Stempel_(Alola-Pokédex).png", BadgeNames.find(table, "MN", 10)?.file)
        assertEquals("pokewiki:UM_Stempel_(Alola-Pokédex).png", BadgeNames.find(table, "UM", 10)?.file)
        assertEquals(BadgeNames.find(table, "SN", 1), BadgeNames.find(table, "UM", 1))
        assertNull(BadgeNames.find(table, "SL", 0))
        assertEquals(8, table.keys.count { it.startsWith("BDSP|") })
    }
}
