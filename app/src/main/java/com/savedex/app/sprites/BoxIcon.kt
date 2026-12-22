package com.savedex.app.sprites

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.core.domain.PokemonInfo
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Seconds each frame of an animated icon stays up. */
private const val FRAME_SECONDS = 0.25f

/** Source of a creature's box picture, or null when the game has none (the caller then shows HOME). */
internal fun boxIconSource(gameCode: String?, species: Int, form: Int, female: Boolean, isEgg: Boolean): BoxIconSource? =
    if (isEgg) BoxIcons.eggSourceFor(gameCode, species) else BoxIcons.sourceFor(gameCode, species, form, female)

/**
 * The icon the creature's game showed in its boxes, drawn nearest-neighbour at a whole-pixel scale and centred.
 * A cached icon is drawn on the first frame; while it loads nothing is drawn (never the HOME picture), and HOME
 * appears only once the game's icon is definitively unavailable (missing file, or offline with nothing cached).
 * Eggs use the game's own egg icon. [clock] is the shared ambient clock: pass it only for the focused cell.
 */
@Composable
internal fun BoxIcon(
    species: Int,
    form: Int,
    shiny: Boolean,
    female: Boolean,
    isEgg: Boolean,
    gameCode: String?,
    modifier: Modifier = Modifier,
    clock: FloatState? = null,
) {
    val source = remember(gameCode, species, form, female, isEgg) { boxIconSource(gameCode, species, form, female, isEgg) }
    if (source == null) {
        PokemonSprite(species, form, shiny, female, modifier, isEgg)
        return
    }

    val repository = BoxIconRepository.get(LocalContext.current)
    var icon by remember(source) { mutableStateOf(repository.peek(source)) }
    var phase by remember(source) { mutableStateOf(initialPhase(icon != null, repository.isAbsent(source))) }
    val online by rememberOnlineSprites()
    LaunchedEffect(source, online) {
        if (icon != null) return@LaunchedEffect
        val loaded = repository.load(source, online)
        icon = loaded
        phase = phaseAfterLoad(loaded != null)
    }

    val loaded = icon
    if (loaded == null) {
        if (phase == PicturePhase.Fallback) {
            PokemonSprite(species, form, shiny, female, modifier, isEgg)
        } else {
            Spacer(modifier)
        }
        return
    }
    val ticking = clock.takeIf { source.animated && loaded.frames.size > 1 && !LocalReduceMotion.current }
    val smooth = source.smooth
    val current = remember(ticking, loaded) {
        ticking?.let { derivedStateOf { (it.floatValue / FRAME_SECONDS).toInt().mod(loaded.frames.size) } }
    }
    Canvas(if (ticking != null) modifier.graphicsLayer() else modifier) {
        val frame = current?.value ?: 0
        val scale = if (smooth) {
            minOf(size.width / loaded.width, size.height / loaded.height) * if (isEgg) EGG_SHARE else 1f
        } else {
            BoxIconPixels.fitScale(loaded.width, loaded.height, size.width, size.height)
        }
        if (scale <= 0f) return@Canvas
        val width = (loaded.width * scale).roundToInt().coerceAtLeast(1)
        val height = (loaded.height * scale).roundToInt().coerceAtLeast(1)
        drawImage(
            image = loaded.frames[frame],
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(loaded.width, loaded.height),
            dstOffset = IntOffset(((size.width - width) / 2f).roundToInt(), ((size.height - height) / 2f).roundToInt()),
            dstSize = IntSize(width, height),
            filterQuality = if (smooth) FilterQuality.Medium else FilterQuality.None,
        )
    }
}

/**
 * Warms the icon cache in the background for every creature of [boxes] (the shown box and its neighbours), so
 * turning the page finds the pictures already decoded. Source lookup and decoding stay off the main thread.
 */
@Composable
internal fun PrefetchBoxIcons(gameCode: String?, boxes: List<List<PokemonInfo?>>) {
    val context = LocalContext.current.applicationContext
    val online by rememberOnlineSprites()
    LaunchedEffect(gameCode, boxes, online) {
        val sources = withContext(Dispatchers.Default) {
            boxes.asSequence().flatten().filterNotNull()
                .mapNotNull { boxIconSource(gameCode, it.species, it.form, it.gender == 1, it.egg) }
                .distinctBy { it.key }
                .toList()
        }
        BoxIconRepository.get(context).prefetch(sources, online)
    }
}
