package com.savedex.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.savedex.app.R
import kotlin.math.roundToInt

/** A pixel font and the units per em of the grid its letters are drawn on. */
private class PixelFont(resource: Int, val grid: Int) {
    val family = FontFamily(Font(resource))
}

private val Latin = PixelFont(R.font.savedex_pixel, grid = 8)

/** Chinese, Japanese and Korean have a font each: they share characters that are drawn differently. */
private val Japanese = PixelFont(R.font.savedex_pixel_ja, grid = 10)
private val Korean = PixelFont(R.font.savedex_pixel_ko, grid = 10)
private val Chinese = PixelFont(R.font.savedex_pixel_zh, grid = 10)

private fun fontFor(language: String): PixelFont = when (language.substringBefore('-')) {
    "ja" -> Japanese
    "ko" -> Korean
    "zh" -> Chinese
    else -> Latin
}

/** Sizes are snapped so that each unit of the grid covers whole screen pixels; otherwise strokes come out uneven. */
private fun Density.pixelStyle(size: Int, font: PixelFont, locales: LocaleList): TextStyle {
    val unit = (size.sp.toPx() / font.grid).roundToInt().coerceAtLeast(1)
    return TextStyle(
        fontFamily = font.family,
        localeList = locales,
        fontWeight = FontWeight.Normal,
        fontSynthesis = FontSynthesis.None,
        fontSize = (unit * font.grid).toFloat().toSp(),
        lineHeight = (unit * (font.grid + 4)).toFloat().toSp(),
        letterSpacing = 0.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

/** Letters missing from the font of [language] come from the system, in the shapes of that language. */
fun saveDexTypography(density: Density, language: String): Typography = with(density) {
    val locales = LocaleList(language)
    val font = fontFor(language)
    Typography(
        displayLarge = pixelStyle(28, font, locales),
        displayMedium = pixelStyle(24, font, locales),
        displaySmall = pixelStyle(20, font, locales),
        headlineLarge = pixelStyle(18, font, locales),
        headlineMedium = pixelStyle(16, font, locales),
        headlineSmall = pixelStyle(15, font, locales),
        titleLarge = pixelStyle(15, font, locales),
        titleMedium = pixelStyle(12, font, locales),
        titleSmall = pixelStyle(11, font, locales),
        bodyLarge = pixelStyle(12, font, locales),
        bodyMedium = pixelStyle(11, font, locales),
        bodySmall = pixelStyle(10, font, locales),
        labelLarge = pixelStyle(12, font, locales),
        labelMedium = pixelStyle(10, font, locales),
        labelSmall = pixelStyle(9, font, locales),
    )
}
