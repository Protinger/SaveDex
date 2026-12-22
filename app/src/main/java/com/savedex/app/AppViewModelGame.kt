package com.savedex.app

import androidx.lifecycle.viewModelScope
import com.savedex.app.audio.Sfx
import com.savedex.app.tutorial.TutorialEvent
import com.savedex.app.ui.screens.friendlyStorageError
import com.savedex.core.domain.EditResult
import com.savedex.core.domain.Game
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.boxLabel
import com.savedex.core.domain.shownName
import com.savedex.core.domain.slotLabel
import com.savedex.core.domain.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/** Process-wide so a revision never repeats, even after the game screen was closed and reopened. */
private val revisionSeq = AtomicLong()

/** One open game: boxes, party, slots and versions. Only the boxes and party tabs read the save. */
abstract class GameViewModelLayer(
    deps: AppDependencies,
    initialState: AppUiState,
) : AppViewModelBase(deps, initialState) {

    private var slotsJob: Job? = null
    private var loadJob: Job? = null
    private val versionJobs = mutableMapOf<String, Job>()

    /** The open game's slots changed (also fired once when the screen opens). */
    protected open fun onSlotsLoaded(slots: List<SaveSlot>) {}

    protected fun openGameScreen(gameId: String, tab: GameTab) {
        closeGameScreen()
        lastSparkledKey = null
        mutableState.update { it.copy(gameScreen = GameScreenUiState(gameId = gameId, tab = tab)) }
        slotsJob = viewModelScope.launch {
            // The slots of every save of this title, the open one first.
            val members = current.familyOf(gameId)?.members.orEmpty().map { it.id }.filter { it != gameId }
            combine((listOf(gameId) + members).map { deps.saveRepository.observeSlots(it) }) { it.toList().flatten() }.collect { slots ->
                mutableState.update {
                    if (it.gameScreen.gameId != gameId) return@update it
                    it.copy(gameScreen = it.gameScreen.copy(slots = slots))
                }
                onSlotsLoaded(slots)
            }
        }
        if (tab != GameTab.SLOTS) {
            val game = current.games.firstOrNull { it.id == gameId }
            if (game != null) {
                loadGameContents(game, silent = false)
            } else {
                mutableState.update {
                    it.copy(gameScreen = it.gameScreen.copy(loadError = tr("No se encontró el juego.")))
                }
            }
        }
    }

    /** Goes on in another save of the open title: its boxes and party take the place of the current ones. */
    fun openSibling(gameId: String) {
        if (current.gameScreen.gameId == gameId || current.gameScreen.busy) return
        prefer(gameId)
        mutableState.update { state ->
            state.copy(
                navStack = state.navStack.map { if (it is AppRoute.GameDetail) AppRoute.GameDetail(gameId) else it },
                highlightedGameId = gameId,
            )
        }
        clearSelection()
        emitSfx(Sfx.Open)
        openGameScreen(gameId, GameTab.BOXES)
    }

    /** The save [slot] belongs to, which with several saves of a title may not be the open one. */
    private fun gameOf(slot: SaveSlot): Game? = current.games.firstOrNull { it.id == slot.gameId }

    protected fun closeGameScreen() {
        slotsJob?.cancel()
        loadJob?.cancel()
        versionJobs.values.forEach { it.cancel() }
        versionJobs.clear()
        mutableState.update { it.copy(gameScreen = GameScreenUiState()) }
    }

    fun reloadCurrentGame() {
        val game = current.currentGame ?: return
        loadGameContents(game, silent = false)
    }

    protected fun loadGameContents(game: Game, silent: Boolean) {
        loadJob?.cancel()
        mutableState.update {
            if (it.gameScreen.gameId != game.id) return@update it
            val showSpinner = !silent || it.gameScreen.contents == null
            it.copy(gameScreen = it.gameScreen.copy(loading = showSpinner, loadError = null))
        }
        loadJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { inspectAndRemember(game) } }
            val contents = result.getOrNull()
            val error = result.exceptionOrNull()?.let(::friendlyStorageError)
                ?: if (contents == null) tr("SaveDex no reconoció este archivo como una partida válida.") else null
            if (current.gameScreen.gameId != game.id) return@launch
            mutableState.update {
                val lastBox = contents?.boxes?.lastIndex ?: -1
                it.copy(
                    gameScreen = it.gameScreen.copy(
                        loading = false,
                        contents = contents,
                        contentsRevision = revisionSeq.incrementAndGet(),
                        loadError = error,
                        boxIndex = if (lastBox >= 0) it.gameScreen.boxIndex.coerceIn(0, lastBox) else 0,
                    ),
                )
            }
            if (contents != null && current.currentRoute is AppRoute.GameDetail) syncSelectedWithGameFocus()
        }
    }

    /** Forgets what was read, without reading again unless the visible tab needs it. */
    protected fun invalidateGameContents(game: Game) {
        if (current.gameScreen.gameId != game.id) return
        loadJob?.cancel()
        mutableState.update {
            it.copy(
                gameScreen = it.gameScreen.copy(
                    contents = null,
                    loading = false,
                    loadError = null,
                    heldFrom = null,
                    heldInfo = null,
                ),
                selectedPokemon = it.selectedPokemon?.takeIf { selected -> selected.sourceGameId != game.id },
            )
        }
        if (current.gameScreen.tab != GameTab.SLOTS) loadGameContents(game, silent = false)
    }

    /** After a successful edit of [game]'s live save: the bridge is already loaded, so refresh right away. */
    protected fun afterWrite(game: Game) {
        val screen = current.gameScreen
        if (screen.gameId == game.id && screen.contents != null && screen.tab != GameTab.SLOTS) {
            loadGameContents(game, silent = true)
            return
        }
        invalidateGameContents(game)
        viewModelScope.launch { runCatching { inspectAndRemember(game) } }
    }

    fun selectGameTab(tab: GameTab) {
        // What is held survives going from the boxes to the party and back: that is how it changes place.
        val keepsHeld = tab != GameTab.SLOTS
        mutableState.update {
            it.copy(
                gameScreen = it.gameScreen.copy(
                    tab = tab,
                    heldFrom = it.gameScreen.heldFrom.takeIf { keepsHeld },
                    heldInfo = it.gameScreen.heldInfo.takeIf { keepsHeld },
                ),
            )
        }
        if (tab == GameTab.SLOTS) {
            clearSelection()
            onTutorialEvent(TutorialEvent.SLOTS_OPENED)
            return
        }
        val game = current.currentGame ?: return
        if (current.gameScreen.contents == null) {
            if (!current.gameScreen.loading) loadGameContents(game, silent = false)
        } else {
            syncSelectedWithGameFocus()
        }
    }

    fun changeGameBox(delta: Int) {
        val contents = current.gameScreen.contents ?: return
        if (contents.boxes.isEmpty()) return
        val index = current.gameScreen.boxIndex
        val next = (index + delta).mod(contents.boxes.size)
        if (next == index) return
        mutableState.update {
            it.copy(
                gameScreen = it.gameScreen.copy(
                    boxIndex = next,
                    boxSlideDirection = if (delta >= 0) 1 else -1,
                    focusedBoxSlot = 0,
                ),
            )
        }
        emitSfx(Sfx.Page)
        syncSelectedWithGameFocus()
    }

    fun onGameBoxCellFocused(slotIndex: Int) {
        mutableState.update { it.copy(gameScreen = it.gameScreen.copy(focusedBoxSlot = slotIndex)) }
        val screen = current.gameScreen
        val box = screen.contents?.boxes?.getOrNull(screen.boxIndex) ?: return
        val info = box.slots.getOrNull(slotIndex)
        if (info != null && screen.gameId != null) {
            selectPokemon(
                SelectedPokemon(
                    info = info,
                    originLabel = boxLabel(box.name, box.index),
                    sourceGameId = screen.gameId,
                    slotRef = SlotRef(box.index, slotIndex),
                ),
            )
        } else if (screen.heldFrom == null) {
            clearSelection()
        }
    }

    fun onGameBoxCellTapped(slotIndex: Int) {
        val game = current.currentGame ?: return
        val screen = current.gameScreen
        val box = screen.contents?.boxes?.getOrNull(screen.boxIndex) ?: return
        val held = screen.heldFrom
        if (held == null) {
            // A second tap on the same slot opens its menu: with touch alone there is no A or Y button.
            if (slotIndex == screen.focusedBoxSlot && holdsSelection(SlotRef(box.index, slotIndex))) {
                showInGameQuickActions(game)
            } else {
                onGameBoxCellFocused(slotIndex)
            }
            return
        }
        dropOn(game, held, SlotRef(box.index, slotIndex))
    }

    /** True when [ref] is what the actions would act on: the selected creature, or an empty slot with none selected. */
    private fun holdsSelection(ref: SlotRef): Boolean =
        current.selectedPokemon?.slotRef == ref.takeIf { pokemonAt(current.gameScreen.contents, it) != null }

    fun toggleGamePickup(ref: SlotRef) {
        val game = current.currentGame ?: return
        if (current.gameScreen.busy) return
        val held = current.gameScreen.heldFrom
        if (held != null) {
            dropOn(game, held, ref)
            return
        }
        val info = pokemonAt(current.gameScreen.contents, ref) ?: return
        mutableState.update { it.copy(gameScreen = it.gameScreen.copy(heldFrom = ref, heldInfo = info)) }
        emitSfx(Sfx.Pickup)
    }

    fun cancelGamePickup() {
        mutableState.update { it.copy(gameScreen = it.gameScreen.copy(heldFrom = null, heldInfo = null)) }
        emitSfx(Sfx.Close)
    }

    fun onPartyFocused(index: Int) {
        mutableState.update { it.copy(gameScreen = it.gameScreen.copy(focusedPartyIndex = index)) }
        val screen = current.gameScreen
        val info = screen.contents?.party?.getOrNull(index)
        if (info == null) {
            if (screen.heldFrom == null) clearSelection()
            return
        }
        selectPokemon(
            SelectedPokemon(
                info = info,
                originLabel = tr("Equipo · Posición {0}", index + 1),
                sourceGameId = screen.gameId,
                slotRef = SlotRef(SlotRef.PARTY, index),
            ),
        )
    }

    fun onPartyTapped(index: Int) {
        val game = current.currentGame ?: return
        val held = current.gameScreen.heldFrom
        if (held == null) {
            if (holdsSelection(SlotRef(SlotRef.PARTY, index))) showInGameQuickActions(game) else onPartyFocused(index)
            return
        }
        dropOn(game, held, SlotRef(SlotRef.PARTY, index))
    }

    fun dropGameHeldOnBox(slotIndex: Int) {
        val game = current.currentGame ?: return
        val screen = current.gameScreen
        val held = screen.heldFrom ?: return
        val box = screen.contents?.boxes?.getOrNull(screen.boxIndex) ?: return
        dropOn(game, held, SlotRef(box.index, slotIndex))
    }

    protected fun dropOn(game: Game, from: SlotRef, to: SlotRef) {
        if (from == to) {
            cancelGamePickup()
        } else {
            performGameMove(game, from, to)
        }
    }

    protected fun syncSelectedWithGameFocus() {
        when (current.gameScreen.tab) {
            GameTab.BOXES -> onGameBoxCellFocused(current.gameScreen.focusedBoxSlot)
            GameTab.PARTY -> onPartyFocused(current.gameScreen.focusedPartyIndex)
            GameTab.SLOTS -> Unit
        }
    }

    protected fun pokemonAt(contents: SaveContents?, ref: SlotRef): PokemonInfo? = when {
        contents == null -> null
        ref.box == SlotRef.PARTY -> contents.party.getOrNull(ref.slot)
        else -> contents.boxes.firstOrNull { it.index == ref.box }?.slots?.getOrNull(ref.slot)
    }

    private fun setGameBusy(message: String?) {
        mutableState.update {
            it.copy(gameScreen = it.gameScreen.copy(busy = message != null, busyMessage = message))
        }
    }

    private fun performGameMove(game: Game, from: SlotRef, to: SlotRef) {
        withWriteWarning {
            if (current.gameScreen.busy) return@withWriteWarning
            mutableState.update { it.copy(gameScreen = it.gameScreen.copy(heldFrom = null, heldInfo = null)) }
            runEdit(game, tr("Moviendo Pokémon…"), tr("No se pudo mover"), onSuccess = {
                emitSfx(Sfx.Drop)
                showToast(tr("Movimiento guardado"))
                onTutorialEvent(TutorialEvent.MOVED)
            }) { deps.editSave(game.id, listOf(SaveEdit.Move(from, to))) }
        }
    }

    fun requestDepositSelected() = depositSelected(copy = false)

    /** Puts a copy of the selected creature in the bank and leaves the original in place. */
    fun requestCopyToBank() = depositSelected(copy = true)

    private fun depositSelected(copy: Boolean) {
        val game = current.currentGame ?: return
        val selected = current.selectedPokemon ?: return
        val slot = selected.slotRef ?: return
        if (selected.sourceGameId != game.id) return

        val action: () -> Unit = {
            if (!current.gameScreen.busy) {
                mutableState.update {
                    it.copy(
                        detailSheetOpen = false,
                        gameScreen = it.gameScreen.copy(heldFrom = null, heldInfo = null),
                    )
                }
                val name = selected.info.shortName()
                if (copy) {
                    runEdit(game, tr("Copiando al banco…"), tr("No se pudo copiar al banco"), onSuccess = {
                        emitSfx(Sfx.Success)
                        showToast(tr("{0} copiado al banco", name))
                        onTutorialEvent(TutorialEvent.DEPOSITED)
                    }) { deps.deposit(game.id, slot, keepOriginal = true) }
                } else {
                    runEdit(game, tr("Enviando al banco…"), tr("No se pudo enviar al banco"), onSuccess = {
                        emitSfx(Sfx.Success)
                        showToast(tr("{0} enviado al banco", name))
                        onTutorialEvent(TutorialEvent.DEPOSITED)
                    }) { deps.deposit(game.id, slot) }
                }
            }
        }
        // A copy leaves the save untouched, so it needs no warning about the emulator.
        if (copy) action() else withWriteWarning(action)
    }

    private fun runEdit(
        game: Game,
        busyText: String,
        errorTitle: String,
        onSuccess: () -> Unit,
        edit: suspend () -> EditResult,
    ) {
        setGameBusy(busyText)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { edit() } }
            setGameBusy(null)
            result.onSuccess { editResult ->
                when (editResult) {
                    is EditResult.Success -> {
                        afterWrite(game)
                        onSuccess()
                    }
                    is EditResult.Failure ->
                        showError(errorTitle, editErrorText(editResult))
                }
            }.onFailure { showError(errorTitle, friendlyStorageError(it)) }
        }
    }

    fun openRenameBoxDialog() {
        val game = current.currentGame ?: return
        val box = current.gameScreen.contents?.boxes?.getOrNull(current.gameScreen.boxIndex) ?: return
        mutableState.update { it.copy(dialog = AppDialog.RenameBox(game.id, box.index, box.name)) }
        emitSfx(Sfx.Open)
    }

    fun confirmRenameBox(gameId: String, boxIndex: Int, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        dismissDialog()
        val game = current.games.firstOrNull { it.id == gameId } ?: return
        withWriteWarning {
            runEdit(game, tr("Renombrando caja…"), tr("No se pudo renombrar"), onSuccess = {
                emitSfx(Sfx.Success)
                showToast(tr("Caja renombrada"))
            }) { deps.editSave(game.id, listOf(SaveEdit.RenameBox(boxIndex, trimmed))) }
        }
    }

    protected fun showInGameQuickActions(game: Game) {
        val selected = current.selectedPokemon?.takeIf { it.sourceGameId == game.id }
        val screen = current.gameScreen
        val actions = if (selected != null) {
            creatureQuickActions(game, selected)
        } else {
            emptySlotQuickActions(game, screen)
        }
        mutableState.update {
            it.copy(dialog = AppDialog.QuickActions(selected?.info?.shortName() ?: game.title, actions))
        }
        emitSfx(Sfx.Open)
    }

    private fun menuHandlers(game: Game, ref: SlotRef?) = GameMenuHandlers(
        details = { dismissDialog(); openDetailSheet() },
        move = { dismissDialog(); ref?.let { toggleGamePickup(it) } },
        transfer = { dismissDialog(); startTransfer() },
        copyToGame = { dismissDialog(); startCopy() },
        sendToBank = { dismissDialog(); requestDepositSelected() },
        copyToBank = { dismissDialog(); requestCopyToBank() },
        edit = { dismissDialog(); ref?.let { openEdit(game.id, it) } },
        create = { dismissDialog(); openCreate(game.id, into = emptyBoxSlotInFocus()) },
        reload = { dismissDialog(); loadGameContents(game, silent = false) },
        goToBank = { dismissDialog(); navigateTo(AppRoute.Bank) },
        removeGame = { mutableState.update { it.copy(dialog = AppDialog.DeleteGame(game)) } },
    )

    internal fun creatureQuickActions(game: Game, selected: SelectedPokemon): List<QuickActionItem> =
        creatureMenu(current.settings.advancedMode, selected.slotRef != null, menuHandlers(game, selected.slotRef))

    /** With no creature selected the menu carries the game-level actions, so none is lost. */
    internal fun emptySlotQuickActions(game: Game, screen: GameScreenUiState): List<QuickActionItem> =
        emptySlotMenu(
            current.settings.advancedMode,
            screen.tab != GameTab.SLOTS,
            menuHandlers(game, null),
            onEmptySlot = emptyBoxSlotInFocus() != null,
        )

    private fun emptyBoxSlotInFocus(): SlotRef? {
        val screen = current.gameScreen
        val box = screen.contents?.boxes?.getOrNull(screen.boxIndex)?.takeIf { screen.tab == GameTab.BOXES } ?: return null
        val slot = screen.focusedBoxSlot
        return if (slot in box.slots.indices && box.slots[slot] == null) SlotRef(box.index, slot) else null
    }

    // ---- Slots and versions ----

    fun openCreateSlotDialog() {
        val game = current.currentGame ?: return
        mutableState.update { it.copy(dialog = AppDialog.CreateSlot(game.id)) }
        emitSfx(Sfx.Open)
    }

    fun confirmCreateSlot(gameId: String, name: String, seedFromCurrent: Boolean) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        dismissDialog()
        val game = current.games.firstOrNull { it.id == gameId } ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    deps.createSlot(
                        gameId = game.id,
                        name = trimmed,
                        seedFromRealPath = if (seedFromCurrent) game.realPath else null,
                    )
                }
            }.onSuccess {
                emitSfx(Sfx.Success)
                showToast(tr("Partida creada"))
            }.onFailure { showError(tr("No se pudo crear la partida"), friendlyStorageError(it)) }
        }
    }

    fun openRenameSlotDialog(slot: SaveSlot) {
        mutableState.update { it.copy(dialog = AppDialog.RenameSlot(slot)) }
        emitSfx(Sfx.Open)
    }

    fun confirmRenameSlot(slot: SaveSlot, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        dismissDialog()
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { deps.renameSlot(slot.id, trimmed) } }
                .onSuccess {
                    emitSfx(Sfx.Success)
                    showToast(tr("Nombre cambiado"))
                }
                .onFailure { showError(tr("No se pudo cambiar el nombre"), friendlyStorageError(it)) }
        }
    }

    fun requestActivateSlot(slot: SaveSlot) {
        val game = gameOf(slot) ?: return
        mutableState.update {
            it.copy(
                dialog = AppDialog.Confirm(
                    title = tr("Activar \"{0}\"", slotLabel(slot.name)),
                    message = if (current.slotPreviews[slot.id]?.isNewGame == true) {
                        tr("Esta partida está vacía: el juego empezará desde cero (Nueva partida). Antes de cambiar, " +
                            "el estado actual del emulador se guarda en la partida activa.")
                    } else {
                        tr("Antes de cambiar, el estado actual del emulador se guarda en la partida activa.")
                    },
                    confirmLabel = tr("Activar"),
                    onConfirm = {
                        dismissDialog()
                        withWriteWarning { performActivateSlot(game, slot.id) }
                    },
                ),
            )
        }
        emitSfx(Sfx.Open)
    }

    private fun performActivateSlot(game: Game, targetSlotId: String) {
        if (current.gameScreen.busy) return
        setGameBusy(tr("Activando partida…"))
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { deps.activateSlot(game.id, targetSlotId, game.realPath) }
            }
            setGameBusy(null)
            result.onSuccess {
                emitSfx(Sfx.Success)
                invalidateGameContents(game)
                showToast(tr("Partida activada"))
            }.onFailure { showError(tr("No se pudo activar la partida"), friendlyStorageError(it)) }
        }
    }

    fun backupActiveSlot(active: SaveSlot) {
        val game = gameOf(active) ?: return
        if (current.gameScreen.busy) return
        setGameBusy(tr("Creando copia…"))
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { deps.backupSave(active.id, game.realPath) }
            }
            setGameBusy(null)
            result.onSuccess {
                emitSfx(Sfx.Success)
                showToast(tr("Copia de seguridad al día"))
            }.onFailure { showError(tr("No se pudo hacer la copia"), friendlyStorageError(it)) }
        }
    }

    fun toggleSlotHistory(slotId: String) {
        if (current.gameScreen.expandedSlotId == slotId) {
            mutableState.update { it.copy(gameScreen = it.gameScreen.copy(expandedSlotId = null)) }
            return
        }
        mutableState.update { it.copy(gameScreen = it.gameScreen.copy(expandedSlotId = slotId)) }
        if (versionJobs[slotId] != null) return
        versionJobs[slotId] = viewModelScope.launch {
            deps.listVersions(slotId).collect { versions ->
                mutableState.update {
                    it.copy(
                        gameScreen = it.gameScreen.copy(
                            versionsBySlot = it.gameScreen.versionsBySlot + (slotId to versions),
                        ),
                    )
                }
            }
        }
    }

    fun requestRestoreVersion(slot: SaveSlot, versionId: String, formattedDate: String) {
        val game = gameOf(slot) ?: return
        mutableState.update {
            it.copy(
                dialog = AppDialog.Confirm(
                    title = tr("Restaurar versión"),
                    message = tr("Se restaurará la copia del {0}. El estado actual se guarda antes de sobrescribirlo.", formattedDate),
                    confirmLabel = tr("Restaurar"),
                    onConfirm = {
                        dismissDialog()
                        withWriteWarning { performRestoreVersion(game, versionId) }
                    },
                ),
            )
        }
        emitSfx(Sfx.Open)
    }

    private fun performRestoreVersion(game: Game, versionId: String) {
        if (current.gameScreen.busy) return
        setGameBusy(tr("Restaurando versión…"))
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { deps.restoreVersion(versionId, game.realPath) }
            }
            setGameBusy(null)
            result.onSuccess {
                emitSfx(Sfx.Success)
                invalidateGameContents(game)
                showToast(tr("Versión restaurada en el emulador"))
            }.onFailure { showError(tr("No se pudo restaurar"), friendlyStorageError(it)) }
        }
    }
}

internal fun PokemonInfo.shortName(): String = shownName
