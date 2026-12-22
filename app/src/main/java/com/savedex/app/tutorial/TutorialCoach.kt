package com.savedex.app.tutorial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.savedex.app.ui.components.ButtonGlyph
import com.savedex.app.ui.components.GlassCapsule
import com.savedex.app.ui.components.GlassDefaults
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.rememberHasGamepad
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.tr

private fun progressOf(step: TutorialStep) = "${step.ordinal + 1}/${TutorialStep.entries.size}"

/**
 * The guide under the screen being driven: what to do now, and the way on. With [explain] it also carries the
 * explanation, because there is no second screen to show it.
 */
@Composable
internal fun TutorialBar(step: TutorialStep, explain: Boolean, onNext: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Dark)
            .padding(start = 14.dp, top = 6.dp, end = 6.dp, bottom = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (explain) {
                Text(
                    text = "${step.title} ·\u00A0${progressOf(step)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = SaveDexColors.Gold,
                )
                Text(text = step.body(rememberHasGamepad()), style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
            Text(
                text = step.action(rememberHasGamepad()),
                style = MaterialTheme.typography.bodySmall,
                color = if (explain) SaveDexColors.Lime else Color.White,
            )
        }
        NextButton(step, onNext)
    }
}

/** Touch only, so the d-pad stays on the screen being taught; the gamepad has START. */
@Composable
private fun NextButton(step: TutorialStep, onNext: () -> Unit) {
    val label = when {
        step == TutorialStep.ADD_OWN -> tr("Terminar")
        step.waitsFor != null -> tr("Opciones")
        else -> tr("Siguiente")
    }
    Row(
        modifier = Modifier
            .focusProperties { canFocus = false }
            .sdClickable(onClick = onNext)
            .glass(cornerRadius = GlassCapsule, tint = if (step.waitsFor == null) GlassTint.Accent else GlassTint.Regular)
            .defaultMinSize(minHeight = 44.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (rememberHasGamepad()) ButtonGlyph("Start")
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (step.waitsFor == null) Color.White else SaveDexColors.Ink,
            maxLines = 1,
        )
    }
}

/** The explanation, on the screen the user looks at while the other one is being driven. */
@Composable
internal fun TutorialCard(step: TutorialStep, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .widthIn(max = 780.dp)
            .fillMaxWidth()
            .glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Dark)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.titleLarge,
                color = SaveDexColors.Gold,
                modifier = Modifier.weight(1f),
            )
            Text(text = progressOf(step), style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
        Text(text = step.body(rememberHasGamepad()), style = MaterialTheme.typography.bodyMedium, color = Color.White)
        Text(text = step.action(rememberHasGamepad()), style = MaterialTheme.typography.bodyMedium, color = SaveDexColors.Lime)
    }
}
