package com.savedex.app.ui.background

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceOpacityTest {
    private val opaque = 0xFF336699.toInt()
    private val clear = 0x00000000

    private fun picture(w: Int, h: Int, fill: (Int, Int) -> Int): IntArray =
        IntArray(w * h) { fill(it % w, it / w) }

    @Test
    fun fullyOpaquePictureCoversAndUsesTheWholePicture() {
        val mask = PlaceOpacity.buildMask(picture(60, 30) { _, _ -> opaque }, 60, 30)
        assertTrue(mask.fullyOpaque)
        assertEquals(CropPlan.Cover, PlaceOpacity.plan(mask, 2f))
        val rect = PlaceOpacity.largestRect(mask, 2f)!!
        assertEquals(60, rect.width)
        assertEquals(30, rect.height)
    }

    @Test
    fun cellIsOpaqueOnlyWhenNinetyFivePercentOfPixelsAre() {
        // One 6x6 cell, 36 pixels: 2 transparent leaves 34/36 = 94.4%.
        val almost = picture(6, 6) { x, y -> if (y == 0 && x < 2) clear else opaque }
        assertTrue(!PlaceOpacity.buildMask(almost, 6, 6).fullyOpaque)
        val enough = picture(6, 6) { x, y -> if (y == 0 && x < 1) clear else opaque }
        assertTrue(PlaceOpacity.buildMask(enough, 6, 6).fullyOpaque)
    }

    @Test
    fun semiTransparentPixelsAreNotOpaque() {
        val faint = picture(12, 12) { _, _ -> 0xF0336699.toInt() }
        assertEquals(0, PlaceOpacity.buildMask(faint, 12, 12).totalOpaque)
    }

    @Test
    fun largestRectAvoidsAHoleAndKeepsTheAspect() {
        // 120x60 picture with a transparent right half-ish band: opaque only for x < 80.
        val mask = PlaceOpacity.buildMask(picture(120, 60) { x, _ -> if (x < 80) opaque else clear }, 120, 60)
        val rect = PlaceOpacity.largestRect(mask, 16f / 9f)!!
        assertTrue(rect.x >= 0 && rect.x + rect.width <= 80)
        assertTrue(rect.y >= 0 && rect.y + rect.height <= 60)
        assertEquals(16f / 9f, rect.width.toFloat() / rect.height, 0.05f)
        // Width 80 would need height 45, which fits, so the best is about that size.
        assertTrue(rect.width >= 72)
        assertTrue(PlaceOpacity.plan(mask, 16f / 9f) is CropPlan.Window)
    }

    @Test
    fun squareAspectInATallOpaqueColumn() {
        val mask = PlaceOpacity.buildMask(picture(100, 100) { x, _ -> if (x in 30 until 60) opaque else clear }, 100, 100)
        val rect = PlaceOpacity.largestRect(mask, 1f)!!
        assertTrue(rect.width in 24..30)
        assertTrue(rect.x >= 30 && rect.x + rect.width <= 60)
    }

    @Test
    fun tinyOpaqueRegionFallsBackToBackfill() {
        // A 6x6 opaque block in a 120x120 picture is far below 20% of the shorter side.
        val mask = PlaceOpacity.buildMask(picture(120, 120) { x, y -> if (x < 6 && y < 6) opaque else clear }, 120, 120)
        assertEquals(CropPlan.Backfill, PlaceOpacity.plan(mask, 1.5f))
    }

    @Test
    fun noOpaqueCellMeansNoRect() {
        val mask = PlaceOpacity.buildMask(IntArray(36 * 36), 36, 36)
        assertNull(PlaceOpacity.largestRect(mask, 1.5f))
        assertEquals(CropPlan.Backfill, PlaceOpacity.plan(mask, 1.5f))
    }

    @Test
    fun partialEdgeCellsAreHandled() {
        val mask = PlaceOpacity.buildMask(picture(50, 31) { _, _ -> opaque }, 50, 31)
        assertTrue(mask.fullyOpaque)
        val rect = PlaceOpacity.largestRect(mask, 1f)!!
        assertEquals(31, rect.height)
    }

    @Test
    fun panWindowStaysInsideTheRegion() {
        val region = PixelRect(10, 20, 160, 90)
        for (phase in listOf(0f, 0.3f, 0.5f, 1f)) {
            val w = PlaceOpacity.panWindow(region, phase)
            assertTrue(w.x >= region.x && w.y >= region.y)
            assertTrue(w.x + w.width <= region.x + region.width)
            assertTrue(w.y + w.height <= region.y + region.height)
            assertEquals(region.width.toFloat() / region.height, w.width.toFloat() / w.height, 0.05f)
        }
    }

    @Test
    fun aspectKeysGroupNearbyAspects() {
        assertEquals(PlaceOpacity.aspectKey(1.78f), PlaceOpacity.aspectKey(1.79f))
        assertTrue(PlaceOpacity.aspectKey(1.2f) != PlaceOpacity.aspectKey(1.78f))
        assertEquals(1.75f, PlaceOpacity.aspectOf(PlaceOpacity.aspectKey(1.78f)), 0.06f)
    }

    @Test
    fun dominantEdgeColourIgnoresTransparentPixels() {
        val green = 0xFF40A040.toInt()
        val pixels = picture(100, 100) { x, y -> if (x < 50) clear else if (y % 10 == 0) opaque else green }
        val colour = PlaceOpacity.dominantEdgeColor(pixels, 100, 100)
        assertNotNull(colour)
        assertEquals(0x40, (colour!! shr 16) and 0xFF)
        assertNull(PlaceOpacity.dominantEdgeColor(IntArray(100), 10, 10))
    }
}
