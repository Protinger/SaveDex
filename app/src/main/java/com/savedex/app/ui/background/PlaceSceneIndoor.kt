package com.savedex.app.ui.background

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private fun room(b: Sb, w0: Int, w1: Int, f0: Int, f1: Int, fy: Float = 0.78f, lines: Float = 0.25f) {
    b.rect(0f, 0f, 1f, fy, b.vg(0f, fy, b.H_(w0), b.H_(w1)))
    b.front()
    b.rect(0f, fy, 1f, 1.01f, b.vg(fy, 1f, b.H_(f0), b.H_(f1)))
    b.rect(0f, fy - 0.014f, 1f, fy, mixc(b.H_(w1), k(0), 0.25f))
    for (q in 1 until 6) {
        val y = fy + (1f - fy) * (q / 6f).pow(1.5f)
        b.line(0f, y, 1f, y, 0.002f, k(0, lines * 0.5f))
    }
    for (i in -6 until 17) {
        val xb = i / 10f
        b.line(0.5f + (xb - 0.5f) * 0.25f, fy, xb, 1f, 0.002f, k(0, lines * 0.4f))
    }
}

private fun ringPts(cx: Float, cy: Float, rx: Float, ry: Float, n: Int): List<Pt> =
    List(n + 1) { i -> (cx + rx * cos(i / n.toFloat() * 6.2832f)) to (cy + ry * sin(i / n.toFloat() * 6.2832f)) }

internal fun pokecenter(b: Sb) {
    room(b, 0xFFF1E6, 0xF6D3C4, 0xEAC9A4, 0xC79B77)
    b.rect(0f, 0f, 1f, 0.09f, b.vg(0f, 0.09f, b.H_(0xFFF8F0), b.H_(0xF6DCCC)))
    for (x in floatArrayOf(0.22f, 0.5f, 0.78f)) {
        b.rect(x - 0.07f, 0.03f, x + 0.07f, 0.055f, k(0xFFFFFF))
        b.glow(x, 0.065f, 0.1f, k(0xFFF2CC), 0.6f, 0.05f)
    }
    for (x in floatArrayOf(0.03f, 0.97f)) b.rect(x - 0.012f, 0.09f, x + 0.012f, 0.76f, b.H_(0xFFFFFF, 0.6f))
    b.ell(0.82f, 0.3f, 0.14f, 0.14f, b.vg(0.16f, 0.5f, b.H_(0x8FD0F4), b.H_(0xE5F7FF)))
    b.rect(0.82f - 0.14f / b.A, 0.3f, 0.82f + 0.14f / b.A, 0.5f, b.vg(0.3f, 0.5f, b.H_(0xB8E3FA), b.H_(0xE5F7FF)))
    b.ray(
        listOf(0.7f to 0.2f, 0.94f to 0.2f, 0.74f to 0.78f, 0.38f to 0.78f), 0.9f, 1f,
        b.vg(0.2f, 0.78f, k(0xFFF3C8, 0.4f), k(0xFFF3C8, 0f)), 0.8f,
    )
    b.rect(0f, 0.56f, 1f, 0.77f, b.vg(0.56f, 0.77f, b.H_(0xF4B8AE, 0f), b.H_(0xF0A9A0)))
    b.rect(0.16f, 0.56f, 0.84f, 0.585f, b.H_(0xFFFFFF))
    b.rect(0.17f, 0.585f, 0.83f, 0.76f, b.vg(0.585f, 0.76f, b.H_(0xFFFFFF), b.H_(0xF3DCD6)))
    b.rect(0.17f, 0.655f, 0.83f, 0.69f, b.H_(0xE85D6B))
    b.rect(0.17f, 0.745f, 0.83f, 0.77f, b.H_(0xB9424E))
    b.rect(0.44f, 0.5f, 0.56f, 0.56f, b.vg(0.5f, 0.56f, b.H_(0xFFF6F2), b.H_(0xE9C9C6)))
    for (i in 0 until 6) {
        val px = 0.462f + (i % 3) * 0.038f
        val py = 0.518f + (i / 3) * 0.02f
        b.circ(px, py, 0.008f, b.H_(0xFF8FA3))
        b.flick(px, py, 0.03f, 2f + i * 0.3f, i.toFloat(), k(0xFF9AB0, 0.6f))
    }
    b.circ(0.5f, 0.2f, 0.05f, b.H_(0xE85D6B))
    b.circ(0.485f, 0.188f, 0.022f, k(0xFFFFFF))
    b.circ(0.515f, 0.188f, 0.022f, k(0xFFFFFF))
    b.poly(listOf(0.47f to 0.205f, 0.53f to 0.205f, 0.5f to 0.235f), k(0xFFFFFF))
    val leaves = floatArrayOf(-0.8f, -0.3f, 0.2f, 0.7f)
    for (px in floatArrayOf(0.08f, 0.92f)) {
        b.rect(px - 0.02f, 0.62f, px + 0.02f, 0.76f, b.H_(0xC87850))
        for (a in leaves) b.ell(px + a * 0.03f, 0.56f - abs(a) * 0.03f, 0.04f, 0.018f, b.H_(0x4DAA5C))
    }
    b.glow(0.5f, 0.97f, 0.5f, k(0xFFF1D0), 0.25f, 0.12f)
}

internal fun shop(b: Sb) {
    room(b, 0x7EC4BE, 0x4E9A98, 0xC99A66, 0x8A5E3A)
    for (i in 0 until 14) {
        val x0 = i / 14f
        b.rect(x0, 0f, x0 + 1f / 14f, 0.09f, b.H_(if (i % 2 == 1) 0xE85D5D else 0xFFFFFF))
    }
    for (i in 0 until 14) {
        b.circ((i + 0.5f) / 14f, 0.09f, 0.017f, b.H_(if (i % 2 == 1) 0xE85D5D else 0xFFFFFF))
    }
    val goods = intArrayOf(0xFFB347, 0xE85D75, 0x7AB8F5, 0xA3D977, 0xF5E663)
    for (y in floatArrayOf(0.3f, 0.46f, 0.62f)) {
        b.rect(0.06f, y, 0.52f, y + 0.014f, b.H_(0x8A5E3A))
        var x = 0.07f
        while (x < 0.5f) {
            val w = b.rr(0.02f, 0.04f)
            val h = b.rr(0.05f, 0.1f)
            val c = goods[b.ri(5)]
            if (b.rnd() > 0.5f) {
                b.rect(x, y - h, x + w, y, b.H_(c))
                b.rect(x, y - h, x + w, y - h * 0.8f, k(0xFFFFFF, 0.3f))
            } else {
                b.rect(x + w * 0.3f, y - h, x + w * 0.7f, y - h * 0.7f, b.H_(0x8A5E3A))
                b.ell(x + w / 2, y - h * 0.3f, w * b.A * 0.5f, h * 0.4f, b.H_(c))
            }
            x += w + 0.008f
        }
    }
    b.rect(0.62f, 0.6f, 0.93f, 0.78f, b.vg(0.6f, 0.78f, b.H_(0xA8743C), b.H_(0x7A4E28)))
    b.rect(0.6f, 0.585f, 0.95f, 0.605f, b.H_(0xD9A066))
    b.rect(0.74f, 0.5f, 0.82f, 0.585f, b.H_(0x3A4A5C))
    b.rect(0.75f, 0.51f, 0.81f, 0.54f, b.H_(0x9CF0C0))
    for (x in floatArrayOf(0.3f, 0.72f)) {
        b.line(x, 0.09f, x, 0.25f, 0.002f, k(0x302010))
        b.poly(listOf((x - 0.03f) to 0.27f, (x + 0.03f) to 0.27f, (x + 0.015f) to 0.23f, (x - 0.015f) to 0.23f), b.H_(0xFFD27A))
        b.flick(x, 0.28f, 0.2f, 2f, x * 7f, k(0xFFD27A, 0.7f))
    }
}

internal fun gym(b: Sb) {
    val acc = intArrayOf(0xFF8A3D, 0x4FC3F7, 0xA5D64B, 0xE05FD0, 0xFFD54F)[b.ri(5)]
    val accC = b.H_(acc)
    room(b, 0x161C3A, 0x27336A, 0x232B52, 0x0E1230, 0.78f)
    val crowd = intArrayOf(0x7F8FD0, 0xC9A0D0, 0x9FD0E0)
    for (r in 0 until 4) {
        val y = 0.34f + r * 0.09f
        b.rect(0f, y, 1f, y + 0.08f, b.vg(y, y + 0.08f, b.H_(0x1F2A55), b.H_(0x131A3C)))
        for (i in 0 until 30) {
            if (b.rnd() > 0.45f) b.circ(b.rnd(), y + b.rr(0.02f, 0.06f), 0.006f, b.H_(crowd[b.ri(3)], 0.5f))
        }
    }
    for (x in floatArrayOf(0.18f, 0.5f, 0.82f)) {
        b.poly(
            listOf((x - 0.04f) to 0f, (x + 0.04f) to 0f, (x + 0.036f) to 0.26f, x to 0.3f, (x - 0.036f) to 0.26f),
            b.vg(0f, 0.3f, accC, mixc(accC, k(0), 0.4f)),
        )
        b.circ(x, 0.1f, 0.03f, k(0xFFFFFF, 0.8f))
    }
    for (x in floatArrayOf(0.3f, 0.7f, 0.9f)) {
        b.circ(x, 0.02f, 0.014f, k(0xFFFFFF))
        val sh = 0.22f * (x - 0.5f)
        b.ray(
            listOf((x - 0.012f) to 0.03f, (x + 0.012f) to 0.03f, (x + sh + 0.12f) to 0.84f, (x + sh - 0.12f) to 0.84f),
            b.rr(0.6f, 1.4f), b.rnd() * 6f, b.vg(0.03f, 0.84f, k(0xFFF6D8, 0.55f), k(0xFFF6D8, 0f)), 0.75f,
        )
    }
    b.ell(0.5f, 0.9f, 0.55f, 0.1f, b.vg(0.8f, 1f, mixc(accC, k(0), 0.6f), mixc(accC, k(0), 0.8f)))
    b.polyline(ringPts(0.5f, 0.9f, 0.55f / b.A * 0.98f, 0.1f * 0.98f, 40), 0.004f, al(accC, 0.8f))
    b.polyline(ringPts(0.5f, 0.9f, 0.3f / b.A, 0.055f, 40), 0.003f, al(accC, 0.5f))
    b.glow(0.5f, 0.9f, 0.5f, accC, 0.2f, 0.1f)
    for (i in 0 until 14) {
        b.twink(b.rnd(), b.rr(0.1f, 0.85f), 0.003f, b.rr(1f, 2f), b.rnd() * 6f, k(0xFFF2C0, 0.6f))
    }
}

internal fun league(b: Sb) {
    room(b, 0x2B2552, 0x4A3F80, 0x35305E, 0x1A1634, 0.8f, 0.4f)
    val gold = b.H_(0xE8B84A)
    b.glow(0.5f, 0.48f, 0.5f, k(0xFFE9B0), 0.6f, 0.5f)
    b.rect(0.42f, 0.4f, 0.58f, 0.8f, b.vg(0.4f, 0.8f, k(0xFFFFFF), k(0xFFE2A0)))
    b.ell(0.5f, 0.4f, 0.08f * b.A, 0.12f, k(0xFFFFFF))
    val frame = ArrayList<Pt>(20)
    frame.add(0.42f to 0.8f)
    frame.add(0.42f to 0.4f)
    for (i in 0..12) frame.add((0.5f - 0.08f * cos(i * PI_F / 12f)) to (0.4f - 0.12f * sin(i * PI_F / 12f)))
    frame.add(0.58f to 0.4f)
    frame.add(0.58f to 0.8f)
    b.polyline(frame, 0.008f, gold)
    b.poly(listOf(0.455f to 0.8f, 0.545f to 0.8f, 0.9f to 1.02f, 0.1f to 1.02f), b.vg(0.8f, 1f, b.H_(0xB8323E), b.H_(0xD9424E)))
    b.polyline(listOf(0.455f to 0.8f, 0.1f to 1.02f), 0.005f, gold)
    b.polyline(listOf(0.545f to 0.8f, 0.9f to 1.02f), 0.005f, gold)
    // x, w, top
    val cols = floatArrayOf(0.07f, 0.07f, 0f, 0.22f, 0.05f, 0.12f, 0.93f, 0.07f, 0f, 0.78f, 0.05f, 0.12f)
    for (q in 0 until 4) {
        val x = cols[q * 3]
        val w = cols[q * 3 + 1]
        val top = cols[q * 3 + 2]
        val yb = 0.84f - (q % 2) * 0.06f
        b.rect(x - w * 0.3f, top, x + w * 0.3f, yb, b.lg(x - w * 0.3f, 0f, x + w * 0.3f, 0f, b.H_(0xE8E4F4), b.H_(0x8C86B0)))
        b.rect(x - w * 0.5f, top, x + w * 0.5f, top + 0.03f, gold)
        b.rect(x - w * 0.5f, yb - 0.025f, x + w * 0.5f, yb, gold)
    }
    for (x in floatArrayOf(0.3f, 0.7f)) {
        b.glow(x, 0.05f, 0.14f, k(0xFFE2A0), 0.8f, 0.1f)
        b.flick(x, 0.05f, 0.1f, 1.5f, x * 9f, k(0xFFE2A0, 0.5f))
    }
    b.ell(0.5f, 0.97f, 0.5f, 0.06f, k(0xFFFFFF, 0.05f))
    for (i in 0 until 24) {
        b.twink(b.rnd(), b.rr(0.05f, 0.95f), 0.004f, b.rr(1.5f, 3.5f), b.rnd() * 6f, k(0xFFE9A0, 0.9f))
    }
}

internal fun houseInterior(b: Sb) {
    room(b, 0xF4DDB6, 0xE8C594, 0xB9824E, 0x8A5A32, 0.78f, 0.35f)
    for (x in 0 until 14) b.line(x / 13f, 0f, x / 13f, 0.76f, 0.002f, k(0x8A5A32, 0.2f))
    val wx0 = 0.62f
    val wx1 = 0.84f
    val wy0 = 0.14f
    val wy1 = 0.5f
    b.rect(wx0 - 0.01f, wy0 - 0.02f, wx1 + 0.01f, wy1 + 0.02f, b.H_(0xFFFFFF))
    b.rect(wx0, wy0, wx1, wy1, b.vg(wy0, wy1, b.H_(0x7EC4F3), b.H_(0xE0F5F6)))
    b.glow(wx1 - 0.04f, wy0 + 0.06f, 0.12f, k(0xFFF4C4), 0.8f)
    b.rect((wx0 + wx1) / 2 - 0.004f, wy0, (wx0 + wx1) / 2 + 0.004f, wy1, b.H_(0xFFFFFF))
    b.rect(wx0, (wy0 + wy1) / 2 - 0.006f, wx1, (wy0 + wy1) / 2 + 0.006f, b.H_(0xFFFFFF))
    b.cloud(0.72f, 0.25f, 0.04f, 0.01f, k(0xFFFFFF, 0.9f), 0.4f)
    val curtain = b.H_(0xD35A66)
    b.poly(listOf((wx0 - 0.03f) to (wy0 - 0.03f), (wx0 + 0.03f) to (wy0 - 0.03f), (wx0 + 0.015f) to (wy1 + 0.02f), (wx0 - 0.03f) to (wy1 + 0.02f)), curtain)
    b.poly(listOf((wx1 + 0.03f) to (wy0 - 0.03f), (wx1 - 0.03f) to (wy0 - 0.03f), (wx1 - 0.015f) to (wy1 + 0.02f), (wx1 + 0.03f) to (wy1 + 0.02f)), curtain)
    b.ray(
        listOf(wx0 to wy0, wx1 to wy0, (wx1 - 0.3f) to 0.9f, (wx0 - 0.45f) to 0.9f), 0.7f, 1f,
        b.vg(wy0, 0.9f, k(0xFFF3C8, 0.4f), k(0xFFF3C8, 0f)), 0.8f,
    )
    b.rect(0.03f, 0.3f, 0.2f, 0.77f, b.H_(0x8A5A32))
    val books = intArrayOf(0xD35A66, 0x4E7FC4, 0xE0B23C, 0x4DAA5C)
    for (r in 0 until 4) {
        val y = 0.32f + r * 0.11f
        b.rect(0.04f, y, 0.19f, y + 0.09f, b.H_(0x5A3A20))
        var x = 0.045f
        while (x < 0.18f) {
            val w = b.rr(0.008f, 0.016f)
            val hh = b.rr(0.05f, 0.08f)
            b.rect(x, y + 0.09f - hh, x + w, y + 0.09f, b.H_(books[b.ri(4)]))
            x += w + 0.002f
        }
    }
    for (pos in arrayOf(0.36f to 0.2f, 0.48f to 0.28f)) {
        val x = pos.first
        val y = pos.second
        b.rect(x - 0.03f, y - 0.04f, x + 0.03f, y + 0.04f, b.H_(0x6A4326))
        b.rect(x - 0.025f, y - 0.033f, x + 0.025f, y + 0.033f, b.vg(y - 0.03f, y + 0.03f, b.H_(0x9CD0A0), b.H_(0xF0D890)))
    }
    b.rect(0.88f, 0.6f, 0.97f, 0.76f, b.H_(0x7A4E28))
    b.rect(0.87f, 0.585f, 0.98f, 0.6f, b.H_(0xA8743C))
    b.poly(listOf(0.915f to 0.5f, 0.935f to 0.5f, 0.945f to 0.585f, 0.905f to 0.585f), b.H_(0xFFE9B0))
    b.flick(0.925f, 0.52f, 0.14f, 1.4f, 1f, k(0xFFD27A, 0.7f))
    b.ell(0.5f, 0.9f, 0.3f, 0.07f, b.vg(0.83f, 0.97f, b.H_(0xC8505E), b.H_(0x9A3A48)))
}

internal fun lab(b: Sb) {
    room(b, 0xE4EFF4, 0xC4D6E0, 0xDCE6EE, 0xA9BBC8, 0.78f, 0.3f)
    for (x in floatArrayOf(0.24f, 0.5f, 0.76f)) {
        b.rect(x - 0.11f, 0.1f, x + 0.11f, 0.4f, b.H_(0x2B3544))
        b.rect(x - 0.1f, 0.12f, x + 0.1f, 0.38f, b.vg(0.12f, 0.38f, b.H_(0x103A4A), b.H_(0x0A2430)))
        val pts = ArrayList<Pt>(11)
        for (i in 0..10) pts.add((x - 0.09f + 0.18f * i / 10f) to (0.3f + b.rr(-0.06f, 0.04f)))
        b.polyline(pts, 0.004f, k(0x6CF0B0, 0.9f))
        b.flick(x, 0.25f, 0.14f, 1.5f, x * 9f, k(0x6CF0B0, 0.35f))
    }
    b.rect(0.463f, 0.46f, 0.537f, 0.77f, b.vg(0.46f, 0.77f, k(0xA8F0E0, 0.5f), k(0x4DD6A8, 0.7f)))
    b.rect(0.45f, 0.44f, 0.55f, 0.47f, b.H_(0x6B7A8A))
    b.rect(0.45f, 0.75f, 0.55f, 0.79f, b.H_(0x6B7A8A))
    b.rect(0.468f, 0.5f, 0.474f, 0.75f, k(0xFFFFFF, 0.5f))
    for (i in 0 until 7) {
        b.bubble(0.5f + b.rr(-0.02f, 0.02f), 0.75f - (i % 3) * 0.1f, 0.005f, 0.15f, b.rnd() * 6f, k(0xFFFFFF))
    }
    for (y in floatArrayOf(0.43f, 0.44f)) {
        b.line(0f, y, 0.45f, y, 0.01f, b.H_(0x8A9AAA))
        b.line(0.55f, y, 1f, y, 0.01f, b.H_(0x8A9AAA))
    }
    val flasks = intArrayOf(0x6CF0B0, 0xFF8FA3, 0x7AB8F5)
    val fx = floatArrayOf(0.08f, 0.14f, 0.92f)
    for (i in 0 until 3) {
        val x = fx[i]
        b.rect(x - 0.012f, 0.6f, x + 0.012f, 0.68f, k(0xFFFFFF, 0.6f))
        b.rect(x - 0.012f, 0.64f, x + 0.012f, 0.68f, al(b.H_(flasks[i]), 0.9f))
    }
    for (q in 0 until 12) b.line(0.5f, 0.86f, q / 11f, 1f, 0.002f, k(0x4DD6A8, 0.35f))
    b.glow(0.5f, 0.88f, 0.4f, k(0x6CF0B0), 0.18f, 0.08f)
}

internal fun tower(b: Sb) {
    room(b, 0x2B2742, 0x463E66, 0x3A3556, 0x1A1730, 0.8f, 0.3f)
    for (r in 0 until 10) {
        val y = r * 0.08f
        b.line(0f, y, 1f, y, 0.002f, k(0, 0.25f))
        for (i in 0 until 8) {
            val x = (i + (if (r % 2 == 1) 0.5f else 0f)) / 8f
            b.line(x, y, x, y + 0.08f, 0.002f, k(0, 0.18f))
        }
    }
    for (x in floatArrayOf(0.2f, 0.5f, 0.8f)) {
        b.ell(x, 0.28f, 0.05f, 0.09f, b.vg(0.2f, 0.4f, b.H_(0xDDE4FF), b.H_(0x9AA8E0)))
        b.rect(x - 0.05f / b.A, 0.28f, x + 0.05f / b.A, 0.5f, b.vg(0.28f, 0.5f, b.H_(0xDDE4FF), b.H_(0x9AA8E0)))
        b.ray(
            listOf((x - 0.05f / b.A) to 0.3f, (x + 0.05f / b.A) to 0.3f, (x + 0.2f) to 0.85f, (x - 0.12f) to 0.85f),
            b.rr(0.4f, 0.8f), b.rnd() * 6f, b.vg(0.3f, 0.85f, k(0xCFD8FF, 0.35f), k(0xCFD8FF, 0f)), 0.7f,
        )
    }
    for (i in 0 until 6) {
        val x0 = 0.55f + i * 0.07f
        b.rect(x0, 0.74f - i * 0.05f, 1f, 0.78f - i * 0.05f + 0.05f, b.vg(0.7f - i * 0.05f, 0.8f, b.H_(0x5A5280), b.H_(0x3A3456)))
    }
    val cx = floatArrayOf(0.12f, 0.4f, 0.9f)
    val cy = floatArrayOf(0.7f, 0.64f, 0.35f)
    for (i in 0 until 3) {
        val x = cx[i]
        val y = cy[i]
        b.rect(x - 0.004f, y, x + 0.004f, y + 0.06f, b.H_(0xC9C2E0))
        b.glow(x, y - 0.015f, 0.09f, k(0x8FB4FF), 0.9f)
        b.flick(x, y - 0.015f, 0.07f, b.rr(1.5f, 3f), x * 5f, k(0xAFC8FF, 0.6f))
    }
    for (i in 0 until 3) {
        b.cloud(b.rnd(), b.rr(0.62f, 0.86f), b.rr(0.12f, 0.2f), b.rr(0.004f, 0.009f), k(0xB8B2E0, 0.2f), 0.22f)
    }
}

internal fun facility(b: Sb) {
    room(b, 0x4A5668, 0x66788E, 0x3B4656, 0x242C3A, 0.78f, 0.3f)
    for (r in 0 until 3) b.rect(0f, 0.1f + r * 0.17f, 1f, 0.11f + r * 0.17f, b.H_(0x2A3340))
    val leds = intArrayOf(0x6CF0B0, 0xFF7A5A, 0x7AD0FF)
    for (i in 0 until 8) {
        val x = 0.04f + i * 0.125f
        b.rect(x, 0.14f, x + 0.1f, 0.28f, b.vg(0.14f, 0.28f, b.H_(0x5E6E84), b.H_(0x4A586C)))
        b.rect(x + 0.02f, 0.2f, x + 0.08f, 0.22f, b.H_(0x2A3340))
        val c = leds[i % 3]
        b.circ(x + 0.05f, 0.17f, 0.006f, b.H_(c))
        b.flick(x + 0.05f, 0.17f, 0.05f, b.rr(1.5f, 4f), b.rnd() * 6f, al(k(c), 0.7f))
    }
    b.circ(0.5f, 0.52f, 0.17f, b.H_(0x2E3846))
    b.circ(0.5f, 0.52f, 0.15f, b.vg(0.37f, 0.67f, b.H_(0x7A8CA4), b.H_(0x4A586C)))
    val blade = b.H_(0x2E3846)
    for (q in 0 until 6) {
        val a = q * 1.047f
        b.poly(
            listOf(
                0.5f to 0.52f,
                (0.5f + cos(a) * 0.14f / b.A) to (0.52f + sin(a) * 0.14f),
                (0.5f + cos(a + 0.5f) * 0.14f / b.A) to (0.52f + sin(a + 0.5f) * 0.14f),
            ),
            blade,
        )
    }
    b.circ(0.5f, 0.52f, 0.025f, b.H_(0x9FB4CC))
    for (x in floatArrayOf(0.06f, 0.94f)) {
        b.rect(x - 0.02f, 0.3f, x + 0.02f, 0.78f, b.lg(x - 0.02f, 0f, x + 0.02f, 0f, b.H_(0x7A8CA4), b.H_(0x3A4656)))
        b.rect(x - 0.004f, 0.3f, x + 0.004f, 0.78f, k(0x7AD0FF, 0.5f))
    }
    b.rect(0f, 0.78f, 1f, 0.83f, b.H_(0xE8B63C))
    val stripe = b.H_(0x1E2430)
    for (i in 0 until 24) {
        val x = i / 24f
        b.poly(listOf(x to 0.78f, (x + 0.02f) to 0.78f, (x + 0.012f) to 0.83f, (x - 0.008f) to 0.83f), stripe)
    }
    b.glow(0.5f, 0.95f, 0.5f, k(0x7AD0FF), 0.18f, 0.1f)
}

internal fun ship(b: Sb) {
    room(b, 0x7A5436, 0x5A3E2B, 0xA06F3F, 0x6E4A2A, 0.78f, 0.35f)
    for (i in 0 until 18) b.line(i / 17f, 0f, i / 17f, 0.76f, 0.002f, k(0, 0.28f))
    b.rect(0f, 0.06f, 1f, 0.075f, b.H_(0xC99C4A))
    b.rect(0f, 0.7f, 1f, 0.715f, b.H_(0xC99C4A))
    val r = 0.14f
    for (cx in floatArrayOf(0.6f, 0.84f)) {
        val cy = 0.38f
        b.circ(cx, cy, r * 1.14f, b.vg(cy - r, cy + r, b.H_(0xF0D080), b.H_(0x9A7228)))
        b.circ(cx, cy, r, b.vg(cy - r, cy + r, b.H_(0x4FA4E0), b.H_(0xFFC98A), b.H_(0x1B6FB0)))
        b.glow(cx + 0.03f, cy - 0.01f, 0.1f, k(0xFFF0C0), 0.9f, 0.05f)
        for (q in 0 until 3) {
            b.shim(cx + b.rr(-0.02f, 0.02f), cy + 0.03f + q * 0.03f, 0.05f, b.rr(1f, 2f), b.rnd() * 6f, k(0xFFFFFF, 0.9f))
        }
        for (a in 0 until 8) {
            val t = a * 0.785f
            b.circ(cx + cos(t) * r * 1.07f / b.A, cy + sin(t) * r * 1.07f, 0.006f, b.H_(0x6A4E1A))
        }
    }
    b.circ(0.12f, 0.32f, 0.08f, b.H_(0xFFFFFF))
    b.circ(0.12f, 0.32f, 0.04f, b.H_(0x6E4A2A))
    for (a in 0 until 4) {
        val t = a * 1.57f + 0.78f
        b.poly(
            listOf(
                (0.12f + cos(t - 0.4f) * 0.04f / b.A) to (0.32f + sin(t - 0.4f) * 0.04f),
                (0.12f + cos(t + 0.4f) * 0.04f / b.A) to (0.32f + sin(t + 0.4f) * 0.04f),
                (0.12f + cos(t + 0.4f) * 0.08f / b.A) to (0.32f + sin(t + 0.4f) * 0.08f),
                (0.12f + cos(t - 0.4f) * 0.08f / b.A) to (0.32f + sin(t - 0.4f) * 0.08f),
            ),
            if (a % 2 == 0) b.H_(0xE05050) else b.H_(0xFFFFFF),
        )
    }
    b.line(0.36f, 0.06f, 0.36f, 0.18f, 0.003f, k(0x20140A))
    b.circ(0.36f, 0.2f, 0.025f, b.H_(0xFFD27A))
    b.flick(0.36f, 0.2f, 0.14f, 1.6f, 1.2f, k(0xFFD27A, 0.7f))
    for (x in floatArrayOf(0.08f, 0.94f)) {
        b.rect(x - 0.02f, 0.62f, x + 0.02f, 0.78f, b.H_(0x8A5A32))
        b.rect(x - 0.022f, 0.6f, x + 0.022f, 0.625f, b.H_(0xC99C4A))
    }
}

internal fun legendary(b: Sb) {
    b.rect(0f, 0f, 1f, 1f, b.vg(0f, 0.8f, k(0x07041A), k(0x1B0F44), k(0x2D1A5C)))
    for (i in 0 until 80) {
        b.circ(b.rnd(), b.rnd() * 0.8f, 0.0015f + 0.002f * b.rnd(), k(0xFFFFFF, 0.3f + 0.6f * b.rnd()))
    }
    b.glow(0.3f, 0.3f, 0.6f, k(0x7B3FE4), 0.38f, 0.5f)
    b.glow(0.78f, 0.5f, 0.55f, k(0x2EC4B6), 0.22f, 0.45f)
    b.glow(0.55f, 0.15f, 0.4f, k(0xE04FA0), 0.18f, 0.3f)
    for (i in 0 until 14) {
        b.twink(b.rnd(), b.rnd() * 0.75f, 0.004f, b.rr(1f, 3f), b.rnd() * 6f, k(0xFFFFFF, 0.95f))
    }
    b.front()
    val cx = 0.5f
    val cy = 0.42f
    val r = 0.28f
    val ring = ringPts(cx, cy, r / b.A, r, 60)
    b.polyline(ring, 0.03f, k(0x9A6CFF, 0.2f))
    b.polyline(ring, 0.012f, k(0xE8D8FF, 0.9f))
    b.polyline(ringPts(cx, cy, r * 0.8f / b.A, r * 0.8f, 60), 0.004f, k(0x7FE8E0, 0.6f))
    b.ray(
        listOf((cx - 0.05f) to 0f, (cx + 0.05f) to 0f, (cx + 0.1f) to 0.8f, (cx - 0.1f) to 0.8f), 0.8f, 0f,
        b.vg(0f, 0.8f, k(0xE8D8FF, 0f), k(0xE8D8FF, 0.45f)), 0.9f,
    )
    b.glow(cx, cy, 0.22f, k(0xFFFFFF), 0.5f)
    b.poly(listOf(0.2f to 0.78f, 0.8f to 0.78f, 0.9f to 0.84f, 0.1f to 0.84f), b.vg(0.78f, 0.84f, k(0x6A5AA8), k(0x3A2E70)))
    b.poly(listOf(0.1f to 0.84f, 0.9f to 0.84f, 1f to 1.01f, 0f to 1.01f), b.vg(0.84f, 1f, k(0x2A2060), k(0x120A36)))
    b.line(0.2f, 0.78f, 0.8f, 0.78f, 0.004f, k(0xCFC0FF, 0.8f))
    for (q in 0 until 9) {
        val x = 0.14f + q * 0.09f
        b.line(x, 0.88f, x, 1f, 0.002f, k(0x9A8CE0, 0.2f))
    }
    b.ell(0.5f, 0.9f, 0.38f, 0.06f, k(0x7A5CE0, 0.18f))
    b.polyline(ringPts(0.5f, 0.9f, 0.3f / b.A, 0.05f, 40), 0.004f, k(0x9FE8F0, 0.8f))
    for (i in 0 until 8) {
        val a = i * 0.785f
        b.flick(0.5f + 0.3f / b.A * cos(a), 0.9f + 0.05f * sin(a), 0.04f, 1.5f + i * 0.1f, i.toFloat(), k(0x9FE8F0, 0.9f))
    }
    for (i in 0 until 22) {
        b.ember(b.rr(0.1f, 0.9f), b.rr(0.7f, 1f), 0.003f, b.rr(0.05f, 0.12f), b.rnd(), k(0xC8B0FF, 0.9f), 0.5f)
    }
}
