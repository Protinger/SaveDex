package com.savedex.core.data.db

import com.savedex.core.domain.PlaceKind
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SavePlace
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveContentsJsonTest {

    private val base = SaveContents(
        gameCode = "B2", gameName = "Negro 2", generation = 5, format = "PK5", trainerName = "Ana",
        trainerId = "12345", playTime = "1:02", money = 100, seenCount = 3, caughtCount = 2,
        party = emptyList(), boxes = emptyList(),
    )

    @Test
    fun `the trainer card and the place round-trip`() {
        val contents = base.copy(
            trainerGender = 1,
            badges = listOf(true, true, false, false, false, false, false, false),
            stars = 3,
            maxStars = 5,
            place = SavePlace("Ciudad Fortuna", PlaceKind.CITY),
        )

        assertEquals(contents, SaveContentsJson.decode(SaveContentsJson.encode(contents)))
    }

    @Test
    fun `the dex flags round-trip and an old row has none`() {
        val withDex = base.copy(dex = "0120")
        assertEquals("0120", SaveContentsJson.decode(SaveContentsJson.encode(withDex)).dex)

        val legacy = JSONObject(SaveContentsJson.encode(withDex)).apply { remove("dex") }.toString()
        assertEquals("", SaveContentsJson.decode(legacy).dex)
    }

    @Test
    fun `absent values round-trip as absent`() {
        val decoded = SaveContentsJson.decode(SaveContentsJson.encode(base))

        assertEquals(-1, decoded.trainerGender)
        assertTrue(decoded.badges.isEmpty())
        assertNull(decoded.stars)
        assertNull(decoded.maxStars)
        assertNull(decoded.place)
    }

    @Test
    fun `a row stored before these fields existed still decodes`() {
        val legacy = JSONObject(SaveContentsJson.encode(base)).apply {
            remove("trainerGender")
            remove("badges")
            remove("stars")
            remove("maxStars")
            remove("place")
        }.toString()

        assertEquals(base, SaveContentsJson.decode(legacy))
    }

    @Test
    fun `an unknown place kind becomes UNKNOWN`() {
        val json = JSONObject(SaveContentsJson.encode(base)).put(
            "place",
            JSONObject().put("name", "Base lunar").put("kind", "MOON_BASE"),
        ).toString()

        assertEquals(SavePlace("Base lunar", PlaceKind.UNKNOWN), SaveContentsJson.decode(json).place)
    }
}
