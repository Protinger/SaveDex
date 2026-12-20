package com.savedex.core.domain

import kotlinx.coroutines.flow.Flow

enum class LegalityVerdict { LEGAL, SUSPICIOUS, ILLEGAL }

/** [issues] are PKHeX's own explanations, worst first. */
data class LegalityReport(val verdict: LegalityVerdict, val issues: List<String>)

data class NamedId(val id: Int, val name: String)

/** What a given save's game can hold, for the creation form. */
data class DraftOptions(
    val species: List<NamedId>,
    val natures: List<NamedId>,
    val items: List<NamedId>,
    val moves: List<NamedId>,
    val maxIv: Int,
    val maxEv: Int,
    val maxEvTotal: Int,
)

/** [abilities] and [forms] depend on the species; list positions of forms are PKHeX form indexes. */
data class SpeciesOptions(val abilities: List<NamedId>, val forms: List<String>)

data class PokemonDraft(
    val species: Int,
    val form: Int = 0,
    val nickname: String = "",
    val level: Int = 50,
    val nature: Int = 0,
    val ability: Int = 0,
    val heldItem: Int = 0,
    val moves: List<Int> = emptyList(),
    val ivs: StatLine = listOf(31, 31, 31, 31, 31, 31),
    val evs: StatLine = listOf(0, 0, 0, 0, 0, 0),
    val shiny: Boolean = false,
)

class DraftResult(val pokemon: ExportedPokemon, val report: LegalityReport)

/** Advanced mode only. [save] decides the game, trainer and format. Null means the request was impossible. */
interface AdvancedTools {
    suspend fun options(save: ByteArray): DraftOptions?
    suspend fun speciesOptions(save: ByteArray, species: Int): SpeciesOptions?
    suspend fun check(save: ByteArray, slot: SlotRef): LegalityReport?

    /** Verdict of every creature in [box] ([SlotRef.PARTY] for the party), keyed by slot. Empty slots are absent. */
    suspend fun checkBox(save: ByteArray, box: Int): Map<Int, LegalityVerdict>?

    /** The creature at [slot] as a draft, to start editing it. */
    suspend fun draftOf(save: ByteArray, slot: SlotRef): PokemonDraft?

    /** The creature at [slot] with only what differs between it and [draft] changed; everything else is kept. */
    suspend fun modify(save: ByteArray, slot: SlotRef, draft: PokemonDraft): DraftResult?

    /** Builds the creature exactly as drafted, legal or not. */
    suspend fun build(save: ByteArray, draft: PokemonDraft): DraftResult?

    /** Closest fully legal creature to [draft]; null if PKHeX finds no valid encounter. */
    suspend fun legalize(save: ByteArray, draft: PokemonDraft): DraftResult?
}

/**
 * Last known contents per game id, without boxes. The library screen reads only this, so browsing, backups
 * and slot switching never load the .NET bridge.
 */
interface SaveSummaryStore {
    fun observeAll(): Flow<Map<String, SaveContents>>
    suspend fun put(gameId: String, contents: SaveContents)
}
