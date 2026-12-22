package com.savedex.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/**
 * One line in the first of [styles] that fits, then two lines in the last one, or nothing at all if it is [optional].
 * Decided in one pass, so it never flickers.
 */
@Composable
internal fun FitText(
    text: String,
    styles: List<TextStyle>,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
    optional: Boolean = false,
) {
    Layout(
        content = {
            styles.forEachIndexed { index, style ->
                Text(
                    text = text,
                    style = style,
                    color = color,
                    textAlign = textAlign,
                    maxLines = if (index == styles.lastIndex) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        // Every size is composed but only one is shown: it must be read aloud once.
        modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
    ) { measurables, constraints ->
        val fitting = measurables.firstOrNull { it.maxIntrinsicWidth(constraints.maxHeight) <= constraints.maxWidth }
        if (fitting == null && optional) return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        val chosen = (fitting ?: measurables.last()).measure(constraints)
        layout(chosen.width, chosen.height) { chosen.place(0, 0) }
    }
}

@Composable
internal fun titleStyles(): List<TextStyle> = with(MaterialTheme.typography) {
    listOf(headlineSmall, titleMedium, titleSmall)
}

@Composable
internal fun labelStyles(): List<TextStyle> = with(MaterialTheme.typography) {
    listOf(labelLarge, labelMedium, labelSmall)
}
