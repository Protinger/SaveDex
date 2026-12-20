package com.savedex.app.ui.background

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

internal typealias Op = DrawScope.() -> Unit
internal typealias Pt = Pair<Float, Float>

internal const val PI_F = 3.1415927f
internal const val TAU_F = 6.2831855f

internal fun k(hex: Int, a: Float = 1f) =
    Color(((hex shr 16) and 255) / 255f, ((hex shr 8) and 255) / 255f, (hex and 255) / 255f, a)

internal fun mixc(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t,
    a.blue + (b.blue - a.blue) * t, a.alpha + (b.alpha - a.alpha) * t,
)

internal fun al(c: Color, a: Float) = c.copy(alpha = a)
internal fun fmod(a: Float, b: Float) = a - b * floor(a / b)
internal fun p(x: Float, y: Float): Pt = x to y

private fun fnv(s: String): Int {
    var h = -2128831035
    for (ch in s) h = (h xor ch.code) * 16777619
    return h
}

private class Pal(val top: Int, val mid: Int, val hor: Int, val haze: Int, val sun: Int, val cl: Int, val cla: Float)

private val PALS = arrayOf(
    Pal(0x3A82DE, 0x7CC3F2, 0xE0F5F6, 0xCFEAF2, 0xFFF4C4, 0xFFFFFF, 0.85f),
    Pal(0x3B3590, 0xD0668F, 0xFFC47C, 0xF0A68E, 0xFFE6A6, 0xFFB8A2, 0.7f),
    Pal(0x070C2B, 0x1B2A66, 0x4663A4, 0x2F4585, 0xEAF2FF, 0x7F95D0, 0.28f),
)

internal const val CLOUD = 0
internal const val FLAKE = 1
internal const val BUBBLE = 2
internal const val EMBER = 3
internal const val BLADE = 4
internal const val TWINK = 5
internal const val FLICK = 6
internal const val SHIM = 7
internal const val RAY = 8

internal class An(
    val k: Int, val x: Float, val y: Float, val s: Float, val v: Float, val ph: Float, val col: Color,
    val e: Float = 0f, val br: Brush? = null, val path: Path? = null,
)

internal fun DrawScope.softEll(br: Brush, cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float = 1f) {
    translate(cx, cy) {
        scale(rx, ry, Offset.Zero) {
            drawCircle(br, 1f, Offset.Zero, alpha)
        }
    }
}

private fun glowBrush(c: Color) = Brush.radialGradient(
    0f to c, 0.5f to c.copy(alpha = c.alpha * 0.4f), 1f to c.copy(alpha = 0f), center = Offset.Zero, radius = 1f,
)

private fun cloudBrush(c: Color) = Brush.radialGradient(
    0f to c, 0.5f to c.copy(alpha = c.alpha * 0.55f), 1f to c.copy(alpha = 0f), center = Offset.Zero, radius = 1f,
)

internal class Sb(val w: Float, val h: Float, seed: String, forcedTod: Int = -1) {
    val A = w / h
    private val hash = fnv(seed)
    private var st = hash
    val tod: Int
    private val pal: Pal
    private val ca: Float
    private val sa: Float
    val haze: Color
    val backOps = ArrayList<Op>()
    val frontOps = ArrayList<Op>()
    val backAn = ArrayList<An>()
    val frontAn = ArrayList<An>()
    private var frontOn = false

    init {
        repeat(3) { rnd() }
        val t = (hash ushr 7) % 4
        tod = if (forcedTod >= 0) forcedTod else if (t < 2) 0 else t - 1
        pal = PALS[tod]
        val a = (((hash ushr 13) and 255) / 255f - 0.5f) * 0.63f
        ca = cos(a)
        sa = sin(a)
        haze = H_(pal.haze)
    }

    val palTop get() = pal.top
    val palMid get() = pal.mid
    val palHor get() = pal.hor
    val palSun get() = pal.sun
    val palCl get() = pal.cl
    val palCla get() = pal.cla

    fun rnd(): Float {
        st = st * 1664525 + 1013904223
        return (st ushr 8) / 16777216f
    }

    fun rr(a: Float, b: Float) = a + (b - a) * rnd()
    fun ri(n: Int) = (rnd() * n).toInt()

    // colours
    fun hue(c: Color): Color {
        val r = c.red
        val g = c.green
        val b = c.blue
        val co = ca
        val si = sa
        val nr = r * (.213f + co * .787f - si * .213f) + g * (.715f - co * .715f - si * .715f) + b * (.072f - co * .072f + si * .928f)
        val ng = r * (.213f - co * .213f + si * .143f) + g * (.715f + co * .285f + si * .140f) + b * (.072f - co * .072f - si * .283f)
        val nb = r * (.213f - co * .213f - si * .787f) + g * (.715f - co * .715f + si * .715f) + b * (.072f + co * .928f + si * .072f)
        return Color(nr.coerceIn(0f, 1f), ng.coerceIn(0f, 1f), nb.coerceIn(0f, 1f), c.alpha)
    }

    fun H_(hex: Int, a: Float = 1f) = hue(k(hex, a))

    fun grade(c: Color): Color {
        val a = c.alpha
        return when (tod) {
            0 -> Color(c.red + (1 - c.red) * .04f, c.green + (1 - c.green) * .04f, c.blue + (1 - c.blue) * .04f, a)
            1 -> mixc(Color(minOf(1f, c.red * 1.08f + .04f), c.green * .74f + .02f, c.blue * .70f + .05f, a), k(0x6A3A70, a), .18f)
            else -> Color(c.red * .40f + .03f, c.green * .48f + .05f, c.blue * .78f + .12f, a)
        }
    }

    fun L(hex: Int, depth: Float = 1f, a: Float = 1f): Color =
        mixc(grade(hue(k(hex, a))), al(haze, a), (1 - depth) * 0.6f)

    // brushes
    private fun stops(cols: List<Color>) = Array(cols.size) { i -> i / (cols.size - 1f) to cols[i] }

    fun vg(y0: Float, y1: Float, c0: Color, c1: Color, c2: Color? = null, c3: Color? = null, c4: Color? = null, c5: Color? = null): Brush =
        Brush.verticalGradient(*stops(listOfNotNull(c0, c1, c2, c3, c4, c5)), startY = y0 * h, endY = y1 * h)

    fun lg(x0: Float, y0: Float, x1: Float, y1: Float, c0: Color, c1: Color, c2: Color? = null, c3: Color? = null, c4: Color? = null, c5: Color? = null): Brush =
        Brush.linearGradient(*stops(listOfNotNull(c0, c1, c2, c3, c4, c5)), start = Offset(x0 * w, y0 * h), end = Offset(x1 * w, y1 * h))

    private fun add(op: Op) {
        if (frontOn) frontOps.add(op) else backOps.add(op)
    }

    private fun pathOf(pts: List<Pt>, close: Boolean): Path {
        val path = Path()
        for (i in pts.indices) {
            val x = pts[i].first * w
            val y = pts[i].second * h
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        if (close) path.close()
        return path
    }

    // primitives (normalised x/y, radii and widths in units of height)
    fun poly(pts: List<Pt>, br: Brush, a: Float = 1f) {
        val path = pathOf(pts, true)
        add { drawPath(path, br, a) }
    }

    fun poly(pts: List<Pt>, c: Color, a: Float = 1f) {
        val path = pathOf(pts, true)
        add { drawPath(path, c, a) }
    }

    fun rect(x0: Float, y0: Float, x1: Float, y1: Float, br: Brush, a: Float = 1f) {
        val tl = Offset(x0 * w, y0 * h)
        val sz = Size((x1 - x0) * w, (y1 - y0) * h)
        add { drawRect(br, tl, sz, a) }
    }

    fun rect(x0: Float, y0: Float, x1: Float, y1: Float, c: Color, a: Float = 1f) {
        val tl = Offset(x0 * w, y0 * h)
        val sz = Size((x1 - x0) * w, (y1 - y0) * h)
        add { drawRect(c, tl, sz, a) }
    }

    fun ell(cx: Float, cy: Float, rx: Float, ry: Float, br: Brush, a: Float = 1f) {
        val tl = Offset(cx * w - rx * h, cy * h - ry * h)
        val sz = Size(rx * h * 2, ry * h * 2)
        add { drawOval(br, tl, sz, a) }
    }

    fun ell(cx: Float, cy: Float, rx: Float, ry: Float, c: Color, a: Float = 1f) {
        val tl = Offset(cx * w - rx * h, cy * h - ry * h)
        val sz = Size(rx * h * 2, ry * h * 2)
        add { drawOval(c, tl, sz, a) }
    }

    fun circ(cx: Float, cy: Float, r: Float, br: Brush, a: Float = 1f) {
        val c = Offset(cx * w, cy * h)
        add { drawCircle(br, r * h, c, a) }
    }

    fun circ(cx: Float, cy: Float, r: Float, col: Color, a: Float = 1f) {
        val c = Offset(cx * w, cy * h)
        add { drawCircle(col, r * h, c, a) }
    }

    fun glow(cx: Float, cy: Float, r: Float, col: Color, a: Float = 1f, ry: Float = r) {
        val br = glowBrush(col.copy(alpha = col.alpha * a))
        val px = cx * w
        val py = cy * h
        add { softEll(br, px, py, r * h, ry * h) }
    }

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, wd: Float, col: Color) {
        val s = Offset(x0 * w, y0 * h)
        val e = Offset(x1 * w, y1 * h)
        val sw = max(wd * h, 1f)
        add { drawLine(col, s, e, sw) }
    }

    fun polyline(pts: List<Pt>, wd: Float, col: Color) {
        val path = pathOf(pts, false)
        val st = Stroke(max(wd * h, 1f))
        add { drawPath(path, col, 1f, st) }
    }

    fun front() {
        frontOn = true
    }

    // animated elements
    private fun addAn(a: An) {
        if (frontOn) frontAn.add(a) else backAn.add(a)
    }

    fun cloud(x: Float, y: Float, sz: Float, v: Float, col: Color, fl: Float = 0.45f) =
        addAn(An(CLOUD, x, y, sz, v, 0f, col, fl, cloudBrush(col)))

    fun flake(x: Float, y: Float, sz: Float, v: Float, ph: Float, col: Color) = addAn(An(FLAKE, x, y, sz, v, ph, col))
    fun bubble(x: Float, y: Float, sz: Float, v: Float, ph: Float, col: Color) = addAn(An(BUBBLE, x, y, sz, v, ph, col))
    fun ember(x: Float, y: Float, sz: Float, v: Float, ph: Float, col: Color, rise: Float = 0.3f) =
        addAn(An(EMBER, x, y, sz, v, ph, col, rise, glowBrush(col)))

    fun blade(x: Float, y: Float, sz: Float, v: Float, ph: Float, col: Color, lean: Float = 0f) =
        addAn(An(BLADE, x, y, sz, v, ph, col, lean))

    fun twink(x: Float, y: Float, sz: Float, v: Float, ph: Float, col: Color) = addAn(An(TWINK, x, y, sz, v, ph, col))
    fun flick(x: Float, y: Float, sz: Float, v: Float, ph: Float, col: Color) =
        addAn(An(FLICK, x, y, sz, v, ph, col, 0f, glowBrush(col)))

    fun shim(x: Float, y: Float, sz: Float, v: Float, ph: Float, col: Color) = addAn(An(SHIM, x, y, sz, v, ph, col))
    fun ray(pts: List<Pt>, v: Float, ph: Float, br: Brush, a: Float) =
        addAn(An(RAY, 0f, 0f, a, v, ph, Color.Transparent, 0f, br, pathOf(pts, true)))

    fun vignette() {
        val br = Brush.radialGradient(
            0f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.34f),
            center = Offset.Zero, radius = 1f,
        )
        val rx = 0.95f * A * h
        val ry = 0.95f * h
        val cx = w / 2f
        val cy = h / 2f
        add {
            translate(cx, cy) {
                scale(rx, ry, Offset.Zero) { drawRect(br, Offset(-4f, -4f), Size(8f, 8f)) }
            }
        }
    }
}
