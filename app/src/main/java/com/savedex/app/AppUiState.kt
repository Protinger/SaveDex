package com.savedex.app

import com.savedex.app.settings.AppSettings
import com.savedex.app.sprites.SpriteDownloadState
import com.savedex.core.data.access.StorageAccess
import com.savedex.core.data.scan.DetectedSave
import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveVersion
import com.savedex.core.domain.SlotRef

sealed interface AppRoute {
    data object Home : AppRoute
    data object AddGame : AppRoute
    data class GameDetail(val gameId: String) : AppRoute
    data object Bank : AppRoute
    data object Settings : AppRoute
    data object Transfer : AppRoute
    /** The creator form; with [editSlot] set it edits the creature in that slot instead of making a new one. */
    data class Create(val gameId: String, val editSlot: SlotRef? = null) : AppRoute
}

enum class GameTab(val label: String) {
    BOXES("Cajas"),
    PARTY("Equipo"),
    SLOTS("Partidas"),
}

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
    val boxIndex: Int = 0,
    val boxSlideDirection: Int = 1,
    val focusedBoxSlot: Int = 0,
    val focusedPartyIndex: Int = 0,
    val heldFrom: SlotRef? = null,
    val heldInfo: PokemonInfo? = null,
    /** Bumps every time [contents] is replaced by a fresh read; keys caches that depend on the save. */
    val contentsRevision: Long = 0L,
)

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
        val confirmLabel: String = "Confirmar",
        val destructive: Boolean = false,
        val onConfirm: () -> Unit,
    ) : AppDialog

    data class EmulatorCloseWarning(val onContinue: () -> Unit) : AppDialog
    data class CreateSlot(val gameId: String) : AppDialog
    data class RenameSlot(val slot: SaveSlot) : AppDialog
    data class RenameBox(val gameId: String, val boxIndex: Int, val currentName: String) : AppDialog
    data class DeleteGame(val game: Game) : AppDialog
    data class WithdrawToGame(val entry: BankEntry) : AppDialog
    data class QuickActions(val title: String, val actions: List<QuickActionItem>) : AppDialog
    data object ClearCacheConfirm : AppDialog
}

data class QuickActionItem(
    val label: String,
    val destructive: Boolean = false,
    val onSelect: () -> Unit,
)

data class AppUiState(
    val bootDone: Boolean = false,
    val navStack: List<AppRoute> = listOf(AppRoute.Home),
    val games: List<Game> = emptyList(),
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

    /** Text for the blocking overlay while a save is being read or written outside a screen's own loading state. */
    val busyMessage: String?
        get() = when {
            transfer?.busy == true -> if (transfer.copy) "Copiando…" else "Transfiriendo…"
            creating -> "Guardando la criatura…"
            gameScreen.busy -> gameScreen.busyMessage ?: "Trabajando…"
            bank.busy -> bank.busyMessage ?: "Trabajando…"
            addGame.adding -> "Añadiendo partidas…"
            else -> null
        }
}
