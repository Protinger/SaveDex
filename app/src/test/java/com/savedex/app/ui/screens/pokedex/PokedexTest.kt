package com.savedex.app.ui.screens.pokedex

import com.savedex.app.DexFilter
import com.savedex.app.GameSummary
import com.savedex.core.domain.DexFlags
import com.savedex.core.domain.DexState
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PokedexTest {

    private val assets = File("src/main/assets")

    private fun bundled() = PokedexCatalog.load { File(assets, it).inputStream() }

    @Test
    fun `parses species lines with one or two types`() {
        val species = PokedexCatalog.parseSpecies(sequenceOf("1\tBulbasaur\tPlanta\tVeneno", "4\tCharmander\tFuego", ""))

        assertEquals(listOf(1, 4), species.map { it.number })
        assertEquals(listOf("Planta", "Veneno"), species[0].types)
        assertEquals(listOf("Fuego"), species[1].types)
    }

    @Test
    fun `parses a regional Pokédex that starts at zero`() {
        val regional = PokedexCatalog.parseRegional(sequenceOf("original-unova\tTeselia\t0\t494,495,496"))

        val dex = regional.getValue("original-unova")
        assertEquals(3, dex.size)
        assertEquals(0, dex.numberAt(0))
        assertEquals(2, dex.numberAt(2))
        assertEquals(listOf(DexCell(0, 494), DexCell(1, 495), DexCell(2, 496)), regionalCells(dex))
    }

    @Test
    fun `the bundled species list is complete`() {
        val catalog = bundled()

        assertEquals(1025, catalog.species.size)
        assertEquals((1..1025).toList(), catalog.species.map { it.number })
        assertTrue(catalog.species.all { it.name.isNotBlank() && it.types.size in 1..2 })
        assertEquals("Pikachu", catalog.species(25)?.name)
        assertEquals(listOf("Eléctrico"), catalog.species(25)?.types)
        assertNull(catalog.species(0))
        assertNull(catalog.species(1026))
    }

    @Test
    fun `every bundled regional Pokédex is consistent and used by some game`() {
        val catalog = bundled()

        assertEquals(GameDexes.allKeys, catalog.regional.keys)
        for (dex in catalog.regional.values) {
            assertTrue(dex.key, dex.species.isNotEmpty() && dex.species.all { it in 1..1025 })
            assertEquals(dex.key, dex.species.size, dex.species.toSet().size)
            assertTrue(dex.key, dex.first in 0..1)
        }
        assertEquals(151, catalog.regional.getValue("kanto").size)
        assertEquals(153, catalog.regional.getValue("letsgo-kanto").size)
        assertEquals(494, catalog.regional.getValue("original-unova").species.first())
        assertEquals(0, catalog.regional.getValue("original-unova").first)
        assertEquals(400, catalog.regional.getValue("paldea").size)
    }

    @Test
    fun `games map to their regional Pokédexes`() {
        assertEquals(listOf("kanto"), GameDexes.keysFor("FR"))
        assertEquals(listOf("kalos-central", "kalos-coastal", "kalos-mountain"), GameDexes.keysFor("X"))
        assertEquals(listOf("galar", "isle-of-armor", "crown-tundra"), GameDexes.keysFor("SW"))
        assertEquals(listOf("hisui"), GameDexes.keysFor("PLA"))
        assertTrue(GameDexes.keysFor("???").isEmpty())
        assertEquals(bundled().regional(listOf("hoenn", "nope")).map { it.key }, listOf("hoenn"))
    }

    private val flags = DexFlags("02100")
    private val cells = nationalCells(5)

    @Test
    fun `progress counts caught species as seen too`() {
        val progress = progressOf(cells, flags)

        assertEquals(DexProgress(total = 5, seen = 2, caught = 1), progress)
        assertEquals(20, progress.caughtPercent)
        assertEquals(0, progressOf(emptyList(), flags).caughtPercent)
    }

    @Test
    fun `filters keep the species of one tier`() {
        fun numbers(filter: DexFilter) = filterCells(cells, flags, filter).map { it.number }

        assertEquals(listOf(1, 2, 3, 4, 5), numbers(DexFilter.ALL))
        assertEquals(listOf(2), numbers(DexFilter.CAUGHT))
        assertEquals(listOf(3), numbers(DexFilter.SEEN))
        assertEquals(listOf(1, 4, 5), numbers(DexFilter.MISSING))
    }

    @Test
    fun `unknown species hide their name`() {
        val entry = SpeciesEntry(25, "Pikachu", listOf("Eléctrico"))

        assertEquals("???", displayName(entry, DexState.UNKNOWN))
        assertEquals("Pikachu", displayName(entry, DexState.SEEN))
        assertEquals("???", displayName(null, DexState.CAUGHT))
    }

    @Test
    fun `page jumps clamp to the list`() {
        assertEquals(40, pagedIndex(10, 1, 30, 100))
        assertEquals(0, pagedIndex(10, -1, 30, 100))
        assertEquals(99, pagedIndex(90, 1, 30, 100))
        assertEquals(0, pagedIndex(0, 1, 30, 0))
        assertEquals(11, pagedIndex(10, 1, 0, 100))
    }

    private fun game(id: String) = Game(id, "Juego $id", 5, Emulator.RETROARCH, "/$id")

    private fun summary(dex: String, party: List<PokemonInfo> = emptyList(), trainer: String = "Ana") = GameSummary(
        contents = SaveContents(
            gameCode = "B2", gameName = "Negro 2", generation = 5, format = "PK5", trainerName = trainer,
            trainerId = "1", playTime = "0:00", money = 0, seenCount = 0, caughtCount = 0,
            party = party, boxes = emptyList(), dex = dex,
        ),
    )

    @Test
    fun `saves are merged and saves without flags are ignored`() {
        val games = listOf(game("a"), game("b"), game("c"))
        val summaries = mapOf(
            "a" to summary("0100"),
            "b" to summary("2000"),
            "c" to summary(""),
        )

        assertEquals("2100", combinedFlags(games, summaries).raw)
        assertEquals(DexFlags.EMPTY, combinedFlags(games, emptyMap()))
    }

    @Test
    fun `a species lists the saves that caught it before those that only saw it`() {
        val games = listOf(game("a"), game("b"), game("c"), game("d"))
        val summaries = mapOf(
            "a" to summary("1"),
            "b" to summary("2", trainer = "Luis"),
            "c" to summary("0"),
        )

        val found = registrationsOf(1, games, summaries)

        assertEquals(listOf("b", "a"), found.map { it.game.id })
        assertEquals(listOf(DexState.CAUGHT, DexState.SEEN), found.map { it.state })
        assertEquals("Luis", found.first().trainer)
        assertTrue(registrationsOf(2, games, summaries).isEmpty())
    }
}
