package com.savedex.app.sprites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EggSpritesTest {
    private val api = "https://raw.githubusercontent.com/PokeAPI/sprites/d7b009d97244ac1454f6ef44ed808ad5b9f8edab/sprites/pokemon/versions/"

    @Test
    fun battleEggsComeFromTheGamesOwnFiles() {
        assertTrue(BattleSprites.eggCandidates("C", 1).single().endsWith("pokecrystal/96e5274b540c3b7f82be6622c18b6c419ea81f72/gfx/pokemon/egg/front.png"))
        assertTrue(BattleSprites.eggCandidates("R", 1).single().contains("pokeruby/") && BattleSprites.eggCandidates("R", 1).single().endsWith("egg/pic.png"))
        assertTrue(BattleSprites.eggCandidates("E", 1).single().contains("pokeemerald/"))
        assertTrue(BattleSprites.eggCandidates("LG", 1).single().contains("pokefirered/"))
        assertTrue(BattleSprites.eggCandidates("Pt", 1).single().endsWith("pokeplatinum/27d419a6588771fdef357c8129840139e7d052ab/res/pokemon/egg/front.png"))
        assertEquals(BattleSprites.eggCandidates("D", 1), BattleSprites.eggCandidates("Pt", 1))
        assertEquals(listOf(api + "generation-iv/heartgold-soulsilver/egg.png"), BattleSprites.eggCandidates("HG", 1))
        assertEquals(listOf(api + "generation-v/black-white/egg.png"), BattleSprites.eggCandidates("B2", 1))
    }

    @Test
    fun manaphyEggComesFirstWhereOneExists() {
        assertEquals(
            listOf(api + "generation-v/black-white/egg-manaphy.png", api + "generation-v/black-white/egg.png"),
            BattleSprites.eggCandidates("W", 490),
        )
        assertEquals(api + "generation-iv/heartgold-soulsilver/egg-manaphy.png", BattleSprites.eggCandidates("SS", 490).first())
    }

    @Test
    fun gen6PlusBankAndGen1UseTheHomeEgg() {
        for (code in listOf("X", "SN", "SW", "SL", "GE", "BD", "PLA", "RD", null, "??")) {
            assertEquals(listOf(BoxIcons.HOME_EGG_URL), BattleSprites.eggCandidates(code, 25))
        }
        assertTrue(BattleSprites.isSmooth(BoxIcons.HOME_EGG_URL))
    }

    @Test
    fun multiFrameSheetsAreCroppedToTheFirstPicture() {
        val crystal = BattleSprites.eggCandidates("C", 1).single()
        assertEquals(40, BattleSprites.cropFor(crystal)!!.height)
        val platinum = BattleSprites.eggCandidates("PT".lowercase().replaceFirstChar { it.uppercase() }, 1).single()
        assertEquals(80, BattleSprites.cropFor(platinum)!!.width)
        assertEquals(null, BattleSprites.cropFor(BoxIcons.HOME_EGG_URL))
    }

    @Test
    fun boxEggsPerGroup() {
        fun urls(code: String?, species: Int = 25) = BoxIcons.eggSourceFor(code, species).candidates.map { it.imageUrl }
        assertTrue(urls("C").single().endsWith("pokecrystal/96e5274b540c3b7f82be6622c18b6c419ea81f72/gfx/icons/egg.png"))
        assertTrue(urls("S").single().contains("pokeruby/") && urls("S").single().endsWith("graphics/pokemon/egg/icon.png"))
        assertTrue(urls("E").single().contains("pokeemerald/"))
        assertTrue(urls("FR").single().contains("pokefirered/"))
        for (code in listOf("D", "Pt", "HG", "B", "W2")) assertTrue(urls(code).single().contains("pokeplatinum/") && urls(code).single().endsWith("res/pokemon/egg/icon.png"))
        assertEquals(listOf(api + "generation-vii/icons/egg.png"), urls("Y"))
        assertTrue(urls("SW").single().endsWith("icons/pokemon/egg.png"))
        assertTrue(urls("SN", 490).first().endsWith("icons/pokemon/egg-manaphy.png"))
        assertEquals(listOf(BoxIcons.HOME_EGG_URL), urls(null))
        assertEquals(listOf(BoxIcons.HOME_EGG_URL), urls("SL"))
        assertTrue(BoxIcons.eggSourceFor("SL", 1).smooth)
        assertTrue(!BoxIcons.eggSourceFor("E", 1).smooth)
        assertNotNull(BoxIcons.eggSourceFor("RD", 1))
    }

    @Test
    fun eggIconsUsePaletteOneAndAreAnimatedOnlyWhenRecoloured() {
        val emerald = BoxIcons.eggSourceFor("E", 1)
        assertTrue(emerald.animated)
        assertTrue(emerald.candidates.single().recolour.let { it is BoxRecolour.Indexed && it.url.endsWith("icon_palette_1.pal") })
        val platinum = BoxIcons.eggSourceFor("Pt", 1).candidates.single().recolour as BoxRecolour.Indexed
        assertEquals(1, platinum.row)
        assertTrue(!BoxIcons.eggSourceFor("Y", 1).animated)
    }
}
