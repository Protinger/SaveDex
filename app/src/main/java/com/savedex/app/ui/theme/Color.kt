package com.savedex.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import java.text.Normalizer
import java.util.Locale

object SaveDexColors {
    val Ink = Color(0xFF0A3B2C)
    val InkSoft = Color(0xFF346253)
    val Surface = Color(0xFFF7FFF9)
    val SurfaceTint = Color(0xFFE5F6EC)
    val Primary = Color(0xFF0E7D54)
    val PrimaryDeep = Color(0xFF08563A)
    val Mint = Color(0xFF3CCB7F)
    val Lime = Color(0xFFC8F560)
    val Gold = Color(0xFFFFC83D)
    val Coral = Color(0xFFFF6B5E)
    val Line = Color(0xFFC6E3D3)

    // Supporting tokens for depth, tactile bevels, and accessible danger fills
    val BgDeep = Color(0xFF0B6B4F)
    val BgMid = Color(0xFF12A06A)
    val BgBright = Color(0xFF3CCB7F)
    val BgMist = Color(0xFFA8EFA0)
    val DangerFill = Color(0xFFD13F34)
    val DangerDeep = Color(0xFF962820)
    val GoldDeep = Color(0xFFB88300)
    val SurfaceEdge = Color(0xFFB8D9C7)
    val ShadowTint = Color(0xFF064230)
    val InkOnBright = Color(0xFF092A20)

    // Liquid glass: veil colours (the readable layer between backdrop and text) and scene tones
    val GlassMint = Color(0xFFCDF6DC)
    val GlassMintThick = Color(0xFFDDF9E7)
    val GlassMintClear = Color(0xFFE6FBEE)
    val GlassAccent = Color(0xFF0A7450)
    val GlassDanger = Color(0xFFB8342B)
    val GlassDark = Color(0xFF042A1E)
    val Abyss = Color(0xFF03241F)
    val Teal = Color(0xFF0F9A9A)
}

private val DiacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")

internal fun normalizeTypeName(raw: String): String {
    val trimmed = raw.trim().lowercase(Locale.ROOT)
    val decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
    return DiacriticsRegex.replace(decomposed, "")
}

fun typeColor(typeName: String): Color = when (normalizeTypeName(typeName)) {
    "normal" -> Color(0xFF8C9288)
    "fuego" -> Color(0xFFC4401F)
    "agua" -> Color(0xFF2176D8)
    "planta" -> Color(0xFF238743)
    "electrico" -> Color(0xFFF2BC1B)
    "hielo" -> Color(0xFF54C1CF)
    "lucha" -> Color(0xFFB83228)
    "veneno" -> Color(0xFF8E3EA8)
    "tierra" -> Color(0xFFC4913B)
    "volador" -> Color(0xFF769CF0)
    "psiquico" -> Color(0xFFC9356D)
    "bicho" -> Color(0xFF5B8012)
    "roca" -> Color(0xFF8A7238)
    "fantasma" -> Color(0xFF5B4B9E)
    "dragon" -> Color(0xFF4B47D6)
    "siniestro" -> Color(0xFF443C38)
    "acero" -> Color(0xFF607286)
    "hada" -> Color(0xFFE882B6)
    else -> Color(0xFF607068)
}

/** Picks white or deep botanical ink, whichever gives higher WCAG contrast. */
fun typeContentColor(background: Color): Color {
    val bgLum = background.luminance()
    val dark = SaveDexColors.InkOnBright
    val whiteContrast = (1.0f + 0.05f) / (bgLum + 0.05f)
    val darkContrast = (bgLum + 0.05f) / (dark.luminance() + 0.05f)
    return if (whiteContrast >= darkContrast) Color.White else dark
}
