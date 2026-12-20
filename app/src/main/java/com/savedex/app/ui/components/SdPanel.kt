package com.savedex.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.ui.theme.SaveDexColors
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
                contentDescription = "Volver",
                onClick = onBack,
            )
        } else {
            Spacer(modifier = Modifier.size(12.dp))
        }

        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = glassContentColor(GlassTint.Regular),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

@Composable
fun SdLoading(
    modifier: Modifier = Modifier,
    text: String? = null,
) {
    val transition = rememberInfiniteTransition(label = "sd_loading")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sd_loading_spin",
    )
    val breathe by transition.animateFloat(
        initialValue = 0.84f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 760, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sd_loading_breathe",
    )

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
