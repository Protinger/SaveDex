package com.savedex.core.domain.usecase

import com.savedex.core.domain.AdvancedTools
import com.savedex.core.domain.DraftOptions
import com.savedex.core.domain.DraftResult
import com.savedex.core.domain.ExportedPokemon
import com.savedex.core.domain.LegalityReport
import com.savedex.core.domain.LegalityVerdict
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.SpeciesOptions

/** Works on [toySave]s: a draft's species is the byte the slot ends up holding. */
class FakeAdvancedTools : AdvancedTools {
    var failModify = false

    override suspend fun options(save: ByteArray): DraftOptions? = null

    override suspend fun speciesOptions(save: ByteArray, species: Int): SpeciesOptions? = null

    override suspend fun check(save: ByteArray, slot: SlotRef): LegalityReport? = null

    override suspend fun checkBox(save: ByteArray, box: Int): Map<Int, LegalityVerdict>? =
        save.boxSlots().withIndex().filter { it.value != 0 }.associate { it.index to LegalityVerdict.LEGAL }

    override suspend fun draftOf(save: ByteArray, slot: SlotRef): PokemonDraft? =
        save.boxSlots().getOrNull(slot.slot)?.takeIf { it != 0 }?.let { PokemonDraft(species = it) }

    override suspend fun modify(save: ByteArray, slot: SlotRef, draft: PokemonDraft): DraftResult? {
        if (failModify) error("bridge down")
        if (save.boxSlots().getOrNull(slot.slot).let { it == null || it == 0 }) return null
        val pokemon = ExportedPokemon(byteArrayOf(draft.species.toByte()), "FK1", toyInfo(draft.species))
        return DraftResult(pokemon, LegalityReport(LegalityVerdict.LEGAL, emptyList()))
    }

    override suspend fun build(save: ByteArray, draft: PokemonDraft): DraftResult? = null

    override suspend fun legalize(save: ByteArray, draft: PokemonDraft): DraftResult? = null
}
