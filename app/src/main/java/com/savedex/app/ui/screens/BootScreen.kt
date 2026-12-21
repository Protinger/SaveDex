package com.savedex.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.savedex.app.R
import com.savedex.app.ui.components.SdLogo
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.SaveDexColors
import kotlinx.coroutines.delay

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
        SdLogo(
            modifier = Modifier.graphicsLayer {
                val t = easeOutBack(phase(progress.value, 0f, 0.24f))
                alpha = phase(progress.value, 0f, 0.12f)
                scaleX = 0.6f + 0.4f * t
                scaleY = scaleX
            },
            size = 200.dp,
        )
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
