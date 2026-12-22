package com.savedex.app.ui.theme

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
/** Where a frame costs this much anyway, asking for more of them only gets in the way of the touch. */
private const val STILL_TICK_MILLIS = 132L
private const val AMBIENT_WRAP_MILLIS = 3_600_000L

private fun now(): Float = SystemClock.uptimeMillis() % AMBIENT_WRAP_MILLIS / 1000f

/** The one clock of a window. It only runs while something on screen is using it. */
internal class AmbientClock {
    val seconds = mutableFloatStateOf(now())
    var users by mutableIntStateOf(0)
}

private val LocalAmbientClock = staticCompositionLocalOf<AmbientClock?> { null }
private val StoppedClock: FloatState = mutableFloatStateOf(0f)

/** Gives [content] a clock shared by everything in it. */
@Composable
internal fun ProvideAmbientClock(content: @Composable () -> Unit) {
    val clock = remember { AmbientClock() }
    Ticker(clock)
    CompositionLocalProvider(LocalAmbientClock provides clock, content = content)
}

/** Apart, so that a change in the number of users recomposes nothing else. */
@Composable
private fun Ticker(clock: AmbientClock) {
    val running = clock.users > 0
    LaunchedEffect(running) {
        while (running) {
            val tick = if (RenderBudget.level >= RenderBudget.STILL) STILL_TICK_MILLIS else AMBIENT_TICK_MILLIS
            delay(tick - SystemClock.uptimeMillis() % tick)
            withFrameNanos { clock.seconds.floatValue = now() }
        }
    }
}

/**
 * Seconds for decorative loops that never end, at about 15 updates a second. An infinite transition would redraw
 * both screens at their full refresh rate (120 Hz on the Thor) for as long as the app is open.
 * Always 0 when not [running]. Stops while the app is hidden.
 *
 * Read it while drawing, never while composing, and through `derivedStateOf` when most ticks change nothing visible.
 */
@Composable
internal fun rememberAmbientSeconds(running: Boolean = true): FloatState {
    if (!running) return StoppedClock
    val clock = LocalAmbientClock.current ?: remember { AmbientClock() }.also { Ticker(it) }
    DisposableEffect(clock) {
        clock.users++
        onDispose { clock.users-- }
    }
    return clock.seconds
}

/** Goes smoothly 0..1..0, taking [halfPeriod] seconds each way. */
internal fun pingPong(seconds: Float, halfPeriod: Float): Float =
    0.5f - 0.5f * cos(PI.toFloat() * seconds / halfPeriod)
