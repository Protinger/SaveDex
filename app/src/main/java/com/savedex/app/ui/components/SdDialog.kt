package com.savedex.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.audio.LocalSoundPlayer
import com.savedex.app.audio.Sfx
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.SaveDexColors

private val DialogMaxWidth = 480.dp
private val DialogPadding = 24.dp
private const val DialogMaxHeightFraction = 0.9f
private val DialogEnterSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

/**
 * In-tree overlay. It is drawn inside the current composition, not in a platform Dialog,
 * so it also works inside an android.app.Presentation on the second screen.
 * Focus moves into the dialog when it opens and cannot leave it with the d-pad.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SdDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val soundPlayer = LocalSoundPlayer.current
    val reduceMotion = LocalReduceMotion.current
    val contentRequester = remember { FocusRequester() }
    val gamepad = usingGamepad()
    var shown by remember { mutableStateOf(false) }
    val enter by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduceMotion) snap<Float>() else DialogEnterSpring,
        label = "sd_dialog_enter",
    )
    val fade = enter.coerceIn(0f, 1f)

    LaunchedEffect(Unit) {
        soundPlayer.play(Sfx.Open)
        shown = true
    }
    LaunchedEffect(gamepad) {
        if (gamepad) {
            withFrameNanos { }
            // The first option, so A chooses something useful; B already closes.
            runCatching { contentRequester.requestFocus() }
        }
    }

    // Presentations have no activity dispatcher; the key handler below covers them.
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(onBack = onDismiss)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .glassOverlay()
            .onPreviewKeyEvent { event ->
                val isBack = event.key == Key.Back ||
                    event.key == Key.Escape ||
                    event.key == Key.ButtonB
                if (isBack && event.type == KeyEventType.KeyUp) {
                    onDismiss()
                }
                isBack
            },
    ) {
        // Scrim is a sibling below the panel, so taps on the panel never reach it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            SaveDexColors.Abyss.copy(alpha = 0.50f * fade),
                            SaveDexColors.ShadowTint.copy(alpha = 0.68f * fade),
                        ),
                    ),
                )
                .pointerInput(onDismiss) {
                    detectTapGestures(onTap = { onDismiss() })
                },
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            val maxPanelHeight = maxHeight * DialogMaxHeightFraction
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .widthIn(max = DialogMaxWidth)
                    .fillMaxWidth()
                    .heightIn(max = maxPanelHeight)
                    .graphicsLayer {
                        val scale = 0.92f + 0.08f * enter
                        scaleX = scale
                        scaleY = scale
                        alpha = fade
                    }
                    .pointerInput(Unit) { detectTapGestures() }
                    // Before focusGroup, or the group would not be the one that refuses to let focus out.
                    .focusProperties { exit = { FocusRequester.Cancel } }
                    .focusGroup()
                    .glass(
                        cornerRadius = GlassDefaults.PanelCorner,
                        tint = GlassTint.Thick,
                        source = GlassSource.Beneath,
                    )
                    .padding(DialogPadding),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = glassContentColor(GlassTint.Thick),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    SdIconButton(
                        icon = SdIcon.Close,
                        contentDescription = "Cerrar",
                        onClick = onDismiss,
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .focusRequester(contentRequester)
                        .focusGroup()
                        .verticalScroll(rememberScrollState())
                        // Room for the focus ring, which the scroll area would clip.
                        .padding(vertical = 4.dp),
                    content = content,
                )
            }
        }
    }
}
