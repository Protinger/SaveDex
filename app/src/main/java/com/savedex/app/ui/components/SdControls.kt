package com.savedex.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.audio.LocalSoundPlayer
import com.savedex.app.audio.Sfx
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.concentricRadius
import kotlin.math.roundToInt

enum class SdButtonStyle {
    Primary,
    Secondary,
    Ghost,
    Danger,
}

/** Rows and fields inside a panel: concentric with the panel corner and its padding. */
private val RowCorner = concentricRadius(GlassDefaults.PanelCorner, GlassDefaults.PanelPadding)
private val FieldCorner = RowCorner
private val CapsuleRing = 24.dp
private val InkColor = SaveDexColors.Ink
private val TrackInk = SaveDexColors.Ink.copy(alpha = 0.18f)
private val FocusFill = Color.White.copy(alpha = 0.5f)

@Composable
fun SdButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: SdButtonStyle = SdButtonStyle.Primary,
    enabled: Boolean = true,
    icon: SdIcon? = null,
    /** Gamepad button that does the same from anywhere on the screen; takes the icon's place when there is one. */
    shortcut: String? = null,
) {
    val soundPlayer = LocalSoundPlayer.current
    val inputModeManager = LocalInputModeManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isFocused by remember { mutableStateOf(false) }

    val isGhost = style == SdButtonStyle.Ghost
    val tint = when (style) {
        SdButtonStyle.Primary -> GlassTint.Accent
        SdButtonStyle.Danger -> GlassTint.Danger
        SdButtonStyle.Secondary, SdButtonStyle.Ghost -> GlassTint.Regular
    }
    val contentColor = if (isGhost) InkColor else glassContentColor(tint)
    val ghostFill by animateColorAsState(
        targetValue = when {
            !enabled -> Color.Transparent
            isPressed -> Color.White.copy(alpha = 0.34f)
            isFocused -> Color.White.copy(alpha = 0.20f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "sd_btn_ghost",
    )

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.50f)
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .onFocusChanged { state ->
                if (state.isFocused && !isFocused && enabled && inputModeManager.inputMode == InputMode.Keyboard) {
                    soundPlayer.play(Sfx.Focus)
                }
                isFocused = state.isFocused
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    soundPlayer.play(Sfx.Tap)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
        // The face fills whatever width the caller asks for, and wraps its label otherwise.
        propagateMinConstraints = true,
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (isGhost) {
                        Modifier.background(ghostFill, CircleShape)
                    } else {
                        Modifier.glass(
                            cornerRadius = GlassCapsule,
                            tint = tint,
                            interactive = true,
                            focused = isFocused,
                            enabled = enabled,
                        )
                    },
                )
                .sdFocusRing(focused = isFocused && enabled, cornerRadius = CapsuleRing, outset = 2.dp)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                if (shortcut != null && rememberHasGamepad()) {
                    ButtonGlyph(shortcut)
                } else if (icon != null) {
                    SdIconImage(
                        icon = icon,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                FitText(text, labelStyles(), contentColor, Modifier.weight(1f, fill = false), TextAlign.Center)
            }
        }
    }
}

@Composable
fun SdIconButton(
    icon: SdIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val soundPlayer = LocalSoundPlayer.current
    val inputModeManager = LocalInputModeManager.current
    val interactionSource = remember { MutableInteractionSource() }
    var isFocused by remember { mutableStateOf(false) }
    val clickSfx = if (icon == SdIcon.Back) Sfx.Back else Sfx.Tap

    Box(
        modifier = modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.46f)
            .semantics { this.contentDescription = contentDescription }
            .onFocusChanged { state ->
                if (state.isFocused && !isFocused && enabled && inputModeManager.inputMode == InputMode.Keyboard) {
                    soundPlayer.play(Sfx.Focus)
                }
                isFocused = state.isFocused
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    soundPlayer.play(clickSfx)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glass(
                    cornerRadius = GlassCapsule,
                    tint = GlassTint.Regular,
                    interactive = true,
                    focused = isFocused,
                    enabled = enabled,
                )
                .sdFocusRing(focused = isFocused && enabled, cornerRadius = CapsuleRing, outset = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            SdIconImage(
                icon = icon,
                tint = glassContentColor(GlassTint.Regular),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
fun SdTabs(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val soundPlayer = LocalSoundPlayer.current
    val inputModeManager = LocalInputModeManager.current
    val trackInset = 5.dp
    // All the labels shrink together when one of them does not fit.
    val styles = labelStyles()
    val measurer = rememberTextMeasurer()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
            .padding(trackInset),
    ) {
        val inset = with(LocalDensity.current) { (TabInset * 2).toPx() }
        val room = with(LocalDensity.current) { (maxWidth - TabGap * (options.size - 1)).toPx() }
        // Equal tabs while the labels allow it; otherwise a long label takes room from the short ones.
        val (style, weights) = remember(options, styles, room, inset) {
            fun widths(style: TextStyle) = options.map { measurer.measure(it, style, maxLines = 1).size.width + inset }
            val equal = styles.firstOrNull { style -> widths(style).all { it <= room / options.size } }
            if (equal != null) {
                equal to options.map { 1f }
            } else {
                val style = styles.firstOrNull { widths(it).sum() <= room } ?: styles.last()
                style to widths(style)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TabGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selected
                var isFocused by remember { mutableStateOf(false) }
                val interactionSource = remember { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()

                val bgColor by animateColorAsState(
                    targetValue = when {
                        isSelected -> SaveDexColors.Primary
                        isPressed -> Color.White.copy(alpha = 0.55f)
                        isFocused -> Color.White.copy(alpha = 0.30f)
                        else -> Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 180),
                    label = "sd_tab_bg",
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else InkColor,
                    animationSpec = tween(durationMillis = 180),
                    label = "sd_tab_fg",
                )
                val scale by animateFloatAsState(
                    targetValue = if (isPressed) 0.96f else 1f,
                    animationSpec = TactileSpring,
                    label = "sd_tab_scale",
                )

                Box(
                    modifier = Modifier
                        .weight(weights[index])
                        .defaultMinSize(minHeight = 48.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .sdFocusRing(focused = isFocused, cornerRadius = CapsuleRing, outset = 1.dp)
                        .clip(CircleShape)
                        .background(bgColor)
                        .then(
                            if (isSelected) {
                                Modifier.border(width = 1.dp, color = Color.White.copy(alpha = 0.40f), shape = CircleShape)
                            } else {
                                Modifier
                            },
                        )
                        .onFocusChanged { state ->
                            if (state.isFocused && !isFocused && inputModeManager.inputMode == InputMode.Keyboard) {
                                soundPlayer.play(Sfx.Focus)
                            }
                            isFocused = state.isFocused
                        }
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                if (!isSelected) {
                                    soundPlayer.play(Sfx.Page)
                                    onSelect(index)
                                }
                            },
                        )
                        .padding(horizontal = TabInset, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = style,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val TabGap = 4.dp

/** On each side of a tab's label. */
private val TabInset = 6.dp

@Composable
fun SdToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val soundPlayer = LocalSoundPlayer.current
    val inputModeManager = LocalInputModeManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isFocused by remember { mutableStateOf(false) }

    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 26.dp else 3.dp,
        animationSpec = tween(durationMillis = 180),
        label = "sd_toggle_thumb",
    )
    val onAmount by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "sd_toggle_on",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = TactileSpring,
        label = "sd_toggle_scale",
    )
    val rowShape = RoundedCornerShape(RowCorner)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .sdFocusRing(focused = isFocused, cornerRadius = RowCorner, outset = 2.dp)
            .clip(rowShape)
            .background(if (isFocused) FocusFill else Color.Transparent)
            .onFocusChanged { state ->
                if (state.isFocused && !isFocused && inputModeManager.inputMode == InputMode.Keyboard) {
                    soundPlayer.play(Sfx.Focus)
                }
                isFocused = state.isFocused
            }
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onValueChange = { next ->
                    soundPlayer.play(Sfx.Tap)
                    onCheckedChange(next)
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = InkColor,
            )
            if (description != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkColor,
                )
            }
        }

        Box(
            modifier = Modifier
                .width(56.dp)
                .height(32.dp)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            androidx.compose.ui.graphics.lerp(TrackInk, SaveDexColors.Primary, onAmount),
                            androidx.compose.ui.graphics.lerp(TrackInk, SaveDexColors.Mint, onAmount),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.55f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(26.dp)
                    .drawBehind {
                        drawCircle(
                            color = SaveDexColors.ShadowTint.copy(alpha = 0.28f),
                            radius = size.minDimension * 0.5f,
                            center = Offset(size.width * 0.5f, size.height * 0.5f + 1.5.dp.toPx()),
                        )
                    }
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color.White, SaveDexColors.SurfaceTint)))
                    .border(width = 1.dp, color = Color.White, shape = CircleShape),
            )
        }
    }
}

@Composable
fun SdSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val soundPlayer = LocalSoundPlayer.current
    val inputModeManager = LocalInputModeManager.current
    var isFocused by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableIntStateOf(1) }
    val clamped = value.coerceIn(0f, 1f)
    val percent = (clamped * 100f).roundToInt()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .sdFocusRing(focused = isFocused, cornerRadius = RowCorner, outset = 2.dp)
            .clip(RoundedCornerShape(RowCorner))
            .background(if (isFocused) FocusFill else Color.Transparent)
            .onFocusChanged { state ->
                if (state.isFocused && !isFocused && inputModeManager.inputMode == InputMode.Keyboard) {
                    soundPlayer.play(Sfx.Focus)
                }
                isFocused = state.isFocused
            }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionLeft -> {
                            onValueChange((clamped - 0.05f).coerceIn(0f, 1f))
                            soundPlayer.play(Sfx.Tap)
                            true
                        }
                        Key.DirectionRight -> {
                            onValueChange((clamped + 0.05f).coerceIn(0f, 1f))
                            soundPlayer.play(Sfx.Tap)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .focusable()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = InkColor,
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelLarge,
                color = InkColor,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(onValueChange) {
                    detectTapGestures { offset ->
                        onValueChange((offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f))
                        soundPlayer.play(Sfx.Tap)
                    }
                }
                .pointerInput(onValueChange) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        onValueChange((change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f))
                    }
                }
                .drawBehind {
                    val trackH = 12.dp.toPx()
                    val trackY = (size.height - trackH) * 0.5f
                    val thumbR = 13.dp.toPx()
                    val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
                    val thumbX = thumbR + usableW * clamped
                    val cr = CornerRadius(trackH * 0.5f, trackH * 0.5f)

                    // Recessed track: a darker translucent groove with a bright lower lip
                    drawRoundRect(
                        color = TrackInk,
                        topLeft = Offset(0f, trackY),
                        size = Size(size.width, trackH),
                        cornerRadius = cr,
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.55f),
                        topLeft = Offset(0.5.dp.toPx(), trackY + 0.5.dp.toPx()),
                        size = Size(size.width - 1.dp.toPx(), trackH - 1.dp.toPx()),
                        cornerRadius = cr,
                        style = Stroke(width = 1.dp.toPx()),
                    )

                    // Filled portion
                    val fillW = thumbX.coerceIn(trackH, size.width)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(SaveDexColors.Primary, SaveDexColors.Mint, SaveDexColors.Lime),
                            startX = 0f,
                            endX = fillW,
                        ),
                        topLeft = Offset(0f, trackY),
                        size = Size(fillW, trackH),
                        cornerRadius = cr,
                    )

                    // Glass knob: soft shadow, bright body, green ring, lime core
                    drawCircle(
                        color = SaveDexColors.ShadowTint.copy(alpha = 0.26f),
                        radius = thumbR,
                        center = Offset(thumbX, size.height * 0.5f + 2.dp.toPx()),
                    )
                    drawCircle(
                        brush = Brush.verticalGradient(
                            listOf(Color.White, SaveDexColors.SurfaceTint),
                            startY = size.height * 0.5f - thumbR,
                            endY = size.height * 0.5f + thumbR,
                        ),
                        radius = thumbR,
                        center = Offset(thumbX, size.height * 0.5f),
                    )
                    drawCircle(
                        color = SaveDexColors.Primary,
                        radius = thumbR - 1.25.dp.toPx(),
                        center = Offset(thumbX, size.height * 0.5f),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                    drawCircle(
                        color = SaveDexColors.Lime,
                        radius = 4.dp.toPx(),
                        center = Offset(thumbX, size.height * 0.5f),
                    )
                },
        )
    }
}

@Composable
fun SdTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(FieldCorner)

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = InkColor,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .sdFocusRing(focused = isFocused, cornerRadius = FieldCorner, outset = 2.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = if (isFocused) 0.96f else 0.80f))
                .border(
                    width = if (isFocused) 2.dp else 1.dp,
                    color = if (isFocused) SaveDexColors.Primary else Color.White.copy(alpha = 0.7f),
                    shape = shape,
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = InkColor),
                cursorBrush = SolidColor(SaveDexColors.Primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused },
            )
        }
    }
}
