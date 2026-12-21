package com.savedex.core.pkhexbridge

import com.savedex.core.domain.LegalityVerdict
import com.savedex.core.domain.PlaceKind
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SavePlace
import com.savedex.core.domain.SlotRef
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeJsonTest {

    private fun contents(extra: String = "") =
        """{"gameCode":"B2","gameName":"Negro 2","generation":5,"format":"PK5","trainerName":"Ana","trainerId":"12345",
        "playTime":"1:02","money":100,"seenCount":3,"caughtCount":2,"party":[],"boxes":[]$extra}"""

    @Test
    fun `reads the trainer card and the place`() {
        val parsed = parseContents(
            contents(""","trainerGender":1,"badges":[true,false,true],"stars":2,"maxStars":5,"place":{"name":"Ruta 210","kind":"ROUTE"}"""),
        )

        assertEquals(1, parsed.trainerGender)
        assertEquals(listOf(true, false, true), parsed.badges)
        assertEquals(2, parsed.stars)
        assertEquals(5, parsed.maxStars)
        assertEquals(SavePlace("Ruta 210", PlaceKind.ROUTE), parsed.place)
    }

    @Test
    fun `reads the dex flags and defaults to none`() {
        assertEquals("0012", parseContents(contents(""","dex":"0012"""")).dex)
        assertEquals("", parseContents(contents()).dex)
    }

    @Test
    fun `null stars and null place stay null`() {
        val parsed = parseContents(contents(""","trainerGender":-1,"badges":[],"stars":null,"maxStars":null,"place":null"""))

        assertNull(parsed.stars)
        assertNull(parsed.maxStars)
        assertNull(parsed.place)
        assertTrue(parsed.badges.isEmpty())
    }

    @Test
    fun `an old library without the new keys gets defaults and an unknown kind is UNKNOWN`() {
        val old = parseContents(contents())
        assertEquals(-1, old.trainerGender)
        assertTrue(old.badges.isEmpty())
        assertNull(old.stars)
        assertNull(old.place)

        val odd = parseContents(contents(""","place":{"name":"Algún sitio","kind":"MOON_BASE"}"""))
        assertEquals(SavePlace("Algún sitio", PlaceKind.UNKNOWN), odd.place)
    }

    @Test
    fun `replace is sent with its slot under at`() {
        val json = editsToJson(listOf(SaveEdit.Replace(byteArrayOf(1, 2, 3), "PK5", SlotRef(SlotRef.PARTY, 2))))

        val op = JSONArray(json).getJSONObject(0)
        assertEquals("replace", op.getString("op"))
        assertEquals("PK5", op.getString("format"))
        assertArrayEquals(byteArrayOf(1, 2, 3), op.getString("pkm").fromBase64())
        assertEquals(-1, op.getJSONObject("at").getInt("box"))
        assertEquals(2, op.getJSONObject("at").getInt("slot"))
    }

    @Test
    fun `the other edits keep their shape`() {
        val json = editsToJson(
            listOf(
                SaveEdit.Move(SlotRef(0, 1), SlotRef(1, 2)),
                SaveEdit.Clear(SlotRef(0, 0)),
                SaveEdit.Put(byteArrayOf(9), "PK4", SlotRef(3, 3)),
                SaveEdit.RenameBox(4, "Caja"),
            ),
        )

        val ops = JSONArray(json)
        assertEquals(listOf("move", "clear", "put", "renameBox"), List(4) { ops.getJSONObject(it).getString("op") })
        assertEquals(3, ops.getJSONObject(2).getJSONObject("to").getInt("slot"))
    }

    @Test
    fun `verdicts are keyed by slot`() {
        val verdicts = parseVerdicts("""{"0":"LEGAL","4":"SUSPICIOUS","29":"ILLEGAL"}""")

        assertEquals(
            mapOf(0 to LegalityVerdict.LEGAL, 4 to LegalityVerdict.SUSPICIOUS, 29 to LegalityVerdict.ILLEGAL),
            verdicts,
        )
        assertTrue(parseVerdicts("{}").isEmpty())
    }

    @Test
    fun `an unknown verdict is treated as illegal`() {
        assertEquals(LegalityVerdict.ILLEGAL, parseVerdicts("""{"1":"WEIRD"}""").getValue(1))
    }

    @Test
    fun `a draft survives going to the bridge and coming back`() {
        val draft = PokemonDraft(
            species = 25, form = 1, nickname = "Rayo", level = 37, nature = 3, ability = 9, heldItem = 149,
            moves = listOf(85, 98), ivs = listOf(1, 2, 3, 4, 5, 6), evs = listOf(0, 4, 8, 12, 16, 20), shiny = true,
        )

        assertEquals(draft, parseDraft(draft.toJson().toString()))
    }

    @Test
    fun `a draft without moves has an empty move list`() {
        val parsed = parseDraft(PokemonDraft(species = 1).toJson().toString())

        assertEquals(emptyList<Int>(), parsed.moves)
        assertFalse(parsed.shiny)
        assertEquals(JSONObject(PokemonDraft(species = 1).toJson().toString()).getInt("level"), parsed.level)
    }

    @Test
    fun `a modified creature carries its report`() {
        val info = """{"species":1,"form":0,"speciesName":"Bulbasaur","nickname":"Bulbasaur","level":5,"shiny":false,
            "egg":false,"gender":0,"types":["Planta"],"nature":"Fuerte","ability":"Espesura","heldItem":"",
            "originalTrainer":"Ana","trainerId":"1","moves":["Placaje"],"stats":[1,2,3,4,5,6],"ivs":[1,1,1,1,1,1],
            "evs":[0,0,0,0,0,0],"friendship":70,"metLocation":"","metLevel":5}"""
        val json = """{"pkm":"AQID","format":"PK5","info":$info,"report":{"verdict":"SUSPICIOUS","issues":["x"]}}"""

        val result = parseDraftResult(json)

        assertArrayEquals(byteArrayOf(1, 2, 3), result.pokemon.pkm)
        assertEquals(LegalityVerdict.SUSPICIOUS, result.report.verdict)
        assertEquals(listOf("x"), result.report.issues)
    }
}
