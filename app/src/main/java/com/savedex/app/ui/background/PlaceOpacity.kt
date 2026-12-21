package com.savedex.app.ui.background

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A rectangle in picture pixels. */
data class PixelRect(val x: Int, val y: Int, val width: Int, val height: Int) {
    val shorterSide: Int get() = min(width, height)
}

/**
 * Coarse opacity of a picture: the picture is cut into square cells and a cell is opaque when almost all of its
 * pixels are. [opaqueCount] answers "how many opaque cells are inside this block" in constant time through a
 * summed-area table. No Android types, so it runs in unit tests.
 */
class OpacityMask internal constructor(
    val width: Int,
    val height: Int,
    val cell: Int,
    val cols: Int,
    val rows: Int,
    private val opaque: BooleanArray,
    private val sat: IntArray,
) {
    val totalOpaque: Int get() = sat[(rows) * (cols + 1) + cols]
    val fullyOpaque: Boolean get() = totalOpaque == cols * rows

    fun isOpaque(col: Int, row: Int): Boolean = opaque[row * cols + col]

    /** Opaque cells in columns [c0, c1) and rows [r0, r1). */
    fun opaqueCount(c0: Int, r0: Int, c1: Int, r1: Int): Int {
        val stride = cols + 1
        return sat[r1 * stride + c1] - sat[r0 * stride + c1] - sat[r1 * stride + c0] + sat[r0 * stride + c0]
    }
}

/** How a picture is laid over an area of a given aspect ratio. */
sealed interface CropPlan {
    /** Fully opaque: today's cover crop of the whole picture, with the slow pan over what overflows. */
    data object Cover : CropPlan

    /** Holes exist: only [region], a fully opaque rectangle with the area's aspect, is drawn, panning inside it. */
    data class Window(val region: PixelRect) : CropPlan

    /** The opaque part is too small to use: composite the whole picture over a solid fill of its edge colour. */
    data object Backfill : CropPlan
}

/** Pure helpers that keep transparent holes of WikiDex maps out of the drawn area. */
object PlaceOpacity {
    const val CELL = 6
    const val OPAQUE_ALPHA = 250
    /** Fraction of a cell's pixels that must be opaque for the cell to count as opaque. */
    const val OPAQUE_FRACTION = 0.95
    /** Smallest acceptable opaque rectangle, as a fraction of the picture's shorter side. */
    const val MIN_SIDE_FRACTION = 0.2f
    /** Part of the opaque rectangle the pan window covers, so there is room to move. */
    const val PAN_WINDOW_FRACTION = 0.9f
    private const val ASPECT_STEP = 0.05f

    /** Aspect ratios within 0.05 of each other share one cached plan. */
    fun aspectKey(aspect: Float): Int = (aspect / ASPECT_STEP).roundToInt().coerceAtLeast(1)

    fun aspectOf(key: Int): Float = key * ASPECT_STEP

    /** Builds the mask of ARGB [pixels] (row-major, [width] x [height]). */
    fun buildMask(pixels: IntArray, width: Int, height: Int, cell: Int = CELL): OpacityMask {
        require(width > 0 && height > 0 && cell > 0 && pixels.size >= width * height)
        val cols = (width + cell - 1) / cell
        val rows = (height + cell - 1) / cell
        val counts = IntArray(cols * rows)
        for (y in 0 until height) {
            val rowBase = (y / cell) * cols
            val line = y * width
            for (x in 0 until width) {
                if ((pixels[line + x] ushr 24) >= OPAQUE_ALPHA) counts[rowBase + x / cell]++
            }
        }
        val opaque = BooleanArray(cols * rows)
        val stride = cols + 1
        val sat = IntArray((rows + 1) * stride)
        for (r in 0 until rows) {
            val ch = min(cell, height - r * cell)
            var rowSum = 0
            for (c in 0 until cols) {
                val cw = min(cell, width - c * cell)
                val isOpaque = counts[r * cols + c] >= OPAQUE_FRACTION * cw * ch
                opaque[r * cols + c] = isOpaque
                if (isOpaque) rowSum++
                sat[(r + 1) * stride + c + 1] = sat[r * stride + c + 1] + rowSum
            }
        }
        return OpacityMask(width, height, cell, cols, rows, opaque, sat)
    }

    /**
     * The largest fully opaque rectangle whose width / height is [aspect], found by binary search on its size with
     * every position checked through the summed-area table. Null when not even one cell fits. The result has
     * exactly the requested aspect (up to rounding to whole pixels).
     */
    fun largestRect(mask: OpacityMask, aspect: Float): PixelRect? {
        if (aspect <= 0f || mask.totalOpaque == 0) return null
        fun cellsHigh(wc: Int): Int = max(1, (wc / aspect).roundToInt())
        var lo = 0
        var hi = min(mask.cols, ((mask.rows + 0.5f) * aspect).toInt()).coerceAtLeast(1)
        var best: IntArray? = null
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            val found = findPosition(mask, mid, cellsHigh(mid))
            if (found != null) {
                best = found
                lo = mid
            } else {
                hi = mid - 1
            }
        }
        val b = best ?: return null
        val x0 = b[0] * mask.cell
        val y0 = b[1] * mask.cell
        val x1 = min(mask.width, (b[0] + b[2]) * mask.cell)
        val y1 = min(mask.height, (b[1] + b[3]) * mask.cell)
        val w = x1 - x0
        val h = y1 - y0
        // Trim to the exact aspect, centred, so the crop is not distorted.
        val (fw, fh) = if (w.toFloat() / h > aspect) (h * aspect).toInt().coerceAtLeast(1) to h
        else w to (w / aspect).toInt().coerceAtLeast(1)
        return PixelRect(x0 + (w - fw) / 2, y0 + (h - fh) / 2, fw, fh)
    }

    private fun findPosition(mask: OpacityMask, wc: Int, hc: Int): IntArray? {
        if (wc > mask.cols || hc > mask.rows) return null
        val need = wc * hc
        for (r in 0..mask.rows - hc) {
            for (c in 0..mask.cols - wc) {
                if (mask.opaqueCount(c, r, c + wc, r + hc) == need) return intArrayOf(c, r, wc, hc)
            }
        }
        return null
    }

    /** Chooses how to draw a picture over an area of [aspect]. */
    fun plan(mask: OpacityMask, aspect: Float): CropPlan {
        if (mask.fullyOpaque) return CropPlan.Cover
        val rect = largestRect(mask, aspect) ?: return CropPlan.Backfill
        val shorter = min(mask.width, mask.height)
        return if (rect.shorterSide < MIN_SIDE_FRACTION * shorter) CropPlan.Backfill else CropPlan.Window(rect)
    }

    /** The source rectangle to draw for [region] at pan [phase] 0..1: a slightly smaller window sliding inside it. */
    fun panWindow(region: PixelRect, phase: Float): PixelRect {
        val w = max(1, (region.width * PAN_WINDOW_FRACTION).toInt())
        val h = max(1, (region.height * PAN_WINDOW_FRACTION).toInt())
        val p = phase.coerceIn(0f, 1f)
        return PixelRect(
            region.x + ((region.width - w) * p).roundToInt(),
            region.y + ((region.height - h) * p).roundToInt(),
            w,
            h,
        )
    }

    /**
     * The most common colour among the opaque pixels, looking at the picture's border first (the area a hole
     * would continue from) and at every pixel when the border is all transparent. ARGB, or null when nothing is opaque.
     */
    fun dominantEdgeColor(pixels: IntArray, width: Int, height: Int): Int? {
        val border = max(1, min(width, height) / 50)
        return dominant(pixels, width, height, edgeOnly = border) ?: dominant(pixels, width, height, edgeOnly = 0)
    }

    private fun dominant(pixels: IntArray, width: Int, height: Int, edgeOnly: Int): Int? {
        val counts = IntArray(4096)
        val sums = LongArray(4096 * 3)
        var any = false
        for (y in 0 until height) {
            val inBand = edgeOnly == 0 || y < edgeOnly || y >= height - edgeOnly
            for (x in 0 until width) {
                if (!inBand && x >= edgeOnly && x < width - edgeOnly) continue
                val p = pixels[y * width + x]
                if ((p ushr 24) < OPAQUE_ALPHA) continue
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val bucket = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                counts[bucket]++
                sums[bucket * 3] += r.toLong()
                sums[bucket * 3 + 1] += g.toLong()
                sums[bucket * 3 + 2] += b.toLong()
                any = true
            }
        }
        if (!any) return null
        var top = 0
        for (i in counts.indices) if (counts[i] > counts[top]) top = i
        val n = counts[top].toLong()
        val r = (sums[top * 3] / n).toInt()
        val g = (sums[top * 3 + 1] / n).toInt()
        val b = (sums[top * 3 + 2] / n).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
