package com.savedex.app

import com.savedex.app.settings.AppSettings
import com.savedex.app.sprites.SpriteDownloadState
import com.savedex.core.data.access.StorageAccess
import com.savedex.core.data.preview.SlotPreview
import com.savedex.core.data.scan.DetectedSave
import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveVersion
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.msg
import com.savedex.core.domain.tr

sealed interface AppRoute {
    data object Home : AppRoute
    data object AddGame : AppRoute
    data class GameDetail(val gameId: String) : AppRoute
    data object Bank : AppRoute
    data object Settings : AppRoute
    data object Transfer : AppRoute
    /** The creator form; with [editSlot] set it edits the creature in that slot instead of making a new one.
     * A new one goes to [into] if that slot is still free, or to the first free one. */
    data class Create(val gameId: String, val editSlot: SlotRef? = null, val into: SlotRef? = null) : AppRoute
}

enum class GameTab(private val text: String) {
    BOXES(msg("Cajas")),
    PARTY(msg("Equipo")),
    SLOTS(msg("Partidas")),
    ;

    val label: String get() = tr(text)
}

enum class DexFilter(private val text: String) {
    ALL(msg("Todos")),
    CAUGHT(msg("Tengo")),
    /** Seen but not caught. */
    SEEN(msg("Vistos")),
    MISSING(msg("Faltan")),
    ;

    val label: String get() = tr(text)
}

enum class PokedexTab(private val text: String) {
    GENERAL(msg("General")),
    GAMES(msg("Por juego")),
    ;

    val label: String get() = tr(text)
}

/**
 * The Pokédex, open over the library while non-null. With [gameId] set it shows that game's regional Pokédex
 * ([regionalIndex] picks one when the game has several), otherwise the national one or the game picker.
 */
data class PokedexUiState(
    val tab: PokedexTab = PokedexTab.GENERAL,
    val gameId: String? = null,
    val regionalIndex: Int = 0,
    val filter: DexFilter = DexFilter.ALL,
    /** National number of the species under the cursor; its detail is what the other screen shows. */
    val focusedSpecies: Int = 1,
    /** Detail sheet over the grid, used on a single narrow screen only. */
    val detailOpen: Boolean = false,
    /** Changes whenever the grid must move the cursor itself (page jump, new filter): [jumpPages] says how far. */
    val moveSeq: Long = 0L,
    val jumpPages: Int = 0,
    /** The move was made with the gamepad, so focus must follow the cursor into the grid. */
    val refocus: Boolean = true,
)

data class GameSummary(
    val loading: Boolean = false,
    val contents: SaveContents? = null,
    val error: String? = null,
)

data class SelectedPokemon(
    val info: PokemonInfo,
    val originLabel: String,
    val sourceGameId: String? = null,
    val slotRef: SlotRef? = null,
    val bankEntryId: String? = null,
)

data class AddGameUiState(
    val scanning: Boolean = false,
    val scanAttempted: Boolean = false,
    val scanProgressText: String? = null,
    val detectedSaves: List<DetectedSave> = emptyList(),
    val selectedPaths: Set<String> = emptySet(),
    val highlightedPath: String? = null,
    val manualEmulator: Emulator = Emulator.RETROARCH,
    val adding: Boolean = false,
)

data class GameScreenUiState(
    val gameId: String? = null,
    val tab: GameTab = GameTab.BOXES,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val busyMessage: String? = null,
    val contents: SaveContents? = null,
    val loadError: String? = null,
    val slots: List<SaveSlot> = emptyList(),
    val expandedSlotId: String? = null,
    val versionsBySlot: Map<String, List<SaveVersion>> = emptyMap(),
    /** The slot under the cursor in the Partidas tab; the top screen previews it. */
    val focusedSlotId: String? = null,
    val boxIndex: Int = 0,
    val boxSlideDirection: Int = 1,
    val focusedBoxSlot: Int = 0,
    val focusedPartyIndex: Int = 0,
    val heldFrom: SlotRef? = null,
    val heldInfo: PokemonInfo? = null,
    /** Bumps every time [contents] is replaced by a fresh read; keys caches that depend on the save. */
    val contentsRevision: Long = 0L,
)

/**
 * The "who is playing" selector over the library. [focusedIndex] equal to `slots.size` is the final
 * "+ Nueva partida" tile.
 */
data class PlayPickerUiState(
    val gameId: String,
    val slots: List<SaveSlot> = emptyList(),
    val focusedIndex: Int = 0,
) {
    val focusedSlot: SaveSlot? get() = slots.getOrNull(focusedIndex)
}

/** The ROM of [gameId] could not be found: the activity asks the user for it once. */
data class RomPickRequest(val gameId: String, val slotId: String?, val seq: Long)

data class BankUiState(
    val entries: List<BankEntry> = emptyList(),
    val boxIndex: Int = 0,
    val boxSlideDirection: Int = 1,
    val focusedSlot: Int = 0,
    val heldEntryId: String? = null,
    val heldInfo: PokemonInfo? = null,
    val busy: Boolean = false,
    val busyMessage: String? = null,
)

/**
 * Origin creature of a transfer between games, plus the destination picked so far.
 * With [copy] the original stays where it is and the destination may be the same game.
 */
data class TransferUiState(
    val fromGameId: String,
    val from: SlotRef,
    val info: PokemonInfo,
    val toGameId: String? = null,
    val toSlotId: String? = null,
    val slots: List<SaveSlot> = emptyList(),
    val busy: Boolean = false,
    val copy: Boolean = false,
)

sealed interface AppDialog {
    data class Error(val title: String, val message: String) : AppDialog
    data class Info(val title: String, val message: String) : AppDialog
    data class Confirm(
        val title: String,
        val message: String,
        val confirmLabel: String = tr("Confirmar"),
        val destructive: Boolean = false,
        val onConfirm: () -> Unit,
    ) : AppDialog

    data class EmulatorCloseWarning(val onContinue: () -> Unit) : AppDialog
    data class CreateSlot(val gameId: String) : AppDialog
    /** Name for a slot created from the play picker, which is then played as a new game. */
    data class NewPlaySlot(val gameId: String, val suggestedName: String) : AppDialog
    data class RenameSlot(val slot: SaveSlot) : AppDialog
    data class RenameBox(val gameId: String, val boxIndex: Int, val currentName: String) : AppDialog
    data class DeleteGame(val game: Game) : AppDialog
    data class WithdrawToGame(val entry: BankEntry) : AppDialog
    data class QuickActions(val title: String, val actions: List<QuickActionItem>) : AppDialog
    data object ClearCacheConfirm : AppDialog
    /** First run: offers the guided tour. */
    data object TutorialWelcome : AppDialog
}

data class QuickActionItem(
    val label: String,
    val destructive: Boolean = false,
    val onSelect: () -> Unit,
)

data class AppUiState(
    val bootDone: Boolean = false,
    val navStack: List<AppRoute> = listOf(AppRoute.Home),
    /** Every save file SaveDex knows, those of one title together. */
    val games: List<Game> = emptyList(),
    /** One entry per title: what the library shows. */
    val families: List<GameFamily> = emptyList(),
    /** Slots of each save, by game id. */
    val slotCounts: Map<String, Int> = emptyMap(),
    /** False until the library has been read once, so the first-run state doesn't flash. */
    val gamesLoaded: Boolean = false,
    val gameSummaries: Map<String, GameSummary> = emptyMap(),
    val highlightedGameId: String? = null,
    val selectedPokemon: SelectedPokemon? = null,
    val detailSheetOpen: Boolean = false,
    val addGame: AddGameUiState = AddGameUiState(),
    val gameScreen: GameScreenUiState = GameScreenUiState(),
    val bank: BankUiState = BankUiState(),
    val transfer: TransferUiState? = null,
    /** Set while a created creature is being written into a save. */
    val creating: Boolean = false,
    /** True while the creator form holds unsaved changes to an existing creature; back asks first. */
    val creatorDirty: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val storageAccess: StorageAccess = StorageAccess.Unavailable,
    val spriteDownload: SpriteDownloadState = SpriteDownloadState(),
    val dialog: AppDialog? = null,
    val playPicker: PlayPickerUiState? = null,
    /** Set while a slot is being activated and the emulator opened. */
    val playBusy: Boolean = false,
    /** Previews of slots by slot id, for the picker and the Partidas tab. */
    val slotPreviews: Map<String, SlotPreview> = emptyMap(),
    /** Games whose active slot has no version yet: a "Nueva partida" waiting for its first in-game save. */
    val newGameIds: Set<String> = emptySet(),
    val romPick: RomPickRequest? = null,
    val pokedex: PokedexUiState? = null,
    /** The guided tour, while it runs. */
    val tutorial: com.savedex.app.tutorial.TutorialUiState? = null,
    /** Set while the tour's example games are being created or deleted. */
    val tutorialBusy: Boolean = false,
    /** What the whole-library copy is doing, while it does it. */
    val archiveBusy: String? = null,
    val cloud: com.savedex.core.data.backup.CloudState = com.savedex.core.data.backup.CloudState(),
    val toast: String? = null,
    val sparkleEventId: Long = 0L,
    val sfxEvent: Pair<Long, com.savedex.app.audio.Sfx>? = null,
) {
    val currentRoute: AppRoute get() = navStack.lastOrNull() ?: AppRoute.Home
    val currentGame: Game?
        get() {
            val id = (currentRoute as? AppRoute.GameDetail)?.gameId ?: return null
            return games.firstOrNull { it.id == id }
        }

    /** The one save per title the library shows. */
    val library: List<Game> get() = families.map { it.lead }

    /** The title [gameId] belongs to. */
    fun familyOf(gameId: String?): GameFamily? = families.firstOrNull { family -> family.members.any { it.id == gameId } }

    /** What names [game] in a list of saves: its title, and where it is when the title has several. */
    fun nameOf(game: Game): String =
        if ((familyOf(game.id)?.members?.size ?: 1) > 1) "${game.title} · ${game.whereLabel()}" else game.title

    /** Text for the blocking overlay while a save is being read or written outside a screen's own loading state. */
    val busyMessage: String?
        get() = when {
            transfer?.busy == true -> if (transfer.copy) tr("Copiando…") else tr("Transfiriendo…")
            creating -> tr("Guardando el Pokémon…")
            gameScreen.busy -> gameScreen.busyMessage ?: tr("Trabajando…")
            bank.busy -> bank.busyMessage ?: tr("Trabajando…")
            addGame.adding -> tr("Añadiendo partidas…")
            playBusy -> tr("Preparando la partida…")
            archiveBusy != null -> archiveBusy
            tutorialBusy -> if (tutorial == null) tr("Preparando el ejemplo…") else tr("Recogiendo el ejemplo…")
            else -> null
        }
}

/** The summary the top screen shows for [slot]: the live one for the active slot, the latest backup's otherwise. */
internal fun AppUiState.slotContents(slot: SaveSlot): SaveContents? {
    val preview = slotPreviews[slot.id]
    return if (slot.isActive && preview?.isNewGame != true) {
        gameSummaries[slot.gameId]?.contents ?: preview?.contents
    } else {
        preview?.contents
    }
}
