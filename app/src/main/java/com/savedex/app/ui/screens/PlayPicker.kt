package com.savedex.app.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.slotContents
import com.savedex.app.whereLabel
import com.savedex.app.sprites.TrainerWalker
import com.savedex.app.ui.components.ButtonHints
import com.savedex.app.ui.components.FitText
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.scrim
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.components.usingGamepad
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.slotLabel
import com.savedex.core.domain.tr

private val AvatarSize = 112.dp
private val TileWidth = 168.dp

/**
 * "Who is playing?": a row of round profiles in the style of a console's user selector. Left and right move,
 * A plays the focused slot, B closes. The focused profile grows and gets a gold ring; the top screen previews it.
 */
@Composable
internal fun PlayPickerOverlay(state: AppUiState, vm: AppViewModel) {
    val picker = state.playPicker ?: return
    val game = state.games.firstOrNull { it.id == picker.gameId } ?: return
    val listState = rememberLazyListState()
    val focusTarget = remember { FocusRequester() }
    val gamepad = usingGamepad()
    val tileCount = picker.slots.size + 1

    LaunchedEffect(tileCount, picker.focusedIndex, state.dialog == null, gamepad) {
        if (state.dialog == null && picker.slots.isNotEmpty()) {
            withFrameNanos { }
            runCatching { focusTarget.requestFocus() }
        }
    }
    LaunchedEffect(picker.focusedIndex) {
        runCatching { listState.animateScrollToItem(picker.focusedIndex.coerceIn(0, tileCount - 1)) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .scrim(SaveDexColors.ShadowTint.copy(alpha = 0.94f))
            .pointerInput(Unit) { detectTapGestures { vm.onActionB() } },
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                text = tr("¿Quién juega?"),
                style = MaterialTheme.typography.displaySmall,
                color = SaveDexColors.GlassMint,
                textAlign = TextAlign.Center,
            )
            Text(
                text = game.title,
                style = MaterialTheme.typography.titleMedium,
                color = SaveDexColors.GlassMint,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth().focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp, vertical = 28.dp),
            ) {
                itemsIndexed(picker.slots, key = { _, slot -> slot.id }) { index, slot ->
                    ProfileTile(
                        slot = slot,
                        state = state,
                        focused = index == picker.focusedIndex,
                        onFocus = { vm.focusPlayPicker(index) },
                        onChoose = { vm.choosePlayPickerIndex(index) },
                        modifier = if (index == picker.focusedIndex) Modifier.focusRequester(focusTarget) else Modifier,
                    )
                }
                item(key = "new") {
                    val index = picker.slots.size
                    NewTile(
                        focused = picker.focusedIndex == index,
                        onFocus = { vm.focusPlayPicker(index) },
                        onChoose = { vm.choosePlayPickerIndex(index) },
                        modifier = if (picker.focusedIndex == index) Modifier.focusRequester(focusTarget) else Modifier,
                    )
                }
            }
            ButtonHints("A" to tr("Jugar"), "B" to tr("Cancelar"))
        }
    }
}

@Composable
private fun focusScale(focused: Boolean): Float {
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.22f else 0.92f,
        animationSpec = if (reduce) spring(stiffness = Spring.StiffnessHigh) else spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "profile_scale",
    )
    return scale
}

@Composable
private fun ProfileTile(
    slot: SaveSlot,
    state: AppUiState,
    focused: Boolean,
    onFocus: () -> Unit,
    onChoose: () -> Unit,
    modifier: Modifier,
) {
    val contents = state.slotContents(slot)
    val preview = state.slotPreviews[slot.id]
    val scale = focusScale(focused)
    val several = (state.familyOf(slot.gameId)?.members?.size ?: 1) > 1
    val where = state.games.firstOrNull { several && it.id == slot.gameId }?.whereLabel()
    Column(
        modifier = modifier
            .width(TileWidth)
            .onFocusChanged { if (it.isFocused) onFocus() }
            .sdClickable(focusCorner = 28.dp, onClick = onChoose)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avatar(focused, scale) {
            when {
                contents != null -> TrainerWalker(
                    gameVersion = contents.gameCode,
                    generation = contents.generation,
                    gender = contents.trainerGender,
                    modifier = Modifier.size(width = 70.dp, height = 82.dp),
                    animate = focused,
                )
                preview?.isNewGame == true -> SdIconImage(SdIcon.Star, Modifier.size(40.dp), tint = SaveDexColors.Ink)
                else -> Text("…", style = MaterialTheme.typography.headlineMedium, color = SaveDexColors.Ink)
            }
        }
        FitText(
            text = slotLabel(slot.name),
            styles = with(MaterialTheme.typography) { listOf(titleMedium, titleSmall) },
            color = SaveDexColors.GlassMint,
            modifier = Modifier.padding(top = (scale * 8).dp),
            textAlign = TextAlign.Center,
        )
        Text(
            text = when {
                preview?.isNewGame == true -> tr("Nueva partida")
                contents != null -> contents.playTime.ifBlank { "—" }.let { tr("Tiempo {0}", it) }
                else -> " "
            },
            style = MaterialTheme.typography.labelMedium,
            color = SaveDexColors.GlassMint,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        if (where != null) {
            Text(
                text = where,
                style = MaterialTheme.typography.labelSmall,
                color = SaveDexColors.GlassMint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        // With several saves each has an active slot: saying so of all of them would tell nothing.
        if (slot.isActive && !several) {
            Text(
                text = tr("Activa"),
                style = MaterialTheme.typography.labelMedium,
                color = SaveDexColors.InkOnBright,
                modifier = Modifier
                    .background(SaveDexColors.Gold, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun NewTile(focused: Boolean, onFocus: () -> Unit, onChoose: () -> Unit, modifier: Modifier) {
    val scale = focusScale(focused)
    Column(
        modifier = modifier
            .width(TileWidth)
            .onFocusChanged { if (it.isFocused) onFocus() }
            .sdClickable(focusCorner = 28.dp, onClick = onChoose)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avatar(focused, scale) { SdIconImage(SdIcon.Add, Modifier.size(44.dp), tint = SaveDexColors.Ink) }
        Text(
            text = tr("Nueva partida"),
            style = MaterialTheme.typography.titleMedium,
            color = SaveDexColors.GlassMint,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = (scale * 8).dp),
        )
    }
}

/** A glass disc; focused, it is larger and ringed in gold. */
@Composable
private fun Avatar(focused: Boolean, scale: Float, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(AvatarSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .glass(cornerRadius = AvatarSize / 2, tint = if (focused) GlassTint.Thick else GlassTint.Regular)
            .then(if (focused) Modifier.border(4.dp, SaveDexColors.Gold, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
