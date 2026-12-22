package com.savedex.app.tutorial

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.SaveDexColors

/** What the current step of the tour points at, if anything. */
internal val LocalTutorialTarget = compositionLocalOf<TutorialTarget?> { null }

private val RingWidth = 3.dp

/** Draws a breathing gold ring around the control while the tour points at it. A capsule by default. */
internal fun Modifier.tutorialTarget(target: TutorialTarget, corner: Dp = Dp.Infinity): Modifier = composed {
    if (LocalTutorialTarget.current != target) return@composed this
    val breath by if (LocalReduceMotion.current) {
        remember { mutableFloatStateOf(1f) }
    } else {
        rememberInfiniteTransition(label = "tutorial").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
            label = "ring",
        )
    }
    drawWithContent {
        drawContent()
        val width = RingWidth.toPx()
        val radius = if (corner == Dp.Infinity) size.minDimension / 2 else corner.toPx()
        // A soft halo that swells, and a solid line that never goes away.
        val halo = width * (0.5f + breath)
        drawRoundRect(
            color = SaveDexColors.Gold.copy(alpha = 0.55f * (1f - breath * 0.6f)),
            topLeft = Offset(-halo, -halo),
            size = Size(size.width + halo * 2, size.height + halo * 2),
            cornerRadius = CornerRadius(radius + halo),
            style = Stroke(width * 1.5f),
        )
        drawRoundRect(
            color = SaveDexColors.Gold,
            cornerRadius = CornerRadius(radius),
            style = Stroke(width),
        )
    }
}
