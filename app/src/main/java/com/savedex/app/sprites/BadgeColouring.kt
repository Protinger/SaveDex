package com.savedex.app.sprites

/**
 * Gen 3 trainer cards draw every badge in four greys. To show them in colour without inventing new art, the grey
 * game sprite keeps its pixels and shading and takes its colours from the badge's official artwork, laid over the
 * sprite: each grey pixel gets the hue and saturation of the artwork at the same spot, and a lightness mostly
 * taken from its own grey, so the game's shading survives. Outlines and other non-grey pixels stay as they are.
 *
 * Pure ARGB arithmetic, so it runs in unit tests. Nothing here is bundled: both pictures are downloaded at runtime.
 */
object BadgeColouring {
    /** Groups whose badges are greyscale in the game. */
    val GREY_GROUPS = setOf("RS", "E", "FRLG")

    /** WikiDex file of the official artwork for a badge, from its Spanish name ("Medalla Piedra"). */
    fun artFile(badgeName: String): String = badgeName.trim().replace(' ', '_') + ".png"

    /**
     * Recolours [sprite] (ARGB, [width] x [height]) with [art], the artwork already cropped to its opaque bounds
     * and scaled to the sprite's opaque bounds ([artWidth] x [artHeight]). Returns a new array.
     */
    fun colour(sprite: IntArray, width: Int, height: Int, art: IntArray, artWidth: Int, artHeight: Int): IntArray {
        val out = sprite.copyOf()
        val bounds = opaqueBounds(sprite, width, height) ?: return out
        if (artWidth <= 0 || artHeight <= 0 || art.size < artWidth * artHeight) return out
        val usable = BooleanArray(art.size) { isUsableArt(art[it]) }
        if (usable.none { it }) return out
        val hsl = FloatArray(3)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val p = sprite[y * width + x]
                if (!isShadedGrey(p)) continue
                val ax = (x - bounds[0]).coerceIn(0, artWidth - 1)
                val ay = (y - bounds[1]).coerceIn(0, artHeight - 1)
                val source = if (usable[ay * artWidth + ax]) art[ay * artWidth + ax] else nearest(art, usable, artWidth, artHeight, ax, ay)
                toHsl(source, hsl)
                val grey = (p and 0xFF) / 255f
                val lightness = (ART_WEIGHT * hsl[2] + (1 - ART_WEIGHT) * grey * GREY_SCALE).coerceIn(0f, 1f)
                out[y * width + x] = (p and 0xFF000000.toInt()) or fromHsl(hsl[0], hsl[1], lightness)
            }
        }
        return out
    }

    /** Left, top, right (exclusive), bottom (exclusive) of the opaque pixels, or null when there are none. */
    fun opaqueBounds(pixels: IntArray, width: Int, height: Int): IntArray? {
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) for (x in 0 until width) {
            if ((pixels[y * width + x] ushr 24) >= OPAQUE) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        return if (right < 0) null else intArrayOf(left, top, right + 1, bottom + 1)
    }

    private fun isShadedGrey(p: Int): Boolean {
        if ((p ushr 24) < OPAQUE) return false
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return r == g && g == b && r >= MIN_GREY
    }

    private fun isUsableArt(p: Int): Boolean {
        if ((p ushr 24) < OPAQUE) return false
        val max = maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
        return max >= MIN_ART_BRIGHTNESS
    }

    private fun nearest(art: IntArray, usable: BooleanArray, w: Int, h: Int, x: Int, y: Int): Int {
        var best = -1
        var bestDistance = Int.MAX_VALUE
        for (yy in 0 until h) for (xx in 0 until w) {
            val i = yy * w + xx
            if (!usable[i]) continue
            val d = (xx - x) * (xx - x) + (yy - y) * (yy - y)
            if (d < bestDistance) {
                bestDistance = d
                best = i
            }
        }
        return art[best]
    }

    private fun toHsl(argb: Int, out: FloatArray) {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        val d = max - min
        if (d == 0f) {
            out[0] = 0f; out[1] = 0f; out[2] = l
            return
        }
        val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        val h = when (max) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f))
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } / 6f
        out[0] = h; out[1] = s; out[2] = l
    }

    private fun fromHsl(h: Float, s: Float, l: Float): Int {
        val r: Float
        val g: Float
        val b: Float
        if (s == 0f) {
            r = l; g = l; b = l
        } else {
            val q = if (l < 0.5f) l * (1 + s) else l + s - l * s
            val p = 2 * l - q
            r = hue(p, q, h + 1f / 3)
            g = hue(p, q, h)
            b = hue(p, q, h - 1f / 3)
        }
        return (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }

    private fun hue(p: Float, q: Float, tIn: Float): Float {
        var t = tIn
        if (t < 0) t += 1f
        if (t > 1) t -= 1f
        return when {
            t < 1f / 6 -> p + (q - p) * 6 * t
            t < 1f / 2 -> q
            t < 2f / 3 -> p + (q - p) * (2f / 3 - t) * 6
            else -> p
        }
    }

    private fun channel(v: Float): Int = (v * 255f + 0.5f).toInt().coerceIn(0, 255)

    private const val OPAQUE = 128
    private const val MIN_GREY = 60
    private const val MIN_ART_BRIGHTNESS = 40
    private const val ART_WEIGHT = 0.3f
    private const val GREY_SCALE = 0.86f
}
