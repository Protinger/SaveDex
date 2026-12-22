package com.savedex.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savedex.app.audio.LocalSoundPlayer
import com.savedex.app.audio.Sfx
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.pingPong
import com.savedex.app.ui.theme.rememberAmbientSeconds

internal val TactileSpring = spring<Float>(
    dampingRatio = 0.58f,
    stiffness = Spring.StiffnessMedium,
)

private const val PULSE_HALF_SECONDS = 0.82f

internal fun DrawScope.drawSdFocusRing(
    pulse: Float,
    cornerRadius: Dp,
    outset: Dp = 2.dp,
) {
    val radiusPx = cornerRadius.toPx() + outset.toPx()
    val outsetPx = outset.toPx()
    val strokePx = (2.8.dp + 0.7.dp * pulse).toPx()
    val glowPx = (5.5.dp + 2.dp * pulse).toPx()
    val ringTopLeft = Offset(-outsetPx, -outsetPx)
    val ringSize = Size(size.width + outsetPx * 2f, size.height + outsetPx * 2f)
    val cr = CornerRadius(radiusPx, radiusPx)

    // Soft outer lime aura
    drawRoundRect(
        color = SaveDexColors.Lime.copy(alpha = 0.24f + 0.16f * pulse),
        topLeft = Offset(ringTopLeft.x - glowPx * 0.28f, ringTopLeft.y - glowPx * 0.28f),
        size = Size(ringSize.width + glowPx * 0.56f, ringSize.height + glowPx * 0.56f),
        cornerRadius = CornerRadius(radiusPx + glowPx * 0.28f, radiusPx + glowPx * 0.28f),
        style = Stroke(width = glowPx),
    )

    // Crisp breathing lime-gold ring
    val startColor = lerpColor(SaveDexColors.Lime, SaveDexColors.Gold, pulse * 0.6f)
    val endColor = lerpColor(SaveDexColors.Gold, SaveDexColors.Lime, pulse * 0.5f)
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(startColor, endColor),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        ),
        topLeft = ringTopLeft,
        size = ringSize,
        cornerRadius = cr,
        style = Stroke(width = strokePx),
    )

    // Thin inner highlight for separation on both dark and light backgrounds
    val inset = strokePx * 0.55f
    drawRoundRect(
        color = Color.White.copy(alpha = 0.72f),
        topLeft = Offset(ringTopLeft.x + inset, ringTopLeft.y + inset),
        size = Size(ringSize.width - inset * 2f, ringSize.height - inset * 2f),
        cornerRadius = CornerRadius((radiusPx - inset).coerceAtLeast(1f), (radiusPx - inset).coerceAtLeast(1f)),
        style = Stroke(width = 1.dp.toPx()),
    )
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = a.alpha + (b.alpha - a.alpha) * f,
    )
}

internal fun Modifier.sdFocusRing(
    focused: Boolean,
    cornerRadius: Dp = 16.dp,
    outset: Dp = 2.dp,
): Modifier = composed {
    if (!focused) {
        this
    } else {
        val seconds = rememberAmbientSeconds()
        // The control keeps its own layer, so the breathing ring does not draw it again.
        drawWithContent {
            drawContent()
            drawSdFocusRing(pingPong(seconds.floatValue, PULSE_HALF_SECONDS), cornerRadius = cornerRadius, outset = outset)
        }.graphicsLayer()
    }
}

/** Fast layered soft green-tinted shadow without expensive GPU blur passes. */
internal fun Modifier.sdGreenShadow(
    cornerRadius: Dp,
    elevationDp: Dp = 8.dp,
    alpha: Float = 0.14f,
): Modifier = drawBehind {
    val r = cornerRadius.toPx()
    val e = elevationDp.toPx()
    // Ambient wide wash
    drawRoundRect(
        color = SaveDexColors.ShadowTint.copy(alpha = alpha * 0.45f),
        topLeft = Offset(-e * 0.12f, e * 0.36f),
        size = Size(size.width + e * 0.24f, size.height + e * 0.32f),
        cornerRadius = CornerRadius(r + e * 0.22f, r + e * 0.22f),
    )
    // Mid soft shadow
    drawRoundRect(
        color = SaveDexColors.ShadowTint.copy(alpha = alpha * 0.65f),
        topLeft = Offset(0f, e * 0.26f),
        size = Size(size.width, size.height + e * 0.14f),
        cornerRadius = CornerRadius(r + e * 0.08f, r + e * 0.08f),
    )
    // Grounded contact shadow
    drawRoundRect(
        color = SaveDexColors.ShadowTint.copy(alpha = alpha * 0.85f),
        topLeft = Offset(e * 0.08f, e * 0.20f),
        size = Size(size.width - e * 0.16f, size.height),
        cornerRadius = CornerRadius(r, r),
    )
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.sdClickable(
    enabled: Boolean = true,
    sound: Sfx = Sfx.Tap,
    onLongClick: (() -> Unit)? = null,
    focusCorner: Dp = 16.dp,
    onClick: () -> Unit,
): Modifier = composed {
    val soundPlayer = LocalSoundPlayer.current
    val inputModeManager = LocalInputModeManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isFocused by remember { mutableStateOf(false) }

    val targetScale = when {
        !enabled -> 1f
        isPressed -> 0.945f
        isFocused -> 1.028f
        else -> 1f
    }
    val scale = animateFloatAsState(
        targetValue = targetScale,
        animationSpec = TactileSpring,
        label = "sd_clickable_scale",
    )
    val ringed = isFocused && enabled
    val seconds = rememberAmbientSeconds(running = ringed)

    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .drawWithContent {
            drawContent()
            if (ringed) {
                drawSdFocusRing(pingPong(seconds.floatValue, PULSE_HALF_SECONDS), cornerRadius = focusCorner, outset = 2.dp)
            }
        }
        // Its own layer, so the breathing ring does not draw the control again.
        .graphicsLayer()
        .onFocusChanged { focusState ->
            val nowFocused = focusState.isFocused
            if (nowFocused && !isFocused && enabled && inputModeManager.inputMode == InputMode.Keyboard) {
                soundPlayer.play(Sfx.Focus)
            }
            isFocused = nowFocused
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onLongClick = onLongClick?.let { handler ->
                {
                    soundPlayer.play(sound)
                    handler()
                }
            },
            onClick = {
                soundPlayer.play(sound)
                onClick()
            },
        )
}

/**
 * False while the user is touching the screen, when Compose refuses focus requests. Key focus effects on it, so
 * the first gamepad press lands where it should instead of on the first button of the window.
 */
@Composable
internal fun usingGamepad(): Boolean = LocalInputModeManager.current.inputMode == InputMode.Keyboard
