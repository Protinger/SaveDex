package com.savedex.app

import android.content.Context
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.savedex.app.audio.Sfx
import com.savedex.app.tutorial.TutorialEvent
import com.savedex.app.tutorial.TutorialSaves
import com.savedex.app.tutorial.TutorialStep
import com.savedex.app.tutorial.TutorialUiState
import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.Game
import com.savedex.core.domain.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TUTORIAL_PREFS = "savedex_tutorial"
private const val KEY_OFFERED = "offered"

/** The first-run guided tour over two example games. */
abstract class TutorialViewModelLayer(
    deps: AppDependencies,
    initialState: AppUiState,
) : PlayViewModelLayer(deps, initialState) {

    private val saves = TutorialSaves(deps)
    private val tutorialPrefs = deps.context.getSharedPreferences(TUTORIAL_PREFS, Context.MODE_PRIVATE)

    /** While true the library and the bank show only the examples; otherwise only what is the user's. */
    protected val showExamples = MutableStateFlow(false)

    /** Set once leftovers of a tour cut short (the process died) are gone. */
    private val leftoversGone = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { saves.delete() } }
            leftoversGone.value = true
        }
        // The last step lives in the screen that adds games; leaving it, with or without them, ends the tour.
        viewModelScope.launch {
            uiState.map { it.tutorial?.step == TutorialStep.ADD_OWN && it.currentRoute != AppRoute.AddGame }
                .distinctUntilChanged()
                .collect { left -> if (left) mutableState.update { it.copy(tutorial = null) } }
        }
    }

    protected fun List<Game>.visible(examples: Boolean): List<Game> = filter { saves.isExample(it) == examples }

    protected fun List<BankEntry>.visibleEntries(examples: Boolean): List<BankEntry> =
        filter { TutorialSaves.isExample(it) == examples }

    /** Offers the tour the first time the app opens with nothing in the library. */
    protected fun offerTutorialOnFirstRun() {
        if (tutorialPrefs.getBoolean(KEY_OFFERED, false)) return
        viewModelScope.launch {
            leftoversGone.first { it }
            uiState.first { it.bootDone && it.gamesLoaded }
            val untouched = current.games.isEmpty() && current.currentRoute == AppRoute.Home && current.dialog == null
            if (untouched) mutableState.update { it.copy(dialog = AppDialog.TutorialWelcome) }
        }
    }

    fun declineTutorial() {
        tutorialPrefs.edit().putBoolean(KEY_OFFERED, true).apply()
        dismissDialog()
        emitSfx(Sfx.Back)
        showToast(tr("Cuando quieras, lo tienes en Ajustes."))
    }

    fun startTutorial() {
        if (current.tutorial != null || current.tutorialBusy) return
        dismissDialog()
        mutableState.update { it.copy(tutorialBusy = true) }
        viewModelScope.launch {
            leftoversGone.first { it }
            val created = withContext(Dispatchers.IO) { runCatching { saves.create() } }
            created.onSuccess { ids ->
                returnToLibrary()
                showExamples.value = true
                mutableState.update {
                    it.copy(tutorial = TutorialUiState(), tutorialBusy = false, highlightedGameId = ids.first())
                }
                emitSfx(Sfx.Success)
            }.onFailure { error ->
                Log.w("SaveDexTutorial", "Example games not created", error)
                withContext(Dispatchers.IO) { runCatching { saves.delete() } }
                mutableState.update { it.copy(tutorialBusy = false) }
                showError(tr("No se pudo preparar el tutorial"), tr("Puedes volver a intentarlo desde Ajustes."))
            }
        }
    }

    final override fun onTutorialEvent(event: TutorialEvent) {
        val step = current.tutorial?.step ?: return
        val next = step.after(event)
        if (next == step) return
        showStep(next)
    }

    /** Shows [step], or the one after it when what it asks for is already on screen. */
    private fun showStep(step: TutorialStep) {
        val done = when (step.waitsFor) {
            TutorialEvent.GAME_OPENED -> current.currentRoute is AppRoute.GameDetail
            TutorialEvent.BANK_OPENED -> current.currentRoute == AppRoute.Bank
            TutorialEvent.SLOTS_OPENED -> current.currentRoute is AppRoute.GameDetail && current.gameScreen.tab == GameTab.SLOTS
            else -> false
        }
        val next = step.next
        if (done && next != null) showStep(next) else mutableState.update { it.copy(tutorial = TutorialUiState(step)) }
    }

    override val inTutorial: Boolean get() = current.tutorial?.usesExamples == true

    /** "Siguiente", or START on the gamepad: explanations advance, tasks offer a way out. */
    fun onTutorialNext(): Boolean {
        val step = current.tutorial?.step ?: return false
        if (current.busyMessage != null || current.dialog != null) return true
        if (step.waitsFor == null) advanceTutorial() else openTutorialMenu()
        return true
    }

    fun openTutorialMenu() {
        val step = current.tutorial?.step ?: return
        if (current.dialog != null) return
        val actions = buildList {
            add(QuickActionItem(tr("Seguir con el tutorial")) { dismissDialog() })
            if (step.waitsFor != null) {
                add(QuickActionItem(tr("Saltar este paso")) { dismissDialog(); advanceTutorial() })
            }
            add(QuickActionItem(tr("Terminar el tutorial"), destructive = true) { dismissDialog(); endTutorial(addOwn = false) })
        }
        mutableState.update { it.copy(dialog = AppDialog.QuickActions(tr("Tutorial"), actions)) }
        emitSfx(Sfx.Open)
    }

    private fun advanceTutorial() {
        val step = current.tutorial?.step ?: return
        when (step) {
            TutorialStep.GOODBYE -> endTutorial(addOwn = true)
            TutorialStep.ADD_OWN -> {
                mutableState.update { it.copy(tutorial = null) }
                emitSfx(Sfx.Success)
            }
            else -> {
                if (step == TutorialStep.WHO_PLAYS) closePlayPicker()
                // Skipping "Jugar" leaves no picker on screen to explain.
                val next = if (step == TutorialStep.PLAY) TutorialStep.POKEDEX else step.next ?: step
                showStep(next)
                emitSfx(Sfx.Page)
            }
        }
    }

    /** Deletes the examples and gives the library back; [addOwn] goes on to the screen that adds the user's games. */
    private fun endTutorial(addOwn: Boolean) {
        if (current.tutorialBusy) return
        if (!inTutorial) {
            mutableState.update { it.copy(tutorial = null) }
            return
        }
        // Only now, so a first run cut short by the system is offered the tour again.
        tutorialPrefs.edit().putBoolean(KEY_OFFERED, true).apply()
        returnToLibrary()
        mutableState.update { it.copy(tutorialBusy = true) }
        viewModelScope.launch {
            withContext(Dispatchers.IO + NonCancellable) { runCatching { saves.delete() } }
            showExamples.value = false
            if (addOwn) navigateTo(AppRoute.AddGame)
            mutableState.update {
                it.copy(
                    tutorial = if (addOwn) TutorialUiState(TutorialStep.ADD_OWN) else null,
                    tutorialBusy = false,
                )
            }
            emitSfx(Sfx.Success)
        }
    }

    /** Closes whatever is open, so nothing on screen refers to a game that is about to appear or vanish. */
    private fun returnToLibrary() {
        closePlayPicker()
        closeGameScreen()
        closeTransfer()
        clearSelection()
        mutableState.update {
            it.copy(
                navStack = listOf(AppRoute.Home),
                pokedex = null,
                dialog = null,
                bank = BankUiState(entries = it.bank.entries),
            )
        }
    }
}
