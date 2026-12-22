package com.savedex.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savedex.app.audio.Sfx
import com.savedex.app.tutorial.TutorialEvent
import com.savedex.app.ui.screens.friendlyEditError
import com.savedex.core.domain.EditResult
import com.savedex.core.domain.Game
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SlotRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREFS_NAME = "savedex_app_prefs"
private const val KEY_WRITE_WARNING_SHOWN = "write_warning_shown"
private const val KEY_PREFERRED = "preferred_saves"
private const val TOAST_MILLIS = 2_600L
private val DETAILED_CODES = setOf("IO", "VERIFY_FAILED", "BOXES_FULL")

/** State, feedback and shared helpers. Collectors are started by [AppViewModel] once every layer exists. */
abstract class AppViewModelBase(
    protected val deps: AppDependencies,
    initialState: AppUiState,
) : ViewModel() {

    protected val mutableState = MutableStateFlow(initialState)
    val uiState: StateFlow<AppUiState> = mutableState.asStateFlow()
    protected val current: AppUiState get() = mutableState.value

    private val prefs = deps.context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var toastJob: Job? = null
    private var sfxSeq = 0L
    private var sparkleSeq = 0L
    protected var lastSparkledKey: String? = null

    /** The saves the user last chose, one per title at most: each leads its title in the library. */
    protected val preferredSaves = MutableStateFlow(prefs.getStringSet(KEY_PREFERRED, null).orEmpty().toSet())

    /** Makes [gameId] the save its title shows and plays from now on. */
    protected fun prefer(gameId: String) {
        val family = current.familyOf(gameId) ?: return
        if (inTutorial || family.members.size < 2) return
        val chosen = preferredSaves.value - family.members.map { it.id }.toSet() + gameId
        if (chosen == preferredSaves.value) return
        preferredSaves.value = chosen
        prefs.edit().putStringSet(KEY_PREFERRED, chosen).apply()
    }

    abstract fun navigateTo(route: AppRoute)
    abstract fun navigateBack(): Boolean
    abstract fun openDetailSheet()
    abstract fun startTransfer()
    abstract fun startCopy()
    abstract fun openCreate(gameId: String, into: SlotRef? = null)
    abstract fun openEdit(gameId: String, slot: SlotRef)

    /** Hook for the guided tour: something a step may be waiting for has just happened. */
    protected abstract fun onTutorialEvent(event: TutorialEvent)

    /** The library holds the tour's example games: nothing may leave the app or reach an emulator. */
    protected abstract val inTutorial: Boolean

    fun dismissDialog() {
        mutableState.update { it.copy(dialog = null) }
    }

    fun dismissToast() {
        mutableState.update { it.copy(toast = null) }
    }

    protected fun emitSfx(sfx: Sfx) {
        sfxSeq++
        mutableState.update { it.copy(sfxEvent = sfxSeq to sfx) }
    }

    protected fun showError(title: String, message: String) {
        mutableState.update { it.copy(dialog = AppDialog.Error(title, message)) }
        emitSfx(Sfx.Error)
    }

    /**
     * The use cases explain failed writes in detail (whether anything changed matters). The bridge's messages
     * for the remaining codes are not user-facing, so those get our own wording.
     */
    protected fun editErrorText(failure: EditResult.Failure, alsoDetailed: Set<String> = emptySet()): String =
        if (failure.code in DETAILED_CODES || failure.code in alsoDetailed) {
            failure.message.ifBlank { friendlyEditError(failure.code, "") }
        } else {
            friendlyEditError(failure.code, failure.message)
        }

    protected fun showInfo(title: String, message: String) {
        mutableState.update { it.copy(dialog = AppDialog.Info(title, message)) }
        emitSfx(Sfx.Open)
    }

    protected fun showToast(message: String) {
        toastJob?.cancel()
        mutableState.update { it.copy(toast = message) }
        toastJob = viewModelScope.launch {
            delay(TOAST_MILLIS)
            mutableState.update { if (it.toast == message) it.copy(toast = null) else it }
        }
    }

    /** Asks once, ever, to close the emulator before the first write. */
    protected fun withWriteWarning(action: () -> Unit) {
        if (inTutorial || prefs.getBoolean(KEY_WRITE_WARNING_SHOWN, false)) {
            action()
            return
        }
        mutableState.update {
            it.copy(
                dialog = AppDialog.EmulatorCloseWarning(
                    onContinue = {
                        prefs.edit().putBoolean(KEY_WRITE_WARNING_SHOWN, true).apply()
                        dismissDialog()
                        action()
                    },
                ),
            )
        }
        emitSfx(Sfx.Confirm)
    }

    protected fun selectPokemon(selected: SelectedPokemon) {
        val key = "${selected.originLabel}|${selected.slotRef}|${selected.bankEntryId}|" +
            "${selected.info.species}|${selected.info.form}|${selected.info.shiny}"
        val sparkle = selected.info.shiny && key != lastSparkledKey
        if (sparkle) {
            lastSparkledKey = key
            sparkleSeq++
        }
        mutableState.update {
            it.copy(
                selectedPokemon = selected,
                sparkleEventId = if (sparkle) sparkleSeq else it.sparkleEventId,
            )
        }
    }

    protected fun clearSelection() {
        lastSparkledKey = null
        mutableState.update { it.copy(selectedPokemon = null, detailSheetOpen = false) }
    }

    /**
     * Reads [game]'s save through the native bridge and refreshes the library cache with it. Only call from
     * places allowed to load the bridge: boxes and party, transfers, add-game and advanced mode.
     */
    protected suspend fun inspectAndRemember(game: Game): SaveContents? = withContext(Dispatchers.IO) {
        deps.inspectSave(game.realPath)?.also { rememberContents(game.id, it) }
    }

    protected suspend fun rememberContents(gameId: String, contents: SaveContents) {
        runCatching { deps.summaryStore.put(gameId, contents.copy(boxes = emptyList())) }
    }
}
