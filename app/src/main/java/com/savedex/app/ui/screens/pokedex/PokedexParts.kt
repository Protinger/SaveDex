package com.savedex.app.ui.screens.pokedex

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savedex.app.sprites.PokemonSprite
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.TypeChip
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.GameSummary
import com.savedex.core.domain.DexFlags
import com.savedex.core.domain.DexState
import com.savedex.core.domain.Game
import com.savedex.core.domain.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The bundled Pokédex facts, read once off the main thread; null while loading (or if the assets are damaged). */
@Composable
internal fun rememberPokedexCatalog(): PokedexCatalog? {
    val context = LocalContext.current
    val catalog by produceState<PokedexCatalog?>(null, context) {
        value = withContext(Dispatchers.IO) { runCatching { PokedexCatalog.get(context) }.getOrNull() }
    }
    return catalog
}

internal fun dexNumberLabel(number: Int): String = "#" + number.toString().padStart(3, '0')

/** Tints whatever it draws to a flat dark shape: a species not registered yet. */
internal fun Modifier.silhouette(): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
    colorFilter = ColorFilter.tint(SaveDexColors.Ink, BlendMode.SrcIn)
    alpha = 0.78f
}

/** The species sprite in its three tiers: caught, seen only (faded) and unknown (silhouette). */
@Composable
internal fun SpeciesSprite(species: Int, state: DexState, modifier: Modifier = Modifier) {
    val tier = when (state) {
        DexState.CAUGHT -> Modifier
        DexState.SEEN -> Modifier.alpha(0.5f)
        DexState.UNKNOWN -> Modifier.silhouette()
    }
    Box(modifier.then(tier)) {
        PokemonSprite(species = species, form = 0, shiny = false, female = false, modifier = Modifier.fillMaxSize())
    }
}

/** A small Poké Ball, the mark for a caught species. */
@Composable
internal fun PokeBallMark(modifier: Modifier = Modifier) {
    Canvas(modifier.semantics { contentDescription = tr("Capturado") }) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val stroke = (radius * 0.16f).coerceAtLeast(1f)
        val box = Size(radius * 2f, radius * 2f)
        val topLeft = Offset(center.x - radius, center.y - radius)
        drawArc(SaveDexColors.Coral, 180f, 180f, useCenter = true, topLeft = topLeft, size = box)
        drawArc(Color.White, 0f, 180f, useCenter = true, topLeft = topLeft, size = box)
        drawLine(SaveDexColors.Ink, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), stroke)
        drawCircle(SaveDexColors.Ink, radius, center, style = Stroke(stroke))
        drawCircle(Color.White, radius * 0.3f, center)
        drawCircle(SaveDexColors.Ink, radius * 0.3f, center, style = Stroke(stroke))
    }
}

/** A thin bar with the species seen behind the species caught. */
@Composable
internal fun DexBar(progress: DexProgress, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(SaveDexColors.Ink.copy(alpha = 0.18f)),
    ) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(progress.seenFraction.coerceIn(0f, 1f))
                .background(SaveDexColors.Mint.copy(alpha = 0.65f)),
        )
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(progress.caughtFraction.coerceIn(0f, 1f))
                .background(SaveDexColors.Primary),
        )
    }
}

internal fun progressText(progress: DexProgress): String =
    tr("Vistos {0}/{1} · Capturados {2}/{1} · {3}%", progress.seen, progress.total, progress.caught, progress.caughtPercent)

/** One species of a grid. Cheap on purpose: a few boxes and two lines of text. */
@Composable
internal fun DexCellView(
    number: Int,
    species: Int,
    name: String,
    state: DexState,
    modifier: Modifier = Modifier,
) {
    val label = if (state == DexState.UNKNOWN) "???" else name
    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "${dexNumberLabel(number)} $label, " + when (state) {
                    DexState.CAUGHT -> "capturado"
                    DexState.SEEN -> "visto"
                    DexState.UNKNOWN -> tr("sin registrar")
                }
            },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SpeciesSprite(species, state, Modifier.size(64.dp))
            Text(
                text = dexNumberLabel(number),
                style = MaterialTheme.typography.labelSmall,
                color = SaveDexColors.Ink,
                maxLines = 1,
            )
            // Long names shrink to fit the cell instead of being cut ("Crabominable" is 12 letters).
            val nameStyle = MaterialTheme.typography.labelSmall
            Text(
                text = label,
                style = nameStyle.copy(fontSize = nameStyle.fontSize * (8.5f / label.length).coerceIn(0.62f, 1f)),
                color = SaveDexColors.Ink.copy(alpha = if (state == DexState.SEEN) 0.72f else 1f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state == DexState.CAUGHT) {
            PokeBallMark(Modifier.align(Alignment.TopEnd).padding(5.dp).size(14.dp))
        }
    }
}

/**
 * What the saves say about one species: sprite, number, name, types and where it is registered.
 * Used by the side panel, the sheet and the top screen of a dual setup.
 */
@Composable
internal fun SpeciesDetail(
    species: Int,
    catalog: PokedexCatalog,
    combined: DexFlags,
    games: List<Game>,
    summaries: Map<String, GameSummary>,
    modifier: Modifier = Modifier,
) {
    val entry = catalog.species(species)
    val state = combined[species]
    val registrations = remember(species, games, summaries) { registrationsOf(species, games, summaries) }

    SdPanel(modifier) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SpeciesSprite(species, state, Modifier.size(160.dp))
            Text(
                text = dexNumberLabel(species),
                style = MaterialTheme.typography.titleSmall,
                color = SaveDexColors.Ink,
            )
            Text(
                text = displayName(entry, state),
                style = MaterialTheme.typography.headlineSmall,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
            )
            if (state != DexState.UNKNOWN && entry != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { entry.types.forEach { TypeChip(it) } }
            }
            Text(
                text = when (state) {
                    DexState.CAUGHT -> tr("Capturado")
                    DexState.SEEN -> tr("Visto, aún sin capturar")
                    DexState.UNKNOWN -> tr("Aún no lo has visto en ninguna partida.")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = SaveDexColors.Ink,
                textAlign = TextAlign.Center,
            )
            if (registrations.isNotEmpty()) {
                Text(
                    text = tr("Registrado en"),
                    style = MaterialTheme.typography.titleSmall,
                    color = SaveDexColors.Ink,
                    modifier = Modifier.fillMaxWidth(),
                )
                registrations.forEach { RegistrationRow(it) }
            }
        }
    }
}

@Composable
private fun RegistrationRow(registration: DexRegistration) {
    Row(
        modifier = Modifier.fillMaxWidth().glass(cornerRadius = 16.dp, tint = GlassTint.Regular).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (registration.state == DexState.CAUGHT) {
            PokeBallMark(Modifier.size(16.dp))
        } else {
            Box(Modifier.size(16.dp).alpha(0.5f).background(SaveDexColors.Ink, CircleShape).padding(5.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = registration.game.title,
                style = MaterialTheme.typography.labelLarge,
                color = SaveDexColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    registration.trainer.takeIf { it.isNotBlank() },
                    if (registration.state == DexState.CAUGHT) tr("Capturado") else tr("Solo visto"),
                    registration.partyCount.takeIf { it > 0 }?.let { tr("en el equipo: {0}", it) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
