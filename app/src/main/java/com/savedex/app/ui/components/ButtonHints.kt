package com.savedex.app.ui.components

import android.view.InputDevice
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.savedex.app.ui.theme.SaveDexColors

/** True when the device has physical buttons, so telling the user about them makes sense. */
@Composable
internal fun rememberHasGamepad(): Boolean = remember {
    InputDevice.getDeviceIds().any { id ->
        val sources = InputDevice.getDevice(id)?.sources ?: 0
        sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
    }
}

/** One slim line of "button, what it does" pairs under a screen. Shows nothing without physical buttons. */
@Composable
internal fun ButtonHints(vararg hints: Pair<String, String>, modifier: Modifier = Modifier) {
    if (hints.isEmpty() || !rememberHasGamepad()) return
    val spoken = hints.joinToString(". ") { "${it.first}: ${it.second}" }
    Row(
        modifier = modifier
            .clearAndSetSemantics { contentDescription = spoken }
            .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
            .height(30.dp)
            .padding(start = 6.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        hints.forEach { (button, action) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ButtonGlyph(button)
                Text(
                    text = action,
                    style = MaterialTheme.typography.labelSmall,
                    color = SaveDexColors.Ink,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The button itself, as a dark cap with its letter. */
@Composable
internal fun ButtonGlyph(button: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 20.dp)
            .height(20.dp)
            .background(SaveDexColors.PrimaryDeep, CircleShape)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = button,
            style = MaterialTheme.typography.labelSmall,
            color = SaveDexColors.GlassMintThick,
            maxLines = 1,
        )
    }
}
