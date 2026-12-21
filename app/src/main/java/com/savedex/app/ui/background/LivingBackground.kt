package com.savedex.app.ui.background

import android.graphics.Paint as AndroidPaint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.rememberAmbientSeconds
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val STATIC_SCENE_TIME = 4.5f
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
    val crestStroke = Stroke(width = 2.0f)
    val waveColor1 = SaveDexColors.BgBright.copy(alpha = 0.22f)
    val waveColor2 = SaveDexColors.BgMist.copy(alpha = 0.17f)
    val waveColor3 = SaveDexColors.BgDeep.copy(alpha = 0.22f)
    val crestColor1 = SaveDexColors.BgMist.copy(alpha = 0.24f)
    val crestColor2 = SaveDexColors.BgMist.copy(alpha = 0.18f)
}

@Composable
fun LivingBackground(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    val timeSec = rememberAmbientSeconds(running = !reduceMotion)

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

    if (agslHolder != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Spacer(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    val width = size.width
                    val height = size.height
                    agslHolder.shader.setFloatUniform(
                        "uResolution",
                        width.coerceAtLeast(1f),
                        height.coerceAtLeast(1f),
                    )
                    onDrawBehind {
                        if (width <= 0f || height <= 0f) return@onDrawBehind
                        val t = if (reduceMotion) STATIC_SCENE_TIME else timeSec.floatValue
                        agslHolder.shader.setFloatUniform("uTime", t)
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawRect(0f, 0f, width, height, agslHolder.paint)
                        }
                    }
                },
        )
    } else {
        val fallback = remember { FallbackBackgroundHolder() }
        Spacer(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    val width = size.width
                    val height = size.height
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

                    onDrawBehind {
                        val t = if (reduceMotion) STATIC_SCENE_TIME else timeSec.floatValue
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
                            crestStroke = fallback.crestStroke,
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
                            crestStroke = fallback.crestStroke,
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
                            crestStroke = fallback.crestStroke,
                        )
                    }
                },
        )
    }
}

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
