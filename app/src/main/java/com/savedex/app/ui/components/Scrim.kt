package com.savedex.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/** Darkens what is behind an overlay, also past its own edges: content stays clear of a phone's camera and bars. */
internal fun Modifier.scrim(color: Color): Modifier = drawBehind {
    drawRect(color, Offset(-size.width, -size.height), Size(size.width * 3f, size.height * 3f))
}
