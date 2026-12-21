package com.savedex.app

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.savedex.app.audio.Sfx
import com.savedex.app.launch.PreparedLaunch
import com.savedex.app.ui.screens.friendlyStorageError
import com.savedex.core.data.preview.SlotPreview
import com.savedex.core.domain.Game
import com.savedex.core.domain.SaveSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Slot previews, "Nueva partida", deleting slots and launching the emulator through the play picker. */
abstract class PlayViewModelLayer(
    deps: AppDependencies,
    initialState: AppUiState,
) : TransferViewModelLayer(deps, initialState) {

    private var pickerSlotsJob: Job? = null
    private val previewJobs = mutableMapOf<String, Job>()
    private var romSeq = 0L
    private var pendingRom: RomPickRequest? = null

    init {
        viewModelScope.launch {
            deps.saveRepository.observeGames().collect { refreshNewGameFlags() }
        }
    }

    // ---- Nueva partida and slot previews ----

    /** Marks the games whose active slot has no version yet. */
    protected suspend fun refreshNewGameFlags() {
        val ids = withContext(Dispatchers.IO) {
            runCatching {
                current.games.filter { game ->
                    val active = deps.saveRepository.getActiveSlot(game.id)
                    active != null && deps.saveRepository.latestVersion(active.id) == null
                }.map { it.id }.toSet()
            }.getOrDefault(emptySet())
        }
        mutableState.update { if (it.newGameIds == ids) it else it.copy(newGameIds = ids) }
    }

    /** Back in the foreground: the game may have written a first save, so back it up and refresh what shows it. */
    fun backUpAfterPlay(then: () -> Unit = {}) {
        viewModelScope.launch {
            val busy = current.gameScreen.busy || current.transfer?.busy == true || current.creating
            if (!busy) withContext(Dispatchers.IO) { runCatching { deps.autoBackup() } }
            refreshNewGameFlags()
            then()
            current.gameScreen.slots.forEach { loadPreview(it) }
            current.playPicker?.slots?.forEach { loadPreview(it) }
        }
    }

    override fun onSlotsLoaded(slots: List<SaveSlot>) {
        slots.forEach { loadPreview(it) }
        mutableState.update { state ->
            val focused = state.gameScreen.focusedSlotId?.takeIf { id -> slots.any { it.id == id } }
            state.copy(gameScreen = state.gameScreen.copy(focusedSlotId = focused ?: slots.firstOrNull { it.isActive }?.id))
        }
    }

    fun focusSlot(slotId: String) {
        if (current.gameScreen.focusedSlotId == slotId) return
        mutableState.update { it.copy(gameScreen = it.gameScreen.copy(focusedSlotId = slotId)) }
    }

    /** Cached preview first, then a read of the slot's latest backup, off the main thread. */
    protected fun loadPreview(slot: SaveSlot) {
        if (previewJobs[slot.id]?.isActive == true) return
        previewJobs[slot.id] = viewModelScope.launch {
            val preview: SlotPreview = withContext(Dispatchers.IO) {
                runCatching { deps.slotPreviews.cached(slot) ?: deps.slotPreviews.load(slot) }.getOrNull()
            } ?: return@launch
            mutableState.update { it.copy(slotPreviews = it.slotPreviews + (slot.id to preview)) }
        }
    }

    // ---- Deleting slots ----

    fun requestDeleteSlot(slot: SaveSlot) {
        if (slot.isActive) {
            showError(
                "No se puede borrar la partida activa",
                "\"${slot.name}\" es la partida que usa el emulador ahora. Activa otra partida primero y " +
                    "después podrás borrarla.",
            )
            return
        }
        mutableState.update {
            it.copy(
                dialog = AppDialog.Confirm(
                    title = "¿Borrar \"${slot.name}\"?",
                    message = "Se borran la partida y todas sus copias guardadas en SaveDex. No se puede deshacer. " +
                        "El archivo del emulador no se toca.",
                    confirmLabel = "Borrar",
                    destructive = true,
                    onConfirm = {
                        dismissDialog()
                        performDeleteSlot(slot)
                    },
                ),
            )
        }
        emitSfx(Sfx.Open)
    }

    private fun performDeleteSlot(slot: SaveSlot) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { deps.deleteSlot(slot.id) } }
                .onSuccess {
                    mutableState.update {
                        it.copy(
                            slotPreviews = it.slotPreviews - slot.id,
                            gameScreen = it.gameScreen.copy(
                                expandedSlotId = it.gameScreen.expandedSlotId?.takeIf { id -> id != slot.id },
                                focusedSlotId = it.gameScreen.focusedSlotId?.takeIf { id -> id != slot.id },
                            ),
                        )
                    }
                    emitSfx(Sfx.Success)
                    showToast("Partida borrada")
                }
                .onFailure { showError("No se pudo borrar la partida", friendlyStorageError(it)) }
        }
    }

    // ---- Play picker ----

    fun openPlayPicker(gameId: String) {
        val game = current.games.firstOrNull { it.id == gameId } ?: return
        if (current.playPicker != null || current.busyMessage != null) return
        mutableState.update { it.copy(playPicker = PlayPickerUiState(game.id)) }
        emitSfx(Sfx.Open)
        pickerSlotsJob?.cancel()
        pickerSlotsJob = viewModelScope.launch {
            var first = true
            deps.saveRepository.observeSlots(game.id).collect { raw ->
                val slots = raw.sortedWith(compareByDescending<SaveSlot> { it.isActive }.thenBy { it.name.lowercase() })
                mutableState.update { state ->
                    val picker = state.playPicker?.takeIf { it.gameId == game.id } ?: return@update state
                    val index = if (first) 0 else picker.focusedIndex.coerceIn(0, slots.size)
                    state.copy(playPicker = picker.copy(slots = slots, focusedIndex = index))
                }
                first = false
                slots.forEach { loadPreview(it) }
            }
        }
    }

    fun closePlayPicker() {
        if (current.playPicker == null) return
        pickerSlotsJob?.cancel()
        mutableState.update { it.copy(playPicker = null) }
    }

    fun focusPlayPicker(index: Int) {
        mutableState.update { state ->
            val picker = state.playPicker ?: return@update state
            val clamped = index.coerceIn(0, picker.slots.size)
            if (clamped == picker.focusedIndex) state else state.copy(playPicker = picker.copy(focusedIndex = clamped))
        }
    }

    /** A or a tap on tile [index]: play that slot, or ask a name for a new one. */
    fun choosePlayPickerIndex(index: Int) {
        val picker = current.playPicker ?: return
        val slot = picker.slots.getOrNull(index)
        if (slot != null) {
            playSlot(picker.gameId, slot.id)
        } else {
            val taken = picker.slots.map { it.name.lowercase() }.toSet()
            val suggestion = generateSequence(picker.slots.size + 1) { it + 1 }
                .map { "Partida $it" }.first { it.lowercase() !in taken }
            mutableState.update { it.copy(dialog = AppDialog.NewPlaySlot(picker.gameId, suggestion)) }
            emitSfx(Sfx.Open)
        }
    }

    fun confirmNewPlaySlot(gameId: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        dismissDialog()
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { deps.createSlot(gameId = gameId, name = trimmed) } }
                .onSuccess { playSlot(gameId, it.id) }
                .onFailure { showError("No se pudo crear la partida", friendlyStorageError(it)) }
        }
    }

    private fun setPlayBusy(busy: Boolean) {
        mutableState.update { it.copy(playBusy = busy) }
    }

    /**
     * Plays [slotId] of [gameId]: finds the ROM and the emulator first (so a failure changes nothing), stops a
     * backgrounded emulator, activates the slot if needed and opens the game.
     */
    fun playSlot(gameId: String, slotId: String) {
        val game = current.games.firstOrNull { it.id == gameId } ?: return
        if (current.busyMessage != null) return
        setPlayBusy(true)
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { prepareAndSwitch(game, slotId) }
            setPlayBusy(false)
            when (outcome) {
                is PlayOutcome.NeedsRom -> requestRom(game, slotId)
                is PlayOutcome.Error -> showError(outcome.title, outcome.message)
                PlayOutcome.Launched -> {
                    closePlayPicker()
                    emitSfx(Sfx.Success)
                    refreshNewGameFlags()
                    current.currentGame?.takeIf { it.id == game.id }?.let { invalidateGameContents(it) }
                }
            }
        }
    }

    private sealed interface PlayOutcome {
        data object Launched : PlayOutcome
        data object NeedsRom : PlayOutcome
        data class Error(val title: String, val message: String) : PlayOutcome
    }

    private suspend fun prepareAndSwitch(game: Game, slotId: String): PlayOutcome {
        val prepared = deps.launcher.prepare(game)
        val ready = when (prepared) {
            is PreparedLaunch.NeedsRom -> return PlayOutcome.NeedsRom
            is PreparedLaunch.Failed -> return PlayOutcome.Error("No se puede abrir el juego", prepared.message)
            is PreparedLaunch.Ready -> prepared
        }
        val switched = runCatching {
            val active = deps.saveRepository.getActiveSlot(game.id)
            if (active?.id != slotId) {
                // A backgrounded emulator would flush its old in-memory save over the file we are about to swap.
                deps.launcher.stopBackgroundEmulator(game)
                deps.activateSlot(game.id, slotId, game.realPath)
            }
        }
        switched.exceptionOrNull()?.let {
            return PlayOutcome.Error("No se pudo activar la partida", friendlyStorageError(it))
        }
        return deps.launcher.launch(ready.plan).fold(
            onSuccess = { PlayOutcome.Launched },
            onFailure = {
                PlayOutcome.Error(
                    "No se pudo abrir el emulador",
                    "La partida está lista, pero el emulador no se abrió: ${it.message ?: "error desconocido"}.",
                )
            },
        )
    }

    // ---- ROM picking ----

    private fun requestRom(game: Game, slotId: String?) {
        romSeq++
        showToast("No encuentro la ROM de ${game.title}. Elígela una vez y SaveDex la recordará.")
        mutableState.update { it.copy(romPick = RomPickRequest(game.id, slotId, romSeq)) }
    }

    /** The activity is about to show the file picker for the pending request. */
    fun takeRomPick() {
        pendingRom = current.romPick
        mutableState.update { it.copy(romPick = null) }
    }

    fun createRomPickIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
    }

    fun onRomPicked(uri: Uri?) {
        val request = pendingRom ?: return
        pendingRom = null
        if (uri == null) return
        deps.roms.remember(request.gameId, uri)
        request.slotId?.let { playSlot(request.gameId, it) }
    }
}
