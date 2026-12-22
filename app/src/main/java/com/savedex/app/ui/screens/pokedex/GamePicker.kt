package com.savedex.app.ui.screens.pokedex

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.ui.components.GlassDefaults
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.components.usingGamepad
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.DexFlags
import com.savedex.core.domain.Game
import com.savedex.core.domain.tr

private val CardMinWidth = 260.dp

/** One card per save in the library; choosing one opens that game's Pokédex. */
@Composable
internal fun GamePicker(state: AppUiState, vm: AppViewModel, catalog: PokedexCatalog, modifier: Modifier) {
    if (state.library.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                text = tr("Añade una partida para ver su Pokédex."),
                style = MaterialTheme.typography.bodyMedium,
                color = SaveDexColors.Ink,
                modifier = Modifier.glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Regular).padding(18.dp),
            )
        }
        return
    }
    val first = remember { FocusRequester() }
    val gamepad = usingGamepad()
    LaunchedEffect(gamepad) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(CardMinWidth),
        state = rememberLazyGridState(),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        items(state.library, key = { it.id }) { game ->
            GameDexCard(
                game = game,
                summary = state.gameSummaries[game.id],
                catalog = catalog,
                onOpen = { vm.openGameDex(game.id) },
                modifier = if (game.id == state.library.first().id) Modifier.focusRequester(first) else Modifier,
            )
        }
    }
}

@Composable
private fun GameDexCard(
    game: Game,
    summary: com.savedex.app.GameSummary?,
    catalog: PokedexCatalog,
    onOpen: () -> Unit,
    modifier: Modifier,
) {
    val contents = summary?.contents
    val ready = !contents?.dex.isNullOrEmpty()
    val progress = remember(contents?.dex, contents?.gameCode) {
        val flags = DexFlags(contents?.dex.orEmpty())
        val cells = catalog.regional(GameDexes.keysFor(contents?.gameCode.orEmpty())).firstOrNull()
            ?.let(::regionalCells) ?: cellsOfSave(flags, catalog)
        progressOf(cells, flags)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .sdClickable(enabled = ready, focusCorner = GlassDefaults.CardCorner, onClick = onOpen)
            .glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Regular)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = game.title,
            style = MaterialTheme.typography.titleMedium,
            color = SaveDexColors.Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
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
        Spacer(Modifier.height(4.dp))
        if (ready) {
            Text(
                text = progressText(progress),
                style = MaterialTheme.typography.labelMedium,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            DexBar(progress)
        } else {
            Text(
                text = tr("Leyendo su Pokédex…"),
                style = MaterialTheme.typography.labelMedium,
                color = SaveDexColors.Ink,
            )
        }
    }
}
