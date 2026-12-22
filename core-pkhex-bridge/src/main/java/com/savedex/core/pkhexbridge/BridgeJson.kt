package com.savedex.core.pkhexbridge

import com.savedex.core.domain.DraftOptions
import com.savedex.core.domain.DraftResult
import com.savedex.core.domain.ExportedPokemon
import com.savedex.core.domain.LegalityReport
import com.savedex.core.domain.LegalityVerdict
import com.savedex.core.domain.NamedId
import com.savedex.core.domain.PlaceKind
import com.savedex.core.domain.PokemonBox
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SavePlace
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.SpeciesOptions
import com.savedex.core.domain.tr
import org.json.JSONArray
import java.util.Base64
import org.json.JSONObject

// Translation between the bridge's JSON and the domain types. Keys are the Kotlin property names.

internal fun ByteArray.toBase64(): String = Base64.getEncoder().encodeToString(this)

internal fun String.fromBase64(): ByteArray = Base64.getDecoder().decode(this)

private fun <T> JSONArray.map(read: (JSONArray, Int) -> T): List<T> = List(length()) { read(this, it) }

private fun JSONObject.strings(name: String): List<String> = getJSONArray(name).map { array, i -> array.getString(i) }

private fun JSONObject.ints(name: String): List<Int> = getJSONArray(name).map { array, i -> array.getInt(i) }

private fun JSONObject.namedIds(name: String): List<NamedId> = getJSONArray(name).map { array, i ->
    val item = array.getJSONObject(i)
    NamedId(item.getInt("id"), item.getString("name"))
}

private fun JSONObject.intOrNull(name: String): Int? = if (isNull(name)) null else getInt(name)

private fun place(json: JSONObject?): SavePlace? {
    if (json == null) return null
    val kind = PlaceKind.entries.firstOrNull { it.name == json.optString("kind") } ?: PlaceKind.UNKNOWN
    return SavePlace(json.optString("name"), kind)
}

private fun pokemonInfo(json: JSONObject) = PokemonInfo(
    species = json.getInt("species"),
    form = json.getInt("form"),
    speciesName = json.getString("speciesName"),
    nickname = json.getString("nickname"),
    level = json.getInt("level"),
    shiny = json.getBoolean("shiny"),
    egg = json.getBoolean("egg"),
    gender = json.getInt("gender"),
    types = json.strings("types"),
    nature = json.getString("nature"),
    ability = json.getString("ability"),
    heldItem = json.getString("heldItem"),
    originalTrainer = json.getString("originalTrainer"),
    trainerId = json.getString("trainerId"),
    moves = json.strings("moves"),
    stats = json.ints("stats"),
    ivs = json.ints("ivs"),
    evs = json.ints("evs"),
    friendship = json.getInt("friendship"),
    metLocation = json.getString("metLocation"),
    metLevel = json.getInt("metLevel"),
)

internal fun parseContents(json: String): SaveContents {
    val root = JSONObject(json)
    return SaveContents(
        gameCode = root.getString("gameCode"),
        gameName = root.getString("gameName"),
        generation = root.getInt("generation"),
        format = root.getString("format"),
        trainerName = root.getString("trainerName"),
        trainerId = root.getString("trainerId"),
        playTime = root.getString("playTime"),
        money = root.getLong("money"),
        seenCount = root.getInt("seenCount"),
        caughtCount = root.getInt("caughtCount"),
        party = root.getJSONArray("party").map { array, i -> pokemonInfo(array.getJSONObject(i)) },
        boxes = root.getJSONArray("boxes").map { array, i ->
            val box = array.getJSONObject(i)
            PokemonBox(
                index = box.getInt("index"),
                name = box.getString("name"),
                slots = box.getJSONArray("slots").map { slots, s ->
                    if (slots.isNull(s)) null else pokemonInfo(slots.getJSONObject(s))
                },
            )
        },
        trainerGender = root.optInt("trainerGender", -1),
        badges = root.optJSONArray("badges")?.map { array, i -> array.optBoolean(i) } ?: emptyList(),
        stars = root.intOrNull("stars"),
        maxStars = root.intOrNull("maxStars"),
        place = place(root.optJSONObject("place")),
        dex = root.optString("dex", ""),
    )
}

private fun exported(json: JSONObject) = ExportedPokemon(
    pkm = json.getString("pkm").fromBase64(),
    format = json.getString("format"),
    info = pokemonInfo(json.getJSONObject("info")),
)

internal fun parseExported(json: String): ExportedPokemon = exported(JSONObject(json))

private fun report(json: JSONObject) = LegalityReport(
    verdict = LegalityVerdict.valueOf(json.getString("verdict")),
    issues = json.strings("issues").map { tr(it) },
)

internal fun parseReport(json: String): LegalityReport = report(JSONObject(json))

internal fun parseDraft(json: String): PokemonDraft {
    val root = JSONObject(json)
    return PokemonDraft(
        species = root.getInt("species"),
        form = root.getInt("form"),
        nickname = root.getString("nickname"),
        level = root.getInt("level"),
        nature = root.getInt("nature"),
        ability = root.getInt("ability"),
        heldItem = root.getInt("heldItem"),
        moves = root.ints("moves"),
        ivs = root.ints("ivs"),
        evs = root.ints("evs"),
        shiny = root.getBoolean("shiny"),
    )
}

/** `{"<slot>":"LEGAL"|"SUSPICIOUS"|"ILLEGAL"}`. */
internal fun parseVerdicts(json: String): Map<Int, LegalityVerdict> {
    val root = JSONObject(json)
    return root.keys().asSequence().associate { key ->
        val verdict = LegalityVerdict.entries.firstOrNull { it.name == root.getString(key) } ?: LegalityVerdict.ILLEGAL
        key.toInt() to verdict
    }
}

internal fun parseDraftResult(json: String): DraftResult {
    val root = JSONObject(json)
    return DraftResult(exported(root), report(root.getJSONObject("report")))
}

internal fun parseDraftOptions(json: String): DraftOptions {
    val root = JSONObject(json)
    return DraftOptions(
        species = root.namedIds("species"),
        natures = root.namedIds("natures"),
        items = root.namedIds("items"),
        moves = root.namedIds("moves"),
        maxIv = root.getInt("maxIv"),
        maxEv = root.getInt("maxEv"),
        maxEvTotal = root.getInt("maxEvTotal"),
    )
}

internal fun parseSpeciesOptions(json: String): SpeciesOptions {
    val root = JSONObject(json)
    return SpeciesOptions(root.namedIds("abilities"), root.strings("forms"))
}

private fun SlotRef.toJson(): JSONObject = JSONObject().put("box", box).put("slot", slot)

internal fun editsToJson(edits: List<SaveEdit>): String {
    val ops = JSONArray()
    for (edit in edits) {
        ops.put(
            when (edit) {
                is SaveEdit.Move -> JSONObject().put("op", "move").put("from", edit.from.toJson()).put("to", edit.to.toJson())
                is SaveEdit.Clear -> JSONObject().put("op", "clear").put("slot", edit.slot.toJson())
                is SaveEdit.Put -> JSONObject().put("op", "put").put("pkm", edit.pkm.toBase64())
                    .put("format", edit.format).put("to", edit.to.toJson())
                is SaveEdit.Replace -> JSONObject().put("op", "replace").put("pkm", edit.pkm.toBase64())
                    .put("format", edit.format).put("at", edit.at.toJson())
                is SaveEdit.RenameBox -> JSONObject().put("op", "renameBox").put("box", edit.box).put("name", edit.name)
            },
        )
    }
    return ops.toString()
}

internal fun PokemonDraft.toJson(): JSONObject = JSONObject()
    .put("species", species)
    .put("form", form)
    .put("nickname", nickname)
    .put("level", level)
    .put("nature", nature)
    .put("ability", ability)
    .put("heldItem", heldItem)
    .put("moves", JSONArray(moves))
    .put("ivs", JSONArray(ivs))
    .put("evs", JSONArray(evs))
    .put("shiny", shiny)
