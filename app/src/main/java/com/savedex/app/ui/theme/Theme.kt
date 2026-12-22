package com.savedex.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity

private val SaveDexLightColorScheme = lightColorScheme(
    primary = SaveDexColors.Primary,
    onPrimary = Color.White,
    primaryContainer = SaveDexColors.SurfaceTint,
    onPrimaryContainer = SaveDexColors.Ink,
    inversePrimary = SaveDexColors.Lime,
    secondary = SaveDexColors.Mint,
    onSecondary = SaveDexColors.Ink,
    secondaryContainer = Color(0xFFD6F7E2),
    onSecondaryContainer = SaveDexColors.Ink,
    tertiary = SaveDexColors.Gold,
    onTertiary = SaveDexColors.Ink,
    tertiaryContainer = Color(0xFFFFF1C2),
    onTertiaryContainer = SaveDexColors.Ink,
    background = SaveDexColors.BgMid,
    onBackground = SaveDexColors.Surface,
    surface = SaveDexColors.Surface,
    onSurface = SaveDexColors.Ink,
    surfaceVariant = SaveDexColors.SurfaceTint,
    onSurfaceVariant = SaveDexColors.InkSoft,
    surfaceTint = SaveDexColors.Primary,
    inverseSurface = SaveDexColors.Ink,
    inverseOnSurface = SaveDexColors.Surface,
    error = SaveDexColors.DangerFill,
    onError = Color.White,
    errorContainer = Color(0xFFFFE0DD),
    onErrorContainer = Color(0xFF5A140F),
    outline = SaveDexColors.Line,
    outlineVariant = Color(0xFFDAEEE2),
    scrim = Color(0xFF04241A),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = SaveDexColors.Surface,
    surfaceContainer = Color(0xFFEDF9F2),
    surfaceContainerHigh = SaveDexColors.SurfaceTint,
    surfaceContainerHighest = Color(0xFFD8EFE2),
)

@Composable
fun SaveDexTheme(language: String, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    MaterialTheme(
        colorScheme = SaveDexLightColorScheme,
        typography = remember(density, language) { saveDexTypography(density, language) },
        shapes = SaveDexShapes,
        content = content,
    )
}
