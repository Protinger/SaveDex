package com.savedex.app

import com.savedex.app.launch.LaunchPlanner
import com.savedex.app.launch.RomSystem
import com.savedex.core.domain.Game
import com.savedex.core.domain.RealPaths

/**
 * A [Game] is one save file. The same title can have several: one per emulator, or a copy in another folder. The
 * library shows a single card for all of them, and their slots are listed together.
 */
data class GameFamily(
    /** The save the card shows and "Jugar" starts with. */
    val lead: Game,
    /** Every save of the title, [lead] first. */
    val members: List<Game>,
)

/**
 * Groups [games] by title, in the order they came. The lead is the save the user last chose ([preferred]) or,
 * failing that, the one played last among those an emulator reads.
 */
fun familiesOf(games: List<Game>, preferred: Set<String>, lastPlayed: (Game) -> Long): List<GameFamily> =
    games.groupBy { it.generation to it.title }.values.map { members ->
        val sorted = members.sortedWith(
            compareByDescending<Game> { it.id in preferred }
                .thenByDescending { it.readByItsEmulator }
                .thenByDescending { lastPlayed(it) },
        )
        GameFamily(sorted.first(), sorted)
    }

/** False for a save kept where no emulator of its console looks, such as a DS save on a copy of a 3DS card. */
val Game.readByItsEmulator: Boolean
    get() {
        val candidates = LaunchPlanner.candidates(RomSystem.forGeneration(generation), sourceEmulator)
        return sourceEmulator in candidates || sourceEmulator == com.savedex.core.domain.Emulator.MGBA
    }

/** "melonDS · Roms/DS": what tells two saves of one title apart. */
fun Game.whereLabel(): String {
    val path = RealPaths.plainPath(realPath) ?: realPath.takeIf { it.startsWith("/") }
    val folders = path?.split('/')?.filter { it.isNotEmpty() }?.dropLast(1).orEmpty()
    val relative = when {
        folders.take(3) == listOf("storage", "emulated", "0") -> folders.drop(3)
        folders.firstOrNull() == "storage" -> folders.drop(2)
        else -> folders
    }
    // Private and console folders are long strings of ids: the emulator's name already says enough.
    val short = relative.takeUnless { it.firstOrNull() == "Android" }.orEmpty().filterNot { ID.matches(it) }
        .let { if (it.size > 2) it.takeLast(2) else it }
    val place = short.joinToString("/").takeUnless { relative.any(ID::matches) }.orEmpty()
    return listOf(sourceEmulator.displayName, place).filter { it.isNotBlank() }.joinToString(" · ")
}

private val ID = Regex("[0-9a-fA-F]{8,}")
