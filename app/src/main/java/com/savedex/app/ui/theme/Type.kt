package com.savedex.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.savedex.app.R
import kotlin.math.roundToInt

private val PixelFamily = FontFamily(Font(R.font.savedex_pixel))

/** Every letter is drawn on a grid of 8 units per em. */
private const val GRID = 8

/** Sizes are snapped so that each unit of the grid covers whole screen pixels; otherwise strokes come out uneven. */
private fun Density.pixelStyle(size: Int): TextStyle {
    val unit = (size.sp.toPx() / GRID).roundToInt().coerceAtLeast(1)
    return TextStyle(
        fontFamily = PixelFamily,
        fontWeight = FontWeight.Normal,
        fontSynthesis = FontSynthesis.None,
        fontSize = (unit * GRID).toFloat().toSp(),
        lineHeight = (unit * (GRID + 4)).toFloat().toSp(),
        letterSpacing = 0.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

fun saveDexTypography(density: Density): Typography = with(density) {
    Typography(
        displayLarge = pixelStyle(28),
        displayMedium = pixelStyle(24),
        displaySmall = pixelStyle(20),
        headlineLarge = pixelStyle(18),
        headlineMedium = pixelStyle(16),
        headlineSmall = pixelStyle(15),
        titleLarge = pixelStyle(15),
        titleMedium = pixelStyle(12),
        titleSmall = pixelStyle(11),
        bodyLarge = pixelStyle(12),
        bodyMedium = pixelStyle(11),
        bodySmall = pixelStyle(10),
        labelLarge = pixelStyle(12),
        labelMedium = pixelStyle(10),
        labelSmall = pixelStyle(9),
    )
}
