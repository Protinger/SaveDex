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
import kotlin.math.sqrt

private const val STATIC_SCENE_TIME = 4.5f
private const val TWO_PI = (2.0 * PI).toFloat()

private const val AGSL_LIVING_BG = """
uniform float2 uResolution;
uniform float uTime;

float sstep(float a, float b, float x) {
    float t = clamp((x - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

half hexEdgeMask(float2 p) {
    float2 q = abs(p);
    float d = max(q.x * 0.8660254 + q.y * 0.5, q.y);
    return half(smoothstep(0.455, 0.495, d));
}

half hexLattice(float2 uv, float scale, float time) {
    float2 r = float2(1.0, 1.7320508);
    float2 h = r * 0.5;
    float2 p = uv * scale + float2(time * 0.035, -time * 0.022);
    float2 a = mod(p, r) - h;
    float2 b = mod(p - h, r) - h;
    float2 gv = dot(a, a) < dot(b, b) ? a : b;
    half edge = hexEdgeMask(gv);
    float shimmer = 0.60 + 0.40 * sin(uv.x * 3.8 + uv.y * 2.4 - time * 0.45);
    return edge * half(shimmer);
}

float bokeh(float2 p, float t, float bx, float by, float r, float sx, float sy, float ph) {
    float2 c = float2(bx + sx * sin(t * 0.16 + ph), by + sy * cos(t * 0.19 + ph * 1.3));
    float d = length(p - c) / r;
    float body = 1.0 - smoothstep(0.85, 1.0, d);
    float ring = smoothstep(0.80, 0.95, d) * (1.0 - smoothstep(0.95, 1.03, d));
    return body * 0.45 + ring * 0.55;
}

half4 main(float2 fragCoord) {
    float minDim = max(1.0, min(uResolution.x, uResolution.y));
    float2 uv = fragCoord / uResolution;
    float2 p = (fragCoord - uResolution * 0.5) / minDim;
    float t = uTime;

    float3 cAbyss = float3(0.0118, 0.1412, 0.1216);  // #03241F
    float3 cDeep = float3(0.0353, 0.3451, 0.2471);   // #09583F
    float3 cMid = float3(0.0706, 0.6275, 0.4157);    // #12A06A
    float3 cBright = float3(0.2353, 0.7961, 0.4980); // #3CCB7F
    float3 cMist = float3(0.6588, 0.9373, 0.6275);   // #A8EFA0
    float3 cLime = float3(0.7843, 0.9608, 0.3765);   // #C8F560
    float3 cTeal = float3(0.0588, 0.6039, 0.6039);   // #0F9A9A
    float3 cGold = float3(1.0, 0.7843, 0.2392);      // #FFC83D

    // Slow organic gradient warp, deep emerald at the bottom left, sunlit mint at the top right
    float warp = 0.08 * sin(p.y * 2.6 + t * 0.22) + 0.06 * cos(p.x * 2.1 - t * 0.17);
    float g = clamp(uv.x * 0.50 + (1.0 - uv.y) * 0.62 + warp, 0.0, 1.0);
    float3 col = mix(cAbyss, cDeep, sstep(0.0, 0.30, g));
    col = mix(col, cMid, sstep(0.22, 0.58, g));
    col = mix(col, cBright, sstep(0.50, 0.86, g));
    col = mix(col, cMist, sstep(0.80, 1.0, g) * 0.60);

    // A cooler teal tide drifting through the middle, for colour variety under the glass
    float tide = 0.5 + 0.5 * sin(p.x * 2.4 - p.y * 1.6 + t * 0.12);
    col = mix(col, cTeal, tide * sstep(0.1, 0.9, uv.y) * 0.30);

    // Soft light shafts from the upper right
    float sd = length(p - float2(0.62, -0.5));
    float shaft = pow(0.5 + 0.5 * sin((p.x * 0.9 - p.y * 0.55) * 7.0 + t * 0.20 + 0.8 * sin(p.y * 3.0)), 3.0);
    col += cMist * (shaft * sstep(1.25, 0.1, sd) * 0.13);

    // Bokeh discs at different depths: glass has crisp round edges to bend
    col += cMist * (bokeh(p, t, -0.62, -0.20, 0.17, 0.16, 0.10, 0.0) * 0.30);
    col += cLime * (bokeh(p, t, 0.58, 0.12, 0.22, 0.12, 0.13, 1.3) * 0.26);
    col += cGold * (bokeh(p, t, -0.20, 0.30, 0.12, 0.18, 0.09, 2.1) * 0.22);
    col += cMist * (bokeh(p, t, 0.18, -0.30, 0.09, 0.10, 0.14, 3.7) * 0.30);
    col += cBright * (bokeh(p, t, 0.82, -0.28, 0.13, 0.14, 0.11, 4.4) * 0.30);
    col += cTeal * (bokeh(p, t, -0.82, 0.28, 0.20, 0.10, 0.15, 5.2) * 0.30);
    col += cMist * (bokeh(p, t, 0.05, 0.12, 0.30, 0.09, 0.07, 0.7) * 0.12);

    // Faint shimmering hexagon lattice
    float hex = float(hexLattice(p, 5.2, t));
    col += cMist * (hex * 0.11);

    // Silky slow waves along the lower horizon
    float w1 = 0.70 + 0.055 * sin(uv.x * 4.4 + t * 0.28) + 0.025 * cos(uv.x * 8.2 - t * 0.19);
    float w2 = 0.80 + 0.048 * sin(uv.x * 3.6 - t * 0.24 + 1.4) + 0.020 * sin(uv.x * 7.1 + t * 0.15);
    float w3 = 0.89 + 0.038 * cos(uv.x * 5.0 + t * 0.20 + 2.6);
    col = mix(col, cBright, sstep(w1 - 0.012, w1 + 0.004, uv.y) * 0.22);
    col = mix(col, cMist, sstep(w2 - 0.012, w2 + 0.004, uv.y) * 0.18);
    col = mix(col, cAbyss, sstep(w3 - 0.010, w3 + 0.004, uv.y) * 0.40);
    col += cMist * (exp(-abs(uv.y - w1) * 140.0) * 0.22 + exp(-abs(uv.y - w2) * 140.0) * 0.18);

    // Edge vignette for depth
    float vig = 1.0 - sstep(0.38, 1.35, length(p * float2(0.82, 1.0)));
    col *= 0.80 + 0.20 * vig;

    // Subtle dither to eliminate 8-bit green banding
    float noise = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453) - 0.5;
    col += noise * (1.0 / 255.0);

    return half4(half3(clamp(col, 0.0, 1.0)), half(1.0));
}
"""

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
    OrbSpec(0.78f, 0.56f, 0.08f, 0.07f, 0.14f, 0.18f, 1.2f, 0.26f, SaveDexColors.Lime, 0.20f),
    OrbSpec(0.45f, 0.80f, 0.09f, 0.05f, 0.11f, 0.23f, 2.5f, 0.24f, Color(0xFFF3FFF6), 0.16f),
    OrbSpec(0.64f, 0.22f, 0.06f, 0.06f, 0.19f, 0.15f, 3.8f, 0.20f, SaveDexColors.BgMist, 0.18f),
    OrbSpec(0.28f, 0.62f, 0.05f, 0.08f, 0.22f, 0.13f, 5.1f, 0.17f, SaveDexColors.Lime, 0.15f),
    OrbSpec(0.10f, 0.80f, 0.04f, 0.05f, 0.17f, 0.20f, 0.9f, 0.22f, SaveDexColors.Teal, 0.28f),
    OrbSpec(0.88f, 0.28f, 0.05f, 0.07f, 0.13f, 0.16f, 4.6f, 0.14f, SaveDexColors.Gold, 0.18f),
)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AgslBackgroundHolder {
    val shader: RuntimeShader = RuntimeShader(AGSL_LIVING_BG)
    val paint: AndroidPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        this.shader = this@AgslBackgroundHolder.shader
    }
}

private class FallbackBackgroundHolder {
    val hexPath = Path()
    val wavePath1 = Path()
    val wavePath2 = Path()
    val wavePath3 = Path()
    val waveCrest1 = Path()
    val waveCrest2 = Path()
    val hexStroke = Stroke(width = 1.6f)
    val crestStroke = Stroke(width = 2.0f)
    val hexColor = SaveDexColors.BgMist.copy(alpha = 0.09f)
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

                    val hexRadius = (minDim * 0.105f).coerceIn(28f, 68f)
                    val tileW = hexRadius * 3f
                    val tileH = hexRadius * sqrt(3f)
                    buildHexTilePath(fallback.hexPath, width + tileW * 2f, height + tileH * 2f, hexRadius)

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

                        // Drifting hexagon lattice wrapped seamlessly by tile size
                        val hexShiftX = ((t * 9f) % tileW) - tileW
                        val hexShiftY = -((t * 5.5f) % tileH)
                        translate(left = hexShiftX, top = hexShiftY) {
                            drawPath(
                                path = fallback.hexPath,
                                color = fallback.hexColor,
                                style = fallback.hexStroke,
                            )
                        }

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

private fun buildHexTilePath(
    path: Path,
    maxWidth: Float,
    maxHeight: Float,
    radius: Float,
) {
    path.reset()
    val dx = radius * 1.5f
    val dy = radius * sqrt(3f)
    val cos60 = 0.5f
    val sin60 = sqrt(3f) * 0.5f

    var col = 0
    var x = -radius
    while (x <= maxWidth + radius) {
        val yOffset = if ((col and 1) == 1) dy * 0.5f else 0f
        var y = -dy + yOffset
        while (y <= maxHeight + dy) {
            path.moveTo(x + radius, y)
            path.lineTo(x + radius * cos60, y + radius * sin60)
            path.lineTo(x - radius * cos60, y + radius * sin60)
            path.lineTo(x - radius, y)
            path.lineTo(x - radius * cos60, y - radius * sin60)
            path.lineTo(x + radius * cos60, y - radius * sin60)
            path.close()
            y += dy
        }
        x += dx
        col++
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
