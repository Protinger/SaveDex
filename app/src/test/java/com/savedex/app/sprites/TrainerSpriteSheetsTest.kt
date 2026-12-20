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
        val sheet = TrainerSheets.find("B", false)!!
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
}
