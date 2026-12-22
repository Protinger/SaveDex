package com.savedex.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.pingPong
import com.savedex.app.ui.theme.rememberAmbientSeconds
import com.savedex.core.domain.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val TopBarHeight = 64.dp

/**
 * Glass panel over the nearest GlassRoot. Content gets [GlassDefaults.PanelPadding] of air on every side.
 * Children that are rounded should use `concentricRadius(GlassDefaults.PanelCorner, GlassDefaults.PanelPadding)`.
 * [tint] other than Regular/Thick changes the veil: then take text colours from `glassContentColor(tint)`.
 */
@Composable
fun SdPanel(
    modifier: Modifier = Modifier,
    tint: GlassTint = GlassTint.Regular,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .glass(cornerRadius = GlassDefaults.PanelCorner, tint = tint)
            .padding(GlassDefaults.PanelPadding),
        content = content,
    )
}

/** Floating capsule bar. Back and action buttons are glass capsules nested in it. */
@Composable
fun SdTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    titleOptional: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TopBarHeight)
            .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (onBack != null) {
            SdIconButton(
                icon = SdIcon.Back,
                contentDescription = tr("Volver"),
                onClick = onBack,
            )
        } else {
            Spacer(modifier = Modifier.size(12.dp))
        }

        FitText(title, titleStyles(), glassContentColor(GlassTint.Regular), Modifier.weight(1f), optional = titleOptional)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

private const val SPIN_SECONDS = 2.2f
private const val BREATHE_MIN = 0.84f
private const val BREATHE_HALF_SECONDS = 0.76f

@Composable
fun SdLoading(
    modifier: Modifier = Modifier,
    text: String? = null,
) {
    // The shared ambient clock instead of an infinite transition, which would redraw at the full refresh rate.
    val time = rememberAmbientSeconds()

    Column(
        modifier = modifier
            .glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Regular)
            .padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(52.dp),
            contentAlignment = Alignment.Center,
        ) {
            Spacer(
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer()
                    .drawWithCache {
                        val hexPath = Path()
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f
                        val baseR = minOf(size.width, size.height) * 0.36f
                        val stroke = Stroke(
                            width = 4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        )
                        val sweep = Brush.sweepGradient(
                            colors = listOf(
                                SaveDexColors.Primary,
                                SaveDexColors.Mint,
                                SaveDexColors.Lime,
                                SaveDexColors.Gold,
                                SaveDexColors.Primary,
                            ),
                            center = Offset(cx, cy),
                        )
                        onDrawBehind {
                            val seconds = time.floatValue
                            val spin = seconds % SPIN_SECONDS / SPIN_SECONDS * 360f
                            val breathe = BREATHE_MIN + (1f - BREATHE_MIN) * pingPong(seconds, BREATHE_HALF_SECONDS)
                            val r = baseR * breathe
                            hexPath.reset()
                            for (i in 0 until 6) {
                                val angle = (-90.0 + i * 60.0) * PI / 180.0
                                val x = cx + cos(angle).toFloat() * r
                                val y = cy + sin(angle).toFloat() * r
                                if (i == 0) hexPath.moveTo(x, y) else hexPath.lineTo(x, y)
                            }
                            hexPath.close()

                            rotate(degrees = spin, pivot = Offset(cx, cy)) {
                                drawPath(
                                    path = hexPath,
                                    color = SaveDexColors.Mint.copy(alpha = 0.22f),
                                )
                                drawPath(
                                    path = hexPath,
                                    brush = sweep,
                                    style = stroke,
                                )
                            }
                            drawCircle(
                                color = SaveDexColors.Gold,
                                radius = 3.8.dp.toPx() * breathe,
                                center = Offset(cx, cy),
                            )
                        }
                    },
            )
        }
        if (text != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = glassContentColor(GlassTint.Regular),
            )
        }
    }
}
