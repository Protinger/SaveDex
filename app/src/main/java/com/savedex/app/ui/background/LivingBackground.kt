package com.savedex.app.ui.background

import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import com.savedex.app.ui.theme.RenderBudget
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.rememberAmbientSeconds
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private const val STATIC_SCENE_TIME = 4.5f

/** On a slow device the background moves half as often, at half the resolution, with its lines a little finer. */
private const val SAVING_STEP_SECONDS = 0.132f
private const val SAVING_SCALE = 0.5f
private const val SAVING_FINE = 0.65f
private const val TWO_PI = (2.0 * PI).toFloat()

private class OrbSpec(
    val baseX: Float,
    val baseY: Float,
    val ampX: Float,
    val ampY: Float,
    val speedX: Float,
    val speedY: Float,
    val phase: Float,
    val radiusFraction: Float,
    val color: Color,
    val alpha: Float,
)

private val FallbackOrbs = arrayOf(
    OrbSpec(0.18f, 0.30f, 0.07f, 0.06f, 0.16f, 0.21f, 0.0f, 0.30f, SaveDexColors.BgMist, 0.24f),
    OrbSpec(0.10f, 0.80f, 0.04f, 0.05f, 0.17f, 0.20f, 0.9f, 0.22f, SaveDexColors.Teal, 0.28f),
)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AgslBackgroundHolder {
    val shader: RuntimeShader = RuntimeShader(XMB_AGSL)
    val paint: AndroidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        this.shader = this@AgslBackgroundHolder.shader
    }
}

private class FallbackBackgroundHolder {
    val wavePath1 = Path()
    val wavePath2 = Path()
    val wavePath3 = Path()
    val waveCrest1 = Path()
    val waveCrest2 = Path()
    val waveColor1 = SaveDexColors.BgBright.copy(alpha = 0.22f)
    val waveColor2 = SaveDexColors.BgMist.copy(alpha = 0.17f)
    val waveColor3 = SaveDexColors.BgDeep.copy(alpha = 0.22f)
    val crestColor1 = SaveDexColors.BgMist.copy(alpha = 0.24f)
    val crestColor2 = SaveDexColors.BgMist.copy(alpha = 0.18f)
}

/** Counts what hides the whole background of a window; it neither moves nor draws while something does. */
internal class BackdropCover {
    var count by mutableIntStateOf(0)
}

internal val LocalBackdropCover = staticCompositionLocalOf<BackdropCover?> { null }

/** Hides the background of the window while this is composed and [ready]. */
@Composable
internal fun CoverWindow(ready: () -> Boolean) {
    val cover = LocalBackdropCover.current ?: return
    val latest by rememberUpdatedState(ready)
    val covering by remember { derivedStateOf { latest() } }
    if (covering) {
        DisposableEffect(cover) {
            cover.count++
            onDispose { cover.count-- }
        }
    }
}

@Composable
fun LivingBackground(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    val cover = LocalBackdropCover.current
    val covered = cover != null && cover.count > 0
    val level = RenderBudget.level
    val still = reduceMotion || level >= RenderBudget.STILL
    val seconds = rememberAmbientSeconds(running = !still && !covered)
    val timeSec = remember(still, level, seconds) {
        derivedStateOf {
            when {
                still -> STATIC_SCENE_TIME
                level == RenderBudget.FULL -> seconds.floatValue
                else -> floor(seconds.floatValue / SAVING_STEP_SECONDS) * SAVING_STEP_SECONDS
            }
        }
    }

    val agslHolder = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                AgslBackgroundHolder()
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    // Painted into a picture of its own: while anything moves above it (a scrolling list redraws the window at the
    // full refresh rate) the picture is copied, and it is only painted again when the background itself moves.
    val picture = rememberGraphicsLayer()

    if (agslHolder != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Spacer(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer()
                .drawWithCache {
                    val share = if (level == RenderBudget.FULL) 1f else SAVING_SCALE
                    val drawn = drawnSize(share)
                    agslHolder.shader.setFloatUniform(
                        "uResolution",
                        drawn.width.toFloat().coerceAtLeast(1f),
                        drawn.height.toFloat().coerceAtLeast(1f),
                    )
                    agslHolder.shader.setFloatUniform("uFine", if (share == 1f) 1f else SAVING_FINE)
                    picture.compositingStrategy = CompositingStrategy.Offscreen
                    val paint: DrawScope.() -> Unit = {
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, agslHolder.paint)
                        }
                    }
                    onDrawBehind {
                        if (covered || drawn.width <= 0 || drawn.height <= 0) return@onDrawBehind
                        agslHolder.shader.setFloatUniform("uTime", timeSec.value)
                        picture.record(drawn, paint)
                        scale(size.width / drawn.width, size.height / drawn.height, Offset.Zero) { drawLayer(picture) }
                    }
                },
        )
    } else {
        val fallback = remember { FallbackBackgroundHolder() }
        Spacer(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer()
                .drawWithCache {
                    val share = if (level == RenderBudget.FULL) 1f else SAVING_SCALE
                    val drawn = drawnSize(share)
                    picture.compositingStrategy = CompositingStrategy.Offscreen
                    val crestStroke = Stroke(width = 2f * share)
                    val width = drawn.width.toFloat()
                    val height = drawn.height.toFloat()
                    val minDim = minOf(width, height).coerceAtLeast(1f)

                    val baseGradient = Brush.linearGradient(
                        0.0f to SaveDexColors.Abyss,
                        0.14f to SaveDexColors.BgDeep,
                        0.42f to SaveDexColors.BgMid,
                        0.74f to SaveDexColors.BgBright,
                        1.0f to SaveDexColors.BgMist,
                        start = Offset(0f, height),
                        end = Offset(width, 0f),
                    )
                    val canopyWash = Brush.radialGradient(
                        0.0f to SaveDexColors.BgMist.copy(alpha = 0.28f),
                        1.0f to Color.Transparent,
                        center = Offset(width * 0.80f, height * 0.14f),
                        radius = minDim * 0.95f,
                    )

                    val orbBrushes = Array(FallbackOrbs.size) { index ->
                        val spec = FallbackOrbs[index]
                        val r = minDim * spec.radiusFraction
                        Brush.radialGradient(
                            0.0f to spec.color.copy(alpha = spec.alpha),
                            0.55f to spec.color.copy(alpha = spec.alpha * 0.42f),
                            1.0f to Color.Transparent,
                            center = Offset.Zero,
                            radius = r,
                        )
                    }

                    val paint: DrawScope.() -> Unit = {
                        val t = timeSec.value
                        drawRect(brush = baseGradient)
                        drawRect(brush = canopyWash)

                        // Soft drifting light orbs (translated cached brushes, zero allocations)
                        for (i in FallbackOrbs.indices) {
                            val spec = FallbackOrbs[i]
                            val cx = (spec.baseX + spec.ampX * sin(t * spec.speedX + spec.phase)) * width
                            val cy = (spec.baseY + spec.ampY * cos(t * spec.speedY + spec.phase)) * height
                            val r = minDim * spec.radiusFraction
                            translate(left = cx, top = cy) {
                                drawCircle(brush = orbBrushes[i], radius = r, center = Offset.Zero)
                            }
                        }

                        // Layered slow sine waves
                        drawWave(
                            path = fallback.wavePath1,
                            crestPath = fallback.waveCrest1,
                            width = width,
                            height = height,
                            baseY = height * 0.70f,
                            amp1 = height * 0.052f,
                            amp2 = height * 0.022f,
                            freq1 = TWO_PI * 0.75f,
                            freq2 = TWO_PI * 1.35f,
                            phase1 = t * 0.28f,
                            phase2 = -t * 0.19f,
                            fillColor = fallback.waveColor1,
                            crestColor = fallback.crestColor1,
                            crestStroke = crestStroke,
                        )
                        drawWave(
                            path = fallback.wavePath2,
                            crestPath = fallback.waveCrest2,
                            width = width,
                            height = height,
                            baseY = height * 0.80f,
                            amp1 = height * 0.044f,
                            amp2 = height * 0.018f,
                            freq1 = TWO_PI * 0.62f,
                            freq2 = TWO_PI * 1.18f,
                            phase1 = -t * 0.24f + 1.4f,
                            phase2 = t * 0.15f,
                            fillColor = fallback.waveColor2,
                            crestColor = fallback.crestColor2,
                            crestStroke = crestStroke,
                        )
                        drawWave(
                            path = fallback.wavePath3,
                            crestPath = null,
                            width = width,
                            height = height,
                            baseY = height * 0.89f,
                            amp1 = height * 0.036f,
                            amp2 = 0f,
                            freq1 = TWO_PI * 0.82f,
                            freq2 = 0f,
                            phase1 = t * 0.20f + 2.6f,
                            phase2 = 0f,
                            fillColor = fallback.waveColor3,
                            crestColor = Color.Transparent,
                            crestStroke = crestStroke,
                        )
                    }
                    onDrawBehind {
                        if (covered || drawn.width <= 0 || drawn.height <= 0) return@onDrawBehind
                        // Read here too, so that a new moment draws again.
                        timeSec.value
                        picture.record(drawn, paint)
                        scale(size.width / drawn.width, size.height / drawn.height, Offset.Zero) { drawLayer(picture) }
                    }
                },
        )
    }
}

private fun CacheDrawScope.drawnSize(share: Float) = IntSize(ceil(size.width * share).toInt(), ceil(size.height * share).toInt())

private fun DrawScope.drawWave(
    path: Path,
    crestPath: Path?,
    width: Float,
    height: Float,
    baseY: Float,
    amp1: Float,
    amp2: Float,
    freq1: Float,
    freq2: Float,
    phase1: Float,
    phase2: Float,
    fillColor: Color,
    crestColor: Color,
    crestStroke: Stroke,
) {
    val steps = 28
    val invSteps = 1f / steps
    path.reset()
    crestPath?.reset()

    for (i in 0..steps) {
        val u = i * invSteps
        val x = u * width
        val y = baseY + amp1 * sin(u * freq1 + phase1) +
            if (amp2 != 0f) amp2 * cos(u * freq2 + phase2) else 0f
        if (i == 0) {
            path.moveTo(x, y)
            crestPath?.moveTo(x, y)
        } else {
            path.lineTo(x, y)
            crestPath?.lineTo(x, y)
        }
    }
    path.lineTo(width, height)
    path.lineTo(0f, height)
    path.close()

    drawPath(path = path, color = fillColor)
    if (crestPath != null) {
        drawPath(path = crestPath, color = crestColor, style = crestStroke)
    }
}
