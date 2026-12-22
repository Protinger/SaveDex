package com.savedex.core.pkhexbridge

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.ExportedPokemon
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.tr
import javax.inject.Inject
import org.json.JSONObject

/** [SaveEditor] backed by PKHeX. Injecting it is free; the library loads on the first call. */
class PkhexSaveEditor @Inject constructor() : SaveEditor {

    override suspend fun inspect(save: ByteArray): SaveContents? =
        bridgeCall { NativeBridge.inspect(save)?.let(::parseContents) }

    override suspend fun export(save: ByteArray, slot: SlotRef): ExportedPokemon? =
        bridgeCall { NativeBridge.exportPokemon(save, slot.box, slot.slot)?.let(::parseExported) }

    override suspend fun edit(save: ByteArray, edits: List<SaveEdit>): EditResult = bridgeCall {
        val result = JSONObject(NativeBridge.edit(save, editsToJson(edits)))
        if (result.getBoolean("ok")) {
            EditResult.Success(result.getString("save").fromBase64())
        } else {
            EditResult.Failure(result.getString("error"), editMessage(result.getString("message")))
        }
    }
}

private val NoOfficialWay = Regex("No hay forma oficial de pasar un (\\w+) a este juego \\((\\w+)\\)\\.")

/** The library explains itself in Spanish; the one sentence it fills in is taken apart to be translated. */
internal fun editMessage(message: String): String {
    val (from, to) = NoOfficialWay.matchEntire(message)?.destructured ?: return tr(message)
    return tr("No hay forma oficial de pasar un {0} a este juego ({1}).", from, to)
}
