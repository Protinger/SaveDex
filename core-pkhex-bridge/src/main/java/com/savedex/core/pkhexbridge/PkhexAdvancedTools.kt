package com.savedex.core.pkhexbridge

import com.savedex.core.domain.AdvancedTools
import com.savedex.core.domain.DraftOptions
import com.savedex.core.domain.DraftResult
import com.savedex.core.domain.LegalityReport
import com.savedex.core.domain.LegalityVerdict
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.SpeciesOptions
import com.savedex.core.domain.Texts
import javax.inject.Inject
import org.json.JSONObject

/** [AdvancedTools] backed by PKHeX. Injecting it is free; the library loads on the first call. */
class PkhexAdvancedTools @Inject constructor() : AdvancedTools {

    override suspend fun options(save: ByteArray): DraftOptions? =
        request(save, { JSONObject().put("op", "options") }, ::parseDraftOptions)

    override suspend fun speciesOptions(save: ByteArray, species: Int): SpeciesOptions? =
        request(save, { JSONObject().put("op", "species").put("species", species) }, ::parseSpeciesOptions)

    override suspend fun check(save: ByteArray, slot: SlotRef): LegalityReport? =
        request(save, { JSONObject().put("op", "check").put("box", slot.box).put("slot", slot.slot) }, ::parseReport)

    override suspend fun checkBox(save: ByteArray, box: Int): Map<Int, LegalityVerdict>? =
        request(save, { JSONObject().put("op", "checkBox").put("box", box) }, ::parseVerdicts)

    override suspend fun draftOf(save: ByteArray, slot: SlotRef): PokemonDraft? =
        request(save, { JSONObject().put("op", "draftOf").put("box", slot.box).put("slot", slot.slot) }, ::parseDraft)

    override suspend fun modify(save: ByteArray, slot: SlotRef, draft: PokemonDraft): DraftResult? =
        request(
            save,
            { JSONObject().put("op", "modify").put("box", slot.box).put("slot", slot.slot).put("draft", draft.toJson()) },
            ::parseDraftResult,
        )

    override suspend fun build(save: ByteArray, draft: PokemonDraft): DraftResult? =
        request(save, { JSONObject().put("op", "build").put("draft", draft.toJson()) }, ::parseDraftResult)

    override suspend fun legalize(save: ByteArray, draft: PokemonDraft): DraftResult? =
        request(save, { JSONObject().put("op", "legalize").put("draft", draft.toJson()) }, ::parseDraftResult)

    private suspend fun <T> request(save: ByteArray, body: () -> JSONObject, parse: (String) -> T): T? =
        bridgeCall { NativeBridge.advanced(save, body().put("language", reportLanguage()).toString())?.let(parse) }
}

/** PKHeX has no Portuguese; its explanations are in English there. */
private fun reportLanguage(): String = when (val language = Texts.language) {
    "pt" -> "en"
    "zh" -> "zh-Hans"
    else -> language
}
