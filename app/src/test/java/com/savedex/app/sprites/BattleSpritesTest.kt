package com.savedex.app.sprites

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BattleSpritesTest {
    private val root =
        "https://raw.githubusercontent.com/PokeAPI/sprites/d7b009d97244ac1454f6ef44ed808ad5b9f8edab/sprites/pokemon/versions/"

    private fun urls(code: String, species: Int, form: Int = 0, shiny: Boolean = false, female: Boolean = false) =
        BattleSprites.candidates(code, species, form, shiny, female).map { it.removePrefix(root) }

    @Test
    fun gen1UsesTransparentCopiesAndYellowHasItsOwnFolder() {
        val expected = listOf("generation-i/red-blue/transparent/25.png", "generation-i/red-blue/25.png")
        assertEquals(expected, urls("RD", 25))
        assertEquals(expected, urls("BU", 25))
        assertEquals(
            listOf("generation-i/yellow/transparent/25.png", "generation-i/yellow/25.png"),
            urls("YW", 25),
        )
        // Gen 1 has no shiny and no female pictures.
        assertEquals(urls("RD", 25), urls("RD", 25, shiny = true, female = true))
    }

    @Test
    fun gen2SplitsGoldSilverAndCrystalAndKeepsShinyAsItIs() {
        assertEquals("generation-ii/gold/transparent/25.png", urls("GD", 25).first())
        assertEquals("generation-ii/silver/transparent/25.png", urls("SI", 25).first())
        assertEquals("generation-ii/crystal/transparent/25.png", urls("C", 25).first())
        assertEquals(listOf("generation-ii/gold/shiny/25.png"), urls("GD", 25, shiny = true))
    }

    @Test
    fun gen3FoldersAndShiny() {
        assertEquals(listOf("generation-iii/ruby-sapphire/1.png"), urls("R", 1))
        assertEquals(listOf("generation-iii/ruby-sapphire/shiny/1.png"), urls("S", 1, shiny = true))
        assertEquals(listOf("generation-iii/emerald/shiny/1.png"), urls("E", 1, shiny = true))
        assertEquals(listOf("generation-iii/firered-leafgreen/1.png"), urls("LG", 1, female = true))
    }

    @Test
    fun gen4UsesFemaleOnlyWhereOneExists() {
        assertEquals(
            listOf("generation-iv/diamond-pearl/female/25.png", "generation-iv/diamond-pearl/25.png"),
            urls("D", 25, female = true),
        )
        assertEquals(listOf("generation-iv/platinum/1.png"), urls("Pt", 1, female = true))
        assertEquals(
            listOf("generation-iv/heartgold-soulsilver/shiny/female/25.png", "generation-iv/heartgold-soulsilver/shiny/25.png"),
            urls("HG", 25, shiny = true, female = true),
        )
    }

    @Test
    fun gen5PrefersTheAnimatedGifAndFallsBackToTheStaticPng() {
        assertEquals(
            listOf("generation-v/black-white/animated/1.gif", "generation-v/black-white/1.png"),
            urls("B2", 1),
        )
        assertEquals(
            listOf(
                "generation-v/black-white/animated/shiny/female/25.gif",
                "generation-v/black-white/animated/shiny/25.gif",
                "generation-v/black-white/shiny/female/25.png",
                "generation-v/black-white/shiny/25.png",
            ),
            urls("W", 25, shiny = true, female = true),
        )
        assertTrue(BattleSprites.isGif(BattleSprites.candidates("B", 1, 0, false, false).first()))
    }

    @Test
    fun formsUseTheirFileAndFallBackToTheBase() {
        // Unown B (form 1): its own file first, then the base picture.
        assertEquals(
            listOf(
                "generation-ii/gold/transparent/201-b.png",
                "generation-ii/gold/201-b.png",
                "generation-ii/gold/transparent/201.png",
                "generation-ii/gold/201.png",
            ),
            urls("GD", 201, form = 1),
        )
        // Deoxys Attack in Black: numeric id 10001, then Deoxys itself.
        assertEquals(
            listOf(
                "generation-v/black-white/animated/10001.gif",
                "generation-v/black-white/10001.png",
                "generation-v/black-white/animated/386.gif",
                "generation-v/black-white/386.png",
            ),
            urls("B", 386, form = 1),
        )
        // Arceus Fire uses the suffix name.
        assertEquals("generation-iv/platinum/493-fire.png", urls("Pt", 493, form = 9).first())
    }

    @Test
    fun otherGamesAndUnknownSpeciesKeepHome() {
        assertTrue(urls("X", 1).isEmpty())
        assertTrue(urls("SL", 25).isEmpty())
        assertTrue(urls("ZZ", 25).isEmpty())
        assertTrue(BattleSprites.candidates(null, 25, 0, false, false).isEmpty())
        assertTrue(urls("RD", 152).isEmpty())
        assertTrue(urls("GD", 252).isEmpty())
        assertTrue(urls("E", 387).isEmpty())
        assertTrue(urls("Pt", 494).isEmpty())
        assertTrue(urls("B", 650).isEmpty())
        assertTrue(urls("B", 0).isEmpty())
    }

    @Test
    fun codesAreCaseInsensitive() {
        assertEquals(urls("PT", 1), urls("pt", 1))
    }

    @Test
    fun backdropTouchingTheEdgeIsClearedButInnerPixelsStay() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        // 5x5: a black ring with a white pixel inside, white around it.
        val pixels = IntArray(25) { white }
        for (y in 1..3) for (x in 1..3) pixels[y * 5 + x] = black
        pixels[2 * 5 + 2] = white
        BattlePixels.clearEdgeBackdrop(pixels, 5, 5)
        assertEquals(0, pixels[0])
        assertEquals(0, pixels[4 * 5 + 4])
        assertEquals(black, pixels[1 * 5 + 1])
        assertEquals(white, pixels[2 * 5 + 2])
    }

    @Test
    fun transparentCornerLeavesThePictureAlone() {
        val pixels = intArrayOf(0, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0)
        val copy = pixels.copyOf()
        BattlePixels.clearEdgeBackdrop(pixels, 2, 2)
        assertArrayEquals(copy, pixels)
    }

    @Test
    fun gifFramesFollowTheirDelays() {
        val gif = GifFrames(1, 1, List(3) { IntArray(1) }, intArrayOf(100, 200, 100))
        assertEquals(0, gif.frameAt(0))
        assertEquals(1, gif.frameAt(100))
        assertEquals(1, gif.frameAt(299))
        assertEquals(2, gif.frameAt(300))
        assertEquals(0, gif.frameAt(400))
    }

    @Test
    fun everyGenerationFillsTheSameBoxAlike() {
        // The same creature filling its canvas: 56 px art of Gen 1, 96 px of Gen 5 and 512 px of HOME.
        val heights = listOf(56, 80, 96, 512).map { side -> BattlePixels.scaleFor(side, side, side, 300f, 300f) * side }
        heights.forEach { assertEquals(heights.first(), it, 0.01f) }
    }

    @Test
    fun smallCreaturesStaySmallerButNeverLost() {
        val big = BattlePixels.scaleFor(96, 96, 96, 300f, 300f) * 96
        val tiny = BattlePixels.scaleFor(20, 20, 96, 300f, 300f) * 20
        assertTrue(tiny < big)
        assertTrue(tiny > 0.7f * 300f)
    }

    @Test
    fun wideAndTallCreaturesNeverLeaveTheBox() {
        listOf(96 to 30, 20 to 96, 1 to 1).forEach { (w, h) ->
            val scale = BattlePixels.scaleFor(w, h, 96, 200f, 120f)
            assertTrue(w * scale <= 200f && h * scale <= 120f)
        }
        assertEquals(0f, BattlePixels.scaleFor(0, 10, 96, 200f, 120f), 0f)
    }
}
