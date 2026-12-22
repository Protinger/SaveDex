package com.savedex.app.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * How much this device can draw. Capable devices never leave [FULL]. A slow one keeps the same screens and gives up
 * only what is hardest to notice, in this order: the resolution and rate of the drifting background ([SAVING]), then
 * the drift itself ([STILL]), which lets every pane of glass be drawn once and reused.
 *
 * Little memory starts at [SAVING]. Everything else is decided by watching how long real frames take.
 */
object RenderBudget {
    const val FULL = 0
    const val SAVING = 1
    const val STILL = 2

    private const val PREFS = "render_budget"
    private const val KEY_LEVEL = "level"
    private const val KEY_INSTALL = "install"
    private const val LITTLE_MEMORY_BYTES = 3_300_000_000L

    /** Frames looked at each time; the ones before them compile shaders or settle a change and are not representative. */
    private const val WARM_UP = 20
    private const val SAMPLE = 40
    private const val ROUNDS = 20
    /** A typical frame slower than this is felt as a stutter whatever the screen's refresh rate. */
    private const val SLOW_NANOS = 34_000_000L
    /** Slower than this there is no need to look twice. */
    private const val HOPELESS_NANOS = 100_000_000L

    var level by mutableIntStateOf(FULL)
        private set
    private var installed = 0L

    /** True on devices short of memory: picture caches are kept small. */
    @Volatile
    var littleMemory = false
        private set

    fun init(context: Context) {
        val manager = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
        littleMemory = manager.isLowRamDevice || memory.totalMem < LITTLE_MEMORY_BYTES
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // A new version may be faster (or slower): it is measured again.
        installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        val known = if (prefs.getLong(KEY_INSTALL, 0L) == installed) prefs.getInt(KEY_LEVEL, FULL) else FULL
        level = maxOf(known, if (littleMemory) SAVING else FULL)
    }

    /** Watches the first frames of [window] and lowers the level while they are slow. Stops by itself. */
    fun watch(window: Window) {
        if (level >= STILL) return
        val app = window.context.applicationContext
        val thread = HandlerThread("frame-watch").apply { start() }
        window.addOnFrameMetricsAvailableListener(
            object : Window.OnFrameMetricsAvailableListener {
                private val times = LongArray(SAMPLE)
                private var seen = -WARM_UP
                private var rounds = 0
                private var slowInRow = 0

                override fun onFrameMetricsAvailable(w: Window, metrics: FrameMetrics, dropped: Int) {
                    if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return
                    if (seen >= 0) times[seen] = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                    if (++seen < SAMPLE) return
                    times.sort()
                    val typical = times[SAMPLE / 2]
                    seen = 0
                    rounds++
                    // One slow stretch can be another app's fault; two in a row are this device.
                    slowInRow = if (typical > SLOW_NANOS) slowInRow + 1 else 0
                    if (slowInRow >= 2 || typical > HOPELESS_NANOS) {
                        lower(app)
                        slowInRow = 0
                        seen = -WARM_UP
                    }
                    if (level >= STILL || rounds >= ROUNDS) {
                        w.removeOnFrameMetricsAvailableListener(this)
                        thread.quitSafely()
                    }
                }
            },
            Handler(thread.looper),
        )
    }

    private fun lower(context: Context) {
        level = (level + 1).coerceAtMost(STILL)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_LEVEL, level)
            .putLong(KEY_INSTALL, installed)
            .apply()
    }

    /** Bytes for a picture cache that would take [normal] on a device with memory to spare. */
    fun cacheBytes(normal: Int): Int = if (littleMemory) normal / 2 else normal
}

/**
 * Moves the pixels to graphics memory, where they are drawn from anyway: without this every big picture is kept twice.
 * Not worth it for small sprites, and unreliable before Android 10.
 */
internal fun ImageBitmap.toGraphicsMemory(): ImageBitmap {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return this
    val bitmap = asAndroidBitmap()
    if (bitmap.config == android.graphics.Bitmap.Config.HARDWARE) return this
    return runCatching { bitmap.copy(android.graphics.Bitmap.Config.HARDWARE, false) }.getOrNull()?.asImageBitmap() ?: this
}
