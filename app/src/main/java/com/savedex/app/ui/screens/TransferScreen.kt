package com.savedex.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppDialog
import com.savedex.app.AppRoute
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.whereLabel
import com.savedex.app.TransferUiState
import com.savedex.app.audio.Sfx
import com.savedex.app.ui.components.SdButton
import com.savedex.app.ui.components.SdButtonStyle
import com.savedex.app.ui.components.GlassCapsule
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.components.TypeChip
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.components.scrim
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.components.usingGamepad
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.Game
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.slotLabel
import com.savedex.core.domain.tr
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * The view model leaves this screen as soon as a transfer succeeds, so the celebration is noted here
 * while the write runs and played by whichever screen is showing when the success sound is requested.
 */
internal object TransferCelebration {
    data class Done(
        val info: PokemonInfo,
        val destination: String,
        val sfxSeq: Long,
        val copy: Boolean = false,
        /** Version code of the destination save, whose box icon the arriving creature wears. */
        val gameCode: String? = null,
    )

    var pending: Done? = null
}

@Composable
internal fun TransferCelebrationHost(state: AppUiState, active: Boolean) {
    var shown by remember { mutableStateOf<TransferCelebration.Done?>(null) }

    LaunchedEffect(state.sfxEvent, active) {
        val pending = TransferCelebration.pending ?: return@LaunchedEffect
        val (sequence, sfx) = state.sfxEvent ?: return@LaunchedEffect
        if (sequence <= pending.sfxSeq) return@LaunchedEffect
        if (sfx == Sfx.Error) {
            TransferCelebration.pending = null
        } else if (sfx == Sfx.Success && active) {
            TransferCelebration.pending = null
            shown = pending
        }
    }

    shown?.let { done ->
        SuccessOverlay(done, state.settings.reduceMotion, onDone = { shown = null })
    }
}

@Composable
private fun SuccessOverlay(done: TransferCelebration.Done, reduceMotion: Boolean, onDone: () -> Unit) {
    val progress = remember(done) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(done) {
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        delay(1_300L)
        onDone()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .scrim(SaveDexColors.ShadowTint.copy(alpha = 0.5f))
            .pointerInput(done) { detectTapGestures { onDone() } },
        contentAlignment = Alignment.Center,
    ) {
        SdPanel(Modifier.width(300.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(150.dp)
                    .drawBehind {
                        val t = progress.value
                        val center = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(
                            color = SaveDexColors.Lime.copy(alpha = 0.5f),
                            radius = size.minDimension * 0.46f * t,
                            center = center,
                        )
                        drawCircle(
                            color = SaveDexColors.Gold.copy(alpha = 1f - t * 0.6f),
                            radius = size.minDimension * (0.3f + 0.16f * t),
                            center = center,
                            style = Stroke(width = 4.dp.toPx()),
                        )
                        for (i in 0 until 8) {
                            val angle = i * PI / 4.0
                            val distance = size.minDimension * (0.25f + 0.21f * t)
                            drawCircle(
                                color = SaveDexColors.Gold,
                                radius = 4.dp.toPx() * (1.2f - t * 0.5f),
                                center = Offset(
                                    center.x + cos(angle).toFloat() * distance,
                                    center.y + sin(angle).toFloat() * distance,
                                ),
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                CreatureSprite(
                    info = done.info,
                    gameCode = done.gameCode,
                    modifier = Modifier
                        .size(112.dp)
                        .graphicsLayer {
                            val t = progress.value
                            translationX = (t - 1f) * 130.dp.toPx()
                            translationY = -sin(t * PI).toFloat() * 36.dp.toPx()
                            val scale = 0.7f + 0.3f * t
                            scaleX = scale
                            scaleY = scale
                        },
                )
            }
            Text(
                text = if (done.copy) tr("¡Copiado!") else tr("¡Transferido!"),
                style = MaterialTheme.typography.displaySmall,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = if (done.copy) {
                    tr("{0} ya está en {1}. El original sigue en su sitio.", done.info.displayName(), done.destination)
                } else {
                    tr("{0} ya está en {1}", done.info.displayName(), done.destination)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun TransferScreen(state: AppUiState, vm: AppViewModel, modifier: Modifier = Modifier) {
    val transfer = state.transfer
    Box(modifier = modifier.fillMaxSize().padding(8.dp)) {
        if (transfer == null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SdTopBar(title = tr("Transferir"), onBack = { vm.navigateBack() })
                SdPanel(Modifier.fillMaxWidth()) {
                    Text(
                        text = tr("Elige primero un Pokémon en las cajas de un juego."),
                        style = MaterialTheme.typography.bodyLarge,
                        color = SaveDexColors.Ink,
                    )
                }
            }
        } else {
            TransferForm(state, vm, transfer)
        }
        TransferCelebrationHost(state, active = state.currentRoute == AppRoute.Transfer && transfer != null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransferForm(state: AppUiState, vm: AppViewModel, transfer: TransferUiState) {
    val info = transfer.info
    val origin = state.games.firstOrNull { it.id == transfer.fromGameId }
    val copy = transfer.copy
    val destinations = if (copy) state.games else state.games.filter { it.id != transfer.fromGameId }
    val destination = destinations.firstOrNull { it.id == transfer.toGameId }
    val slot = transfer.slots.firstOrNull { it.id == transfer.toSlotId }
    val needsActivation = slot != null && !slot.isActive

    SideEffect {
        if (transfer.busy && destination != null) {
            TransferCelebration.pending =
                TransferCelebration.Done(
                    info, destination.title, state.sfxEvent?.first ?: 0L, transfer.copy, state.gameCodeOf(destination.id),
                )
        }
    }

    var failure by remember(transfer.toGameId, transfer.toSlotId) { mutableStateOf<String?>(null) }
    LaunchedEffect(state.dialog) {
        (state.dialog as? AppDialog.Error)?.let { failure = it.message }
    }

    val firstChoice = remember { FocusRequester() }
    val gamepad = usingGamepad()
    LaunchedEffect(state.dialog == null, gamepad) {
        if (state.dialog == null) {
            withFrameNanos { }
            runCatching { firstChoice.requestFocus() }
        }
    }
    LaunchedEffect(destinations.size, transfer.toGameId) {
        if (transfer.toGameId == null && destinations.size == 1) {
            vm.chooseTransferGame(destinations.first().id)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val roomy = maxWidth >= 520.dp

        @Composable
        fun CreatureCard(cardModifier: Modifier) {
            SdPanel(cardModifier) {
                val where = if (transfer.from.box == SlotRef.PARTY) {
                    tr("Equipo, posición {0}", transfer.from.slot + 1)
                } else {
                    tr("Caja {0}, casilla {1}", transfer.from.box + 1, transfer.from.slot + 1)
                }
                Text(
                    text = if (copy) tr("Se queda en {0}", origin?.title.orEmpty()) else tr("Sale de {0}", origin?.title.orEmpty()),
                    style = MaterialTheme.typography.titleMedium,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = where,
                    style = MaterialTheme.typography.bodySmall,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                CreatureSprite(
                    info = info,
                    gameCode = state.gameCodeOf(transfer.fromGameId),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(if (roomy) 100.dp else 88.dp),
                    contentDescription = info.displayName(),
                )
                Row(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = info.displayName(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = SaveDexColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (info.shiny) ShinyMark(Modifier.size(14.dp))
                }
                Text(
                    text = tr("Nv. {0} · {1}", info.level, genderSymbol(info.gender)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    info.types.forEach { TypeChip(it, compact = true) }
                }
            }
        }

        @Composable
        fun Choices() {
            SectionTitle(if (copy) tr("¿A qué juego se copia?") else tr("¿A qué juego va?"))
            destinations.forEachIndexed { index, game ->
                val chosen = game.id == transfer.toGameId
                val focusHere = chosen || (transfer.toGameId == null && index == 0)
                ChoiceCard(
                    title = game.title,
                    subtitle = destinationSubtitle(state, game),
                    chosen = chosen,
                    onClick = { if (!transfer.busy) vm.chooseTransferGame(game.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (focusHere) Modifier.focusRequester(firstChoice) else Modifier),
                )
            }
            if (destinations.isEmpty()) {
                SectionTitle(if (copy) tr("No hay ninguna partida a la que copiar.") else tr("No hay otra partida a la que enviar. Añade una desde el inicio."))
            }
            // With a single one there is nothing to choose.
            if (destination != null && transfer.slots.size > 1) {
                SectionTitle(tr("¿En cuál de sus partidas?"))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    transfer.slots.forEach { candidate ->
                        ChoiceCard(
                            title = candidate.name,
                            subtitle = if (candidate.isActive) tr("Activa") else tr("Se activará"),
                            chosen = candidate.id == transfer.toSlotId,
                            onClick = { if (!transfer.busy) vm.chooseTransferSlot(candidate.id) },
                            modifier = Modifier.width(160.dp),
                        )
                    }
                }
            }
        }

        val summary = if (destination == null) {
            tr("Elige el juego de destino.")
        } else if (copy) {
            val into = if (slot != null && transfer.slots.size > 1) tr(", en «{0}»", slotLabel(slot.name)) else ""
            val activation = if (needsActivation) tr(" Antes se activará esa partida.") else ""
            tr("Se copiará {0} a {1}{2}. El original se queda en " +
                "{3}.{4} Primero se guarda una copia de seguridad.", info.displayName(), destination.title, into, origin?.title.orEmpty(), activation)
        } else {
            val into = if (slot != null && transfer.slots.size > 1) tr(", en «{0}»", slotLabel(slot.name)) else ""
            val activation = if (needsActivation) tr(" Antes se activará esa partida.") else ""
            tr("{0} saldrá de {1} y llegará a {2}{3}." +
                "{4} Primero se guarda una copia de las dos partidas.", info.displayName(), origin?.title.orEmpty(), destination.title, into, activation)
        }
        // From generation 8 on, real games expect the tracking number only HOME can issue.
        val lacksHomeTracker = destination != null && origin != null &&
            origin.generation < 8 && destination.generation >= 8

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SdTopBar(title = if (copy) tr("Copiar") else tr("Transferir"), onBack = { vm.navigateBack() })

            if (roomy) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.4f)
                            .verticalScroll(rememberScrollState())
                            .padding(4.dp),
                    ) {
                        CreatureCard(Modifier.fillMaxWidth())
                    }
                    Box(
                        modifier = Modifier.size(44.dp).glass(cornerRadius = GlassCapsule, tint = GlassTint.Regular),
                        contentAlignment = Alignment.Center,
                    ) {
                        SdIconImage(SdIcon.Right, Modifier.size(22.dp), tint = SaveDexColors.Ink)
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.6f)
                            .verticalScroll(rememberScrollState())
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Choices()
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CreatureCard(Modifier.fillMaxWidth())
                    Choices()
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .glass(cornerRadius = 28.dp, tint = GlassTint.Regular)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                failure?.let {
                    Text(
                        text = if (copy) tr("No se pudo copiar: {0}", it) else tr("No se pudo transferir: {0}", it),
                        style = MaterialTheme.typography.bodySmall,
                        color = SaveDexColors.DangerDeep,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = SaveDexColors.Ink,
                )
                if (lacksHomeTracker) {
                    Text(
                        text = tr("Ojo: al no pasar por HOME, en {0} saldrá como ilegal " +
                            "en la revisión de legalidad.", destination?.title.orEmpty()),
                        style = MaterialTheme.typography.bodySmall,
                        color = SaveDexColors.DangerDeep,
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SdButton(
                        text = tr("Cancelar"),
                        onClick = { vm.navigateBack() },
                        style = SdButtonStyle.Secondary,
                        enabled = !transfer.busy,
                    )
                    SdButton(
                        text = when {
                            copy && needsActivation -> tr("Activar y copiar")
                            copy -> tr("Copiar")
                            needsActivation -> tr("Activar y transferir")
                            else -> tr("Transferir")
                        },
                        onClick = { vm.confirmTransfer() },
                        enabled = destination != null && !transfer.busy,
                        icon = SdIcon.Swap,
                    )
                }
            }
        }
    }
}

private fun destinationSubtitle(state: AppUiState, game: Game): String {
    val contents = state.gameSummaries[game.id]?.contents
    return if (contents != null && (state.familyOf(game.id)?.members?.size ?: 1) > 1) {
        listOf(contents.trainerName, contents.playTime, game.whereLabel()).filter { it.isNotBlank() }.joinToString(" · ")
    } else if (contents != null) {
        tr("Generación {0} · Entrenador {1}", contents.generation, contents.trainerName)
    } else {
        tr("Generación {0}", game.generation)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = SaveDexColors.Ink,
        modifier = Modifier
            .glass(cornerRadius = 20.dp, tint = GlassTint.Regular)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun ChoiceCard(
    title: String,
    subtitle: String,
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .sdClickable(onClick = onClick)
            .glassCell(cornerRadius = 20.dp, selected = chosen)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (chosen) SdIconImage(SdIcon.Check, Modifier.size(18.dp), tint = SaveDexColors.Ink)
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
