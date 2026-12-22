package com.savedex.app.ui.screens.pokedex

import com.savedex.app.DexFilter
import com.savedex.app.GameSummary
import com.savedex.core.domain.DexFlags
import com.savedex.core.domain.DexState
import com.savedex.core.domain.Game
import com.savedex.core.domain.Term

/** One cell of a Pokédex grid: what the game calls it ([number]) and which species it is. */
data class DexCell(val number: Int, val species: Int)

/** Totals of a Pokédex: [seen] counts every species seen, caught ones included. */
data class DexProgress(val total: Int, val seen: Int, val caught: Int) {
    val seenFraction: Float get() = if (total == 0) 0f else seen.toFloat() / total
    val caughtFraction: Float get() = if (total == 0) 0f else caught.toFloat() / total
    val caughtPercent: Int get() = if (total == 0) 0 else (caught * 100.0 / total).toInt()
}

/** One game or save where a species is registered. */
data class DexRegistration(
    val game: Game,
    val trainer: String,
    val state: DexState,
    val partyCount: Int,
)

/** The flags the game's cached summary holds; none until it has been read by a version that stores them. */
internal fun dexFlagsOf(summary: GameSummary?): DexFlags? =
    summary?.contents?.dex?.takeIf { it.isNotEmpty() }?.let(::DexFlags)

/** Every save merged: a species counts as soon as one of them has it. */
fun combinedFlags(games: List<Game>, summaries: Map<String, GameSummary>): DexFlags =
    DexFlags.merge(games.mapNotNull { dexFlagsOf(summaries[it.id]) })

/** The whole national Pokédex, 1..[speciesCount]. */
fun nationalCells(speciesCount: Int): List<DexCell> = List(speciesCount) { DexCell(it + 1, it + 1) }

fun regionalCells(dex: RegionalDex): List<DexCell> = dex.species.mapIndexed { index, species ->
    DexCell(dex.numberAt(index), species)
}

fun progressOf(cells: List<DexCell>, flags: DexFlags): DexProgress {
    var seen = 0
    var caught = 0
    for (cell in cells) {
        when (flags[cell.species]) {
            DexState.CAUGHT -> {
                seen++
                caught++
            }
            DexState.SEEN -> seen++
            DexState.UNKNOWN -> Unit
        }
    }
    return DexProgress(cells.size, seen, caught)
}

fun DexFilter.accepts(state: DexState): Boolean = when (this) {
    DexFilter.ALL -> true
    DexFilter.CAUGHT -> state == DexState.CAUGHT
    DexFilter.SEEN -> state == DexState.SEEN
    DexFilter.MISSING -> state == DexState.UNKNOWN
}

fun filterCells(cells: List<DexCell>, flags: DexFlags, filter: DexFilter): List<DexCell> =
    if (filter == DexFilter.ALL) cells else cells.filter { filter.accepts(flags[it.species]) }

/** The cells to list for a game that has no regional Pokédex of its own: every species its save can hold. */
fun cellsOfSave(flags: DexFlags, catalog: PokedexCatalog): List<DexCell> =
    nationalCells(flags.size.coerceIn(0, catalog.species.size))

/** Saves where [species] is caught, then those where it was only seen. */
fun registrationsOf(species: Int, games: List<Game>, summaries: Map<String, GameSummary>): List<DexRegistration> =
    games.mapNotNull { game ->
        val contents = summaries[game.id]?.contents ?: return@mapNotNull null
        val state = dexFlagsOf(summaries[game.id])?.get(species) ?: return@mapNotNull null
        if (state == DexState.UNKNOWN) return@mapNotNull null
        DexRegistration(
            game = game,
            trainer = contents.trainerName,
            state = state,
            partyCount = contents.party.count { !it.egg && it.species == species },
        )
    }.sortedByDescending { it.state }.distinctBy { it.game.generation to it.game.title }

/** What a species looks like on screen: three tiers, as in Pokémon HOME. */
fun displayName(entry: SpeciesEntry?, state: DexState): String =
    if (state == DexState.UNKNOWN || entry == null) "???" else Term.SPECIES.of(entry.name)

/** Wraps [index] stepping by [delta] pages of [pageSize] cells, clamped to the list. */
fun pagedIndex(index: Int, delta: Int, pageSize: Int, count: Int): Int =
    if (count == 0) 0 else (index + delta * pageSize.coerceAtLeast(1)).coerceIn(0, count - 1)
