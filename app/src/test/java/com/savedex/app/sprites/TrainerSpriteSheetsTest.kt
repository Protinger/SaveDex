package com.savedex.app.sprites

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainerSpriteSheetsTest {

    private val games = listOf(
        "RD", "BU", "GN", "YW", "GD", "SI", "C", "R", "S", "E", "FR", "LG", "D", "P", "Pt", "HG", "SS",
        "B", "W", "B2", "W2", "X", "Y", "AS", "OR", "SN", "MN", "US", "UM", "GP", "GE", "SW", "SH", "BD", "SP",
        "PLA", "SL", "VL",
    )

    @Test
    fun everyGameHasASheetForBothGenders() {
        for (game in games) for (female in listOf(false, true)) {
            assertNotNull("$game female=$female", TrainerSheets.find(game, female))
        }
    }

    @Test
    fun unknownGamesHaveNoSheet() {
        assertNull(TrainerSheets.find("ZA", false))
        assertNull(TrainerSheets.find(null, true))
        assertNull(TrainerSheets.find("", false))
    }

    @Test
    fun everyRowIsWellFormed() {
        val entries = TrainerSheets.entries
        assertTrue(entries.size >= games.size)
        for (entry in entries) {
            val sheet = entry.sheet
            assertTrue(entry.game, entry.gender in "mfa")
            assertTrue(sheet.url, sheet.url.startsWith("https://"))
            when (sheet.decode) {
                SheetDecode.Still -> assertTrue(entry.game, sheet.frames.isEmpty())
                else -> {
                    assertEquals(entry.game, 4, sheet.frames.size)
                    assertTrue(entry.game, sheet.frameWidth > 0 && sheet.frameHeight > 0)
                }
            }
            if (sheet.decode == SheetDecode.Gray) assertEquals(3, sheet.palette?.size)
            if (sheet.url.contains("raw.githubusercontent.com")) {
                assertTrue(sheet.url, Regex("/pret/[a-z]+/[0-9a-f]{40}/").containsMatchIn(sheet.url))
            }
        }
    }

    @Test
    fun gameBoyGamesWithOnePlayerIgnoreGender() {
        assertEquals(TrainerSheets.find("GD", false)!!.url, TrainerSheets.find("GD", true)!!.url)
        assertNotEquals(TrainerSheets.find("C", false)!!.url, TrainerSheets.find("C", true)!!.url)
    }

    @Test
    fun gamesSharingAFileKeepTheirOwnColours() {
        assertEquals(TrainerSheets.find("RD", false)!!.url, TrainerSheets.find("BU", false)!!.url)
        assertNotEquals(TrainerSheets.find("RD", false)!!.key, TrainerSheets.find("BU", false)!!.key)
    }

    @Test
    fun lookupIgnoresCase() {
        assertEquals(TrainerSheets.find("Pt", true)!!.key, TrainerSheets.find("PT", true)!!.key)
    }

    @Test
    fun walkFramesAreCutMirroredAndCroppedToOneSize() {
        val sheet = TrainerSheets.parse("T|a|pret:x/${"0".repeat(40)}/a.png|key|4x2|0,1,0,1m").sheet
        val red = 0xFFFF0000.toInt()
        val bg = 0xFF00FF00.toInt()
        // Two 4x2 frames side by side; frame 1 has a pixel at its left edge.
        val pixels = IntArray(8 * 2) { bg }
        pixels[1 * 8 + 1] = red
        pixels[1 * 8 + 4] = red
        val cut = TrainerPixels.cut(sheet, 8, 2, pixels)!!
        assertEquals(4, cut.frames.size)
        assertEquals(cut.width * cut.height, cut.frames[0].size)
        assertEquals(1, cut.height)
        assertEquals(4, cut.width)
        val frame0 = cut.frames[0].toList()
        val frame1 = cut.frames[1].toList()
        assertEquals(listOf(0, red, 0, 0), frame0)
        assertEquals(listOf(red, 0, 0, 0), frame1)
        assertArrayEquals(cut.frames[1].reversedArray(), cut.frames[3])
    }

    @Test
    fun grayDecodeRecoloursAndClearsTheLightestGrey() {
        val sheet = TrainerSheets.find("RD", false)!!
        val palette = sheet.palette!!
        val grey = { level: Int -> (0xFF shl 24) or (level shl 16) or (level shl 8) or level }
        val pixels = IntArray(16 * 96)
        pixels[0] = grey(255)
        pixels[1] = grey(170)
        pixels[2] = grey(85)
        pixels[3] = grey(0)
        val cut = TrainerPixels.cut(sheet, 16, 96, pixels)
        assertNotNull(cut)
        val first = cut!!.frames[0]
        assertTrue(first.any { it == palette[0] })
        assertTrue(first.any { it == palette[1] })
        assertTrue(first.any { it == palette[2] })
        assertTrue(first.none { it != 0 && it !in palette })
    }

    @Test
    fun stillPicturesGetAPaddedBobWithoutLosingPixels() {
        val sheet = TrainerSheets.find("X", false)!!
        val pixels = IntArray(10 * 10)
        pixels[5 * 10 + 5] = 0xFF123456.toInt()
        val cut = TrainerPixels.cut(sheet, 10, 10, pixels)!!
        assertEquals(3, cut.width)
        assertEquals(3, cut.height)
        assertEquals(4, cut.frames.size)
        for (frame in cut.frames) assertEquals(1, frame.count { it != 0 })
        assertNotEquals(cut.frames[0].toList(), cut.frames[1].toList())
        assertEquals(cut.frames[0].toList(), cut.frames[2].toList())
    }

    @Test
    fun gen5PlayersAreWikiDexGifs() {
        val urls = mapOf(
            "B|false" to "https://images.wikidexcdn.net/mwuploads/wikidex/b/bf/Lucho_mini.gif",
            "W|false" to "https://images.wikidexcdn.net/mwuploads/wikidex/b/bf/Lucho_mini.gif",
            "B|true" to "https://images.wikidexcdn.net/mwuploads/wikidex/0/0f/Liza_mini_NB.gif",
            "B2|false" to "https://images.wikidexcdn.net/mwuploads/wikidex/6/60/Rizzo_mini.gif",
            "W2|true" to "https://images.wikidexcdn.net/mwuploads/wikidex/0/08/Nanci_mini.gif",
        )
        for ((key, url) in urls) {
            val (game, female) = key.split('|')
            val sheet = TrainerSheets.find(game, female.toBoolean())!!
            assertEquals(key, url, sheet.url)
            assertEquals(key, SheetDecode.Gif, sheet.decode)
        }
        // Hilda walks on GIF frames 0, 2, 4, 6.
        assertEquals(listOf(0, 2, 4, 6), TrainerSheets.find("B", true)!!.frames.map { it.index })
    }

    @Test
    fun gifFramesAreCroppedToTheirSharedVisibleBounds() {
        val sheet = TrainerSheets.parse("T|a|wikidex:A.gif|gif|4x3|0,2,0,3").sheet
        val red = 0xFFFF0000.toInt()
        fun frame(vararg at: Pair<Int, Int>) = IntArray(12).also { for ((x, y) in at) it[y * 4 + x] = red }
        val gif = GifFrames(
            4, 3,
            listOf(frame(1 to 1), frame(0 to 0), frame(1 to 1, 2 to 1), frame(3 to 1, 3 to 2)),
            IntArray(4) { 100 },
        )
        val cut = TrainerPixels.cutGif(sheet, gif)!!
        assertEquals(4, cut.frames.size)
        // Frame 2 (x 1..2, y 1) and frame 3 (x 3, y 1..2) together span x 1..3, y 1..2.
        assertEquals(3, cut.width)
        assertEquals(2, cut.height)
        assertEquals(listOf(red, 0, 0, 0, 0, 0), cut.frames[0].toList())
        assertEquals(listOf(red, red, 0, 0, 0, 0), cut.frames[1].toList())
        assertEquals(listOf(0, 0, red, 0, 0, red), cut.frames[3].toList())
    }

    @Test
    fun gifWithAnotherCanvasSizeOrTooFewFramesIsRejected() {
        val sheet = TrainerSheets.parse("T|a|wikidex:A.gif|gif|4x3|0,1,2,3").sheet
        val one = IntArray(12) { 0xFFFF0000.toInt() }
        assertNull(TrainerPixels.cutGif(sheet, GifFrames(5, 3, List(4) { IntArray(15) { 1 } }, IntArray(4))))
        assertNull(TrainerPixels.cutGif(sheet, GifFrames(4, 3, List(3) { one }, IntArray(3))))
    }

    @Test
    fun emptySheetsAreRejected() {
        val sheet = TrainerSheets.find("E", false)!!
        assertNull(TrainerPixels.cut(sheet, 144, 32, IntArray(144 * 32)))
        assertNull(TrainerPixels.cut(sheet, 144, 32, IntArray(3)))
    }

    @Test
    fun fallbackWalkerHasAFullCycleForBothOutfits() {
        for (female in listOf(false, true)) {
            val frames = FallbackWalker.frames(female)
            assertEquals(4, frames.size)
            for (frame in frames) {
                assertEquals(FallbackWalker.WIDTH * FallbackWalker.HEIGHT, frame.size)
                assertTrue(frame.any { it != 0 })
            }
            assertArrayEquals(frames[0], frames[2])
            assertTrue(!frames[0].contentEquals(frames[1]))
            assertTrue(!frames[1].contentEquals(frames[3]))
        }
        assertTrue(!FallbackWalker.frames(false)[0].contentEquals(FallbackWalker.frames(true)[0]))
    }

    @Test
    fun groundShadowIsClearedButDarkGreysStay() {
        val shadow = 0xFFB4B4B4.toInt()
        val shorts = 0xFF989898.toInt()
        val cell = IntArray(9) { 0 }.also { it[6] = shadow; it[7] = shorts; it[0] = shadow }
        val out = TrainerPixels.withoutGroundShadow(cell, 3, 3)
        assertEquals(0, out[6])
        assertEquals(shorts, out[7])
        assertEquals(shadow, out[0])
    }
}
