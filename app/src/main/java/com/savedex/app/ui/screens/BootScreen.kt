package com.savedex.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.savedex.app.R
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.SaveDexColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val OPENING_MILLIS = 2_000
private const val STATIC_MILLIS = 1_200L
private const val STATIC_FRAME = 0.86f

/** Cold-start opening: a hexagonal box lifts its lid, a spark flies out and the wordmark settles. */
@Composable
internal fun BootScreen(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val reduceMotion = LocalReduceMotion.current
    val finish by rememberUpdatedState(onFinished)
    val progress = remember { Animatable(if (reduceMotion) STATIC_FRAME else 0f) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            delay(STATIC_MILLIS)
        } else {
            progress.animateTo(1f, tween(OPENING_MILLIS, easing = LinearEasing))
        }
        finish()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { finish() } }
            .safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(width = 280.dp, height = 230.dp)) {
            drawOpeningBox(progress.value)
        }
        Text(
            text = "SaveDex",
            style = MaterialTheme.typography.displayLarge.copy(
                color = Color.White,
                shadow = Shadow(SaveDexColors.PrimaryDeep, Offset(0f, 5f), 8f),
            ),
            modifier = Modifier.graphicsLayer {
                val t = phase(progress.value, 0.52f, 0.76f)
                alpha = t
                translationY = (1f - easeOutBack(t)) * 26.dp.toPx()
            },
        )
        Text(
            text = stringResource(R.string.boot_tagline),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.graphicsLayer { alpha = phase(progress.value, 0.68f, 0.9f) },
        )
    }
}

private fun phase(value: Float, from: Float, to: Float): Float = ((value - from) / (to - from)).coerceIn(0f, 1f)

private fun easeOutBack(t: Float): Float {
    val overshoot = 1.70158f
    val p = t - 1f
    return 1f + (overshoot + 1f) * p * p * p + overshoot * p * p
}

private fun hexPoints(cx: Float, cy: Float, radius: Float): List<Offset> = List(6) { i ->
    val angle = (i * 60.0) * PI / 180.0
    Offset(cx + radius * cos(angle).toFloat(), cy + radius * sin(angle).toFloat() * 0.52f)
}

private fun polygon(points: List<Offset>): Path = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
    close()
}

private fun DrawScope.drawOpeningBox(progress: Float) {
    val appear = easeOutBack(phase(progress, 0f, 0.24f))
    val open = easeOutBack(phase(progress, 0.28f, 0.56f))
    val spark = phase(progress, 0.4f, 0.8f)
    val radius = size.width * 0.27f * appear
    if (radius <= 0f) return
    val depth = radius * 0.72f
    val cx = size.width / 2f
    val cy = size.height * 0.56f
    val top = hexPoints(cx, cy, radius)
    val outline = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round)

    drawOval(
        color = SaveDexColors.ShadowTint.copy(alpha = 0.28f),
        topLeft = Offset(cx - radius * 1.15f, cy + depth + radius * 0.22f),
        size = androidx.compose.ui.geometry.Size(radius * 2.3f, radius * 0.45f),
    )

    // Front faces: the three lower edges, extruded downwards.
    val faceColors = listOf(SaveDexColors.Primary, SaveDexColors.PrimaryDeep, Color(0xFF12A06A))
    for (i in 0..2) {
        val a = top[i]
        val b = top[i + 1]
        val face = polygon(listOf(a, b, Offset(b.x, b.y + depth), Offset(a.x, a.y + depth)))
        drawPath(face, faceColors[i])
        drawPath(face, SaveDexColors.Surface.copy(alpha = 0.55f), style = outline)
    }

    // Inside of the box, lit as the lid lifts.
    val mouth = polygon(top)
    drawPath(mouth, SaveDexColors.Ink)
    val glow = open.coerceIn(0f, 1f)
    drawPath(
        mouth,
        Brush.radialGradient(
            colors = listOf(SaveDexColors.Lime.copy(alpha = glow), SaveDexColors.Lime.copy(alpha = 0f)),
            center = Offset(cx, cy),
            radius = radius,
        ),
    )
    drawPath(mouth, SaveDexColors.Surface, style = outline)

    // Lid: a thin hexagonal slab that hinges up and back.
    val lift = open * radius * 0.95f
    val thickness = radius * 0.2f
    withTransform({
        translate(left = -open * radius * 0.28f, top = -lift)
        rotate(degrees = -18f * open, pivot = Offset(cx - radius, cy))
    }) {
        for (i in 0..2) {
            val a = top[i]
            val b = top[i + 1]
            drawPath(
                polygon(listOf(a, b, Offset(b.x, b.y + thickness), Offset(a.x, a.y + thickness))),
                SaveDexColors.Mint,
            )
        }
        val lid = polygon(hexPoints(cx, cy - 1f, radius))
        drawPath(lid, SaveDexColors.Surface)
        drawPath(lid, SaveDexColors.PrimaryDeep, style = outline)
        val emblem = polygon(hexPoints(cx, cy, radius * 0.34f))
        drawPath(emblem, SaveDexColors.Lime)
        drawPath(emblem, SaveDexColors.PrimaryDeep, style = outline)
    }

    if (spark > 0f) drawSpark(cx, cy, radius, spark)
}

private fun DrawScope.drawSpark(cx: Float, cy: Float, radius: Float, t: Float) {
    val rise = 1f - (1f - t) * (1f - t)
    val center = Offset(cx + radius * 0.18f * rise, cy - radius * 1.75f * rise)
    val pop = easeOutBack((t * 2.2f).coerceAtMost(1f))
    val star = radius * 0.36f * pop
    drawCircle(
        brush = Brush.radialGradient(
            listOf(SaveDexColors.Gold.copy(alpha = 0.75f), SaveDexColors.Gold.copy(alpha = 0f)),
            center = center,
            radius = (star * 2.2f).coerceAtLeast(1f),
        ),
        radius = star * 2.2f,
        center = center,
    )
    val inner = star * 0.28f
    val points = List(8) { i ->
        val angle = (i * 45.0 - 90.0 + rise * 90.0) * PI / 180.0
        val r = if (i % 2 == 0) star else inner
        Offset(center.x + r * cos(angle).toFloat(), center.y + r * sin(angle).toFloat())
    }
    drawPath(polygon(points), SaveDexColors.Gold)
    drawPath(polygon(points), Color.White, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))

    // Short rays thrown out as the spark pops.
    val burst = ((t - 0.25f) / 0.6f).coerceIn(0f, 1f)
    if (burst <= 0f || burst >= 1f) return
    for (i in 0 until 7) {
        val angle = (i * 360.0 / 7.0 + 12.0) * PI / 180.0
        val from = radius * (0.45f + burst * 0.55f)
        val to = from + radius * 0.2f * (1f - burst)
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        drawLine(
            color = SaveDexColors.Lime.copy(alpha = 1f - burst),
            start = Offset(center.x + dx * from, center.y + dy * from),
            end = Offset(center.x + dx * to, center.y + dy * to),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
