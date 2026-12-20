package com.savedex.app.ui.theme

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos

/**
 * True when the user asked for reduced motion. The app shell provides it from settings;
 * components use it to replace springs and loops with instant state changes.
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

private const val AMBIENT_TICK_MILLIS = 66L
private const val AMBIENT_WRAP_MILLIS = 3_600_000L

/**
 * Seconds for decorative loops that never end, at about 15 updates a second: they drift slowly,
 * and each update redraws the glass above them. An infinite transition would redraw
 * both screens at their full refresh rate (120 Hz on the Thor) for as long as the app is open.
 * Every caller ticks on the same boundaries, so separate loops share frames. Stops while the app is hidden.
 */
@Composable
internal fun rememberAmbientSeconds(running: Boolean = true): FloatState {
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        while (running) {
            delay(AMBIENT_TICK_MILLIS - SystemClock.uptimeMillis() % AMBIENT_TICK_MILLIS)
            withFrameNanos { seconds.floatValue = SystemClock.uptimeMillis() % AMBIENT_WRAP_MILLIS / 1000f }
        }
    }
    return seconds
}

/** Goes smoothly 0..1..0, taking [halfPeriod] seconds each way. */
internal fun pingPong(seconds: Float, halfPeriod: Float): Float =
    0.5f - 0.5f * cos(PI.toFloat() * seconds / halfPeriod)
