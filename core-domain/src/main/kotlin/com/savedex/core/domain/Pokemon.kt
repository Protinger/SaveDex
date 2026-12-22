package com.savedex.core.domain

import kotlinx.coroutines.flow.Flow

/** Six values in the order HP, Attack, Defense, Sp. Atk, Sp. Def, Speed. */
typealias StatLine = List<Int>

/** Everything the UI shows about one creature. Text is already localised by the bridge. */
data class PokemonInfo(
    val species: Int,
    val form: Int,
    val speciesName: String,
    val nickname: String,
    val level: Int,
    val shiny: Boolean,
    val egg: Boolean,
    /** 0 male, 1 female, 2 genderless. */
    val gender: Int,
    val types: List<String>,
    val nature: String,
    val ability: String,
    val heldItem: String,
    val originalTrainer: String,
    val trainerId: String,
    val moves: List<String>,
    val stats: StatLine,
    val ivs: StatLine,
    val evs: StatLine,
    val friendship: Int,
    val metLocation: String,
    val metLevel: Int,
)

/** The name to show: the nickname, or the species in the language in use when it has none. */
val PokemonInfo.shownName: String
    get() = when {
        egg -> tr("Huevo")
        nickname.isBlank() || nickname.equals(speciesName, ignoreCase = true) -> Term.SPECIES.of(speciesName)
        else -> nickname
    }

/** [slots] always has the box's full capacity; null marks an empty slot. */
data class PokemonBox(val index: Int, val name: String, val slots: List<PokemonInfo?>)

/** What a place looks like, to choose its scenery. */
enum class PlaceKind {
    TOWN, CITY, ROUTE, FOREST, CAVE, MOUNTAIN, SNOW, DESERT, BEACH, SEA, UNDERWATER, LAKE, SWAMP, RUINS, VOLCANO,
    POKEMON_CENTER, SHOP, GYM, LEAGUE, HOUSE, LAB, TOWER, FACILITY, SHIP, LEGENDARY, UNKNOWN,
}

/** Where the game was saved. [name] is in Spanish, e.g. "Ruta 210". */
data class SavePlace(val name: String, val kind: PlaceKind)

data class SaveContents(
    /** PKHeX version code, e.g. "B2", "E", "US". */
    val gameCode: String,
    val gameName: String,
    val generation: Int,
    /** Storage format of this save's creatures, e.g. "PK5". */
    val format: String,
    val trainerName: String,
    val trainerId: String,
    val playTime: String,
    val money: Long,
    val seenCount: Int,
    val caughtCount: Int,
    val party: List<PokemonInfo>,
    val boxes: List<PokemonBox>,
    /** 0 male, 1 female, -1 when the game has no such choice. */
    val trainerGender: Int = -1,
    /** One entry per badge (or trial/stamp) of the game in order, true when earned. Empty when the game has none. */
    val badges: List<Boolean> = emptyList(),
    /** Trainer card stars; null in games whose card has no stars. */
    val stars: Int? = null,
    val maxStars: Int? = null,
    /** Null when the map can't be named. */
    val place: SavePlace? = null,
    /**
     * National Pokédex flags, one character per species from 1 up to the game's last species:
     * '0' unknown, '1' seen, '2' caught (see [DexFlags]). Empty until the save has been read by a version
     * that knew about it; a game without a Pokédex reports only zeros.
     */
    val dex: String = "",
) {
    val storedCount: Int get() = boxes.sumOf { box -> box.slots.count { it != null } }
}

/** A position inside a save. [box] is [PARTY] for the party. */
data class SlotRef(val box: Int, val slot: Int) {
    companion object {
        const val PARTY = -1
    }
}

sealed interface SaveEdit {
    /** Moves [from] to [to]; if [to] is occupied both swap places. */
    data class Move(val from: SlotRef, val to: SlotRef) : SaveEdit

    data class Clear(val slot: SlotRef) : SaveEdit

    /** Writes a creature previously exported in [format]. Only an empty [to] is accepted. */
    class Put(val pkm: ByteArray, val format: String, val to: SlotRef) : SaveEdit

    /** Overwrites the creature at [at] (party included) with one of the save's own [format]. Never accepts an empty slot. */
    class Replace(val pkm: ByteArray, val format: String, val at: SlotRef) : SaveEdit

    data class RenameBox(val box: Int, val name: String) : SaveEdit
}

sealed interface EditResult {
    class Success(val save: ByteArray) : EditResult

    /**
     * Nothing was written. [code] is one of UNRECOGNISED, EMPTY_SOURCE, OCCUPIED, OUT_OF_RANGE,
     * LAST_IN_PARTY, INCOMPATIBLE, UNSUPPORTED, IO, VERIFY_FAILED, INTERNAL.
     */
    data class Failure(val code: String, val message: String) : EditResult
}

class ExportedPokemon(val pkm: ByteArray, val format: String, val info: PokemonInfo)

/** Pure byte-in/byte-out save access. Never touches files. */
interface SaveEditor {
    /** Null when [save] isn't a recognised save. */
    suspend fun inspect(save: ByteArray): SaveContents?

    suspend fun export(save: ByteArray, slot: SlotRef): ExportedPokemon?

    /** Applies every edit in order, all or nothing. */
    suspend fun edit(save: ByteArray, edits: List<SaveEdit>): EditResult
}

/** A creature kept in SaveDex's own bank, outside any save. */
class BankEntry(
    val id: String,
    val box: Int,
    val slot: Int,
    val pkm: ByteArray,
    val format: String,
    val info: PokemonInfo,
    val originGame: String,
    val depositedAtEpochMillis: Long,
)

interface BankRepository {
    fun observeEntries(): Flow<List<BankEntry>>
    suspend fun get(id: String): BankEntry?

    /** First free bank position as (box, slot), 30 slots per box. */
    suspend fun firstFreePosition(): Pair<Int, Int>
    suspend fun upsert(entry: BankEntry)

    /** Moves an entry, swapping with whatever is at the destination. */
    suspend fun move(id: String, box: Int, slot: Int)
    suspend fun delete(id: String)

    companion object {
        const val BOXES = 50
        const val SLOTS_PER_BOX = 30
    }
}
