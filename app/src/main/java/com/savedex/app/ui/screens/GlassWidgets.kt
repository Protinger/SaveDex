package com.savedex.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savedex.app.sprites.BadgePicture
import com.savedex.app.sprites.hasStamps
import com.savedex.app.ui.components.GlassCapsule
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.LegalityVerdict
import androidx.compose.ui.platform.LocalDensity
import com.savedex.core.domain.tr
import kotlin.math.floor
import kotlin.math.round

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
    LegalityVerdict.LEGAL -> tr("Legal")
    LegalityVerdict.SUSPICIOUS -> tr("Dudoso")
    LegalityVerdict.ILLEGAL -> tr("Ilegal")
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

private val StarRows = listOf(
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
    val description = tr("{0} de {1} estrellas", stars, count)
    // Stars are drawn by whole screen pixels, so the space they take is measured in the same unit.
    val unitDp = with(LocalDensity.current) { floor(cell.toPx()).coerceAtLeast(1f).toDp() }
    Spacer(
        modifier
            .semantics { contentDescription = description }
            .size(width = unitDp * (9 * count - 2), height = unitDp * 7)
            .drawWithCache {
                val unit = floor(cell.toPx()).coerceAtLeast(1f)
                val shape = pixelPath(StarRows, unit)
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

private fun pixelPath(rows: List<String>, unit: Float): Path = Path().apply {
    rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            if (c == 'X') addRect(androidx.compose.ui.geometry.Rect(x * unit, y * unit, (x + 1) * unit, (y + 1) * unit))
        }
    }
}

private val PokeDollarRows = listOf(
    ".XXXXX.",
    ".XX..XX",
    ".XX..XX",
    "XXXXXX.",
    ".XX....",
    "XXXXX..",
    ".XX....",
)

/** The games' money sign: a P with two bars across its stem, as tall and as thick as the figures beside it. */
@Composable
internal fun PokeDollar(modifier: Modifier = Modifier, cell: Dp = 1.5.dp) {
    val unit = with(LocalDensity.current) { round(cell.toPx()).coerceAtLeast(1f) }
    val unitDp = with(LocalDensity.current) { unit.toDp() }
    Spacer(
        modifier
            // Text sits a little above the middle of its line.
            .offset(y = -unitDp)
            .size(width = unitDp * PokeDollarRows[0].length, height = unitDp * PokeDollarRows.size)
            .drawWithCache {
                val shape = pixelPath(PokeDollarRows, unit)
                onDrawBehind { drawPath(shape, SaveDexColors.Ink) }
            },
    )
}

private val OUTLINE_STEPS = listOf(-1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f)

// ---- Badges ----

/** The game's own badge for this slot (see [BadgePicture]); until it arrives, a faint empty disc, brighter if earned. */
@Composable
internal fun BadgeGem(gameCode: String?, index: Int, earned: Boolean, size: Dp, modifier: Modifier = Modifier) {
    BadgePicture(gameCode, index, earned, size, modifier) {
        Spacer(
            modifier
                .size(size)
                .padding(size / 8)
                .background(if (earned) SaveDexColors.Gold.copy(alpha = 0.55f) else SaveDexColors.Abyss.copy(alpha = 0.18f), CircleShape),
        )
    }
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
    val description = if (hasStamps(gameCode)) {
        tr("Sellos: {0} de {1}", earned, badges.size)
    } else {
        tr("Medallas: {0} de {1}", earned, badges.size)
    }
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
