package com.savedex.app.sprites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BadgeColouringTest {
    private val clear = 0
    private val outline = 0xFF000000.toInt()
    private fun grey(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test
    fun greysTakeTheArtHueOutlinesAndBackgroundStay() {
        // 3x1 sprite: background, light grey, outline.
        val sprite = intArrayOf(clear, grey(208), outline)
        val red = 0xFFE02020.toInt()
        val art = intArrayOf(red, red)
        val out = BadgeColouring.colour(sprite, 3, 1, art, 2, 1)
        assertEquals(clear, out[0])
        assertEquals(outline, out[2])
        val r = (out[1] shr 16) and 0xFF
        val g = (out[1] shr 8) and 0xFF
        assertTrue("red dominates", r > g + 40)
        assertEquals(0xFF, out[1] ushr 24)
    }

    @Test
    fun transparentArtFallsBackToTheNearestColouredPixel() {
        val sprite = intArrayOf(grey(176), grey(176))
        val blue = 0xFF2040E0.toInt()
        val art = intArrayOf(0, blue)
        val out = BadgeColouring.colour(sprite, 2, 1, art, 2, 1)
        val b0 = out[0] and 0xFF
        val r0 = (out[0] shr 16) and 0xFF
        assertTrue(b0 > r0)
        assertNotEquals(grey(176), out[0])
    }

    @Test
    fun artFileFromSpanishName() {
        assertEquals("Medalla_Arcoíris.png", BadgeColouring.artFile("Medalla Arcoíris"))
    }
}
