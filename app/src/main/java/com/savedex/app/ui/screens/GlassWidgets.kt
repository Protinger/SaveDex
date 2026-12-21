package com.savedex.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savedex.app.sprites.BadgePicture
import com.savedex.app.ui.components.GlassCapsule
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.LegalityVerdict
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Which game card on the library has its badge panel open; shared by touch, the gamepad key and both windows. */
@Stable
internal class BadgePanelState {
    var openGameId by mutableStateOf<String?>(null)
        private set

    fun toggle(gameId: String) {
        openGameId = if (openGameId == gameId) null else gameId
    }

    fun close() {
        openGameId = null
    }
}

internal val LocalBadgePanel = staticCompositionLocalOf { BadgePanelState() }

// ---- Legality ----

internal fun LegalityVerdict.label(): String = when (this) {
    LegalityVerdict.LEGAL -> "Legal"
    LegalityVerdict.SUSPICIOUS -> "Dudoso"
    LegalityVerdict.ILLEGAL -> "Ilegal"
}

private val LegalGreen = Color(0xFF1B8F4B)
private val IllegalRed = Color(0xFFD13F34)
private val SuspiciousAmber = Color(0xFFFFC83D)

/** Round badge told apart by shape as well as colour: tick, cross, exclamation mark. */
@Composable
internal fun LegalityMark(verdict: LegalityVerdict, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val description = verdict.label()
    Canvas(
        modifier
            .size(size)
            .semantics { contentDescription = description },
    ) {
        val s = this.size.minDimension
        val ring = (s * 0.09f).coerceAtLeast(1f)
        val fill = when (verdict) {
            LegalityVerdict.LEGAL -> LegalGreen
            LegalityVerdict.ILLEGAL -> IllegalRed
            LegalityVerdict.SUSPICIOUS -> SuspiciousAmber
        }
        drawCircle(Color.White, radius = s / 2f)
        drawCircle(fill, radius = s / 2f - ring)
        val line = (s * 0.14f).coerceAtLeast(1.5f)
        fun at(x: Float, y: Float) = Offset(x * s, y * s)
        when (verdict) {
            LegalityVerdict.LEGAL -> {
                val tick = Path().apply {
                    moveTo(at(0.28f, 0.52f).x, at(0.28f, 0.52f).y)
                    lineTo(at(0.44f, 0.68f).x, at(0.44f, 0.68f).y)
                    lineTo(at(0.74f, 0.34f).x, at(0.74f, 0.34f).y)
                }
                drawPath(tick, Color.White, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            LegalityVerdict.ILLEGAL -> {
                drawLine(Color.White, at(0.32f, 0.32f), at(0.68f, 0.68f), line, StrokeCap.Round)
                drawLine(Color.White, at(0.68f, 0.32f), at(0.32f, 0.68f), line, StrokeCap.Round)
            }
            LegalityVerdict.SUSPICIOUS -> {
                drawLine(SaveDexColors.InkOnBright, at(0.5f, 0.24f), at(0.5f, 0.56f), line, StrokeCap.Round)
                drawCircle(SaveDexColors.InkOnBright, radius = line * 0.62f, center = at(0.5f, 0.74f))
            }
        }
    }
}

// ---- Stars ----

private val StarRows = arrayOf(
    "...X...",
    "..XXX..",
    "XXXXXXX",
    ".XXXXX.",
    "..XXX..",
    ".XX.XX.",
    ".X...X.",
)

/** [max] pixel stars, the first [stars] filled. */
@Composable
internal fun PixelStars(stars: Int, max: Int, modifier: Modifier = Modifier, cell: Dp = 2.dp) {
    val count = max.coerceIn(1, 10)
    val description = "$stars de $count estrellas"
    Spacer(
        modifier
            .semantics { contentDescription = description }
            .size(width = cell * (9 * count - 2), height = cell * 7)
            .drawWithCache {
                val unit = floor(cell.toPx()).coerceAtLeast(1f)
                val shape = Path()
                StarRows.forEachIndexed { y, row ->
                    row.forEachIndexed { x, c ->
                        if (c == 'X') shape.addRect(androidx.compose.ui.geometry.Rect(x * unit, y * unit, (x + 1) * unit, (y + 1) * unit))
                    }
                }
                val outline = SaveDexColors.InkOnBright
                onDrawBehind {
                    for (i in 0 until count) {
                        translate(left = i * 9 * unit) {
                            if (i < stars) {
                                for ((dx, dy) in OUTLINE_STEPS) {
                                    translate(dx * unit, dy * unit) { drawPath(shape, outline) }
                                }
                                drawPath(shape, SaveDexColors.Gold)
                            } else {
                                drawPath(shape, outline.copy(alpha = 0.28f))
                            }
                        }
                    }
                }
            },
    )
}

private val OUTLINE_STEPS = listOf(-1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f)

// ---- Badges ----

private val GemColors = listOf(
    Color(0xFFE8B923),
    Color(0xFF3FB4EC),
    Color(0xFF4CBF6A),
    Color(0xFFEB4F4B),
    Color(0xFFA652C2),
    Color(0xFFFF9638),
    Color(0xFF1FC2B2),
    Color(0xFFF0629B),
)

private fun polygonPath(w: Float, h: Float, vararg xy: Float): Path = Path().apply {
    for (i in xy.indices step 2) {
        if (i == 0) moveTo(xy[0] * w, xy[1] * h) else lineTo(xy[i] * w, xy[i + 1] * h)
    }
    close()
}

private fun starPath(w: Float, h: Float, points: Int, inner: Float): Path = Path().apply {
    val cx = 0.5f
    val cy = 0.53f
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) 0.5f else inner
        val a = (-90.0 + i * 180.0 / points) * PI / 180.0
        val x = (cx + cos(a).toFloat() * r) * w
        val y = (cy + sin(a).toFloat() * r) * h
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Eight original shapes, repeated for later badges with another colour. */
private fun gemPath(index: Int, w: Float, h: Float): Path = when (index % 8) {
    0 -> polygonPath(w, h, 0.5f, 0.04f, 0.94f, 0.27f, 0.94f, 0.73f, 0.5f, 0.96f, 0.06f, 0.73f, 0.06f, 0.27f)
    1 -> Path().apply {
        moveTo(0.12f * w, 0.1f * h)
        lineTo(0.88f * w, 0.1f * h)
        lineTo(0.88f * w, 0.52f * h)
        cubicTo(0.88f * w, 0.78f * h, 0.66f * w, 0.9f * h, 0.5f * w, 0.97f * h)
        cubicTo(0.34f * w, 0.9f * h, 0.12f * w, 0.78f * h, 0.12f * w, 0.52f * h)
        close()
    }
    2 -> Path().apply {
        moveTo(0.5f * w, 0.03f * h)
        cubicTo(0.62f * w, 0.28f * h, 0.9f * w, 0.46f * h, 0.9f * w, 0.66f * h)
        cubicTo(0.9f * w, 0.86f * h, 0.72f * w, 0.97f * h, 0.5f * w, 0.97f * h)
        cubicTo(0.28f * w, 0.97f * h, 0.1f * w, 0.86f * h, 0.1f * w, 0.66f * h)
        cubicTo(0.1f * w, 0.46f * h, 0.38f * w, 0.28f * h, 0.5f * w, 0.03f * h)
        close()
    }
    3 -> polygonPath(w, h, 0.5f, 0.02f, 0.95f, 0.5f, 0.5f, 0.98f, 0.05f, 0.5f)
    4 -> starPath(w, h, 5, 0.23f)
    5 -> polygonPath(w, h, 0.3f, 0.04f, 0.7f, 0.04f, 0.96f, 0.3f, 0.96f, 0.7f, 0.7f, 0.96f, 0.3f, 0.96f, 0.04f, 0.7f, 0.04f, 0.3f)
    6 -> polygonPath(w, h, 0.5f, 0.04f, 0.96f, 0.38f, 0.78f, 0.94f, 0.22f, 0.94f, 0.04f, 0.38f)
    else -> starPath(w, h, 8, 0.34f)
}

internal fun gemColor(index: Int): Color = GemColors[(index * 3 + index / 8) % GemColors.size]

/**
 * The game's own badge for this slot (see [BadgePicture]); while it is not available, the procedural gem: an earned
 * badge is a coloured gem, a missing one a dark empty silhouette of the same shape.
 */
@Composable
internal fun BadgeGem(gameCode: String?, index: Int, earned: Boolean, size: Dp, modifier: Modifier = Modifier) {
    BadgePicture(gameCode, index, earned, size, modifier) {
        ProceduralBadgeGem(index, earned, size, modifier)
    }
}

@Composable
private fun ProceduralBadgeGem(index: Int, earned: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Spacer(
        modifier
            .size(size)
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                val path = gemPath(index, w, h)
                val base = gemColor(index)
                val light = lerp(base, Color.White, 0.4f)
                val dark = lerp(base, Color.Black, 0.35f)
                val edge = lerp(base, Color.Black, 0.6f)
                val fill = Brush.verticalGradient(listOf(light, base, dark), startY = 0f, endY = h)
                val line = Stroke((w * 0.07f).coerceAtLeast(1f), join = StrokeJoin.Round)
                onDrawBehind {
                    if (earned) {
                        drawPath(path, fill)
                        drawPath(path, edge, style = line)
                        drawCircle(Color.White.copy(alpha = 0.6f), radius = w * 0.07f, center = Offset(w * 0.36f, h * 0.3f))
                    } else {
                        drawPath(path, SaveDexColors.Abyss.copy(alpha = 0.55f))
                        drawPath(path, Color.White.copy(alpha = 0.3f), style = line)
                    }
                }
            },
    )
}

/** Badges in rows of [perRow]; the first row is the first eight. */
@Composable
internal fun BadgeGrid(
    gameCode: String?,
    badges: List<Boolean>,
    gem: Dp,
    modifier: Modifier = Modifier,
    gap: Dp = 4.dp,
    perRow: Int = 8,
) {
    val earned = badges.count { it }
    val description = "Medallas: $earned de ${badges.size}"
    Column(
        modifier.semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        badges.chunked(perRow).forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEachIndexed { column, has -> BadgeGem(gameCode, rowIndex * perRow + column, has, gem) }
            }
        }
    }
}

// ---- Text and chips ----

/** One line in the first style that fits, then two lines in the last one. */
@Composable
internal fun FitText(
    text: String,
    styles: List<TextStyle>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    var level by remember(text, styles) { mutableIntStateOf(0) }
    val last = level >= styles.lastIndex
    Text(
        text = text,
        style = styles[level.coerceAtMost(styles.lastIndex)],
        color = color,
        maxLines = if (last) 2 else 1,
        softWrap = last,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (it.hasVisualOverflow && level < styles.lastIndex) level++ },
        modifier = modifier,
    )
}

@Composable
internal fun titleStyles(): List<TextStyle> = with(MaterialTheme.typography) {
    listOf(headlineSmall, titleMedium, titleSmall)
}

/** Capsule with a small icon and a short label; the label wraps instead of being cut. */
@Composable
internal fun IconLabel(icon: SdIcon, label: String, modifier: Modifier = Modifier, tint: Color = SaveDexColors.Ink) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SdIconImage(icon, Modifier.size(16.dp), tint = tint)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** A small glass capsule that hugs its content. */
internal fun Modifier.glassPill(tint: GlassTint = GlassTint.Regular): Modifier =
    this.glass(cornerRadius = GlassCapsule, tint = tint)
