package com.savedex.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savedex.app.AppRoute
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.SelectedPokemon
import com.savedex.app.i18n.gameTitle
import com.savedex.app.slotContents
import com.savedex.app.display.DisplayLayout
import com.savedex.app.sprites.TrainerWalker
import com.savedex.app.sprites.hasStamps
import com.savedex.app.ui.background.PlaceBackdrop
import com.savedex.app.ui.components.GlassDefaults
import com.savedex.app.ui.components.GlassRoot
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.SdLoading
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.sprites.BattleCreatureSprite
import com.savedex.app.ui.theme.rememberAmbientSeconds
import com.savedex.core.domain.Game
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.Term
import com.savedex.core.domain.slotLabel
import com.savedex.core.domain.tr
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

/** What the cinematic title card shows. */
private class Showcase(
    val key: String,
    val title: String,
    val subtitle: String,
    val contents: SaveContents?,
)

/** The top display in dual mode: a showcase for whatever the other screen is doing. */
@Composable
internal fun StagePane(
    state: AppUiState,
    vm: AppViewModel,
    layout: DisplayLayout,
    modifier: Modifier = Modifier,
) {
    val selected = state.selectedPokemon
    val route = state.currentRoute

    fun showcaseOf(game: Game, contents: SaveContents?) = Showcase(
        key = game.id,
        title = game.title,
        subtitle = tr("Gen. {0} · {1}", game.generation, game.sourceEmulator.displayName),
        contents = contents,
    )

    // The slot the other screen points at (play picker or Partidas tab) takes over the stage.
    val picker = state.playPicker
    val previewSlot = when {
        picker != null -> picker.focusedSlot
        route is AppRoute.GameDetail && state.gameScreen.tab == com.savedex.app.GameTab.SLOTS ->
            state.gameScreen.slots.firstOrNull { it.id == state.gameScreen.focusedSlotId }
                ?: state.gameScreen.slots.firstOrNull { it.isActive }
        else -> null
    }
    val previewGame = state.games.firstOrNull {
        it.id == (previewSlot?.gameId ?: picker?.gameId ?: (route as? AppRoute.GameDetail)?.gameId)
    }
    val previewPreview = previewSlot?.let { state.slotPreviews[it.id] }
    val previewContents = previewSlot?.let { state.slotContents(it) }
    val newGameMessage: Pair<String, String>? = when {
        picker != null && previewSlot == null ->
            tr("Nueva partida") to tr("Elige este perfil para empezar una partida desde cero en {0}.", previewGame?.title.orEmpty())
        previewSlot != null && previewPreview?.isNewGame == true ->
            tr("Nueva partida") to tr("\"{0}\": guarda en el juego para empezar.", slotLabel(previewSlot.name))
        previewSlot == null && route == AppRoute.Home &&
            state.highlightedGameId != null && state.highlightedGameId in state.newGameIds ->
            tr("Nueva partida") to tr("Guarda en el juego para empezar.")
        previewSlot != null && previewContents == null ->
            slotLabel(previewSlot.name) to if (previewPreview == null) tr("Leyendo la partida…") else tr("No se pudo leer esta copia.")
        else -> null
    }

    val showcase: Showcase? = when {
        newGameMessage != null -> null
        previewSlot != null && previewGame != null && previewContents != null -> Showcase(
            key = "slot:${previewSlot.id}:${previewPreview?.versionHash}:${previewContents.playTime}",
            title = previewGame.title,
            subtitle = listOfNotNull(
                slotLabel(previewSlot.name),
                previewPreview?.savedAtMillis?.let { tr("guardada el {0}", formatDateTime(it)) },
            ).joinToString(" · "),
            contents = previewContents,
        )
        else -> showcaseForRoute(state, route, selected, ::showcaseOf)
    }

    Box(modifier) {
        if (showcase != null) {
            key(showcase.key) { GameShowcase(showcase, guided = state.tutorial != null) }
        } else if (newGameMessage != null) {
            Box(
                Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
                contentAlignment = Alignment.Center,
            ) { MessageShowcase(newGameMessage.first, newGameMessage.second) }
        } else {
            StageFallback(state, vm, layout, route, selected)
        }
    }
}

private fun showcaseForRoute(
    state: AppUiState,
    route: AppRoute,
    selected: SelectedPokemon?,
    showcaseOf: (Game, SaveContents?) -> Showcase,
): Showcase? {
    return when (route) {
        AppRoute.Home -> state.games.firstOrNull { it.id == state.highlightedGameId }
            ?.let { showcaseOf(it, state.gameSummaries[it.id]?.contents) }
        is AppRoute.GameDetail -> if (selected != null) {
            null
        } else {
            state.games.firstOrNull { it.id == route.gameId }
                ?.let { showcaseOf(it, state.gameScreen.contents ?: state.gameSummaries[it.id]?.contents) }
        }
        is AppRoute.Create -> state.games.firstOrNull { it.id == route.gameId }
            ?.let { showcaseOf(it, state.gameSummaries[it.id]?.contents) }
        AppRoute.AddGame -> {
            val addGame = state.addGame
            addGame.detectedSaves.firstOrNull { it.realPath == addGame.highlightedPath }?.takeIf { !addGame.scanning }
                ?.let { save ->
                    Showcase(
                        key = save.realPath,
                        title = gameTitle(save.contents.gameName).ifBlank { save.fileName },
                        subtitle = "${save.emulator.displayName} · ${save.fileName} · ${formatBytes(save.sizeBytes)}",
                        contents = save.contents,
                    )
                }
        }
        else -> null
    }
}

@Composable
private fun StageFallback(
    state: AppUiState,
    vm: AppViewModel,
    layout: DisplayLayout,
    route: AppRoute,
    selected: SelectedPokemon?,
) {
    Box(
        Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (route) {
            AppRoute.Home ->
                MessageShowcase("SaveDex", tr("Tus partidas, sus copias y tus Pokémon, a salvo en tu dispositivo."))
            AppRoute.AddGame -> DetectedShowcase(state)
            is AppRoute.GameDetail -> if (selected != null) {
                PokemonDetail(selected, state, vm, wide = true, modifier = Modifier.fillMaxSize())
            }
            AppRoute.Bank -> {
                if (selected != null) {
                    PokemonDetail(selected, state, vm, wide = true, modifier = Modifier.fillMaxSize())
                } else {
                    val count = state.bank.entries.size
                    MessageShowcase(
                        tr("Banco SaveDex"),
                        when (count) {
                            0 -> tr("Aún no hay Pokémon guardados. Envía alguno desde una de tus partidas.")
                            1 -> tr("1 Pokémon guardado a buen recaudo.")
                            else -> tr("{0} Pokémon guardados a buen recaudo.", count)
                        },
                    )
                }
            }
            AppRoute.Transfer -> TransferShowcase(state)
            is AppRoute.Create -> Unit
            AppRoute.Settings -> DisplaysShowcase(layout)
        }
    }
}

/** Entrance with a small delay per [index]; static when motion is reduced. */
@Composable
internal fun Modifier.staggerIn(index: Int): Modifier {
    val reduceMotion = LocalReduceMotion.current
    val progress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            delay(index.coerceIn(0, 8) * 45L)
            progress.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    return this.graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 28.dp.toPx()
    }
}

/** Radians advancing forever, or a fixed 0 when motion is reduced. */
@Composable
private fun rememberFloatPhase(): State<Float> {
    if (LocalReduceMotion.current) return remember { mutableFloatStateOf(0f) }
    val seconds = rememberAmbientSeconds()
    return remember { derivedStateOf { (2 * PI).toFloat() * (seconds.floatValue % 3.6f) / 3.6f } }
}

@Composable
internal fun MessageShowcase(title: String, body: String, modifier: Modifier = Modifier) {
    SdPanel(modifier.widthIn(max = 460.dp).fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * A cinematic title card: the place fills the screen, the player walks on it, and a few glass plates carry the
 * title, the trainer card, the badges and the party.
 */
@Composable
private fun GameShowcase(showcase: Showcase, guided: Boolean) {
    val contents = showcase.contents
    val place = contents?.place
    GlassRoot(
        background = {
            PlaceBackdrop(gameCode = contents?.gameCode, place = place, fallbackSeed = showcase.title, coversWindow = !guided)
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            if (contents != null) {
                TrainerWalker(
                    gameVersion = contents.gameCode,
                    generation = contents.generation,
                    gender = contents.trainerGender,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 40.dp)
                        .size(width = 160.dp, height = 210.dp),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .widthIn(max = 400.dp)
                    .glass(cornerRadius = GlassDefaults.PanelCorner, tint = GlassTint.Regular)
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = showcase.title,
                    style = MaterialTheme.typography.displaySmall,
                    color = SaveDexColors.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (place != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SdIconImage(SdIcon.Pin, Modifier.size(18.dp), tint = SaveDexColors.Ink)
                        Text(
                            text = Term.PLACE.of(place.name),
                            style = MaterialTheme.typography.titleMedium,
                            color = SaveDexColors.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = showcase.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SaveDexColors.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (contents == null) {
                    Text(
                        text = tr("Ábrela para leer los datos del entrenador y del equipo."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SaveDexColors.Ink,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            if (contents != null) {
                TrainerCard(
                    contents = contents,
                    modifier = Modifier.align(Alignment.TopEnd).width(310.dp),
                )
                if (contents.party.isNotEmpty()) {
                    FloatingParty(
                        party = contents.party,
                        gameCode = contents.gameCode,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrainerCard(contents: SaveContents, modifier: Modifier = Modifier) {
    SdPanel(modifier) {
        TrainerFacts(contents)
        val stars = contents.stars
        if (stars != null) {
            PixelStars(stars, contents.maxStars ?: 5, Modifier.padding(top = 10.dp))
        }
        if (contents.badges.isNotEmpty()) {
            val stamps = hasStamps(contents.gameCode)
            BadgeGrid(
                contents.gameCode,
                contents.badges,
                gem = if (stamps) 38.dp else 24.dp,
                modifier = Modifier.padding(top = 12.dp),
                perRow = if (stamps) 5 else 8,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainerFacts(contents: SaveContents) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 2,
    ) {
        val width = Modifier.weight(1f)
        Fact(tr("Entrenador"), contents.trainerName.ifBlank { "—" }, width)
        Fact(tr("ID"), contents.trainerId.ifBlank { "—" }, width)
        Fact(tr("Tiempo"), contents.playTime.ifBlank { "—" }, width)
        Fact(tr("Dinero"), "%,d".format(contents.money), width, unit = { PokeDollar() })
        Fact(tr("Vistos"), contents.seenCount.toString(), width)
        Fact(tr("Capturados"), contents.caughtCount.toString(), width)
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier = Modifier, unit: (@Composable () -> Unit)? = null) {
    Column(modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = SaveDexColors.Ink,
            maxLines = 1,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            unit?.invoke()
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The party on a slim glass strip, each creature gently bobbing. */
@Composable
private fun FloatingParty(party: List<PokemonInfo>, gameCode: String, modifier: Modifier = Modifier) {
    val phase = rememberFloatPhase()
    Row(
        modifier = modifier
            .glass(cornerRadius = GlassDefaults.PanelCorner, tint = GlassTint.Regular)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        party.forEachIndexed { index, info ->
            FloatingMember(info, index, phase, gameCode)
        }
    }
}

@Composable
private fun FloatingMember(info: PokemonInfo, index: Int, phase: State<Float>, gameCode: String) {
    Column(
        modifier = Modifier.width(88.dp).staggerIn(index),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The top screen is the big picture, so it shows the game's battle sprite (HOME from Gen 6 on).
        BattleCreatureSprite(
            info = info,
            gameCode = gameCode,
            modifier = Modifier
                .size(88.dp)
                .graphicsLayer { translationY = sin(phase.value + index * 0.9f) * 4.dp.toPx() },
            contentDescription = info.displayName(),
        )
        Text(
            text = if (info.egg) tr("Huevo") else tr("Nv. {0}", info.level),
            style = MaterialTheme.typography.labelMedium,
            color = SaveDexColors.Ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun DetectedShowcase(state: AppUiState) {
    if (state.addGame.scanning) {
        SdLoading(text = tr("Buscando partidas…"))
    } else {
        MessageShowcase(
            tr("Añadir partidas"),
            tr("SaveDex busca los guardados que tus emuladores escriben en el dispositivo. Nada sale de él."),
        )
    }
}

@Composable
private fun TransferShowcase(state: AppUiState) {
    val transfer = state.transfer ?: return
    val from = state.games.firstOrNull { it.id == transfer.fromGameId }
    val to = state.games.firstOrNull { it.id == transfer.toGameId }
    val phase = rememberFloatPhase()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BattleCreatureSprite(
            info = transfer.info,
            gameCode = state.gameCodeOf(transfer.fromGameId),
            modifier = Modifier
                .size(200.dp)
                .graphicsLayer { translationY = sin(phase.value) * 8.dp.toPx() },
            contentDescription = transfer.info.displayName(),
        )
        SdPanel(Modifier.widthIn(max = 620.dp).fillMaxWidth()) {
            Text(
                text = transfer.info.displayName(),
                style = MaterialTheme.typography.displaySmall,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = from?.title.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                SdIconImage(SdIcon.Right, Modifier.size(28.dp), tint = SaveDexColors.Primary)
                Text(
                    text = to?.title ?: tr("Elige destino"),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DisplaysShowcase(layout: DisplayLayout) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreenGlyph(tr("Escaparate"), 180.dp, 102.dp, active = true)
            ScreenGlyph(tr("Controles"), 130.dp, 112.dp, active = layout.dual)
        }
        MessageShowcase(
            title = if (layout.secondaryAvailable) tr("Dos pantallas detectadas") else tr("Una pantalla detectada"),
            body = tr("Cruceta para moverte · A elegir · B atrás · Y opciones · Select medallas. X juega en la biblioteca y coge o suelta en las cajas; L y R cambian de caja."),
        )
    }
}

@Composable
private fun ScreenGlyph(label: String, width: Dp, height: Dp, active: Boolean) {
    Box(
        modifier = Modifier
            .size(width, height)
            .glass(cornerRadius = 20.dp, tint = if (active) GlassTint.Thick else GlassTint.Clear),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.titleMedium, color = SaveDexColors.Ink)
    }
}
