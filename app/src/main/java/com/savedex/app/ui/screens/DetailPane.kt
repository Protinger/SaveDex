package com.savedex.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.SelectedPokemon
import com.savedex.app.sprites.BattleCreatureSprite
import com.savedex.app.sprites.GameGroup
import com.savedex.app.advanced.AdvancedViewModel
import com.savedex.app.ui.components.GlassDefaults
import com.savedex.app.ui.components.MoveChip
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconImage
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.StatBar
import com.savedex.app.ui.components.TypeChip
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.concentricRadius
import com.savedex.app.ui.theme.pingPong
import com.savedex.app.ui.theme.rememberAmbientSeconds
import com.savedex.core.domain.LegalityReport
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.Term
import com.savedex.core.domain.tr

/**
 * Everything about one creature. [wide] is the top display or a side panel, otherwise the portrait sheet.
 * [vm] is part of the screen contract; the pane only reads.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun PokemonDetail(
    selected: SelectedPokemon,
    state: AppUiState,
    vm: AppViewModel,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val twoColumns = wide && maxWidth >= 520.dp && constraints.hasBoundedHeight
        val scrolls = constraints.hasBoundedHeight

        if (twoColumns) {
            val spriteSize = minOf(maxWidth * 0.34f, maxHeight * 0.48f)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .verticalScroll(rememberScrollState())
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HeroCard(selected, state, spriteSize)
                    SelectedLegality(selected, state)
                }
                Column(
                    modifier = Modifier
                        .weight(0.58f)
                        .verticalScroll(rememberScrollState())
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DetailSections(selected, state, moveColumns = 2)
                }
            }
        } else {
            val spriteSize = minOf(maxWidth * 0.45f, if (wide) 180.dp else 132.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroCard(selected, state, spriteSize)
                SelectedLegality(selected, state)
                DetailSections(selected, state, moveColumns = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCard(selected: SelectedPokemon, state: AppUiState, spriteSize: Dp) {
    val info = selected.info
    SdPanel(Modifier.fillMaxWidth()) {
        Text(
            text = selected.originLabel,
            style = MaterialTheme.typography.labelMedium,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            FloatingSprite(info, spriteSize, state.settings.reduceMotion, battleGameCode(selected, state))
        }
        Row(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = info.displayName(),
                style = MaterialTheme.typography.displaySmall,
                color = SaveDexColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (info.shiny) ShinyMark(Modifier.size(18.dp))
        }
        val species = if (!info.egg && info.nickname.isNotBlank() && !info.nickname.equals(info.speciesName, ignoreCase = true)) {
            "${Term.SPECIES.of(info.speciesName)} · "
        } else {
            ""
        }
        Text(
            text = tr("{0}Nv. {1} · {2} {3}", species, info.level, genderSymbol(info.gender), genderLabel(info.gender)) +
                if (info.shiny) tr(" · Variocolor") else "",
            style = MaterialTheme.typography.bodyMedium,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            info.types.forEach { TypeChip(it) }
        }
    }
}

@Composable
private fun FloatingSprite(info: PokemonInfo, size: Dp, reduceMotion: Boolean, gameCode: String?) {
    val bob: State<Float> = if (reduceMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val seconds = rememberAmbientSeconds()
        remember { derivedStateOf { 2f * pingPong(seconds.floatValue, halfPeriod = 1.7f) - 1f } }
    }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(info.species, info.form, info.shiny, info.egg) {
        if (!reduceMotion) {
            pop.snapTo(0.82f)
            pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            // The shadow moves all the time: apart from the rest of the sheet.
            .graphicsLayer()
            .drawBehind {
                val spread = 1f - 0.08f * (1f - bob.value)
                val width = this.size.width * 0.6f * spread
                drawOval(
                    color = SaveDexColors.ShadowTint.copy(alpha = 0.18f),
                    topLeft = Offset((this.size.width - width) / 2f, this.size.height * 0.86f),
                    size = Size(width, this.size.height * 0.1f),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        BattleCreatureSprite(
            info = info,
            gameCode = gameCode,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = bob.value * 5.dp.toPx()
                    scaleX = pop.value
                    scaleY = pop.value
                },
            contentDescription = info.displayName(),
        )
        if (info.shiny) {
            ShinyMark(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = size * 0.08f, top = size * 0.16f)
                    .size(14.dp)
                    .graphicsLayer { alpha = 0.65f + 0.35f * bob.value },
            )
            ShinyMark(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = size * 0.06f, bottom = size * 0.24f)
                    .size(10.dp)
                    .graphicsLayer { alpha = 0.65f - 0.35f * bob.value },
            )
        }
    }
}

/** Version code of the save the selected creature lives in; null for the bank, which keeps the HOME picture. */
private fun battleGameCode(selected: SelectedPokemon, state: AppUiState): String? {
    val id = selected.sourceGameId ?: return null
    val contents = if (id == state.gameScreen.gameId) state.gameScreen.contents else null
    return (contents ?: state.gameSummaries[id]?.contents)?.gameCode
}

@Composable
private fun SelectedLegality(selected: SelectedPokemon, state: AppUiState) {
    val gameId = selected.sourceGameId
    val slot = selected.slotRef
    if (state.settings.advancedMode && gameId != null && slot != null && gameId == state.gameScreen.gameId) {
        LegalityStatus(gameId, slot, state.gameScreen.contentsRevision)
    }
}

@Composable
private fun DetailSections(selected: SelectedPokemon, state: AppUiState, moveColumns: Int) {
    val info = selected.info
    val gameId = selected.sourceGameId

    DetailCard(tr("Datos")) {
        DetailLine(tr("Naturaleza"), Term.NATURE.of(info.nature))
        DetailLine(tr("Habilidad"), Term.ABILITY.of(info.ability))
        DetailLine(tr("Objeto"), Term.ITEM.of(info.heldItem), emptyText = tr("Ninguno"))
    }

    DetailCard(tr("Movimientos")) {
        val moves = info.moves.filter { it.isNotBlank() }
        val generation = GameGroup.of(battleGameCode(selected, state))?.generation
        if (moves.isEmpty()) {
            Text(tr("Sin movimientos"), style = MaterialTheme.typography.bodyMedium, color = SaveDexColors.Ink)
        }
        moves.chunked(moveColumns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { move ->
                    MoveChip(
                        name = move,
                        generation = generation,
                        maxLines = if (moveColumns > 1) 1 else 2,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 2.dp),
                    )
                }
                if (row.size < moveColumns) Spacer(Modifier.weight(1f))
            }
        }
    }

    DetailCard(tr("Estadísticas")) {
        val highest = maxOf(250, info.stats.maxOrNull() ?: 0)
        StatLabels.forEachIndexed { index, label ->
            StatBar(label, info.stats.getOrElse(index) { 0 }, highest, Modifier.padding(vertical = 2.dp))
        }
    }

    // Generations 1 and 2 use 0–15 genes and 16-bit effort values.
    val bankFormat = selected.bankEntryId?.let { id -> state.bank.entries.firstOrNull { it.id == id }?.format }
    val generation = gameId?.let { state.gameSummaries[it]?.contents?.generation }
    val oldScale = bankFormat == tr("PK1") || bankFormat == tr("PK2") || generation == 1 || generation == 2

    DetailCard(tr("Valores individuales (IV)")) {
        StatLabels.forEachIndexed { index, label ->
            StatBar(label, info.ivs.getOrElse(index) { 0 }, if (oldScale) 15 else 31, Modifier.padding(vertical = 2.dp))
        }
    }

    DetailCard(tr("Puntos de esfuerzo (EV)")) {
        StatLabels.forEachIndexed { index, label ->
            StatBar(label, info.evs.getOrElse(index) { 0 }, if (oldScale) 65535 else 252, Modifier.padding(vertical = 2.dp))
        }
    }

    DetailCard(tr("Entrenador y origen")) {
        DetailLine(tr("Entrenador"), info.originalTrainer)
        DetailLine(tr("ID"), info.trainerId)
        DetailLine(tr("Encontrado en"), Term.PLACE.of(info.metLocation), emptyText = tr("Desconocido"))
        DetailLine(tr("Al nivel"), if (info.metLevel > 0) info.metLevel.toString() else "", emptyText = tr("Desconocido"))
        StatBar(tr("Amistad"), info.friendship, 255, Modifier.padding(top = 6.dp))
    }
}

/** A focusable card, so the d-pad can walk down the pane and scroll it. */
@Composable
private fun DetailCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    var focused by remember { mutableStateOf(false) }
    SdPanel(
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                if (focused) {
                    drawRoundRect(
                        color = SaveDexColors.Gold,
                        cornerRadius = CornerRadius(GlassDefaults.PanelCorner.toPx()),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable(),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = SaveDexColors.Primary,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        content()
    }
}

@Composable
private fun DetailLine(label: String, value: String, emptyText: String = "—") {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = SaveDexColors.Ink,
        )
        Text(
            text = value.ifBlank { emptyText },
            style = MaterialTheme.typography.titleSmall,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Advanced mode only. The result follows the selection by itself; the reasons open on tap. */
@Composable
private fun LegalityStatus(gameId: String, slot: SlotRef, revision: Long) {
    val advanced: AdvancedViewModel = hiltViewModel()
    val auto by advanced.autoCheck.collectAsState()
    val key = advanced.legalityKey(gameId, slot, revision)
    val current = auto.takeIf { it.key == key }
    var expanded by remember(key) { mutableStateOf(false) }
    val report = current?.report

    SdPanel(Modifier.fillMaxWidth()) {
        when {
            report != null -> LegalityStatusRow(report, expanded) { expanded = !expanded }
            current?.failed == true -> Text(
                text = tr("No se pudo comprobar este Pokémon."),
                style = MaterialTheme.typography.bodyMedium,
                color = SaveDexColors.Ink,
            )
            else -> Text(
                text = tr("Comprobando…"),
                style = MaterialTheme.typography.bodyMedium,
                color = SaveDexColors.Ink,
            )
        }
    }
}

@Composable
private fun LegalityStatusRow(report: LegalityReport, expanded: Boolean, onToggle: () -> Unit) {
    val hasReasons = report.issues.isNotEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (hasReasons) Modifier.sdClickable(onClick = onToggle) else Modifier)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LegalityMark(report.verdict, size = 22.dp)
        Text(
            text = report.verdict.label(),
            style = MaterialTheme.typography.titleMedium,
            color = SaveDexColors.Ink,
            modifier = Modifier.weight(1f),
        )
        if (hasReasons) {
            Text(
                text = if (expanded) tr("Ocultar") else if (report.issues.size == 1) tr("1 motivo") else tr("{0} motivos", report.issues.size),
                style = MaterialTheme.typography.labelMedium,
                color = SaveDexColors.Ink,
            )
            SdIconImage(
                SdIcon.Right,
                Modifier.size(18.dp).graphicsLayer { rotationZ = if (expanded) 90f else 0f },
                tint = SaveDexColors.Ink,
            )
        }
    }
    AnimatedVisibility(visible = expanded && hasReasons) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            report.issues.forEach { issue ->
                Text(
                    text = "• $issue",
                    style = MaterialTheme.typography.bodySmall,
                    color = SaveDexColors.Ink,
                )
            }
        }
    }
}

/** Verdict with every reason listed, for the creator's preview. */
@Composable
internal fun LegalityBadge(report: LegalityReport, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LegalityMark(report.verdict, size = 22.dp)
            Text(
                text = report.verdict.label(),
                style = MaterialTheme.typography.titleMedium,
                color = SaveDexColors.Ink,
            )
        }
        report.issues.forEach { issue ->
            Text(
                text = "• $issue",
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
            )
        }
    }
}
