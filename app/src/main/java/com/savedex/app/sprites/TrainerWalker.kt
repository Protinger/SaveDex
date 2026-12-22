package com.savedex.app.sprites

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.rememberAmbientSeconds
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

private const val BEAT_MS = 132L
private const val BEATS = 4

/** Source pixels left under the feet for the shadow. */
private const val SHADOW_ROOM = 1.5f

/**
 * The player of [gameVersion] (PKHeX's GameVersion name) walking towards the viewer on the spot.
 * [gender] 1 is female; anything else is male, or the only player the game has. Games without a known
 * sheet, or with nothing downloaded yet, show an original stand-in walker.
 */
@Composable
fun TrainerWalker(
    gameVersion: String?,
    generation: Int,
    gender: Int,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val female = gender == 1
    val sheet = remember(gameVersion, female) { TrainerSheets.find(gameVersion, female) }
    val context = LocalContext.current
    val repository = LocalTrainerSpriteRepository.current ?: remember(context) { TrainerSpriteRepository.get(context) }
    val online = LocalSpriteRepository.current?.settings?.collectAsState()?.value?.onlineSprites ?: true

    var frames by remember(sheet, repository) { mutableStateOf(sheet?.let(repository::peek)) }
    var failed by remember(sheet, repository) { mutableStateOf(sheet == null) }
    LaunchedEffect(sheet, repository, online) {
        if (sheet == null || frames != null) return@LaunchedEffect
        failed = false
        val loaded = repository.load(sheet, online)
        if (loaded != null) frames = loaded else failed = true
    }

    val standIn = remember(female, failed) {
        if (failed) TrainerWalkFrames.of(FallbackWalker.WIDTH, FallbackWalker.HEIGHT, FallbackWalker.frames(female)) else null
    }
    val shown = frames ?: standIn

    val moving = animate && !LocalReduceMotion.current
    val seconds = rememberAmbientSeconds(running = moving)
    val beat = remember(seconds) { derivedStateOf { ((seconds.floatValue * 1000f).toLong() / BEAT_MS % BEATS).toInt() } }

    // Its own layer, and the beat is read inside: a step draws the walker and nothing else.
    Canvas(modifier.graphicsLayer()) {
        val index = beat.value
        val walker = shown ?: return@Canvas
        val w = walker.width
        val h = walker.height
        val fit = min(size.width / w, size.height / (h + SHADOW_ROOM))
        if (fit <= 0f) return@Canvas
        val scale = if (fit >= 1f) floor(fit) else fit
        val drawW = (w * scale).roundToInt()
        val drawH = (h * scale).roundToInt()
        val left = ((size.width - drawW) / 2f).roundToInt()
        val top = (size.height - drawH - SHADOW_ROOM * scale).roundToInt()
        val feet = top + drawH

        val shadowWidth = w * scale * 0.9f
        val shadowHeight = scale * 3f
        drawOval(
            color = Color.Black.copy(alpha = 0.10f),
            topLeft = Offset(size.width / 2f - shadowWidth / 2f, feet - shadowHeight / 2f),
            size = Size(shadowWidth, shadowHeight),
        )
        drawOval(
            color = Color.Black.copy(alpha = 0.14f),
            topLeft = Offset(size.width / 2f - shadowWidth * 0.35f, feet - shadowHeight * 0.3f),
            size = Size(shadowWidth * 0.7f, shadowHeight * 0.6f),
        )
        drawImage(
            image = walker.images[index % walker.images.size],
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(w, h),
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(drawW, drawH),
            filterQuality = FilterQuality.None,
        )
    }
}
