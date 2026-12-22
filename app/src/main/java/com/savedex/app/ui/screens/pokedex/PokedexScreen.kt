package com.savedex.app.ui.screens.pokedex

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.AppUiState
import com.savedex.app.AppViewModel
import com.savedex.app.DexFilter
import com.savedex.app.PokedexTab
import com.savedex.app.PokedexUiState
import com.savedex.app.display.DisplayLayout
import com.savedex.app.ui.components.ButtonHints
import com.savedex.app.ui.components.GlassDefaults
import com.savedex.app.ui.components.GlassTint
import com.savedex.app.ui.components.SdIcon
import com.savedex.app.ui.components.SdIconButton
import com.savedex.app.ui.components.SdLoading
import com.savedex.app.ui.components.SdPanel
import com.savedex.app.ui.components.SdTabs
import com.savedex.app.ui.components.SdTopBar
import com.savedex.app.ui.components.glass
import com.savedex.app.ui.components.glassCell
import com.savedex.app.ui.components.scrim
import com.savedex.app.ui.components.sdClickable
import com.savedex.app.ui.components.usingGamepad
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.core.domain.DexFlags
import com.savedex.core.domain.DexState
import com.savedex.core.domain.Game
import com.savedex.core.domain.Term
import com.savedex.core.domain.tr

private val CellMinWidth = 96.dp
private val CellHeight = 112.dp
private val SidePanelMinWidth = 700.dp
private val SidePanelWidth = 330.dp
private val TabsWidth = 264.dp

/** Below it the title and the tabs do not fit in one bar. */
private val NarrowWidth = 440.dp
private val BackButtonRoom = 80.dp

/**
 * The Pokédex, drawn over the library. The general one merges every save; "Por juego" lists the saves and opens
 * the regional Pokédex of one. The detail of the species under the cursor lives on the other screen in a dual
 * setup, beside the grid on a wide window, and in a sheet on a narrow one.
 */
@Composable
internal fun PokedexScreen(state: AppUiState, vm: AppViewModel, layout: DisplayLayout, modifier: Modifier = Modifier) {
    val dex = state.pokedex ?: return
    val catalog = rememberPokedexCatalog()
    val combined = remember(state.games, state.gameSummaries) { combinedFlags(state.games, state.gameSummaries) }

    BoxWithConstraints(modifier.padding(8.dp)) {
        val sideBySide = !layout.dual && maxWidth >= SidePanelMinWidth
        val sheet = !layout.dual && !sideBySide
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val game = dex.gameId?.let { id -> state.games.firstOrNull { it.id == id } }
                // On a phone the tabs take the title's place.
                val narrow = this@BoxWithConstraints.maxWidth < NarrowWidth
                SdTopBar(title = game?.title ?: if (narrow) "" else "Pokédex", onBack = { vm.navigateBack() }) {
                    if (game == null) {
                        SdTabs(
                            options = PokedexTab.entries.map { it.label },
                            selected = dex.tab.ordinal,
                            onSelect = { vm.setPokedexTab(PokedexTab.entries[it]) },
                            modifier = Modifier.width(if (narrow) this@BoxWithConstraints.maxWidth - BackButtonRoom else TabsWidth),
                        )
                    }
                }
                val body = Modifier.fillMaxWidth().weight(1f)
                when {
                    catalog == null -> Box(body, contentAlignment = Alignment.Center) { SdLoading(text = tr("Abriendo la Pokédex…")) }
                    game != null -> GameDex(state, vm, dex, game, catalog, sheet, body)
                    dex.tab == PokedexTab.GENERAL -> {
                        val cells = remember(catalog) { nationalCells(catalog.species.size) }
                        DexView(
                            cells = cells, flags = combined, catalog = catalog, dex = dex, vm = vm,
                            sheet = sheet, regionalTabs = emptyList(), modifier = body, hints = state.tutorial == null,
                        )
                    }
                    else -> GamePicker(state, vm, catalog, body)
                }
            }
            if (sideBySide && catalog != null) {
                SpeciesDetail(
                    species = dex.focusedSpecies,
                    catalog = catalog,
                    combined = combined,
                    games = state.games,
                    summaries = state.gameSummaries,
                    modifier = Modifier.width(SidePanelWidth).fillMaxHeight(),
                )
            }
        }
        if (sheet && dex.detailOpen && catalog != null) {
            DetailSheet(state, vm, catalog, combined, dex)
        }
    }
}

/** What the top screen of a dual setup shows while the Pokédex is open. */
@Composable
internal fun PokedexStage(state: AppUiState, modifier: Modifier = Modifier) {
    val dex = state.pokedex ?: return
    val catalog = rememberPokedexCatalog()
    val combined = remember(state.games, state.gameSummaries) { combinedFlags(state.games, state.gameSummaries) }
    Box(modifier.safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.Center) {
        if (catalog == null) {
            SdLoading(text = tr("Abriendo la Pokédex…"))
        } else {
            SpeciesDetail(
                species = dex.focusedSpecies,
                catalog = catalog,
                combined = combined,
                games = state.games,
                summaries = state.gameSummaries,
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth().fillMaxHeight(),
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DetailSheet(
    state: AppUiState,
    vm: AppViewModel,
    catalog: PokedexCatalog,
    combined: DexFlags,
    dex: PokedexUiState,
) {
    val close = remember { FocusRequester() }
    LaunchedEffect(usingGamepad()) { runCatching { close.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .scrim(SaveDexColors.ShadowTint.copy(alpha = 0.62f))
                .pointerInput(Unit) { detectTapGestures { vm.closePokedexDetail() } },
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .pointerInput(Unit) { detectTapGestures() }
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SdIconButton(
                icon = SdIcon.Close,
                contentDescription = tr("Cerrar ficha"),
                onClick = vm::closePokedexDetail,
                modifier = Modifier.align(Alignment.End).focusRequester(close),
            )
            SpeciesDetail(
                species = dex.focusedSpecies,
                catalog = catalog,
                combined = combined,
                games = state.games,
                summaries = state.gameSummaries,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

/** One game's regional Pokédex, with a switch between its regional lists when it has several. */
@Composable
private fun GameDex(
    state: AppUiState,
    vm: AppViewModel,
    dex: PokedexUiState,
    game: Game,
    catalog: PokedexCatalog,
    sheet: Boolean,
    modifier: Modifier,
) {
    val contents = state.gameSummaries[game.id]?.contents
    val flags = remember(contents?.dex) { DexFlags(contents?.dex.orEmpty()) }
    val regionals = remember(contents?.gameCode, catalog) {
        catalog.regional(GameDexes.keysFor(contents?.gameCode ?: ""))
    }
    val index = dex.regionalIndex.coerceIn(0, (regionals.size - 1).coerceAtLeast(0))
    val cells = remember(regionals, index, flags.size, catalog) {
        regionals.getOrNull(index)?.let(::regionalCells) ?: cellsOfSave(flags, catalog)
    }
    val tabs = if (regionals.size > 1) regionals.map { tr(it.title) } else emptyList()
    DexView(
        cells = cells, flags = flags, catalog = catalog, dex = dex.copy(regionalIndex = index), vm = vm,
        sheet = sheet, regionalTabs = tabs, modifier = modifier, hints = state.tutorial == null,
        scopeKey = game.id + index,
    )
}

/** Header with totals and filters over a grid of [cells]. */
@Composable
private fun DexView(
    cells: List<DexCell>,
    flags: DexFlags,
    catalog: PokedexCatalog,
    dex: PokedexUiState,
    vm: AppViewModel,
    sheet: Boolean,
    regionalTabs: List<String>,
    modifier: Modifier,
    hints: Boolean,
    scopeKey: String = "general",
) {
    val progress = remember(cells, flags) { progressOf(cells, flags) }
    val shown = remember(cells, flags, dex.filter) { filterCells(cells, flags, dex.filter) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (regionalTabs.isNotEmpty()) {
            SdTabs(options = regionalTabs, selected = dex.regionalIndex, onSelect = vm::setRegionalDex)
        }
        SdPanel(Modifier.fillMaxWidth()) {
            Text(
                text = progressText(progress),
                style = MaterialTheme.typography.titleSmall,
                color = SaveDexColors.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            DexBar(progress)
        }
        SdTabs(
            options = DexFilter.entries.map { it.label },
            selected = dex.filter.ordinal,
            onSelect = { vm.setPokedexFilter(DexFilter.entries[it]) },
        )
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (shown.isEmpty()) {
                Text(
                    text = if (cells.isEmpty()) tr("Esta partida aún no tiene Pokédex.") else tr("Ningún Pokémon cumple este filtro."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaveDexColors.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .glass(cornerRadius = GlassDefaults.CardCorner, tint = GlassTint.Regular)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                )
            } else {
                DexGrid(shown, flags, catalog, dex, vm, sheet, scopeKey)
            }
        }
        if (hints) {
            ButtonHints(
                *listOfNotNull(
                    ("A" to tr("Ficha")).takeIf { sheet },
                    "L R" to tr("Página"),
                    "Y" to tr("Filtro"),
                    ("X" to tr("Por juego")).takeIf { dex.gameId == null },
                ).toTypedArray(),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun DexGrid(
    cells: List<DexCell>,
    flags: DexFlags,
    catalog: PokedexCatalog,
    dex: PokedexUiState,
    vm: AppViewModel,
    sheet: Boolean,
    scopeKey: String,
) {
    val cursor = remember(cells, dex.focusedSpecies) {
        cells.indexOfFirst { it.species == dex.focusedSpecies }.coerceAtLeast(0)
    }
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = cursor)
    val target = remember { FocusRequester() }
    val focusedSpecies = rememberUpdatedState(dex.focusedSpecies)

    // The cursor moves by itself after a page jump or a new filter, and once when the grid opens (no jump then).
    val openedAt = remember(scopeKey) { dex.moveSeq }
    LaunchedEffect(dex.moveSeq, scopeKey) {
        val opening = dex.moveSeq == openedAt
        moveCursor(gridState, cells, cursor, if (opening) 0 else dex.jumpPages, opening || dex.refocus, vm, target)
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(CellMinWidth),
        state = gridState,
        contentPadding = PaddingValues(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxSize()
            .glass(cornerRadius = 20.dp, tint = GlassTint.Clear)
            .padding(2.dp),
    ) {
        items(cells, key = { it.species }) { cell ->
            val entry = catalog.species(cell.species)
            val cellState = flags[cell.species]
            // Only the cells that gain or lose the cursor recompose when it moves, not every visible one.
            val focused by remember(cell.species) { derivedStateOf { focusedSpecies.value == cell.species } }
            DexCellView(
                number = cell.number,
                species = cell.species,
                name = entry?.name?.let(Term.SPECIES::of) ?: "???",
                state = cellState,
                modifier = Modifier
                    .then(if (focused) Modifier.focusRequester(target) else Modifier)
                    .onFocusChanged { if (it.hasFocus) vm.pokedexFocus(cell.species) }
                    .fillMaxWidth()
                    .height(CellHeight)
                    .glassCell(selected = focused && cellState != DexState.UNKNOWN)
                    .sdClickable(focusCorner = GlassDefaults.CellCorner) { vm.pokedexSelect(cell.species, openSheet = sheet) },
            )
        }
    }
}

private suspend fun moveCursor(
    grid: LazyGridState,
    cells: List<DexCell>,
    cursor: Int,
    pages: Int,
    refocus: Boolean,
    vm: AppViewModel,
    target: FocusRequester,
) {
    if (cells.isEmpty()) return
    val onScreen = grid.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
    val index = pagedIndex(cursor, pages, onScreen, cells.size)
    vm.pokedexFocus(cells[index].species)
    grid.scrollToItem(index)
    // Two frames: the new cursor cell must be composed and hold the requester before it can take focus.
    withFrameNanos { }
    withFrameNanos { }
    if (refocus) runCatching { target.requestFocus() }
}
