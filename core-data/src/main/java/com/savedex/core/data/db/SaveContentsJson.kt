package com.savedex.core.data.db

import com.savedex.core.domain.PlaceKind
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SavePlace
import org.json.JSONArray
import org.json.JSONObject

/** Stores everything except boxes: the library only shows trainer and party. */
internal object SaveContentsJson {

    fun encode(contents: SaveContents): String = JSONObject().apply {
        put("gameCode", contents.gameCode)
        put("gameName", contents.gameName)
        put("generation", contents.generation)
        put("format", contents.format)
        put("trainerName", contents.trainerName)
        put("trainerId", contents.trainerId)
        put("playTime", contents.playTime)
        put("money", contents.money)
        put("seenCount", contents.seenCount)
        put("caughtCount", contents.caughtCount)
        put("dex", contents.dex)
        put("party", JSONArray().apply { contents.party.forEach { put(PokemonInfoJson.toJson(it)) } })
        put("trainerGender", contents.trainerGender)
        put("badges", JSONArray().apply { contents.badges.forEach { put(it) } })
        put("stars", contents.stars ?: JSONObject.NULL)
        put("maxStars", contents.maxStars ?: JSONObject.NULL)
        put(
            "place",
            contents.place?.let { JSONObject().put("name", it.name).put("kind", it.kind.name) } ?: JSONObject.NULL,
        )
    }.toString()

    fun decode(json: String): SaveContents {
        val obj = JSONObject(json)
        val party = obj.optJSONArray("party")
        return SaveContents(
            gameCode = obj.getString("gameCode"),
            gameName = obj.getString("gameName"),
            generation = obj.getInt("generation"),
            format = obj.optString("format", ""),
            trainerName = obj.optString("trainerName", ""),
            trainerId = obj.optString("trainerId", ""),
            playTime = obj.optString("playTime", ""),
            money = obj.optLong("money", 0L),
            seenCount = obj.optInt("seenCount", 0),
            caughtCount = obj.optInt("caughtCount", 0),
            dex = obj.optString("dex", ""),
            party = if (party == null) {
                emptyList<PokemonInfo>()
            } else {
                List(party.length()) { index -> PokemonInfoJson.fromJson(party.getJSONObject(index)) }
            },
            boxes = emptyList(),
            trainerGender = obj.optInt("trainerGender", -1),
            badges = obj.optJSONArray("badges")?.let { badges -> List(badges.length()) { badges.optBoolean(it) } }
                ?: emptyList(),
            stars = obj.optIntOrNull("stars"),
            maxStars = obj.optIntOrNull("maxStars"),
            place = obj.optJSONObject("place")?.let { place ->
                val kind = PlaceKind.entries.firstOrNull { it.name == place.optString("kind") } ?: PlaceKind.UNKNOWN
                SavePlace(place.optString("name"), kind)
            },
        )
    }

    private fun JSONObject.optIntOrNull(name: String): Int? = if (isNull(name)) null else getInt(name)
}
