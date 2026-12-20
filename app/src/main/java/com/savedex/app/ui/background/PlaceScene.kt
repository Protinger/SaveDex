package com.savedex.app.ui.background

import android.util.LruCache
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.rememberAmbientSeconds
import com.savedex.core.domain.PlaceKind
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val STATIC_T = 2f
private const val MAX_BITMAP_SIDE = 1280f

/**
 * Layered illustration of where a game was saved. The static layers are rendered once per size into two bitmaps
 * (behind and in front of the animated clouds and stars); only a few dozen primitives are drawn per frame.
 */
@Composable
fun PlaceScene(
    kind: PlaceKind,
    seed: String,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val running = animate && !LocalReduceMotion.current
    val time = rememberAmbientSeconds(running = running)
    Spacer(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w < 8f || h < 8f) {
                    onDrawBehind { }
                } else {
                    val key = "${kind.ordinal}|$seed|${w.roundToInt()}x${h.roundToInt()}"
                    val data = SceneCache.get(key) ?: buildScene(kind, seed, w, h, this, layoutDirection)
                        .also { SceneCache.put(key, it) }
                    val dst = IntSize(ceil(w).toInt(), ceil(h).toInt())
                    onDrawBehind {
                        val t = if (running) time.floatValue else STATIC_T
                        drawImage(data.back, dstSize = dst)
                        drawAnims(data.backAn, t)
                        drawImage(data.front, dstSize = dst)
                        drawAnims(data.frontAn, t)
                    }
                }
            },
    )
}

private class SceneData(
    val back: ImageBitmap,
    val front: ImageBitmap,
    val backAn: Array<An>,
    val frontAn: Array<An>,
    val kilobytes: Int,
)

private val SceneCache = object : LruCache<String, SceneData>(32 * 1024) {
    override fun sizeOf(key: String, value: SceneData): Int = value.kilobytes
}

private fun buildScene(kind: PlaceKind, seed: String, w: Float, h: Float, density: Density, dir: LayoutDirection): SceneData {
    val b = Sb(w, h, seed)
    paintPlace(kind, b)
    b.vignette()
    val kk = min(1f, MAX_BITMAP_SIDE / max(w, h))
    val bw = max(1, ceil(w * kk).toInt())
    val bh = max(1, ceil(h * kk).toInt())
    val back = renderOps(b.backOps, bw, bh, kk, density, dir)
    val front = renderOps(b.frontOps, bw, bh, kk, density, dir)
    return SceneData(back, front, b.backAn.toTypedArray(), b.frontAn.toTypedArray(), bw * bh * 8 / 1024)
}

private fun renderOps(ops: List<Op>, bw: Int, bh: Int, kk: Float, density: Density, dir: LayoutDirection): ImageBitmap {
    val bmp = ImageBitmap(bw, bh)
    CanvasDrawScope().draw(density, dir, Canvas(bmp), Size(bw.toFloat(), bh.toFloat())) {
        scale(kk, kk, Offset.Zero) {
            for (i in ops.indices) ops[i].invoke(this)
        }
    }
    return bmp
}

private fun paintPlace(kind: PlaceKind, b: Sb) {
    when (kind) {
        PlaceKind.TOWN -> town(b)
        PlaceKind.CITY -> city(b)
        PlaceKind.ROUTE -> route(b)
        PlaceKind.FOREST -> forest(b)
        PlaceKind.CAVE -> cave(b)
        PlaceKind.MOUNTAIN -> mountain(b)
        PlaceKind.SNOW -> snow(b)
        PlaceKind.DESERT -> desert(b)
        PlaceKind.BEACH -> beach(b)
        PlaceKind.SEA -> sea(b)
        PlaceKind.UNDERWATER -> underwater(b)
        PlaceKind.LAKE -> lake(b)
        PlaceKind.SWAMP -> swamp(b)
        PlaceKind.RUINS -> ruins(b)
        PlaceKind.VOLCANO -> volcano(b)
        PlaceKind.POKEMON_CENTER -> pokecenter(b)
        PlaceKind.SHOP -> shop(b)
        PlaceKind.GYM -> gym(b)
        PlaceKind.LEAGUE -> league(b)
        PlaceKind.HOUSE -> houseInterior(b)
        PlaceKind.LAB -> lab(b)
        PlaceKind.TOWER -> tower(b)
        PlaceKind.FACILITY -> facility(b)
        PlaceKind.SHIP -> ship(b)
        PlaceKind.LEGENDARY -> legendary(b)
        PlaceKind.UNKNOWN -> unknown(b)
    }
}

private val PUFF = floatArrayOf(
    -0.9f, 0.05f, 0.55f,
    -0.35f, -0.1f, 0.75f,
    0.25f, -0.18f, 0.85f,
    0.85f, 0.0f, 0.6f,
    0.0f, 0.1f, 0.8f,
)
private val EmberCore = k(0xFFF2C0)
private val BubbleShine = Color.White.copy(alpha = 0.7f)

private fun DrawScope.drawAnims(list: Array<An>, t: Float) {
    val w = size.width
    val h = size.height
    val asp = w / h
    val hair = max(0.0045f * h, 1f)
    for (i in list.indices) {
        val a = list[i]
        when (a.k) {
            CLOUD -> {
                val cx = fmod(a.x + a.v * t, 1.5f) - 0.25f
                val br = a.br ?: continue
                for (j in 0 until 5) {
                    val ox = PUFF[j * 3]
                    val oy = PUFF[j * 3 + 1]
                    val r = PUFF[j * 3 + 2] * a.s
                    softEll(br, (cx + ox * a.s / asp) * w, (a.y + oy * a.s * a.e) * h, r * h, r * a.e * 1.6f * h)
                }
            }
            FLAKE -> {
                val y = fmod(a.y + a.v * t, 1.1f) - 0.05f
                val x = a.x + sin(t * 0.8f + a.ph) * 0.012f
                drawCircle(a.col, a.s * h, Offset(x * w, y * h))
            }
            BUBBLE -> {
                val y = fmod(a.y - a.v * t, 1.15f) - 0.05f
                val x = a.x + sin(t * 1.3f + a.ph) * 0.01f
                drawCircle(a.col.copy(alpha = 0.18f), a.s * h, Offset(x * w, y * h))
                drawCircle(BubbleShine, a.s * 0.3f * h, Offset((x - a.s * 0.3f / asp) * w, (y - a.s * 0.3f) * h))
            }
            EMBER -> {
                val pr = fmod(t * a.v + a.ph, 1f)
                val y = a.y - pr * a.e
                val x = a.x + sin(t * 1.1f + a.ph * 7f) * 0.012f
                val br = a.br ?: continue
                softEll(br, x * w, y * h, a.s * 3f * h, a.s * 3f * h, (1f - pr) * 0.9f)
                drawCircle(EmberCore.copy(alpha = 1f - pr), a.s * 0.7f * h, Offset(x * w, y * h))
            }
            BLADE -> {
                val ang = sin(t * a.v + a.ph) * 0.32f + a.e
                drawLine(
                    a.col,
                    Offset(a.x * w, a.y * h),
                    Offset((a.x + sin(ang) * a.s / asp) * w, (a.y - cos(ang) * a.s) * h),
                    hair,
                )
            }
            TWINK -> drawCircle(
                a.col.copy(alpha = a.col.alpha * (0.55f + 0.45f * sin(t * a.v + a.ph))),
                a.s * h,
                Offset(a.x * w, a.y * h),
            )
            FLICK -> {
                val f = 0.72f + 0.28f * sin(t * a.v + a.ph) * sin(t * a.v * 1.7f + a.ph * 2f)
                val br = a.br ?: continue
                softEll(br, a.x * w, a.y * h, a.s * h, a.s * h, f)
            }
            SHIM -> {
                val cx = a.x + 0.02f * sin(t * a.v + a.ph)
                val al = 0.25f + 0.35f * sin(t * a.v * 1.3f + a.ph * 3f)
                drawLine(
                    a.col.copy(alpha = a.col.alpha * max(0f, al)),
                    Offset((cx - a.s / 2f / asp) * w, a.y * h),
                    Offset((cx + a.s / 2f / asp) * w, a.y * h),
                    max(0.003f * h, 1f),
                )
            }
            RAY -> {
                val br = a.br ?: continue
                val path = a.path ?: continue
                drawPath(path, br, a.s * (0.6f + 0.4f * sin(t * a.v + a.ph)))
            }
        }
    }
}
