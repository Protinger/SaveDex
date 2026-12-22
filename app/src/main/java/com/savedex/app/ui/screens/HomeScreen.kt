package com.savedex.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.savedex.app.audio.LocalSoundPlayer
import com.savedex.app.audio.Sfx
import com.savedex.app.sprites.TrainerWalker
import com.savedex.app.ui.background.PlaceBackdrop
import com.savedex.app.ui.components.FitText
import com.savedex.app.ui.components.GlassCapsule
import com.savedex.app.ui.components.GlassDefaults
import com.savedex.app.ui.components.GlassRoot
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.sprites.hasStamps
import com.savedex.app.ui.components.ButtonHints
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.tutorial.TutorialTarget
import com.savedex.app.tutorial.tutorialTarget
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.glassFrame
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.concentricRadius
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SavePlace
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppRoute
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconButton
import com.savedex.app.ui.components.SdLoading
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.components.usingGamepad
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.Game
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.Term
import com.savedex.core.domain.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val CompactWidth = 480.dp
private val CardMinWidth = 250.dp
private val CardHeight = 208.dp

/** In a single column two whole cards fill the window, as long as they stay between these heights. */
private val CardHeightRange = 184.dp..236.dp
private val GridInset = 6.dp
private val CardGap = 12.dp
private val CardInset = 8.dp
private val PartySprite = 30.dp

/** The library. It only shows what was remembered from earlier reads, so it never loads a save. */
@Composable
internal fun HomeScreen(state: AppUiState, vm: AppViewModel, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.padding(8.dp)) {
        val compact = maxWidth < CompactWidth
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SdTopBar(title = "SaveDex", titleOptional = true) {
                if (compact) {
                    SdIconButton(SdIcon.Star, "Pokédex", vm::openPokedex, Modifier.tutorialTarget(TutorialTarget.Pokedex))
                    SdIconButton(SdIcon.Bank, tr("Banco"), { vm.navigateTo(AppRoute.Bank) }, Modifier.tutorialTarget(TutorialTarget.Bank))
                    SdIconButton(SdIcon.Add, tr("Añadir partidas"), { vm.navigateTo(AppRoute.AddGame) })
                } else {
                    SdButton(
                        text = "Pokédex",
                        onClick = vm::openPokedex,
                        modifier = Modifier.tutorialTarget(TutorialTarget.Pokedex),
                        style = SdButtonStyle.Secondary,
                        icon = SdIcon.Star,
                    )
                    SdButton(
                        text = tr("Banco"),
                        onClick = { vm.navigateTo(AppRoute.Bank) },
                        modifier = Modifier.tutorialTarget(TutorialTarget.Bank),
                        style = SdButtonStyle.Secondary,
                        icon = SdIcon.Bank,
                    )
                    SdButton(text = tr("Añadir"), onClick = { vm.navigateTo(AppRoute.AddGame) }, icon = SdIcon.Add)
                }
                SdIconButton(SdIcon.Settings, tr("Ajustes"), { vm.navigateTo(AppRoute.Settings) })
            }
            val body = Modifier.fillMaxWidth().weight(1f)
            when {
                !state.gamesLoaded -> Box(body, contentAlignment = Alignment.Center) {
                    SdLoading(text = tr("Abriendo tu biblioteca…"))
                }
                state.library.isEmpty() -> EmptyLibrary(vm, body)
                else -> Library(state, vm, body)
            }
        }
    }
}

@Composable
private fun Library(state: AppUiState, vm: AppViewModel, modifier: Modifier) {
    val focusTarget = remember { FocusRequester() }
    val initialIndex = remember { state.library.indexOfFirst { it.id == state.highlightedGameId }.coerceAtLeast(0) }
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialIndex)
    val targetId = state.highlightedGameId

    // Initial focus, and focus back on the highlighted card once a dialog closes.
    val gamepad = usingGamepad()
    LaunchedEffect(state.dialog == null, gamepad) {
        if (state.dialog == null) {
            withFrameNanos { }
            runCatching { focusTarget.requestFocus() }
        }
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val oneColumn = maxWidth < CardMinWidth * 2 + CardGap + GridInset * 2
            val cardHeight = if (oneColumn) {
                ((maxHeight - GridInset * 2 - CardGap) / 2).coerceIn(CardHeightRange.start, CardHeightRange.endInclusive)
            } else {
                CardHeight
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(CardMinWidth),
                state = gridState,
                contentPadding = PaddingValues(GridInset),
                horizontalArrangement = Arrangement.spacedBy(CardGap),
                verticalArrangement = Arrangement.spacedBy(CardGap),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(state.families, key = { _, family -> family.members.minOf { it.id } }) { index, family ->
                    val game = family.lead
                    val isNew = game.id in state.newGameIds
                    GameCard(
                        game = game,
                        contents = if (isNew) null else state.gameSummaries[game.id]?.contents,
                        isNew = isNew,
                        saves = family.members.sumOf { state.slotCounts[it.id] ?: 1 },
                        vm = vm,
                        first = index == 0,
                        modifier = Modifier
                            .height(cardHeight)
                            .staggerIn(index)
                            .then(if (game.id == targetId) Modifier.focusRequester(focusTarget) else Modifier),
                    )
                }
            }
        }
        // The tour already says which button to press, and its bar needs the room.
        if (state.tutorial == null) ButtonHints("A" to tr("Abrir"), "X" to tr("Jugar"), "Y" to tr("Opciones"), "Select" to tr("Medallas"))
    }
}

/**
 * A library card is its own small world: the place where the game was saved, the player walking on it, the
 * party, and a tab that opens the badges.
 */
@Composable
private fun GameCard(
    game: Game,
    contents: SaveContents?,
    isNew: Boolean,
    saves: Int,
    vm: AppViewModel,
    first: Boolean,
    modifier: Modifier,
) {
    val place = contents?.place
    val badges = contents?.badges.orEmpty()
    val panel = LocalBadgePanel.current
    val open by remember(panel, game.id) { derivedStateOf { panel.openGameId == game.id } }

    GlassRoot(
        background = {
            PlaceBackdrop(
                gameCode = contents?.gameCode,
                place = place,
                fallbackSeed = game.title,
            )
        },
        modifier = modifier
            .onFocusChanged { if (it.hasFocus) vm.highlightGame(game.id) }
            .sdClickable(
                focusCorner = GlassDefaults.CardCorner,
                onLongClick = {
                    vm.highlightGame(game.id)
                    vm.showGameQuickActions(game)
                },
                onClick = { vm.openGame(game.id) },
            )
            .fillMaxWidth()
            .then(if (first) Modifier.tutorialTarget(TutorialTarget.Card, GlassDefaults.CardCorner) else Modifier)
            .glassFrame(GlassDefaults.CardCorner),
    ) {
        Box(Modifier.fillMaxSize()) {
            // Top to bottom on the left: the title, the place, the player and the badges.
            Column(
                modifier = Modifier.fillMaxSize().padding(CardInset),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CardHeader(game, contents, first) {
                    vm.highlightGame(game.id)
                    vm.openPlayPicker(game.id)
                }
                if (contents == null) {
                    Text(
                        text = if (isNew) tr("Nueva partida · guarda en el juego para empezar") else tr("Ábrela para leer su equipo"),
                        style = MaterialTheme.typography.labelMedium,
                        color = SaveDexColors.Ink,
                        modifier = Modifier
                            .glass(cornerRadius = 16.dp, tint = GlassTint.Regular)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                } else {
                    CardPlace(place, contents)
                    TrainerWalker(
                        gameVersion = contents.gameCode,
                        generation = contents.generation,
                        gender = contents.trainerGender,
                        modifier = Modifier.padding(start = 12.dp).weight(1f).width(WalkerWidth),
                    )
                    if (badges.isNotEmpty() || saves > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (badges.isNotEmpty()) BadgeChip(game.id, badges, open, vm)
                            if (saves > 1) SavesChip(saves) { vm.openGameSlots(game.id) }
                        }
                    }
                }
            }

            if (contents != null && contents.party.isNotEmpty()) {
                PartyStrip(
                    party = contents.party,
                    gameCode = contents.gameCode,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(CardInset),
                )
            }
            if (badges.isNotEmpty()) {
                BadgePanel(game.id, contents?.gameCode, badges, open, panel, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

private val WalkerWidth = 66.dp
private val PlayButtonSide = 40.dp

/** Title plate; the play button is part of it, concentric with its rounded end. */
@Composable
private fun CardHeader(game: Game, contents: SaveContents?, first: Boolean, onPlay: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glass(cornerRadius = concentricRadius(GlassDefaults.CardCorner, CardInset), tint = GlassTint.Regular)
            .padding(start = 14.dp, top = 5.dp, end = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            FitText(game.title, with(MaterialTheme.typography) { listOf(titleMedium, bodySmall) }, SaveDexColors.Ink)
            Text(
                text = listOfNotNull(
                    contents?.trainerName?.takeIf { it.isNotBlank() },
                    contents?.playTime?.takeIf { it.isNotBlank() },
                ).joinToString(" · ").ifBlank { game.sourceEmulator.displayName },
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Touch only: with the gamepad X plays, so the d-pad goes from card to card.
        val corner = concentricRadius(concentricRadius(GlassDefaults.CardCorner, CardInset), 5.dp)
        Box(
            modifier = Modifier
                .then(if (first) Modifier.tutorialTarget(TutorialTarget.Play, corner) else Modifier)
                .size(width = 52.dp, height = PlayButtonSide)
                .focusProperties { canFocus = false }
                .sdClickable(focusCorner = corner, onClick = onPlay)
                .semantics { contentDescription = tr("Jugar a {0}", game.title) }
                .glass(cornerRadius = corner, tint = GlassTint.Accent, interactive = true),
            contentAlignment = Alignment.Center,
        ) {
            SdIconImage(SdIcon.Play, Modifier.size(20.dp), tint = Color.White)
        }
    }
}

/** Where the game was saved, with the trainer card stars when the game has them. */
private val PillHeight = 28.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardPlace(place: SavePlace?, contents: SaveContents) {
    val stars = contents.stars
    if (place == null && stars == null) return
    val pill = Modifier.glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular).height(PillHeight)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (place != null) {
            Row(
                modifier = pill.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SdIconImage(SdIcon.Pin, Modifier.size(14.dp), tint = SaveDexColors.Ink)
                Text(
                    text = Term.PLACE.of(place.name),
                    style = MaterialTheme.typography.labelMedium,
                    color = SaveDexColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (stars != null) {
            Box(pill.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                PixelStars(stars, contents.maxStars ?: 5)
            }
        }
    }
}

/** The party as six small sprites on a slim strip, no boxes. */
@Composable
private fun PartyStrip(party: List<PokemonInfo>, gameCode: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .glass(cornerRadius = concentricRadius(GlassDefaults.CardCorner, CardInset), tint = GlassTint.Regular)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // Four make a square instead of leaving one alone on its own row.
        party.chunked(if (party.size == 4) 2 else 3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { info ->
                    CreatureSprite(info, Modifier.size(PartySprite), contentDescription = info.displayName(), gameCode = gameCode)
                }
            }
        }
    }
}

/** How many playthroughs the title has, over all its saves, opening the list. Touch only: with the gamepad they are in the play menu. */
@Composable
private fun SavesChip(count: Int, onOpen: () -> Unit) {
    val description = tr("{0} partidas", count)
    Row(
        modifier = Modifier
            .focusProperties { canFocus = false }
            .sdClickable(focusCorner = PillHeight / 2, onClick = onOpen)
            .semantics { contentDescription = description }
            .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
            .height(PillHeight)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SdIconImage(SdIcon.Save, Modifier.size(16.dp), tint = SaveDexColors.Ink)
        Text("$count", style = MaterialTheme.typography.labelMedium, color = SaveDexColors.Ink, maxLines = 1)
    }
}

/** How many badges, opening the panel with all of them. Touch only: the gamepad uses Select. */
@Composable
private fun BadgeChip(gameId: String, badges: List<Boolean>, open: Boolean, vm: AppViewModel, modifier: Modifier = Modifier) {
    val panel = LocalBadgePanel.current
    val sound = LocalSoundPlayer.current
    val earned = badges.count { it }
    val description = tr("Medallas: {0} de {1}. ", earned, badges.size) + if (open) tr("Toca para cerrar.") else tr("Toca para ver.")
    Row(
        modifier = modifier
            .semantics {
                contentDescription = description
                onClick {
                    panel.toggle(gameId)
                    true
                }
            }
            .pointerInput(gameId) {
                detectTapGestures {
                    vm.highlightGame(gameId)
                    sound.play(Sfx.Tap)
                    panel.toggle(gameId)
                }
            }
            .tutorialTarget(TutorialTarget.Badges, PillHeight / 2)
            .glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular)
            .height(PillHeight)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SdIconImage(SdIcon.Medal, Modifier.size(16.dp), tint = SaveDexColors.Ink)
        Text(
            text = "$earned/${badges.size}",
            style = MaterialTheme.typography.labelMedium,
            color = SaveDexColors.Ink,
            maxLines = 1,
        )
    }
}

/** The badges, unfolding from the tab with a spring. Earned ones in colour, missing ones dark silhouettes. */
@Composable
private fun BadgePanel(
    gameId: String,
    gameCode: String?,
    badges: List<Boolean>,
    open: Boolean,
    panel: BadgePanelState,
    modifier: Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val progress = remember { Animatable(if (open) 1f else 0f) }
    LaunchedEffect(open) {
        val target = if (open) 1f else 0f
        if (reduceMotion) {
            progress.snapTo(target)
        } else {
            progress.animateTo(target, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val visible by remember { derivedStateOf { progress.value > 0.01f } }
    if (!visible && !open) return

    val earned = badges.count { it }
    BoxWithConstraints(
        modifier = modifier
            .padding(start = CardInset, end = CardInset, bottom = CardInset + PillHeight + 6.dp)
            .fillMaxWidth()
            .graphicsLayer {
                val p = progress.value
                val scale = 0.25f + 0.75f * p
                scaleX = scale
                scaleY = scale
                alpha = p.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.12f, 1f)
            }
            .pointerInput(gameId) { detectTapGestures { panel.close() } }
            .glass(cornerRadius = 22.dp, tint = GlassTint.Thick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        val gap = 4.dp
        val gem = ((maxWidth - gap * 7) / 8).coerceIn(12.dp, if (hasStamps(gameCode)) 40.dp else 28.dp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (hasStamps(gameCode)) tr("Sellos") else tr("Medallas"),
                    style = MaterialTheme.typography.labelMedium,
                    color = SaveDexColors.Ink,
                )
                Text(
                    text = "$earned/${badges.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = SaveDexColors.Ink,
                )
            }
            BadgeGrid(gameCode, badges, gem, gap = gap)
        }
    }
}

@Composable
private fun EmptyLibrary(vm: AppViewModel, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        SdPanel(Modifier.widthIn(max = 460.dp).fillMaxWidth().staggerIn(0)) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HexNest(Modifier.size(width = 132.dp, height = 84.dp))
                Text(
                    text = tr("Tu biblioteca está vacía"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = tr("Añade tus partidas de emulador para ver tus cajas, guardar versiones y llevar Pokémon al banco."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                )
                SdButton(
                    text = tr("Añadir mis partidas"),
                    onClick = { vm.navigateTo(AppRoute.AddGame) },
                    icon = SdIcon.Add,
                    modifier = Modifier.focusRequester(focus),
                )
            }
        }
    }
}

/** Three small hexagons, waiting to be filled. */
@Composable
private fun HexNest(modifier: Modifier) {
    Canvas(modifier) {
        val radius = size.height * 0.3f
        val centers = listOf(
            Offset(size.width * 0.22f, size.height * 0.62f),
            Offset(size.width * 0.5f, size.height * 0.36f),
            Offset(size.width * 0.78f, size.height * 0.62f),
        )
        val fills = listOf(SaveDexColors.Mint, SaveDexColors.Lime, SaveDexColors.Gold)
        centers.forEachIndexed { index, center ->
            val path = Path()
            for (i in 0 until 6) {
                val angle = (i * 60.0 - 90.0) * PI / 180.0
                val x = center.x + radius * cos(angle).toFloat()
                val y = center.y + radius * sin(angle).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, fills[index])
            drawPath(path, SaveDexColors.PrimaryDeep, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}
