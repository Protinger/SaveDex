package com.savedex.core.data.db

import com.savedex.core.domain.PokemonInfo
import org.json.JSONArray
import org.json.JSONObject

internal object PokemonInfoJson {

    fun encode(info: PokemonInfo): String = toJson(info).toString()

    fun decode(json: String): PokemonInfo = fromJson(JSONObject(json))

    fun toJson(info: PokemonInfo): JSONObject = JSONObject().apply {
        put("species", info.species)
        put("form", info.form)
        put("speciesName", info.speciesName)
        put("nickname", info.nickname)
        put("level", info.level)
        put("shiny", info.shiny)
        put("egg", info.egg)
        put("gender", info.gender)
        put("types", info.types.toJsonArray())
        put("nature", info.nature)
        put("ability", info.ability)
        put("heldItem", info.heldItem)
        put("originalTrainer", info.originalTrainer)
        put("trainerId", info.trainerId)
        put("moves", info.moves.toJsonArray())
        put("stats", info.stats.toIntJsonArray())
        put("ivs", info.ivs.toIntJsonArray())
        put("evs", info.evs.toIntJsonArray())
        put("friendship", info.friendship)
        put("metLocation", info.metLocation)
        put("metLevel", info.metLevel)
    }

    fun fromJson(obj: JSONObject): PokemonInfo {
        return PokemonInfo(
            species = obj.getInt("species"),
            form = obj.optInt("form", 0),
            speciesName = obj.getString("speciesName"),
            nickname = obj.optString("nickname", ""),
            level = obj.getInt("level"),
            shiny = obj.optBoolean("shiny", false),
            egg = obj.optBoolean("egg", false),
            gender = obj.optInt("gender", 2),
            types = obj.optJSONArray("types").toStringList(),
            nature = obj.optString("nature", ""),
            ability = obj.optString("ability", ""),
            heldItem = obj.optString("heldItem", ""),
            originalTrainer = obj.optString("originalTrainer", ""),
            trainerId = obj.optString("trainerId", ""),
            moves = obj.optJSONArray("moves").toStringList(),
            stats = obj.optJSONArray("stats").toIntList(),
            ivs = obj.optJSONArray("ivs").toIntList(),
            evs = obj.optJSONArray("evs").toIntList(),
            friendship = obj.optInt("friendship", 0),
            metLocation = obj.optString("metLocation", ""),
            metLevel = obj.optInt("metLevel", 0),
        )
    }

    private fun List<String>.toJsonArray(): JSONArray = JSONArray().apply {
        for (item in this@toJsonArray) put(item)
    }

    private fun List<Int>.toIntJsonArray(): JSONArray = JSONArray().apply {
        for (item in this@toIntJsonArray) put(item)
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { index -> optString(index, "") }
    }

    private fun JSONArray?.toIntList(): List<Int> {
        if (this == null) return emptyList()
        return List(length()) { index -> optInt(index, 0) }
    }
}
