package com.savedex.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.audio.LocalSoundPlayer
import com.savedex.app.audio.Sfx
import com.savedex.app.sprites.BoxIcon
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.components.usingGamepad
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.pingPong
import com.savedex.app.ui.theme.rememberAmbientSeconds
import com.savedex.core.domain.LegalityVerdict
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.shownName
import com.savedex.core.domain.tr
import kotlin.math.abs

/** Version code of the save [gameId] (the open one first), or null for the bank and unknown games (HOME art). */
internal fun AppUiState.gameCodeOf(gameId: String?): String? {
    gameId ?: return null
    val contents = if (gameId == gameScreen.gameId) gameScreen.contents else null
    return (contents ?: gameSummaries[gameId]?.contents)?.gameCode
}

internal fun PokemonInfo.displayName(): String =
    shownName

/**
 * A small creature picture. Tied to a save ([gameCode] given) it is that game's box icon or egg; without a game
 * (the bank, the Pokedex) or where the game has no icons it is the HOME picture.
 */
@Composable
internal fun CreatureSprite(
    info: PokemonInfo,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    gameCode: String? = null,
    clock: FloatState? = null,
) {
    val described = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    }
    BoxCreature(info, gameCode, described, clock)
}

/** A creature as its game drew it in the boxes; HOME art when [gameCode] is null (the bank) or has no box icons. */
@Composable
private fun BoxCreature(
    info: PokemonInfo,
    gameCode: String?,
    modifier: Modifier = Modifier,
    clock: FloatState? = null,
) {
    BoxIcon(
        species = info.species,
        form = info.form,
        shiny = info.shiny,
        female = info.gender == 1,
        isEgg = info.egg,
        gameCode = gameCode,
        modifier = modifier,
        clock = clock,
    )
}

/** Four-pointed gold star used to mark shiny creatures. */
@Composable
internal fun ShinyMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.drawWithCache {
            val path = Path()
            val c = size.width / 2f
            val inner = c * 0.3f
            path.moveTo(c, 0f)
            path.lineTo(c + inner, c - inner)
            path.lineTo(size.width, c)
            path.lineTo(c + inner, c + inner)
            path.lineTo(c, size.width)
            path.lineTo(c - inner, c + inner)
            path.lineTo(0f, c)
            path.lineTo(c - inner, c - inner)
            path.close()
            val outline = Stroke(width = 1.2.dp.toPx())
            onDrawBehind {
                drawPath(path, SaveDexColors.Gold)
                drawPath(path, SaveDexColors.Ink, style = outline)
            }
        },
    )
}

@Composable
private fun EggMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.drawBehind {
            val w = size.width * 0.74f
            val left = (size.width - w) / 2f
            drawOval(Color.White, Offset(left, 0f), Size(w, size.height))
            drawOval(SaveDexColors.Ink, Offset(left, 0f), Size(w, size.height), style = Stroke(1.4.dp.toPx()))
            drawCircle(SaveDexColors.Mint, w * 0.16f, Offset(size.width * 0.5f, size.height * 0.62f))
        },
    )
}

private enum class PressOutcome { Tap, Moved, Cancelled }

/**
 * One box of creatures, shared by game boxes and the bank. Always fits the space it is given.
 * A single gesture detector handles tap, swipe and drag; the d-pad moves focus between cells.
 */
@Composable
internal fun CreatureGrid(
    slots: List<PokemonInfo?>,
    pageKey: Int,
    slideDirection: Int,
    cursor: Int,
    held: PokemonInfo?,
    heldIndex: Int?,
    reduceMotion: Boolean,
    inputActive: Boolean,
    onFocus: (Int) -> Unit,
    onTap: (Int) -> Unit,
    onConfirm: (Int) -> Unit,
    onPickUp: (Int) -> Unit,
    onDrop: (Int) -> Unit,
    onSwipe: (Int) -> Unit,
    modifier: Modifier = Modifier,
    verdicts: Map<Int, LegalityVerdict> = emptyMap(),
    gameCode: String? = null,
) {
    val count = slots.size
    if (count == 0) return
    val columns = computeGridColumns(count)
    val rows = (count + columns - 1) / columns
    val safeCursor = cursor.coerceIn(0, count - 1)

    val requesters = remember(count) { List(count) { FocusRequester() } }
    var gridHasFocus by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Offset?>(null) }

    val currentSlots by rememberUpdatedState(slots)
    val currentHeld by rememberUpdatedState(held)
    val currentCursor by rememberUpdatedState(safeCursor)
    val currentActive by rememberUpdatedState(inputActive)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnPickUp by rememberUpdatedState(onPickUp)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    val haptics = LocalHapticFeedback.current

    // Initial focus, and focus back on the cursor once a dialog or overlay closes.
    val gamepad = usingGamepad()
    LaunchedEffect(inputActive, gamepad) {
        if (inputActive) {
            withFrameNanos { }
            runCatching { requesters[currentCursor].requestFocus() }
        }
    }
    LaunchedEffect(pageKey) {
        if (gridHasFocus) {
            withFrameNanos { }
            runCatching { requesters[currentCursor].requestFocus() }
        }
    }

    // One shared clock drives the cursor pulse and the focused icon's frames.
    val ambient: FloatState? = if (reduceMotion) null else rememberAmbientSeconds()
    val pulse: State<Float> = if (ambient == null) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        remember(ambient) { derivedStateOf { pingPong(ambient.floatValue, halfPeriod = 0.9f) } }
    }

    // A new page starts off to one side and glides in.
    val seenPage = remember { booleanArrayOf(false) }
    val slide = remember(pageKey) {
        Animatable(if (seenPage[0] && !reduceMotion) 0f else 1f).also { seenPage[0] = true }
    }
    LaunchedEffect(slide) {
        slide.animateTo(1f, tween(230, easing = FastOutSlowInEasing))
    }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val gap = 4.dp
        val availableHeight = if (constraints.hasBoundedHeight) maxHeight else maxWidth * rows / columns
        val rawWidth = (maxWidth - gap * (columns - 1)) / columns
        val rawHeight = (availableHeight - gap * (rows - 1)) / rows
        // On a phone on its side the rows are low: wider cells keep the marks off the creature.
        val cellWidth = minOf(rawWidth, rawHeight * if (rawHeight < 48.dp) 2.4f else 1.4f).coerceAtLeast(1.dp)
        val cellHeight = minOf(rawHeight, rawWidth * 1.15f).coerceAtLeast(1.dp)
        val gridWidth = cellWidth * columns + gap * (columns - 1)
        val gridHeight = cellHeight * rows + gap * (rows - 1)

        val density = LocalDensity.current
        val cellWidthPx = with(density) { cellWidth.toPx() }
        val cellHeightPx = with(density) { cellHeight.toPx() }
        val pitchX = with(density) { (cellWidth + gap).toPx() }
        val pitchY = with(density) { (cellHeight + gap).toPx() }

        // Read through state: the gesture must survive the grid changing size while a creature is being dragged.
        val currentPitchX by rememberUpdatedState(pitchX)
        val currentPitchY by rememberUpdatedState(pitchY)

        fun topLeftOf(index: Int) = Offset((index % columns) * pitchX, (index / columns) * pitchY)

        Box(
            modifier = Modifier
                .size(gridWidth, gridHeight)
                .onFocusChanged { gridHasFocus = it.hasFocus }
                .pointerInput(count) {
                    val swipeThreshold = 48.dp.toPx()

                    fun indexAt(position: Offset): Int? {
                        if (position.x < 0f || position.y < 0f) return null
                        val column = (position.x / currentPitchX).toInt()
                        val row = (position.y / currentPitchY).toInt()
                        if (column >= columns || row >= rows) return null
                        return (row * columns + column).takeIf { it < count }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (!currentActive) return@awaitEachGesture
                        val start = indexAt(down.position)
                        var position = down.position
                        var flicked = false
                        // A null outcome means the finger stayed put until the long-press timeout.
                        val outcome: PressOutcome? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            var result: PressOutcome? = null
                            while (result == null) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                if (change == null || change.isConsumed) {
                                    result = PressOutcome.Cancelled
                                } else {
                                    position = change.position
                                    val up = change.changedToUpIgnoreConsumed()
                                    if (up) change.consume()
                                    // A quick flick can lift the finger in the same event that first moves it.
                                    if ((position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        flicked = up
                                        result = PressOutcome.Moved
                                    } else if (up) {
                                        result = PressOutcome.Tap
                                    }
                                }
                            }
                            result
                        }

                        when (outcome) {
                            PressOutcome.Cancelled -> Unit
                            PressOutcome.Tap -> if (start != null) {
                                currentOnTap(start)
                                runCatching { requesters[start].requestFocus() }
                            }
                            PressOutcome.Moved -> {
                                var lifted = flicked
                                while (!lifted) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    position = change.position
                                    if (abs(position.x - down.position.x) > abs(position.y - down.position.y)) {
                                        change.consume()
                                    }
                                    lifted = change.changedToUpIgnoreConsumed()
                                }
                                val delta = position - down.position
                                if (lifted && abs(delta.x) > swipeThreshold && abs(delta.x) > abs(delta.y) * 1.3f) {
                                    currentOnSwipe(if (delta.x < 0f) 1 else -1)
                                }
                            }
                            null -> {
                                val wasHolding = currentHeld != null
                                val canDrag = start != null && (wasHolding || currentSlots.getOrNull(start) != null)
                                if (canDrag) {
                                    if (!wasHolding && start != null) currentOnPickUp(start)
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    drag = position
                                }
                                var lifted = false
                                while (!lifted) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    position = change.position
                                    change.consume()
                                    lifted = change.changedToUpIgnoreConsumed()
                                    if (canDrag && !lifted) drag = position
                                }
                                drag = null
                                val target = indexAt(position)
                                // Released where it was picked up: keep holding it.
                                if (canDrag && lifted && target != null && (wasHolding || target != start)) {
                                    currentOnDrop(target)
                                    runCatching { requesters[target].requestFocus() }
                                }
                            }
                        }
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .size(gridWidth, gridHeight)
                    .graphicsLayer {
                        val progress = slide.value
                        translationX = (1f - progress) * size.width * 0.35f * slideDirection
                        alpha = 0.2f + 0.8f * progress.coerceIn(0f, 1f)
                    },
            ) {
                for (index in 0 until count) {
                    key(index) {
                        GridCell(
                            index = index,
                            info = slots[index],
                            verdict = verdicts[index],
                            lifted = held != null && heldIndex == index,
                            requester = requesters[index],
                            gameCode = gameCode,
                            clock = if (index == safeCursor) ambient else null,
                            onFocus = onFocus,
                            onConfirm = { if (currentActive) onConfirm(index) },
                            onTap = { if (currentActive) onTap(index) },
                            modifier = Modifier
                                .offset(x = (cellWidth + gap) * (index % columns), y = (cellHeight + gap) * (index / columns))
                                .size(cellWidth, cellHeight),
                        )
                    }
                }
            }

            val cursorPosition = animateOffsetAsState(
                targetValue = topLeftOf(safeCursor),
                animationSpec = if (reduceMotion) {
                    snap()
                } else {
                    spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                },
                label = "grid_cursor_position",
            )
            Box(
                modifier = Modifier
                    .size(cellWidth, cellHeight)
                    .graphicsLayer {
                        translationX = cursorPosition.value.x
                        translationY = cursorPosition.value.y
                        val grow = 1f + 0.05f * pulse.value
                        scaleX = grow
                        scaleY = grow
                    }
                    .drawBehind {
                        val radius = CornerRadius(12.dp.toPx())
                        drawRoundRect(
                            color = SaveDexColors.Lime.copy(alpha = 0.55f),
                            cornerRadius = radius,
                            style = Stroke(width = 7.dp.toPx()),
                        )
                        drawRoundRect(
                            color = SaveDexColors.Gold,
                            cornerRadius = radius,
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    },
            )

            if (held != null) {
                val cursorTopLeft = topLeftOf(safeCursor)
                val restPosition = animateOffsetAsState(
                    targetValue = Offset(cursorTopLeft.x + cellWidthPx / 2f, cursorTopLeft.y + cellHeightPx / 2f),
                    animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                    label = "grid_held_position",
                )
                Box(
                    modifier = Modifier
                        .size(cellWidth, cellHeight)
                        .graphicsLayer {
                            val finger = drag
                            val center = finger ?: restPosition.value
                            val lift = if (finger != null) size.height * 0.55f else size.height * 0.28f
                            translationX = center.x - size.width / 2f
                            translationY = center.y - size.height / 2f - lift
                            scaleX = 1.22f
                            scaleY = 1.22f
                        }
                        .drawBehind {
                            drawOval(
                                color = SaveDexColors.Ink.copy(alpha = 0.28f),
                                topLeft = Offset(size.width * 0.2f, size.height * 1.02f),
                                size = Size(size.width * 0.6f, size.height * 0.16f),
                            )
                        },
                ) {
                    BoxCreature(info = held, gameCode = gameCode, modifier = Modifier.fillMaxSize(), clock = ambient)
                }
            }
        }
    }
}

@Composable
private fun GridCell(
    index: Int,
    info: PokemonInfo?,
    verdict: LegalityVerdict?,
    lifted: Boolean,
    requester: FocusRequester,
    gameCode: String?,
    clock: FloatState?,
    onFocus: (Int) -> Unit,
    onConfirm: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val soundPlayer = LocalSoundPlayer.current
    val inputModeManager = LocalInputModeManager.current
    val shape = RoundedCornerShape(12.dp)
    val armed = remember { booleanArrayOf(false) }
    val description = when {
        info == null -> tr("Casilla {0}, vacía", index + 1)
        info.egg -> tr("Casilla {0}, huevo", index + 1)
        else -> tr("Casilla {0}, {1}, nivel {2}", index + 1, info.displayName(), info.level) +
            (if (info.shiny) tr(", variocolor") else "") +
            (if (verdict != null) ", ${verdict.label().lowercase()}" else "")
    }

    Box(
        modifier = modifier
            .focusRequester(requester)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    if (inputModeManager.inputMode == InputMode.Keyboard) soundPlayer.play(Sfx.Focus)
                    onFocus(index)
                } else {
                    armed[0] = false
                }
            }
            .onKeyEvent { event ->
                if (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter) {
                    if (event.type == KeyEventType.KeyDown) {
                        armed[0] = true
                    } else if (event.type == KeyEventType.KeyUp && armed[0]) {
                        armed[0] = false
                        onConfirm()
                    }
                    true
                } else {
                    false
                }
            }
            .focusable()
            .semantics {
                contentDescription = description
                onClick {
                    onTap()
                    true
                }
            }
            .then(
                when {
                    info == null -> Modifier
                        .background(Color.White.copy(alpha = 0.16f), shape)
                        .border(1.dp, Color.White.copy(alpha = 0.34f), shape)
                    info.shiny -> Modifier
                        .background(Color(0xFFFFF1C2).copy(alpha = 0.86f), shape)
                        .border(1.dp, SaveDexColors.Gold.copy(alpha = 0.9f), shape)
                    else -> Modifier.glassCell(12.dp)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (info != null) {
            BoxCreature(
                info = info,
                gameCode = gameCode,
                clock = clock,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .alpha(if (lifted) 0.28f else 1f),
            )
            if (verdict != null) {
                LegalityMark(
                    verdict = verdict,
                    size = 15.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp),
                )
            }
            if (info.shiny) {
                ShinyMark(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(11.dp),
                )
            }
            if (info.egg) {
                EggMark(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .size(width = 11.dp, height = 13.dp),
                )
            }
        }
    }
}
