package com.savedex.app.sprites

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.savedex.app.ui.theme.SaveDexColors
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

val LocalSpriteRepository = staticCompositionLocalOf<SpriteRepository?> { null }

private const val FADE_MS = 180

@Composable
fun PokemonSprite(
    species: Int,
    form: Int,
    shiny: Boolean,
    female: Boolean,
    modifier: Modifier = Modifier,
    isEgg: Boolean = false,
    contentDescription: String? = null,
) {
    val described = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    }
    if (isEgg) {
        Canvas(described) { drawEgg() }
        return
    }

    val repository = LocalSpriteRepository.current
    val key = SpriteKey(species, form, shiny, female)
    var image by remember(key, repository) { mutableStateOf<ImageBitmap?>(repository?.peek(key)) }
    val immediate = remember(key, repository) { image != null }
    val alpha = remember(key, repository) { Animatable(if (immediate) 1f else 0f) }
    val online = repository?.settings?.collectAsState()?.value?.onlineSprites

    LaunchedEffect(key, repository, online) {
        val source = repository ?: return@LaunchedEffect
        if (image == null) image = source.load(key)
        if (image != null) {
            if (source.settings.value.reduceMotion) alpha.snapTo(1f) else alpha.animateTo(1f, tween(FADE_MS))
        }
    }

    Box(described, contentAlignment = Alignment.Center) {
        val loaded = image
        if (loaded == null || !immediate) {
            val measurer = rememberTextMeasurer()
            val style = MaterialTheme.typography.labelSmall.copy(color = SaveDexColors.Ink)
            Canvas(Modifier.fillMaxSize().graphicsLayer { this.alpha = 1f - alpha.value }) {
                drawPlaceholder(species, measurer, style)
            }
        }
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value },
            )
        }
    }
}

private fun DrawScope.drawPlaceholder(species: Int, measurer: TextMeasurer, style: TextStyle) {
    val side = min(size.width, size.height)
    if (side <= 0f) return
    val hue = (species.coerceAtLeast(0) * 47 % 360).toFloat()
    val hexagon = roundedHexagon(center, side * 0.44f)
    drawPath(hexagon, Color.hsv(hue, 0.24f, 0.96f))
    drawPath(hexagon, Color.hsv(hue, 0.42f, 0.74f), style = Stroke(width = side * 0.025f))

    if (species <= 0) return
    val label = measurer.measure(
        text = "#" + species.toString().padStart(3, '0'),
        style = style,
        maxLines = 1,
    )
    if (label.size.width > side * 0.92f) return
    drawText(
        label,
        topLeft = Offset(center.x - label.size.width / 2f, center.y - label.size.height / 2f),
    )
}

private fun roundedHexagon(center: Offset, radius: Float): Path {
    val corners = List(6) { index ->
        val angle = Math.toRadians(60.0 * index - 90.0)
        Offset(center.x + radius * cos(angle).toFloat(), center.y + radius * sin(angle).toFloat())
    }
    val rounding = 0.24f
    return Path().apply {
        corners.forEachIndexed { index, corner ->
            val before = corners[(index + 5) % 6]
            val after = corners[(index + 1) % 6]
            val enter = corner + (before - corner) * rounding
            val leave = corner + (after - corner) * rounding
            if (index == 0) moveTo(enter.x, enter.y) else lineTo(enter.x, enter.y)
            quadraticTo(corner.x, corner.y, leave.x, leave.y)
        }
        close()
    }
}

private fun DrawScope.drawEgg() {
    val side = min(size.width, size.height)
    if (side <= 0f) return
    val w = side * 0.46f
    val h = side * 0.59f
    val left = center.x - w / 2f
    val top = center.y - h / 2f
    val widest = top + h * 0.6f

    drawOval(
        color = SaveDexColors.Ink.copy(alpha = 0.16f),
        topLeft = Offset(center.x - w * 0.42f, top + h - side * 0.03f),
        size = Size(w * 0.84f, side * 0.08f),
    )
    val shell = Path().apply {
        moveTo(center.x, top)
        cubicTo(left + w * 0.82f, top, left + w, top + h * 0.36f, left + w, widest)
        cubicTo(left + w, top + h * 0.86f, left + w * 0.77f, top + h, center.x, top + h)
        cubicTo(left + w * 0.23f, top + h, left, top + h * 0.86f, left, widest)
        cubicTo(left, top + h * 0.36f, left + w * 0.18f, top, center.x, top)
        close()
    }
    drawPath(shell, Color(0xFFFFF6DC))
    drawPath(shell, Color(0xFFC9B37A), style = Stroke(width = side * 0.022f))

    fun speckle(x: Float, y: Float, radius: Float, color: Color) =
        drawCircle(color, radius = side * radius, center = Offset(left + w * x, top + h * y))

    speckle(0.34f, 0.34f, 0.055f, SaveDexColors.Mint)
    speckle(0.68f, 0.52f, 0.07f, SaveDexColors.Mint)
    speckle(0.3f, 0.7f, 0.042f, SaveDexColors.Gold)
    speckle(0.55f, 0.82f, 0.032f, SaveDexColors.Mint)
    speckle(0.6f, 0.23f, 0.025f, SaveDexColors.Gold)
}
