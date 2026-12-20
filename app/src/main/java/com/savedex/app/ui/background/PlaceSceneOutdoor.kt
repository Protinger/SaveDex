package com.savedex.app.ui.background

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private fun sky(b: Sb, ov: IntArray? = null, sun: Boolean = true, ncl: Int = 3): Pt {
    val t = ov?.get(0) ?: b.palTop
    val m = ov?.get(1) ?: b.palMid
    val hr = ov?.get(2) ?: b.palHor
    val c = { hx: Int -> if (ov != null) b.L(hx, 1f) else b.H_(hx) }
    b.rect(0f, 0f, 1f, 1f, b.vg(0f, 0.74f, c(t), c(m), c(hr)))
    val sx = 0.58f + 0.30f * b.rnd()
    val s0 = 0.15f + 0.1f * b.rnd()
    val s1 = 0.47f + 0.05f * b.rnd()
    val s2 = 0.16f + 0.1f * b.rnd()
    val sy = when (b.tod) { 0 -> s0; 1 -> s1; else -> s2 }
    val sc = b.H_(b.palSun)
    if (sun) {
        b.glow(sx, sy, 0.75f, sc, if (b.tod < 2) 0.55f else 0.22f, 0.75f)
        b.circ(sx, sy, if (b.tod == 1) 0.06f else 0.045f, sc)
        if (b.tod == 2) {
            b.circ(sx - 0.012f / b.A, sy + 0.01f, 0.014f, k(0xC8D6F2, 0.7f))
            b.circ(sx + 0.014f / b.A, sy - 0.012f, 0.009f, k(0xC8D6F2, 0.6f))
        }
    }
    if (b.tod == 2) {
        for (i in 0 until 48) {
            b.circ(b.rnd(), b.rnd() * 0.55f, 0.0018f + 0.002f * b.rnd(), k(0xFFFFFF, 0.45f + 0.45f * b.rnd()))
        }
        for (i in 0 until 10) {
            b.twink(b.rnd(), b.rnd() * 0.5f, 0.004f, 0.8f + b.rnd() * 1.2f, b.rnd() * 6.28f, k(0xFFFFFF, 0.9f))
        }
    }
    for (i in 0 until ncl) {
        b.cloud(b.rnd() * 1.4f, 0.1f + 0.3f * b.rnd(), 0.05f + 0.05f * b.rnd(), 0.004f + 0.006f * b.rnd(), al(b.H_(b.palCl), b.palCla))
    }
    b.rect(0f, 0.45f, 1f, 0.74f, b.vg(0.45f, 0.74f, al(b.haze, 0f), al(b.haze, 0.55f)))
    b.front()
    return sx to sy
}

private fun hill(b: Sb, base: Float, amp: Float, depth: Float, col: Int, f: Float = 1f, rim: Boolean = true): (Float) -> Float {
    val p0 = b.rnd() * 6.283f
    val p1 = b.rnd() * 6.283f
    val p2 = b.rnd() * 6.283f
    val fy = { x: Float ->
        val v = 0.55f * sin(x * f * 6.283f + p0) + 0.30f * sin(x * f * 13.1f + p1) + 0.15f * sin(x * f * 27.3f + p2)
        base - amp * (0.5f + 0.5f * v)
    }
    val top = b.L(col, depth)
    val bot = mixc(top, al(b.haze, 1f), 0.55f)
    val n = 44
    val pts = ArrayList<Pt>(n + 3)
    for (i in 0..n) {
        val x = -0.01f + 1.02f * i / n
        pts.add(x to fy(x))
    }
    val outline = ArrayList<Pt>(pts)
    outline.add(1.01f to 1.02f)
    outline.add(-0.01f to 1.02f)
    b.poly(outline, b.vg(base - amp, base + 0.12f, top, bot))
    if (rim && b.tod < 2) b.polyline(pts, 0.003f, al(b.H_(b.palSun), 0.35f * depth))
    return fy
}

private fun peak(b: Sb, xc: Float, yt: Float, w: Float, yb: Float, col: Int, depth: Float, snow: Boolean = true) {
    val top = b.L(col, depth)
    val hz = al(b.haze, 1f)
    val lx = xc - w / b.A
    val rx = xc + w / b.A
    val mid = xc + w / b.A * 0.12f
    val lm = ((xc + lx) / 2 + b.rr(-0.012f, 0.012f)) to ((yt + yb) / 2 - 0.03f + b.rr(-0.012f, 0.012f))
    val rm = ((xc + rx) / 2 + b.rr(-0.012f, 0.012f)) to ((yt + yb) / 2 - 0.02f + b.rr(-0.012f, 0.012f))
    val lit = mixc(top, k(0xFFFFFF), 0.12f)
    val dk = mixc(top, k(0x101030), 0.22f)
    b.poly(listOf(xc to yt, lm, lx to yb, mid to yb), b.vg(yt, yb, lit, mixc(lit, hz, 0.6f)))
    b.poly(listOf(xc to yt, mid to yb, rx to yb, rm), b.vg(yt, yb, dk, mixc(dk, hz, 0.6f)))
    if (snow) {
        val sy = yt + (yb - yt) * 0.36f
        val sw = w / b.A * 0.36f
        val sl = b.L(0xFFFFFF, depth)
        val sr = b.L(0xC4D4F0, depth)
        b.poly(
            listOf(
                xc to yt, (xc - sw * 0.9f) to (sy - 0.008f), (xc - sw * 0.5f) to (sy + 0.012f),
                (xc - sw * 0.2f) to (sy - 0.004f), (xc + sw * 0.05f) to (sy + 0.02f), (xc + sw * 0.1f) to (yt + (sy - yt) * 0.7f),
            ),
            sl,
        )
        b.poly(
            listOf(
                xc to yt, (xc + sw * 0.1f) to (yt + (sy - yt) * 0.7f), (xc + sw * 0.05f) to (sy + 0.02f),
                (xc + sw * 0.4f) to (sy - 0.006f), (xc + sw * 0.8f) to (sy + 0.01f),
            ),
            sr,
        )
    }
}

private fun dune(b: Sb, base: Float, amp: Float, depth: Float, col: Int, f: Float) {
    val ph = b.rnd() * 3f
    val top = b.L(col, depth)
    val pts = ArrayList<Pt>(64)
    for (i in 0..60) {
        val x = -0.01f + 1.02f * i / 60
        pts.add(x to (base - amp * (1f - abs(sin(PI_F * x * f * 2f + ph))).pow(0.8f)))
    }
    val outline = ArrayList<Pt>(pts)
    outline.add(1.01f to 1.02f)
    outline.add(-0.01f to 1.02f)
    b.poly(outline, b.vg(base - amp, base + 0.1f, top, mixc(top, k(0xA0603C), 0.35f)))
    b.polyline(pts, 0.003f, al(b.H_(b.palSun), 0.45f * depth))
}

private fun mesa(b: Sb, x: Float, yt: Float, w: Float, yb: Float, col: Int, depth: Float) {
    val c = b.L(col, depth)
    val wn = w / b.A
    b.poly(
        listOf(
            (x - wn) to yb, (x - wn * 0.9f) to (yt + 0.06f), (x - wn * 0.7f) to (yt + 0.06f), (x - wn * 0.65f) to yt,
            (x + wn * 0.55f) to yt, (x + wn * 0.6f) to (yt + 0.05f), (x + wn * 0.85f) to (yt + 0.05f), (x + wn) to yb,
        ),
        b.vg(yt, yb, mixc(c, k(0xFFFFFF), 0.1f), mixc(c, al(b.haze, 1f), 0.5f)),
    )
    b.poly(
        listOf(
            (x + wn * 0.1f) to yt, (x + wn * 0.55f) to yt, (x + wn * 0.6f) to (yt + 0.05f), (x + wn * 0.85f) to (yt + 0.05f),
            (x + wn) to yb, (x + wn * 0.1f) to yb,
        ),
        k(0x301030, 0.25f),
    )
}

private fun frond(b: Sb, x: Float, y: Float, ang: Float, ln: Float, col: Color) {
    val left = ArrayList<Pt>(8)
    val right = ArrayList<Pt>(8)
    for (i in 0 until 8) {
        val t = i / 7f
        val px = x + cos(ang) * ln * t / b.A
        val py = y + sin(ang) * ln * t + ln * 0.55f * t * t
        val w = 0.028f * sin(t * 3f) * (1f - 0.4f * t)
        left.add(px to (py - w))
        right.add(px to (py + w))
    }
    right.reverse()
    b.poly(left + right, col)
}

private fun pine(b: Sb, x: Float, yb: Float, h: Float, col: Int, depth: Float, snow: Boolean = false) {
    val c = b.L(col, depth)
    val lc = mixc(c, k(0xFFFFFF), 0.14f)
    b.rect(x - 0.012f / b.A * h * 4f, yb - h * 0.12f, x + 0.012f / b.A * h * 4f, yb, b.L(0x4A3326, depth))
    val w = h * 0.36f / b.A
    for (i in 0 until 3) {
        val ay = yb - h * (1f - 0.25f * i)
        val by = ay + h * 0.46f
        val hw = w * (0.55f + 0.25f * i)
        b.poly(listOf(x to ay, (x + hw) to by, (x - hw) to by), c)
        b.poly(listOf(x to ay, x to by, (x - hw) to by), lc)
        if (snow) {
            b.poly(listOf(x to ay, (x + hw * 0.5f) to (ay + (by - ay) * 0.5f), (x - hw * 0.5f) to (ay + (by - ay) * 0.5f)), b.L(0xF4FAFF, depth, 0.9f))
        }
    }
}

private fun rtree(b: Sb, x: Float, yb: Float, h: Float, col: Int, depth: Float) {
    val c = b.L(col, depth)
    b.rect(x - 0.01f / b.A * h * 4f, yb - h * 0.4f, x + 0.01f / b.A * h * 4f, yb, b.L(0x5A3E2C, depth))
    val bumps = floatArrayOf(-0.22f, 0.52f, 0.27f, 0.22f, 0.52f, 0.27f, 0f, 0.7f, 0.32f, -0.12f, 0.9f, 0.24f, 0.13f, 0.86f, 0.23f)
    for (i in 0 until 5) {
        b.circ(x + bumps[i * 3] * h / b.A, yb - bumps[i * 3 + 1] * h, bumps[i * 3 + 2] * h, c)
    }
}

private fun blades(b: Sb, n: Int, y0: Float, y1: Float, cols: List<Color>, big: Float, avoid: ((Float, Float) -> Boolean)? = null) {
    for (i in 0 until n) {
        val y = b.rr(y0, y1)
        val x = b.rnd() * 1.06f - 0.03f
        val s = big * (0.35f + 0.65f * (y - y0) / max(0.01f, y1 - y0))
        if (avoid != null && avoid(x, y)) continue
        val c = cols[b.ri(cols.size)]
        for (q in 0 until 2) {
            b.blade(x + (q - 0.5f) * 0.006f, y, s * (0.75f + 0.25f * b.rnd()), b.rr(1.2f, 2.2f), b.rnd() * 6.28f, c, (q - 0.5f) * 0.5f)
        }
    }
}

private fun trail(b: Sb, y0: Float, hw0: Float, hw1: Float, c0: Int, c1: Int) {
    b.poly(listOf((0.5f - hw0) to y0, (0.5f + hw0) to y0, (0.5f + hw1) to 1.01f, (0.5f - hw1) to 1.01f), b.vg(y0, 1f, b.L(c0), b.L(c1)))
    for (i in 1 until 4) {
        val y = y0 + (1f - y0) * (i / 4f).pow(1.5f)
        val w = hw0 + (hw1 - hw0) * (y - y0) / (1f - y0)
        b.line(0.5f - w, y, 0.5f + w, y, 0.002f, k(0, 0.1f))
    }
    b.line(0.5f - hw0, y0, 0.5f - hw1, 1.01f, 0.003f, k(0xFFFFFF, 0.2f))
}

private fun ground(b: Sb, y0: Float, c0: Int, c1: Int, d: Float = 1f) {
    b.rect(0f, y0, 1f, 1.01f, b.vg(y0, 1f, b.L(c0, d), b.L(c1, d)))
    b.line(0f, y0, 1f, y0, 0.003f, al(b.H_(b.palSun), if (b.tod < 2) 0.25f else 0.08f))
}

private fun flower(b: Sb) = b.L(intArrayOf(0xFFE066, 0xFF8FA8, 0xFFFFFF)[b.ri(3)])

internal fun route(b: Sb) {
    sky(b)
    hill(b, 0.55f, 0.14f, 0.15f, 0x6FA7B8, 0.8f)
    val fm = hill(b, 0.63f, 0.08f, 0.45f, 0x5DAA6C, 1.3f)
    for (i in 0 until 7) {
        val x = b.rnd()
        rtree(b, x, fm(x) + 0.02f, 0.07f, 0x3F8F54, 0.5f)
    }
    hill(b, 0.71f, 0.05f, 0.75f, 0x4DA45C, 1.6f)
    ground(b, 0.74f, 0x56B05F, 0x3B9150)
    val ph = b.rnd() * 6f
    val amp = b.rr(0.05f, 0.12f)
    val cx = { y: Float -> 0.5f + amp * sin((1.02f - y) * 5f + ph) * (1.02f - y) * 3f }
    val hw = { y: Float -> 0.012f + 0.16f * (y - 0.7f) / 0.32f }
    val left = ArrayList<Pt>(16)
    val right = ArrayList<Pt>(16)
    for (i in 0..14) {
        val y = 0.7f + 0.33f * i / 14f
        left.add((cx(y) - hw(y)) to y)
        right.add((cx(y) + hw(y)) to y)
    }
    val outline = ArrayList<Pt>(left)
    outline.addAll(right.reversed())
    b.poly(outline, b.vg(0.7f, 1f, b.L(0xD7BE86, 0.8f), b.L(0xEAD3A0)))
    b.polyline(left, 0.003f, b.L(0x9C8458, 0.9f, 0.6f))
    b.polyline(right, 0.003f, b.L(0x9C8458, 0.9f, 0.6f))
    for (i in 0 until 6) {
        val x0 = b.rr(0.05f, 0.9f)
        b.circ(x0, b.rr(0.8f, 0.97f), 0.006f, flower(b))
    }
    for (i in 0 until 6) {
        val x = 0.05f + 0.055f * i
        b.rect(x - 0.003f, 0.7f, x + 0.003f, 0.75f, b.L(0xB58A5A, 0.6f))
    }
    b.rect(0.05f, 0.712f, 0.05f + 0.055f * 5, 0.719f, b.L(0xB58A5A, 0.6f))
    b.rect(0.05f, 0.728f, 0.05f + 0.055f * 5, 0.735f, b.L(0xB58A5A, 0.6f))
    blades(b, 30, 0.76f, 0.99f, listOf(b.L(0x6CC25A), b.L(0x3F9A48), b.L(0x8ED35E)), 0.085f) { x, y -> abs(x - cx(y)) < hw(y) + 0.03f }
}

private fun house(b: Sb, x: Float, yb: Float, w: Float, h: Float, roof: Int, wall: Int, depth: Float) {
    val wn = w / b.A
    b.rect(x - wn / 2, yb - h, x + wn / 2, yb, b.vg(yb - h, yb, b.L(wall, depth), mixc(b.L(wall, depth), k(0x502040), 0.15f)))
    val ov = wn * 0.12f
    val ry = yb - h - w * 0.5f
    b.poly(listOf((x - wn / 2 - ov) to (yb - h), x to ry, (x + wn / 2 + ov) to (yb - h)), b.L(roof, depth))
    b.poly(listOf((x - wn / 2 - ov) to (yb - h), x to ry, x to (yb - h)), mixc(b.L(roof, depth), k(0xFFFFFF), 0.16f))
    val lc = if (b.tod > 0) b.H_(0xFFD27A) else b.L(0x9CC6E6, depth)
    for (q in intArrayOf(-1, 1)) {
        b.rect(x + q * wn * 0.26f - wn * 0.07f, yb - h * 0.68f, x + q * wn * 0.26f + wn * 0.07f, yb - h * 0.38f, lc)
    }
    b.rect(x - wn * 0.08f, yb - h * 0.45f, x + wn * 0.08f, yb, b.L(0x7A4A30, depth))
}

internal fun town(b: Sb) {
    sky(b)
    hill(b, 0.54f, 0.13f, 0.15f, 0x78AEBE, 0.7f)
    val fm = hill(b, 0.64f, 0.07f, 0.4f, 0x5BA86A, 1.1f)
    for (i in 0 until 9) {
        val x = b.rnd()
        rtree(b, x, fm(x) + 0.02f, 0.06f, 0x3F8F54, 0.4f)
    }
    val roofs = intArrayOf(0xD9524A, 0x4E7FC4, 0xE09A3C, 0xB2494F)
    val walls = intArrayOf(0xF4E8D0, 0xEFD9B8, 0xF8F2E4)
    for (i in 0 until 6) {
        val x = 0.1f + i * 0.16f + b.rr(-0.02f, 0.02f)
        house(b, x, 0.71f + 0.02f * (i % 2), b.rr(0.15f, 0.22f), b.rr(0.07f, 0.1f), roofs[b.ri(4)], walls[b.ri(3)], 0.7f)
    }
    hill(b, 0.75f, 0.03f, 0.9f, 0x5CB863, 1.8f)
    ground(b, 0.77f, 0x62BE66, 0x3F9A52)
    trail(b, 0.79f, 0.12f, 0.3f, 0xE3D3AE, 0xCDB98D)
    rtree(b, 0.08f, 0.86f, 0.3f, 0x3F9A48, 1f)
    rtree(b, 0.93f, 0.88f, 0.34f, 0x358F44, 1f)
    blades(b, 14, 0.82f, 0.99f, listOf(b.L(0x6CC25A), b.L(0x3F9A48)), 0.07f) { x, _ -> x > 0.26f && x < 0.74f }
    for (i in 0 until 8) {
        b.circ(b.rnd() * 0.24f + (if (i % 2 == 1) 0f else 0.74f), b.rr(0.84f, 0.97f), 0.006f, flower(b))
    }
}

internal fun city(b: Sb) {
    sky(b)
    val cols = intArrayOf(0x7C95B8, 0x5B6F95, 0x3D4E72)
    val wl = if (b.tod > 0) b.H_(0xFFD27A) else b.L(0xBFE0F5, 1f)
    // base, hmin, hmax, wmin, wmax, depth
    val spec = floatArrayOf(
        0.74f, 0.14f, 0.34f, 0.05f, 0.1f, 0.15f,
        0.78f, 0.1f, 0.3f, 0.06f, 0.12f, 0.5f,
        0.82f, 0.08f, 0.2f, 0.07f, 0.14f, 0.85f,
    )
    for (layer in 0 until 3) {
        val base = spec[layer * 6]
        val d = spec[layer * 6 + 5]
        var x = -0.02f
        while (x < 1.02f) {
            val w = b.rr(spec[layer * 6 + 3], spec[layer * 6 + 4])
            val h = b.rr(spec[layer * 6 + 1], spec[layer * 6 + 2])
            val wn = w / b.A * 1.6f
            val c = b.L(cols[layer], d)
            b.rect(x, base - h, x + wn, base + 0.05f, b.vg(base - h, base, mixc(c, k(0xFFFFFF), 0.1f), c))
            if (b.rnd() > 0.55f) b.line(x + wn / 2, base - h, x + wn / 2, base - h - 0.05f, 0.003f, c)
            if (b.rnd() > 0.6f) b.rect(x + wn * 0.2f, base - h - 0.02f, x + wn * 0.8f, base - h, c)
            val cw = 0.012f / b.A * 1.4f
            val ch = 0.016f
            val nx = max(1, (wn * 0.8f / (cw * 2)).toInt())
            val ny = (h / (ch * 2)).toInt()
            for (iy in 0 until ny) {
                for (ix in 0 until nx) {
                    if (layer == 0 && b.rnd() > 0.35f) continue
                    if ((if (b.tod > 0) 0.5f else 0.7f) > b.rnd()) {
                        val px = x + wn * 0.1f + ix * cw * 2.2f
                        val py = base - h + 0.02f + iy * ch * 2
                        val a = if (b.tod > 0) (if (layer > 0) 0.9f else 0.4f) else 0.45f + 0.1f * layer
                        b.rect(px, py, px + cw, py + ch, al(wl, a))
                    }
                }
            }
            x += wn * b.rr(0.9f, 1.15f)
        }
    }
    ground(b, 0.82f, 0x4F5565, 0x2D3140, 1f)
    b.rect(0f, 0.82f, 1f, 0.835f, b.L(0x8C93A5))
    for (i in 0 until 7) {
        val x = 0.04f + i * 0.16f
        b.rect(x, 0.93f, x + 0.07f, 0.945f, al(b.L(0xFFF1B0), 0.75f))
    }
    if (b.tod > 0) {
        for (x in floatArrayOf(0.1f, 0.9f)) {
            b.line(x, 0.62f, x, 0.82f, 0.006f, b.L(0x30343F))
            b.glow(x, 0.62f, 0.1f, k(0xFFD680), 0.8f)
            b.flick(x, 0.62f, 0.1f, 2f, x * 9f, k(0xFFD680, 0.5f))
        }
    }
}

internal fun forest(b: Sb) {
    sky(b, intArrayOf(0x4E8F9A, 0x9CCDB0, 0xE4F2C4), ncl = 2)
    val broad = b.rnd() > 0.7f
    // yb, h, colour, depth
    val rows = floatArrayOf(0.5f, 0.15f, 0.2f, 0.58f, 0.2f, 0.4f, 0.67f, 0.27f, 0.65f, 0.78f, 0.38f, 0.9f)
    val cols = intArrayOf(0x3E7C6C, 0x2E6B55, 0x245C46, 0x1B4A38)
    for (r in 0 until 4) {
        val yb = rows[r * 3]
        val h = rows[r * 3 + 1]
        val d = rows[r * 3 + 2]
        b.rect(0f, yb - 0.01f, 1f, yb + 0.2f, b.vg(yb - 0.01f, yb + 0.15f, b.L(cols[r], d), b.L(0x1F4A3A, d)))
        var x = -0.02f + b.rnd() * 0.04f
        while (x < 1.04f) {
            val hh = h * b.rr(0.8f, 1.2f)
            val y = yb + b.rr(0f, 0.03f)
            if (broad) rtree(b, x, y, hh, cols[r], d) else pine(b, x, y, hh, cols[r], d)
            x += hh / b.A * b.rr(0.35f, 0.55f)
        }
    }
    ground(b, 0.8f, 0x2E6B3E, 0x1E4A32, 0.95f)
    trail(b, 0.8f, 0.1f, 0.26f, 0x7A5E40, 0x5A432E)
    for (i in 0 until 10) {
        b.ell(b.rr(0.05f, 0.95f), b.rr(0.84f, 0.98f), b.rr(0.01f, 0.02f), 0.006f, b.L(intArrayOf(0xC4772E, 0xE0A23C, 0x8A4A24)[b.ri(3)]))
    }
    for (i in 0 until 4) {
        val sw = b.rr(0.05f, 0.1f)
        val top = 0.9f + b.rr(0f, 0.05f)
        b.ray(
            listOf(top to 0f, (top + sw) to 0f, (top - 0.35f + sw) to 0.9f, (top - 0.35f - 0.05f) to 0.9f),
            0.6f + b.rnd() * 0.5f, b.rnd() * 6f, b.vg(0f, 0.9f, k(0xFFF6C0, 0.55f), k(0xFFF6C0, 0f)), 0.6f,
        )
    }
    for (i in 0 until 16) {
        b.twink(b.rnd(), b.rr(0.45f, 0.9f), 0.004f, b.rr(1f, 2.5f), b.rnd() * 6.28f, k(0xEAFF9A, 0.9f))
    }
    b.cloud(0.2f, 0.72f, 0.18f, 0.003f, k(0xDFF5E6, 0.16f), 0.2f)
}

internal fun cave(b: Sb) {
    b.rect(0f, 0f, 1f, 1f, b.vg(0f, 0.8f, b.H_(0x120F26), b.H_(0x2A2150), b.H_(0x1B1638)))
    val ex = b.rr(0.55f, 0.72f)
    b.glow(ex, 0.5f, 0.5f, k(0xBFE4FF), 0.5f, 0.45f)
    b.ell(ex, 0.52f, 0.11f, 0.17f, b.vg(0.35f, 0.69f, k(0xE6F6FF), k(0xA6D4F4)))
    b.front()
    val rock = b.H_(0x251C40)
    val rockDark = mixc(rock, k(0x000000), 0.3f)
    b.poly(listOf(-0.01f to 0f, 0.12f to 0f, 0.07f to 0.3f, 0.13f to 0.6f, 0.03f to 0.8f, -0.01f to 0.8f), b.vg(0f, 0.8f, rockDark, rock))
    b.poly(listOf(1.01f to 0f, 0.86f to 0f, 0.93f to 0.35f, 0.87f to 0.6f, 0.97f to 0.8f, 1.01f to 0.8f), b.vg(0f, 0.8f, rockDark, rock))
    var x = -0.02f
    while (x < 1.03f) {
        val w = b.rr(0.02f, 0.05f)
        val ln = b.rr(0.05f, 0.28f) * (if (x < 0.3f) 0.5f else 1f)
        b.poly(listOf(x to 0f, (x + w) to 0f, (x + w * 0.45f) to ln), b.vg(0f, ln, mixc(rock, k(0), 0.35f), rock))
        b.poly(listOf((x + w * 0.45f) to ln, (x + w) to 0f, (x + w * 0.6f) to 0f), mixc(rock, k(0x6C5CA8), 0.35f))
        x += w * b.rr(0.5f, 0.9f)
    }
    ground(b, 0.78f, 0x3A2F5C, 0x1E1838, 1f)
    val cr = intArrayOf(0x4FE3E8, 0xC77DFF, 0x6CF0B0)[b.ri(3)]
    val crc = k(cr)
    val cxs = floatArrayOf(b.rr(0.1f, 0.3f), b.rr(0.42f, 0.55f), b.rr(0.8f, 0.92f))
    for (cxx in cxs) {
        val yb = b.rr(0.8f, 0.9f)
        b.flick(cxx, yb - 0.1f, 0.16f, b.rr(1f, 2f), b.rnd() * 6f, al(crc, 0.55f))
        for (q in 0 until 5) {
            val h = b.rr(0.07f, 0.2f)
            val xx = cxx + (q - 2) * 0.012f
            val w = 0.012f / b.A * b.rr(0.8f, 1.4f)
            val lean = (q - 2) * 0.012f
            b.poly(
                listOf(
                    (xx - w) to yb, (xx - w + lean * 0.4f) to (yb - h * 0.75f), (xx + lean) to (yb - h),
                    (xx + w + lean * 0.4f) to (yb - h * 0.75f), (xx + w) to yb,
                ),
                b.vg(yb - h, yb, mixc(crc, k(0xFFFFFF), 0.5f), crc),
            )
            b.poly(
                listOf((xx - w) to yb, (xx - w + lean * 0.4f) to (yb - h * 0.75f), (xx + lean) to (yb - h), (xx + lean * 0.5f) to yb),
                k(0xFFFFFF, 0.28f),
            )
        }
    }
    for (i in 0 until 14) {
        b.twink(b.rnd(), b.rr(0.2f, 0.85f), 0.003f, b.rr(1f, 3f), b.rnd() * 6.28f, al(crc, 0.9f))
    }
    b.cloud(0.5f, 0.8f, 0.2f, 0.004f, k(0x7A6AC8, 0.18f), 0.22f)
}

internal fun mountain(b: Sb) {
    sky(b, ncl = 2)
    peak(b, 0.3f, 0.2f, 0.25f, 0.66f, 0x8DA3C4, 0.2f)
    peak(b, 0.78f, 0.26f, 0.28f, 0.66f, 0x8399BB, 0.25f)
    peak(b, 0.52f, 0.36f, 0.3f, 0.7f, 0x6E86A8, 0.45f)
    b.cloud(0.4f, 0.5f, 0.14f, 0.004f, al(b.H_(b.palCl), b.palCla * 0.8f), 0.2f)
    peak(b, 0.12f, 0.4f, 0.28f, 0.76f, 0x56698C, 0.65f)
    peak(b, 0.9f, 0.44f, 0.25f, 0.76f, 0x4D6082, 0.7f)
    val fm = hill(b, 0.74f, 0.05f, 0.8f, 0x3E7A52, 1.4f)
    for (i in 0 until 10) {
        val x = b.rnd()
        pine(b, x, fm(x) + 0.03f, 0.09f, 0x2F6A48, 0.8f)
    }
    ground(b, 0.78f, 0x7C8A6A, 0x56634E)
    trail(b, 0.79f, 0.1f, 0.26f, 0xB8A98A, 0x9A8C70)
    for (i in 0 until 8) {
        b.ell(b.rr(0.05f, 0.95f), b.rr(0.85f, 0.98f), b.rr(0.01f, 0.025f), 0.01f, b.L(0x6F7480))
    }
    blades(b, 12, 0.82f, 0.99f, listOf(b.L(0x6C9A58)), 0.05f) { x, _ -> x > 0.27f && x < 0.73f }
}

internal fun snow(b: Sb) {
    sky(b, intArrayOf(0x6E9ED6, 0xAFD2EC, 0xEAF6FC), ncl = 3)
    peak(b, 0.68f, 0.3f, 0.3f, 0.66f, 0xB8CBE2, 0.25f)
    peak(b, 0.3f, 0.38f, 0.26f, 0.66f, 0xA6BBD6, 0.35f)
    val fm = hill(b, 0.66f, 0.08f, 0.5f, 0xE6F0FA, 1.2f)
    for (i in 0 until 10) {
        val x = b.rnd()
        pine(b, x, fm(x) + 0.03f, 0.1f, 0x3A6F5F, 0.5f, true)
    }
    val fn = hill(b, 0.74f, 0.06f, 0.8f, 0xF2F8FF, 1.5f)
    for (i in 0 until 7) {
        val x = b.rnd()
        pine(b, x, fn(x) + 0.03f, 0.17f, 0x2F6455, 0.85f, true)
    }
    ground(b, 0.78f, 0xF4FAFF, 0xCFE0F2)
    for (i in 0 until 24) {
        b.twink(b.rnd(), b.rr(0.8f, 0.98f), 0.003f, b.rr(2f, 4f), b.rnd() * 6f, k(0xFFFFFF, 0.95f))
    }
    for (i in 0 until 40) {
        b.flake(b.rnd(), b.rnd(), b.rr(0.003f, 0.007f), b.rr(0.05f, 0.12f), b.rnd() * 6f, k(0xFFFFFF, 0.9f))
    }
}

internal fun desert(b: Sb) {
    sky(b, intArrayOf(0x4A94D8, 0xF2CE8A, 0xFFE9B8), ncl = 2)
    mesa(b, 0.2f, 0.46f, 0.17f, 0.7f, 0xC27B4E, 0.35f)
    mesa(b, 0.8f, 0.52f, 0.13f, 0.7f, 0xB46F46, 0.4f)
    dune(b, 0.68f, 0.07f, 0.35f, 0xE3B676, 0.9f)
    dune(b, 0.75f, 0.07f, 0.6f, 0xE9BD7A, 1.2f)
    for (i in 0 until 3) {
        val x = b.rr(0.1f, 0.9f)
        val h = b.rr(0.07f, 0.12f)
        val c = b.L(0x4F8A4A, 0.7f)
        val w = 0.012f / b.A
        b.rect(x - w, 0.74f - h, x + w, 0.76f, c)
        b.rect(x - w * 4, 0.74f - h * 0.6f, x - w * 3, 0.74f - h * 0.25f, c)
        b.rect(x - w * 4, 0.74f - h * 0.25f, x, 0.74f - h * 0.15f, c)
        b.rect(x + w * 3, 0.74f - h * 0.75f, x + w * 4, 0.74f - h * 0.4f, c)
        b.rect(x, 0.74f - h * 0.4f, x + w * 4, 0.74f - h * 0.3f, c)
    }
    dune(b, 0.82f, 0.05f, 0.85f, 0xF0C685, 0.8f)
    ground(b, 0.8f, 0xF2CF93, 0xD9A767)
    for (i in 0 until 14) {
        val y = b.rr(0.82f, 0.98f)
        val x = b.rnd()
        val pts = ArrayList<Pt>(5)
        for (q in 0 until 5) pts.add((x + q * 0.02f) to (y + 0.004f * sin(q * 1.3f)))
        b.polyline(pts, 0.002f, b.L(0xBE8F55, 1f, 0.5f))
    }
    for (i in 0 until 10) {
        b.shim(b.rnd(), b.rr(0.62f, 0.74f), b.rr(0.05f, 0.12f), b.rr(0.8f, 1.6f), b.rnd() * 6f, k(0xFFFFFF, 0.5f))
    }
}

internal fun beach(b: Sb) {
    val (sx, _) = sky(b, intArrayOf(0x3C9AE6, 0x8AD6F0, 0xE0F8F6), ncl = 3)
    hill(b, 0.585f, 0.04f, 0.2f, 0x6FB0A0, 2.2f)
    b.rect(0f, 0.56f, 1f, 0.78f, b.vg(0.56f, 0.76f, b.L(0x9DEBEA), b.L(0x39C6D4), b.L(0x1C9BC0)))
    b.glow(sx, 0.62f, 0.35f, b.H_(b.palSun), 0.5f, 0.06f)
    for (q in 0 until 3) {
        val y = 0.62f + q * 0.045f
        val pts = ArrayList<Pt>(31)
        for (i in 0..30) pts.add((i / 30f) to (y + 0.006f * sin(i * 0.9f + q * 2f)))
        b.polyline(pts, 0.003f, k(0xFFFFFF, 0.5f))
    }
    for (i in 0 until 16) {
        b.shim(b.rnd(), b.rr(0.58f, 0.74f), b.rr(0.04f, 0.09f), b.rr(0.8f, 1.6f), b.rnd() * 6f, k(0xFFFFFF, 0.8f))
    }
    val shore = ArrayList<Pt>(41)
    for (i in 0..40) shore.add((i / 40f) to (0.745f + 0.012f * sin(i * 0.5f)))
    val outline = ArrayList<Pt>(shore)
    outline.add(1f to 1.01f)
    outline.add(0f to 1.01f)
    b.poly(outline, b.vg(0.74f, 1f, b.L(0xF6E2B0), b.L(0xE2C58D)))
    b.polyline(shore, 0.008f, k(0xFFFFFF, 0.8f))
    b.polyline(shore.map { it.first to (it.second + 0.012f) }, 0.004f, k(0xFFFFFF, 0.4f))
    val tx = 0.88f
    b.polyline(listOf(tx to 0.8f, (tx - 0.01f) to 0.62f, (tx - 0.02f) to 0.48f, (tx - 0.015f) to 0.36f), 0.016f, b.L(0x8A5E3A))
    val angs = floatArrayOf(-3.0f, -2.5f, -1.9f, -1.2f, -0.6f, -0.1f)
    for (i in angs.indices) {
        frond(b, tx - 0.015f, 0.36f, angs[i], 0.2f, b.L(if (i % 2 == 1) 0x2F9A4E else 0x3FB05A))
    }
    for (i in 0 until 7) {
        b.circ(b.rr(0.05f, 0.75f), b.rr(0.85f, 0.98f), 0.008f, b.L(intArrayOf(0xFFB6C1, 0xFFFFFF, 0xF4A261)[b.ri(3)]))
    }
    b.ell(0.1f, 0.9f, 0.05f, 0.02f, b.L(0xB8A58A))
}

internal fun sea(b: Sb) {
    val (sx, _) = sky(b, intArrayOf(0x3C8EE0, 0x8CCDF2, 0xD5F1F8), ncl = 3)
    val hy = 0.5f
    b.rect(0f, hy, 1f, 0.82f, b.vg(hy, 0.82f, b.L(0x7FD6E8, 0.7f), b.L(0x2A9AD0), b.L(0x145C98)))
    b.glow(sx, hy + 0.02f, 0.3f, b.H_(b.palSun), 0.6f, 0.05f)
    val sxs = b.rr(0.2f, 0.4f)
    b.poly(listOf(sxs to (hy - 0.002f), (sxs + 0.05f) to (hy - 0.002f), (sxs + 0.045f) to (hy - 0.025f), (sxs + 0.04f) to (hy - 0.002f)), b.L(0xFFFFFF, 0.5f))
    b.poly(listOf((sxs - 0.01f) to hy, (sxs + 0.06f) to hy, (sxs + 0.045f) to (hy + 0.012f), sxs to (hy + 0.012f)), b.L(0x3A4A60, 0.5f))
    for (q in 0 until 5) {
        val y = 0.56f + q * 0.05f
        val pts = ArrayList<Pt>(31)
        for (i in 0..30) pts.add((i / 30f) to (y + (0.004f + 0.003f * q) * sin(i * 1.1f + q * 2f)))
        b.polyline(pts, 0.002f + 0.0008f * q, k(0xFFFFFF, 0.25f + 0.07f * q))
    }
    val sunc = b.H_(b.palSun)
    for (i in 0 until 24) {
        b.shim(sx + b.rr(-0.08f, 0.08f), b.rr(hy + 0.02f, 0.78f), b.rr(0.02f, 0.06f), b.rr(0.8f, 1.8f), b.rnd() * 6f, al(sunc, 0.9f))
    }
    for (i in 0 until 18) {
        b.shim(b.rnd(), b.rr(hy + 0.04f, 0.78f), b.rr(0.03f, 0.08f), b.rr(0.8f, 1.6f), b.rnd() * 6f, k(0xFFFFFF, 0.6f))
    }
    b.rect(0f, 0.8f, 1f, 1.01f, b.vg(0.8f, 1f, b.L(0xA57B4F), b.L(0x6F4D32)))
    b.line(0f, 0.8f, 1f, 0.8f, 0.004f, b.L(0xC99C6A))
    for (i in 0 until 10) {
        val y = 0.8f + (i + 1) * 0.02f
        b.line(0f, y, 1f, y, 0.002f, b.L(0x4A3220, 1f, 0.5f))
    }
    for (x in floatArrayOf(0.06f, 0.94f)) {
        b.rect(x - 0.012f, 0.7f, x + 0.012f, 0.86f, b.L(0x6E4A2E))
        b.circ(x, 0.7f, 0.012f, b.L(0x4A3220))
    }
}

internal fun underwater(b: Sb) {
    b.rect(0f, 0f, 1f, 1f, b.vg(0f, 0.85f, b.H_(0x37C3E0), b.H_(0x1B86C4), b.H_(0x0B3F7A)))
    b.front()
    for (i in 0 until 5) {
        val x = b.rr(0.35f, 1f)
        val w = b.rr(0.04f, 0.09f)
        b.ray(
            listOf(x to 0f, (x + w) to 0f, (x - 0.25f + w * 2) to 0.9f, (x - 0.25f - w) to 0.9f),
            b.rr(0.4f, 0.9f), b.rnd() * 6f, b.vg(0f, 0.9f, k(0xDFF8FF, 0.5f), k(0xDFF8FF, 0f)), 0.7f,
        )
    }
    hill(b, 0.62f, 0.14f, 0.2f, 0x3C93C8, 0.9f, false)
    hill(b, 0.72f, 0.1f, 0.5f, 0x2D78B2, 1.3f, false)
    ground(b, 0.8f, 0xE4D49C, 0xB79F6C, 0.7f)
    b.rect(0f, 0.78f, 1f, 0.8f, b.vg(0.78f, 0.8f, k(0xE4D49C, 0f), b.L(0xE4D49C, 0.7f)))
    val corals = intArrayOf(0xFF7A9C, 0xFFA64D, 0xB06CE0, 0xFF5F6D)
    for (i in 0 until 8) {
        var x = b.rr(0.04f, 0.96f)
        if (x > 0.35f && x < 0.65f) x += 0.3f
        val yb = 0.84f
        val c = corals[b.ri(4)]
        for (q in 0 until 5) {
            val a = -1.57f + (q - 2) * 0.5f
            val ex = x + cos(a) * 0.1f / b.A
            val ey = yb + sin(a) * 0.11f
            b.line(x, yb, ex, ey, 0.007f, b.L(c, 0.8f))
            b.circ(ex, ey, 0.009f, b.L(c, 1f))
        }
    }
    for (i in 0 until 7) {
        val x = b.rr(0.03f, 0.97f)
        if (x > 0.38f && x < 0.62f) continue
        for (q in 0 until 3) {
            b.blade(x + q * 0.006f, 0.95f, b.rr(0.14f, 0.24f), b.rr(0.6f, 1.2f), b.rnd() * 6f, b.L(0x2FA55A, 0.9f), (q - 1) * 0.12f)
        }
    }
    for (i in 0 until 16) {
        b.bubble(b.rnd(), b.rnd() * 1.1f, b.rr(0.006f, 0.016f), b.rr(0.04f, 0.1f), b.rnd() * 6f, k(0xDFF8FF))
    }
    for (i in 0 until 3) {
        val x = b.rr(0.1f, 0.9f)
        val y = b.rr(0.35f, 0.6f)
        val fc = b.L(0x1A5E94, 0.7f)
        b.poly(listOf(x to y, (x + 0.03f / b.A) to (y - 0.015f), (x + 0.06f / b.A) to y, (x + 0.03f / b.A) to (y + 0.015f)), fc)
        b.poly(listOf((x + 0.06f / b.A) to y, (x + 0.085f / b.A) to (y - 0.016f), (x + 0.085f / b.A) to (y + 0.016f)), fc)
    }
}

internal fun lake(b: Sb) {
    val (sx, _) = sky(b, ncl = 3)
    val hm = 0.64f
    val fa = hill(b, hm, 0.1f, 0.2f, 0x7A9EC0, 0.8f)
    peak(b, 0.7f, 0.3f, 0.26f, hm + 0.01f, 0x6F88AA, 0.3f)
    val fm = hill(b, hm + 0.02f, 0.06f, 0.5f, 0x4E9A68, 1.4f)
    for (i in 0 until 9) {
        val x = b.rnd()
        pine(b, x, fm(x) + 0.03f, 0.08f, 0x2F7A52, 0.5f)
    }
    b.rect(0f, hm + 0.02f, 1f, 0.8f, b.vg(hm + 0.02f, 0.8f, mixc(b.L(0xA7D6F0, 0.9f), al(b.haze, 1f), 0.3f), b.L(0x3F8FB8)))
    val m = hm + 0.02f
    val refl = arrayOf(fa to (0x7A9EC0 to 0.2f), fm to (0x4E9A68 to 0.5f))
    for ((fy, spec) in refl) {
        val pts = ArrayList<Pt>(43)
        for (i in 0..40) pts.add((i / 40f) to (2 * m - fy(i / 40f)))
        pts.add(1f to m)
        pts.add(0f to m)
        b.poly(pts, b.vg(m, m + 0.1f, b.L(spec.first, spec.second), b.L(0x3F8FB8)))
    }
    b.rect(0f, m, 1f, 0.8f, b.vg(m, 0.8f, k(0x9CD2F0, 0.45f), k(0x3F8FB8, 0.6f)))
    b.glow(sx, hm + 0.06f, 0.25f, b.H_(b.palSun), 0.4f, 0.05f)
    for (i in 0 until 30) {
        b.shim(b.rnd(), b.rr(hm + 0.03f, 0.78f), b.rr(0.04f, 0.12f), b.rr(0.7f, 1.5f), b.rnd() * 6f, k(0xFFFFFF, 0.7f))
    }
    val bank = ArrayList<Pt>(43)
    for (i in 0..40) bank.add((i / 40f) to (0.775f + 0.012f * sin(i * 0.6f)))
    val outline = ArrayList<Pt>(bank)
    outline.add(1f to 1.01f)
    outline.add(0f to 1.01f)
    b.poly(outline, b.vg(0.78f, 1f, b.L(0x5DB05E), b.L(0x3A8F48)))
    b.polyline(bank, 0.004f, k(0xFFFFFF, 0.5f))
    for (i in 0 until 9) {
        val x = b.rr(0.02f, 0.98f)
        if (x > 0.35f && x < 0.65f) continue
        for (q in 0 until 3) {
            b.blade(x + q * 0.005f, 0.94f + 0.04f * b.rnd(), b.rr(0.07f, 0.15f), b.rr(1f, 2f), b.rnd() * 6f, b.L(0x2F8F48), (q - 1) * 0.25f)
        }
    }
}

internal fun swamp(b: Sb) {
    sky(b, intArrayOf(0x6F8F7E, 0xA8BF92, 0xD4DC9E), sun = false, ncl = 2)
    hill(b, 0.58f, 0.1f, 0.25f, 0x4F6F58, 0.9f, false)
    for (i in 0 until 6) {
        val x = b.rr(0.05f, 0.95f)
        val h = b.rr(0.28f, 0.46f)
        val c = b.L(0x2C3E2E, 0.5f + 0.3f * (i % 2))
        b.polyline(listOf(x to 0.7f, (x + 0.012f) to (0.7f - h * 0.5f), (x - 0.01f) to (0.7f - h)), 0.012f + 0.008f * (i % 2), c)
        for (q in 0 until 4) {
            val a = b.rr(-0.3f, 0.3f) + (q - 1.5f) * 0.9f
            val ex = x - 0.01f + cos(a) * 0.12f / b.A
            val ey = 0.7f - h + sin(a) * 0.04f
            b.line(x - 0.01f, 0.7f - h, ex, ey, 0.01f, c)
            b.ell(ex, ey, 0.05f, 0.02f, b.L(0x3E5A3C, 0.7f))
            for (m in 0 until 4) {
                val mx = ex + (m - 1.5f) * 0.012f
                b.line(mx, ey, mx + 0.003f, ey + b.rr(0.04f, 0.12f), 0.002f, b.L(0x9CBF86, 0.8f, 0.7f))
            }
        }
    }
    b.rect(0f, 0.68f, 1f, 0.82f, b.vg(0.68f, 0.82f, b.L(0x5F7A52, 0.6f), b.L(0x2A4034)))
    for (i in 0 until 6) {
        b.ell(b.rnd(), b.rr(0.72f, 0.8f), b.rr(0.025f, 0.05f), 0.008f, b.L(0x4E8A44))
    }
    ground(b, 0.82f, 0x4E5A3A, 0x2C3624)
    for (i in 0 until 9) {
        val x = b.rr(0.04f, 0.96f)
        b.rect(x - 0.004f, 0.86f, x + 0.004f, 0.9f, b.L(0xE8E0C0))
        b.ell(x, 0.86f, 0.016f, 0.01f, b.L(intArrayOf(0xD4584A, 0x9A6AD0)[b.ri(2)]))
    }
    for (i in 0 until 18) {
        b.twink(b.rnd(), b.rr(0.55f, 0.92f), 0.004f, b.rr(1f, 2.5f), b.rnd() * 6.28f, k(0xD6FF7A, 0.95f))
    }
    b.cloud(0.3f, 0.76f, 0.2f, 0.004f, k(0xCFE0B0, 0.35f), 0.18f)
    b.cloud(0.8f, 0.7f, 0.22f, 0.003f, k(0xCFE0B0, 0.3f), 0.16f)
}

internal fun ruins(b: Sb) {
    sky(b, intArrayOf(0x4F90D8, 0xF0CFA0, 0xFFEBC6), ncl = 2)
    hill(b, 0.56f, 0.12f, 0.2f, 0xA39AA6, 0.8f)
    for (x in floatArrayOf(0.12f, 0.26f, 0.6f, 0.78f, 0.92f)) {
        val h = b.rr(0.12f, 0.26f)
        val w = 0.016f / b.A
        val yb = 0.72f
        val c = b.L(0xD9C49A, 0.7f)
        b.poly(
            listOf(
                (x - w) to yb, (x - w) to (yb - h), (x - w * 0.4f) to (yb - h - 0.012f * b.rnd()),
                (x + w * 0.6f) to (yb - h + 0.01f), (x + w) to (yb - h * 0.9f), (x + w) to yb,
            ),
            b.lg(x - w, 0f, x + w, 0f, mixc(c, k(0xFFFFFF), 0.2f), mixc(c, k(0x402010), 0.25f)),
        )
        b.rect(x - w * 1.3f, yb - 0.01f, x + w * 1.3f, yb, c)
    }
    val ax = b.rr(0.42f, 0.52f)
    val ac = b.L(0xCDB88C, 0.75f)
    b.rect(ax - 0.1f, 0.46f, ax - 0.07f, 0.74f, ac)
    b.rect(ax + 0.07f, 0.46f, ax + 0.1f, 0.74f, ac)
    val arch = ArrayList<Pt>(40)
    arch.add((ax - 0.1f) to 0.46f)
    for (i in 0..14) arch.add((ax + 0.1f * cos(PI_F - i * PI_F / 14f)) to (0.46f - 0.12f * sin(i * PI_F / 14f)))
    arch.add((ax + 0.1f) to 0.46f)
    arch.add((ax + 0.07f) to 0.46f)
    for (i in 0..14) arch.add((ax + 0.07f * cos(i * PI_F / 14f)) to (0.46f - 0.085f * sin(i * PI_F / 14f)))
    arch.add((ax - 0.07f) to 0.46f)
    b.poly(arch, ac)
    b.rect(ax - 0.1f, 0.73f, ax + 0.1f, 0.75f, ac)
    for (i in 0 until 5) {
        val x = b.rr(0.05f, 0.95f)
        b.circ(x, 0.74f, b.rr(0.02f, 0.035f), b.L(0x4E8A44, 0.7f))
    }
    ground(b, 0.76f, 0xB8A27A, 0x8A7656, 0.9f)
    for (i in 0 until 6) {
        val y = 0.76f + 0.24f * (i / 6f).pow(1.6f) + 0.02f
        b.line(0f, y, 1f, y, 0.002f, b.L(0x6F5C40, 1f, 0.5f))
    }
    for (xb in -4 until 15) {
        b.line(0.5f + (xb / 10f - 0.5f) * 0.2f, 0.76f, xb / 10f, 1f, 0.002f, b.L(0x6F5C40, 1f, 0.4f))
    }
    for (i in 0 until 10) {
        b.ell(b.rr(0.02f, 0.98f), b.rr(0.82f, 0.98f), b.rr(0.015f, 0.03f), 0.01f, b.L(0x9C8A66))
    }
    blades(b, 10, 0.82f, 0.99f, listOf(b.L(0x6C9A48), b.L(0x8DB35A)), 0.05f) { x, _ -> x > 0.3f && x < 0.7f }
    for (i in 0 until 14) {
        b.ember(b.rnd(), b.rr(0.6f, 0.95f), 0.003f, b.rr(0.04f, 0.1f), b.rnd(), k(0xFFE9B0, 0.7f), 0.1f)
    }
}

internal fun volcano(b: Sb) {
    b.rect(0f, 0f, 1f, 1f, b.vg(0f, 0.75f, b.H_(0x2A1020), b.H_(0x8A2E2E), b.H_(0xFFA34D)))
    b.glow(0.62f, 0.42f, 0.9f, k(0xFF8A3C), 0.5f, 0.8f)
    b.front()
    b.poly(
        listOf(-0.01f to 0.62f, 0.08f to 0.5f, 0.18f to 0.58f, 0.3f to 0.48f, 0.4f to 0.6f, 0.4f to 0.8f, -0.01f to 0.8f),
        b.vg(0.48f, 0.8f, b.H_(0x4A2C30), b.H_(0x2A1A22)),
    )
    val cx = 0.62f
    b.poly(
        listOf((cx - 0.34f) to 0.8f, (cx - 0.05f) to 0.3f, (cx - 0.02f) to 0.28f, (cx + 0.03f) to 0.31f, (cx + 0.06f) to 0.29f, (cx + 0.35f) to 0.8f),
        b.lg(cx - 0.3f, 0f, cx + 0.3f, 0f, b.H_(0x5A3236), b.H_(0x2C1820)),
    )
    b.glow(cx + 0.005f, 0.3f, 0.14f, k(0xFFB55A), 1f, 0.07f)
    val streams = floatArrayOf(-0.02f, 0.01f, 0.02f, -0.012f, 0.04f, 0.008f)
    for (s in 0 until 3) {
        val dx = streams[s * 2]
        val wob = streams[s * 2 + 1]
        val pts = ArrayList<Pt>(9)
        for (i in 0..8) pts.add((cx + dx + wob * sin(i * 1.4f) + dx * 4f * i / 8f) to (0.3f + 0.5f * (i / 8f).pow(1.1f)))
        b.polyline(pts, 0.012f, k(0xFF7A1C, 0.35f))
        b.polyline(pts, 0.005f, k(0xFFD070))
    }
    b.poly(
        listOf(0.55f to 0.8f, 0.75f to 0.8f, 0.9f to 0.62f, 1.01f to 0.5f, 1.01f to 0.8f),
        b.vg(0.5f, 0.8f, b.H_(0x3A2228), b.H_(0x22141A)),
    )
    ground(b, 0.8f, 0x2C2026, 0x17101A, 1f)
    for (i in 0 until 9) {
        val x = b.rr(0.04f, 0.96f)
        val y = b.rr(0.84f, 0.98f)
        val pts = listOf(x to y, (x + 0.03f) to (y + 0.01f), (x + 0.045f) to (y - 0.01f), (x + 0.07f) to (y + 0.004f))
        b.polyline(pts, 0.007f, k(0xFF6A1A, 0.4f))
        b.polyline(pts, 0.003f, k(0xFFC060, 0.9f))
        b.flick(x + 0.035f, y, 0.07f, b.rr(1.5f, 3f), b.rnd() * 6f, k(0xFF8A2A, 0.45f))
    }
    for (i in 0 until 3) {
        b.cloud(0.55f + 0.1f * i, 0.12f + 0.05f * i, b.rr(0.12f, 0.18f), 0.005f, k(0x2A1822, 0.65f), 0.5f)
    }
    for (i in 0 until 26) {
        b.ember(b.rr(0f, 1f), b.rr(0.75f, 1f), 0.003f + 0.003f * b.rnd(), b.rr(0.08f, 0.18f), b.rnd(), k(0xFF9A3A), 0.5f)
    }
}

internal fun unknown(b: Sb) {
    b.rect(0f, 0f, 1f, 1f, b.vg(0f, 0.75f, k(0x0B6B4F), k(0x12A06A), k(0xA8EFA0)))
    b.glow(0.78f, 0.2f, 0.7f, k(0xA8EFA0), 0.5f, 0.7f)
    b.front()
    hill(b, 0.55f, 0.12f, 0.4f, 0x3CCB7F, 0.9f)
    hill(b, 0.66f, 0.09f, 0.6f, 0x12A06A, 1.3f)
    for (i in 0 until 5) rtree(b, b.rnd(), 0.72f, 0.07f, 0x0B6B4F, 0.7f)
    hill(b, 0.74f, 0.05f, 0.9f, 0x0B6B4F, 1.7f)
    ground(b, 0.78f, 0x0E7D54, 0x08563A)
    for (i in 0 until 6) {
        b.flick(b.rnd(), b.rr(0.15f, 0.7f), b.rr(0.08f, 0.16f), b.rr(0.4f, 0.9f), b.rnd() * 6f, k(0xC8F560, 0.3f))
    }
    for (i in 0 until 12) {
        b.twink(b.rnd(), b.rr(0.1f, 0.85f), 0.004f, b.rr(1f, 2f), b.rnd() * 6f, k(0xC8F560, 0.8f))
    }
    blades(b, 14, 0.82f, 0.99f, listOf(k(0x3CCB7F), k(0xA8EFA0, 0.8f)), 0.06f) { x, _ -> x > 0.3f && x < 0.7f }
}
