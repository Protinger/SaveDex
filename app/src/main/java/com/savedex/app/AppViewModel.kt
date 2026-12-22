package com.savedex.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.savedex.app.audio.Sfx
import com.savedex.app.i18n.AppLanguage
import com.savedex.app.i18n.Languages
import com.savedex.app.i18n.gameTitle
import com.savedex.app.tutorial.TutorialEvent
import com.savedex.app.settings.AppSettings
import com.savedex.app.ui.screens.friendlyStorageError
import com.savedex.core.data.access.StorageAccess
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.Hashing
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.tr
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val SUMMARY_PREFS_NAME = "savedex_summary_refresh"

private var bootShownInProcess = false

/** Summaries cached before place, badges, stars, gender and the Pokédex flags existed carry none of them. */
internal fun SaveContents.lacksNewFields(): Boolean =
    (place == null && badges.isEmpty() && stars == null && trainerGender < 0) || dex.isEmpty()

/**
 * One activity-scoped model so both screens render the same state. The library never reads a save: it shows
 * what [com.savedex.core.domain.SaveSummaryStore] remembers, so the native bridge stays unloaded there.
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    dependencies: AppDependencies,
) : ArchiveViewModelLayer(
    dependencies,
    AppUiState(
        bootDone = bootShownInProcess,
        settings = dependencies.settings.settings.value,
        storageAccess = runCatching { dependencies.storageAccess.currentAccess() }
            .getOrDefault(StorageAccess.Unavailable),
        spriteDownload = dependencies.sprites.downloadState.value,
    ),
) {

    private var hasCompletedInitialResume = false
    private var summaryRefreshJob: Job? = null
    private val summaryPrefs by lazy {
        deps.context.getSharedPreferences(SUMMARY_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun fingerprintKey(gameId: String) = "fp_$gameId"

    private fun stampKey(gameId: String) = "st_$gameId"

    init {
        viewModelScope.launch {
            // The tour teaches the creator, so its example games always have it.
            deps.settings.settings.combine(showExamples) { settings, examples ->
                if (examples) settings.copy(advancedMode = true) else settings
            }.collect { settings -> mutableState.update { it.copy(settings = settings) } }
        }
        viewModelScope.launch {
            deps.settings.settings.map { it.autoBackupHours }.distinctUntilChanged().collect { hours ->
                withContext(Dispatchers.IO) { runCatching { deps.backupScheduler.schedule(hours) } }
            }
        }
        viewModelScope.launch {
            deps.sprites.downloadState.collect { download ->
                mutableState.update { it.copy(spriteDownload = download) }
            }
        }
        viewModelScope.launch {
            combine(deps.saveRepository.observeGames(), showExamples, Languages.current, preferredSaves) { games, examples, _, preferred ->
                val shown = games.visible(examples).map { it.copy(title = gameTitle(it.title)) }
                val played = shown.associate { it.id to File(RealPaths.identity(it.realPath)).lastModified() }
                familiesOf(shown, preferred) { played[it.id] ?: 0L }
            }.flowOn(Dispatchers.IO).collect { families ->
                mutableState.update { state ->
                    val highlighted = families.firstOrNull { family -> family.members.any { it.id == state.highlightedGameId } }
                        ?: families.firstOrNull()
                    state.copy(
                        games = families.flatMap { it.members },
                        families = families,
                        gamesLoaded = true,
                        highlightedGameId = highlighted?.lead?.id,
                    )
                }
            }
        }
        viewModelScope.launch {
            deps.saveRepository.observeSlotCounts().collect { counts -> mutableState.update { it.copy(slotCounts = counts) } }
        }
        viewModelScope.launch {
            deps.summaryStore.observeAll().collect { stored ->
                mutableState.update { state ->
                    state.copy(gameSummaries = stored.mapValues { GameSummary(contents = it.value) })
                }
            }
        }
        viewModelScope.launch {
            // Once the library is known, bring old cached summaries up to date (also covers the first start).
            // The list is passed on: the state may not hold it yet.
            refreshStaleSummaries(deps.saveRepository.observeGames().first { it.isNotEmpty() })
        }
        viewModelScope.launch {
            deps.bankRepository.observeEntries().combine(showExamples) { all, examples ->
                val shown = all.visibleEntries(examples)
                shown to (all - shown.toSet()).map { it.box to it.slot }.toSet()
            }.collect { (entries, hidden) ->
                hiddenBankPositions = hidden
                mutableState.update { state ->
                    val held = state.bank.heldEntryId?.takeIf { id -> entries.any { it.id == id } }
                    state.copy(
                        bank = state.bank.copy(
                            entries = entries,
                            heldEntryId = held,
                            heldInfo = if (held != null) state.bank.heldInfo else null,
                        ),
                    )
                }
            }
        }
    }

    /** One file reached in two ways was registered twice: leaves it once, with all its slots and copies. */
    private suspend fun mergeDuplicateGames() = withContext(Dispatchers.IO) {
        runCatching { deps.mergeDuplicates() }.getOrDefault(emptyMap()).forEach { (gone, kept) -> deps.roms.move(gone, kept) }
    }

    init {
        viewModelScope.launch { mergeDuplicateGames() }
        offerTutorialOnFirstRun()
    }

    fun chooseLanguage() {
        val actions = listOf(null, *AppLanguage.entries.toTypedArray()).map { language ->
            QuickActionItem(language?.endonym ?: tr("Automático")) {
                dismissDialog()
                deps.settings.update { it.copy(language = language) }
                viewModelScope.launch(Dispatchers.IO) { Languages.apply(deps.context, language) }
            }
        }
        mutableState.update { it.copy(dialog = AppDialog.QuickActions(tr("Idioma"), actions)) }
    }

    fun finishBoot() {
        bootShownInProcess = true
        if (current.bootDone) return
        mutableState.update { it.copy(bootDone = true) }
    }

    fun onResume() {
        refreshStorageAccess()
        // The game may have written its first save: store it before anything re-reads the file.
        backUpAfterPlay(then = ::refreshStaleSummaries)
        if (!hasCompletedInitialResume) {
            hasCompletedInitialResume = true
            return
        }
        reloadCurrentContent()
    }

    /**
     * Read-only upkeep of the library cache, one game at a time off the main thread: summaries written by
     * earlier versions lack place, badges, stars and gender, and a save changed by the emulator is stale.
     * Never writes to a save. Skipped while a game is busy or open for editing.
     */
    fun refreshStaleSummaries(games: List<Game> = current.games) {
        if (summaryRefreshJob?.isActive == true) return
        if (games.isEmpty()) return
        summaryRefreshJob = viewModelScope.launch {
            // Read once: each game only rewrites its own row, and decoding every row per game was quadratic.
            val stored = deps.summaryStore.observeAll().first()
            for (game in games) {
                if (current.gameScreen.busy || current.gameScreen.loading || current.transfer?.busy == true || current.creating) break
                val summary = stored[game.id]
                runCatching {
                    withContext(Dispatchers.IO) {
                        val fresh = summary != null && !summary.lacksNewFields()
                        // Untouched since the last time: not even opened.
                        val stamp = deps.realSaveAccess.stamp(game.realPath)?.let { "${game.realPath}:$it" }
                        if (fresh && stamp != null && stamp == summaryPrefs.getString(stampKey(game.id), null)) return@withContext
                        val bytes = deps.realSaveAccess.read(game.realPath) ?: return@withContext
                        val fingerprint = "${bytes.size}:${Hashing.sha256(bytes)}"
                        val known = summaryPrefs.getString(fingerprintKey(game.id), null)
                        if (fresh && known == fingerprint) {
                            if (stamp != null) summaryPrefs.edit().putString(stampKey(game.id), stamp).apply()
                            return@withContext
                        }
                        val contents = deps.inspectSave(game.realPath) ?: return@withContext
                        rememberContents(game.id, contents)
                        summaryPrefs.edit()
                            .putString(fingerprintKey(game.id), fingerprint)
                            .putString(stampKey(game.id), stamp)
                            .apply()
                    }
                }
            }
        }
    }

    /** Waits for the new games to reach the library, then reads the ones whose save is on this device. */
    override fun onLibraryImported() {
        viewModelScope.launch {
            mergeDuplicateGames()
            refreshNewGameFlags()
            refreshStaleSummaries(deps.saveRepository.observeGames().first())
        }
    }

    fun refreshStorageAccess() {
        val access = runCatching { deps.storageAccess.currentAccess() }.getOrDefault(StorageAccess.Unavailable)
        mutableState.update { it.copy(storageAccess = access) }
    }

    /** The emulator may have written while we were away: re-read only what is on screen and needs the save. */
    fun reloadCurrentContent() {
        when (val route = current.currentRoute) {
            is AppRoute.GameDetail -> {
                val game = current.games.firstOrNull { it.id == route.gameId } ?: return
                if (current.gameScreen.busy) return
                if (current.gameScreen.tab == GameTab.SLOTS) {
                    invalidateGameContents(game)
                } else {
                    loadGameContents(game, silent = true)
                }
            }
            AppRoute.AddGame -> {
                val addGame = current.addGame
                if (!addGame.scanAttempted && current.storageAccess != StorageAccess.Unavailable) scanForSaves()
            }
            else -> Unit
        }
    }

    // ---- Navigation ----

    override fun navigateTo(route: AppRoute) {
        if (current.currentRoute == route) return
        if (route == AppRoute.AddGame && inTutorial && !current.tutorialBusy) {
            showToast(tr("Al terminar el tutorial te enseño a añadir las tuyas."))
            return
        }
        mutableState.update {
            val keepsSelection = route == AppRoute.Transfer || route is AppRoute.Create ||
                route == AppRoute.Settings
            it.copy(
                navStack = it.navStack + route,
                detailSheetOpen = false,
                selectedPokemon = if (keepsSelection) it.selectedPokemon else null,
            )
        }
        when (route) {
            is AppRoute.GameDetail -> {
                if (current.gameScreen.gameId != route.gameId) openGameScreen(route.gameId, GameTab.BOXES)
                onTutorialEvent(TutorialEvent.GAME_OPENED)
                if (current.gameScreen.tab == GameTab.SLOTS) onTutorialEvent(TutorialEvent.SLOTS_OPENED)
            }
            AppRoute.AddGame -> {
                refreshStorageAccess()
                mutableState.update { it.copy(addGame = AddGameUiState(manualEmulator = it.addGame.manualEmulator)) }
                if (current.storageAccess != StorageAccess.Unavailable) scanForSaves()
            }
            AppRoute.Settings -> refreshStorageAccess()
            AppRoute.Bank -> {
                lastSparkledKey = null
                if (inTutorial) {
                    // Straight to the creature just sent, wherever the bank had room for it.
                    current.bank.entries.firstOrNull()?.let { entry ->
                        mutableState.update { it.copy(bank = it.bank.copy(boxIndex = entry.box, focusedSlot = entry.slot)) }
                    }
                }
                onBankCellFocused(current.bank.focusedSlot)
                onTutorialEvent(TutorialEvent.BANK_OPENED)
            }
            AppRoute.Home -> {
                closeGameScreen()
                closeTransfer()
                mutableState.update { it.copy(navStack = listOf(AppRoute.Home)) }
            }
            is AppRoute.Create -> if (route.editSlot == null) onTutorialEvent(TutorialEvent.CREATOR_OPENED)
            AppRoute.Transfer -> Unit
        }
    }

    override fun navigateBack(): Boolean {
        if (current.dialog == AppDialog.TutorialWelcome) return true
        if (current.dialog != null) {
            dismissDialog()
            emitSfx(Sfx.Back)
            return true
        }
        if (current.detailSheetOpen) {
            closeDetailSheet()
            emitSfx(Sfx.Close)
            return true
        }
        if (current.busyMessage != null) return true
        if (current.playPicker != null) {
            closePlayPicker()
            emitSfx(Sfx.Back)
            return true
        }
        if (current.pokedex != null) return pokedexBack()
        if (current.navStack.size <= 1) return false

        val leaving = current.currentRoute
        if (leaving is AppRoute.Create && leaving.editSlot != null && current.creatorDirty) {
            mutableState.update {
                it.copy(
                    dialog = AppDialog.Confirm(
                        title = tr("¿Descartar los cambios?"),
                        message = tr("Has modificado este Pokémon y todavía no has guardado. Si sales, los cambios se pierden."),
                        confirmLabel = tr("Descartar"),
                        destructive = true,
                        onConfirm = {
                            mutableState.update { it.copy(creatorDirty = false) }
                            dismissDialog()
                            navigateBack()
                        },
                    ),
                )
            }
            emitSfx(Sfx.Confirm)
            return true
        }
        mutableState.update {
            it.copy(
                navStack = it.navStack.dropLast(1),
                detailSheetOpen = false,
                selectedPokemon = null,
                bank = if (leaving == AppRoute.Bank) it.bank.copy(heldEntryId = null, heldInfo = null) else it.bank,
            )
        }
        when (leaving) {
            is AppRoute.GameDetail -> closeGameScreen()
            AppRoute.Transfer -> closeTransfer()
            else -> Unit
        }
        emitSfx(Sfx.Back)
        restoreRoute(leaving)
        return true
    }

    /** Puts the screen we returned to back in order. */
    private fun restoreRoute(left: AppRoute) {
        when (val route = current.currentRoute) {
            is AppRoute.GameDetail -> {
                if (current.gameScreen.gameId != route.gameId) {
                    openGameScreen(route.gameId, GameTab.BOXES)
                } else if (left == AppRoute.Bank) {
                    // The bank may have written into this game.
                    reloadCurrentContent()
                } else if (current.gameScreen.contents != null) {
                    syncSelectedWithGameFocus()
                }
            }
            AppRoute.Bank -> onBankCellFocused(current.bank.focusedSlot)
            else -> Unit
        }
    }

    fun highlightGame(gameId: String) {
        mutableState.update { it.copy(highlightedGameId = gameId) }
    }

    fun openGame(gameId: String) {
        highlightGame(gameId)
        emitSfx(Sfx.Open)
        navigateTo(AppRoute.GameDetail(gameId))
    }

    /** Opens straight on the slots and versions, which never needs to read the save. */
    fun openGameSlots(gameId: String) {
        highlightGame(gameId)
        emitSfx(Sfx.Open)
        openGameScreen(gameId, GameTab.SLOTS)
        navigateTo(AppRoute.GameDetail(gameId))
    }

    fun closeDetailSheet() {
        mutableState.update { it.copy(detailSheetOpen = false) }
    }

    override fun openDetailSheet() {
        if (current.selectedPokemon == null) return
        mutableState.update { it.copy(detailSheetOpen = true) }
        emitSfx(Sfx.Open)
    }

    // ---- Gamepad actions ----

    fun onActionB(): Boolean {
        if (!current.bootDone) {
            finishBoot()
            return true
        }
        if (current.dialog != null || current.detailSheetOpen) return navigateBack()
        if (current.busyMessage != null) return true
        if (current.currentRoute is AppRoute.GameDetail && current.gameScreen.heldFrom != null) {
            cancelGamePickup()
            return true
        }
        if (current.currentRoute == AppRoute.Bank && current.bank.heldEntryId != null) {
            cancelBankPickup()
            return true
        }
        return navigateBack()
    }

    /** Back on the library root: ask before leaving instead of exiting at once. */
    fun requestExit(onExit: () -> Unit) {
        mutableState.update { it.copy(dialog = exitConfirmDialog { dismissDialog(); onExit() }) }
        emitSfx(Sfx.Open)
    }

    private val acceptsGridInput: Boolean
        get() = current.bootDone && current.dialog == null && !current.detailSheetOpen && current.busyMessage == null &&
            current.playPicker == null

    private fun focusedGameSlot(): SlotRef? {
        val screen = current.gameScreen
        val contents = screen.contents ?: return null
        return when (screen.tab) {
            GameTab.BOXES -> contents.boxes.getOrNull(screen.boxIndex)?.let { SlotRef(it.index, screen.focusedBoxSlot) }
            GameTab.PARTY -> SlotRef(SlotRef.PARTY, screen.focusedPartyIndex)
            GameTab.SLOTS -> null
        }
    }

    fun onActionX(): Boolean {
        if (!acceptsGridInput) return false
        if (current.pokedex != null) return togglePokedexTab()
        return when (current.currentRoute) {
            is AppRoute.GameDetail -> {
                val ref = focusedGameSlot() ?: return false
                val screen = current.gameScreen
                if (screen.heldFrom == null && pokemonAt(screen.contents, ref) == null) return false
                toggleGamePickup(ref)
                true
            }
            AppRoute.Home -> {
                // X plays the highlighted game.
                val gameId = current.highlightedGameId ?: return false
                openPlayPicker(gameId)
                true
            }
            AppRoute.Bank -> {
                val bank = current.bank
                if (bank.heldEntryId == null && bankEntryAt(bank.boxIndex, bank.focusedSlot) == null) return false
                toggleBankPickup(bank.boxIndex, bank.focusedSlot)
                true
            }
            is AppRoute.Create -> creatorShortcuts?.let { it.legalize(); true } ?: false
            else -> false
        }
    }

    /** A button on a grid: drop what is held, otherwise offer the actions for the focused creature. */
    fun onCellConfirm(): Boolean {
        if (!acceptsGridInput) return false
        return when (current.currentRoute) {
            is AppRoute.GameDetail -> {
                val game = current.currentGame ?: return false
                val ref = focusedGameSlot() ?: return false
                val screen = current.gameScreen
                val held = screen.heldFrom
                if (held != null) {
                    dropOn(game, held, ref)
                    true
                } else if (pokemonAt(screen.contents, ref) != null) {
                    syncSelectedWithGameFocus()
                    showInGameQuickActions(game)
                    true
                } else {
                    false
                }
            }
            AppRoute.Bank -> {
                val bank = current.bank
                if (bank.heldEntryId != null) {
                    onBankCellTapped(bank.focusedSlot)
                    true
                } else if (bankEntryAt(bank.boxIndex, bank.focusedSlot) != null) {
                    onBankCellFocused(bank.focusedSlot)
                    showBankQuickActions()
                    true
                } else {
                    false
                }
            }
            else -> false
        }
    }

    fun onActionY(): Boolean {
        if (!current.bootDone || current.dialog != null || current.busyMessage != null) return false
        if (current.playPicker != null) return false
        if (current.pokedex != null) return cyclePokedexFilter()
        return when (val route = current.currentRoute) {
            AppRoute.Home -> {
                val game = current.games.firstOrNull { it.id == current.highlightedGameId } ?: return false
                showGameQuickActions(game)
                true
            }
            is AppRoute.GameDetail -> {
                val game = current.games.firstOrNull { it.id == route.gameId } ?: return false
                showInGameQuickActions(game)
                true
            }
            AppRoute.Bank -> {
                showBankQuickActions()
                true
            }
            is AppRoute.Create -> creatorShortcuts?.let { it.save(); true } ?: false
            else -> false
        }
    }

    fun prevBox(): Boolean = stepBox(-1)

    fun nextBox(): Boolean = stepBox(1)

    private fun stepBox(delta: Int): Boolean {
        if (!acceptsGridInput) return false
        if (current.pokedex != null) return pokedexPage(delta)
        return when (current.currentRoute) {
            is AppRoute.GameDetail -> {
                if (current.gameScreen.tab != GameTab.BOXES) return false
                changeGameBox(delta)
                true
            }
            AppRoute.Bank -> {
                changeBankBox(delta)
                true
            }
            else -> false
        }
    }

    // ---- Pokédex ----

    fun openPokedex() {
        if (current.pokedex != null) return
        mutableState.update { it.copy(pokedex = PokedexUiState(), selectedPokemon = null, detailSheetOpen = false) }
        emitSfx(Sfx.Open)
        onTutorialEvent(TutorialEvent.POKEDEX_OPENED)
    }

    fun closePokedex() {
        mutableState.update { it.copy(pokedex = null) }
    }

    /** Back inside the Pokédex: the detail sheet first, then a game's Pokédex, then the Pokédex itself. */
    private fun pokedexBack(): Boolean {
        val dex = current.pokedex ?: return false
        when {
            dex.detailOpen -> updatePokedex { it.copy(detailOpen = false) }
            dex.gameId != null -> updatePokedex { it.copy(gameId = null, regionalIndex = 0, filter = DexFilter.ALL) }
            else -> closePokedex()
        }
        emitSfx(Sfx.Back)
        return true
    }

    private fun updatePokedex(block: (PokedexUiState) -> PokedexUiState) {
        mutableState.update { state -> state.pokedex?.let { state.copy(pokedex = block(it)) } ?: state }
    }

    fun setPokedexTab(tab: PokedexTab) {
        updatePokedex { it.copy(tab = tab, gameId = null, regionalIndex = 0, filter = DexFilter.ALL, detailOpen = false) }
    }

    private fun togglePokedexTab(): Boolean {
        val dex = current.pokedex ?: return false
        if (dex.gameId != null) return false
        emitSfx(Sfx.Page)
        setPokedexTab(if (dex.tab == PokedexTab.GENERAL) PokedexTab.GAMES else PokedexTab.GENERAL)
        return true
    }

    fun openGameDex(gameId: String) {
        emitSfx(Sfx.Open)
        updatePokedex {
            it.copy(tab = PokedexTab.GAMES, gameId = gameId, regionalIndex = 0, filter = DexFilter.ALL, focusedSpecies = 1)
        }
    }

    fun setRegionalDex(index: Int) {
        updatePokedex {
            it.copy(regionalIndex = index, filter = DexFilter.ALL, moveSeq = it.moveSeq + 1, jumpPages = 0, refocus = false)
        }
    }

    /** From the filter tabs the focus stays where it is; with Y ([refocus]) it follows the cursor into the grid. */
    fun setPokedexFilter(filter: DexFilter, refocus: Boolean = false) {
        updatePokedex { it.copy(filter = filter, moveSeq = it.moveSeq + 1, jumpPages = 0, refocus = refocus) }
    }

    private fun cyclePokedexFilter(): Boolean {
        val dex = current.pokedex ?: return false
        if (dex.tab == PokedexTab.GAMES && dex.gameId == null) return false
        emitSfx(Sfx.Page)
        setPokedexFilter(DexFilter.entries[(dex.filter.ordinal + 1) % DexFilter.entries.size], refocus = true)
        return true
    }

    fun pokedexFocus(species: Int) {
        if (current.pokedex?.focusedSpecies == species) return
        updatePokedex { it.copy(focusedSpecies = species) }
    }

    /** A or a tap on a species. [openSheet] is set when the detail has no screen of its own to live on. */
    fun pokedexSelect(species: Int, openSheet: Boolean) {
        updatePokedex { it.copy(focusedSpecies = species, detailOpen = openSheet) }
        if (openSheet) emitSfx(Sfx.Open)
    }

    fun closePokedexDetail() {
        updatePokedex { it.copy(detailOpen = false) }
    }

    private fun pokedexPage(delta: Int): Boolean {
        val dex = current.pokedex ?: return false
        if (dex.tab == PokedexTab.GAMES && dex.gameId == null) return false
        if (dex.detailOpen) return true
        updatePokedex { it.copy(moveSeq = it.moveSeq + 1, jumpPages = delta, refocus = true) }
        return true
    }

    // ---- Library ----

    fun showGameQuickActions(game: Game) {
        val actions = buildList {
            add(QuickActionItem(tr("Jugar")) {
                dismissDialog()
                openPlayPicker(game.id)
            })
            add(QuickActionItem(tr("Abrir")) {
                dismissDialog()
                openGame(game.id)
            })
            add(QuickActionItem(tr("Partidas y copias")) {
                dismissDialog()
                openGameSlots(game.id)
            })
            if (current.settings.advancedMode) {
                add(QuickActionItem(tr("Crear Pokémon")) {
                    dismissDialog()
                    openCreate(game.id)
                })
            }
            if (!inTutorial) {
                add(QuickActionItem(tr("Elegir la ROM")) {
                    dismissDialog()
                    requestRom(game, slotId = null, missing = false)
                })
            }
            add(QuickActionItem(tr("Quitar de SaveDex"), destructive = true) {
                mutableState.update { it.copy(dialog = AppDialog.DeleteGame(game)) }
            })
        }
        mutableState.update { it.copy(dialog = AppDialog.QuickActions(game.title, actions)) }
        emitSfx(Sfx.Open)
    }

    fun confirmDeleteGame(game: Game) {
        dismissDialog()
        if (inTutorial) {
            showToast(tr("Las partidas de ejemplo se borran solas al terminar."))
            return
        }
        viewModelScope.launch {
            // The card stands for every save of the title.
            val gone = current.familyOf(game.id)?.members?.map { it.id } ?: listOf(game.id)
            runCatching { withContext(Dispatchers.IO) { gone.forEach { deps.deleteGame(it) } } }
                .onSuccess {
                    if (current.gameScreen.gameId in gone) {
                        closeGameScreen()
                        closeTransfer()
                        clearSelection()
                        mutableState.update { it.copy(navStack = listOf(AppRoute.Home)) }
                    }
                    emitSfx(Sfx.Success)
                    showToast(tr("Quitado de SaveDex. El archivo del emulador sigue en su sitio."))
                }
                .onFailure { showError(tr("No se pudo quitar el juego"), friendlyStorageError(it)) }
        }
    }

    // ---- Add game ----

    fun createManageAllFilesIntent(): Intent = deps.storageAccess.createManageAllFilesIntent()
    fun createOpenDocumentTreeIntent(): Intent = deps.storageAccess.createOpenDocumentTreeIntent()
    fun createManualSavePickerIntent(): Intent = deps.emulatorSaves.createManualSavePickerIntent()

    fun onDocumentTreeGranted(uri: Uri) {
        runCatching { deps.storageAccess.onDocumentTreeGranted(uri) }
            .onSuccess {
                refreshStorageAccess()
                showToast(tr("Carpeta añadida"))
                if (current.currentRoute == AppRoute.AddGame) scanForSaves()
            }
            .onFailure { showError(tr("Error de permisos"), friendlyStorageError(it)) }
    }

    fun setManualEmulator(emulator: Emulator) {
        mutableState.update { it.copy(addGame = it.addGame.copy(manualEmulator = emulator)) }
    }

    fun scanForSaves() {
        refreshStorageAccess()
        if (current.addGame.scanning) return
        mutableState.update {
            it.copy(
                addGame = it.addGame.copy(
                    scanning = true,
                    scanAttempted = true,
                    scanProgressText = tr("Buscando partidas de tus emuladores…"),
                ),
            )
        }
        viewModelScope.launch {
            // The games themselves are looked for along with the saves, so playing never has to ask for them.
            launch(Dispatchers.IO) { runCatching { deps.roms.searchDevice() } }
            val result = withContext(Dispatchers.IO) { runCatching { deps.scanner.scan() } }
            result.onSuccess { detected ->
                val known = current.games.map { RealPaths.identity(it.realPath) }.toSet()
                mutableState.update {
                    it.copy(
                        addGame = it.addGame.copy(
                            scanning = false,
                            scanProgressText = null,
                            detectedSaves = detected,
                            selectedPaths = detected.map { save -> save.realPath }.filterNot { p -> RealPaths.identity(p) in known }.toSet(),
                            highlightedPath = detected.firstOrNull()?.realPath,
                        ),
                    )
                }
                if (detected.isNotEmpty()) emitSfx(Sfx.Success)
            }.onFailure { error ->
                mutableState.update {
                    it.copy(addGame = it.addGame.copy(scanning = false, scanProgressText = null))
                }
                showError(tr("Error al buscar"), friendlyStorageError(error))
            }
        }
    }

    fun toggleDetectedSelection(realPath: String) {
        if (current.games.any { RealPaths.identity(it.realPath) == RealPaths.identity(realPath) }) return
        mutableState.update {
            val selected = it.addGame.selectedPaths
            it.copy(
                addGame = it.addGame.copy(
                    selectedPaths = if (realPath in selected) selected - realPath else selected + realPath,
                    highlightedPath = realPath,
                ),
            )
        }
    }

    fun highlightDetectedSave(realPath: String) {
        mutableState.update { it.copy(addGame = it.addGame.copy(highlightedPath = realPath)) }
    }

    fun addSelectedDetectedSaves() {
        val addGame = current.addGame
        if (addGame.adding) return
        val known = current.games.map { RealPaths.identity(it.realPath) }.toSet()
        val toAdd = addGame.detectedSaves.filter { it.realPath in addGame.selectedPaths && RealPaths.identity(it.realPath) !in known }
        if (toAdd.isEmpty()) return

        mutableState.update { it.copy(addGame = it.addGame.copy(adding = true)) }
        viewModelScope.launch {
            var added = 0
            var firstError: Throwable? = null
            withContext(Dispatchers.IO) {
                for (save in toAdd) {
                    runCatching {
                        val game = deps.createGame(
                            title = save.contents.gameName.ifBlank { save.fileName },
                            generation = save.contents.generation.coerceAtLeast(1),
                            sourceEmulator = save.emulator,
                            realPath = save.realPath,
                        )
                        rememberContents(game.id, save.contents)
                    }.onSuccess { added++ }
                        .onFailure { if (firstError == null) firstError = it }
                }
            }
            mutableState.update { it.copy(addGame = it.addGame.copy(adding = false)) }
            if (added > 0) {
                if (current.currentRoute == AppRoute.AddGame) navigateBack()
                emitSfx(Sfx.Success)
                showToast(if (added == 1) tr("1 partida añadida") else tr("{0} partidas añadidas", added))
            }
            firstError?.let { showError(tr("No se pudieron añadir todas"), friendlyStorageError(it)) }
        }
    }

    fun importManualFile(uri: Uri) {
        if (current.addGame.adding) return
        val emulator = current.addGame.manualEmulator
        mutableState.update { it.copy(addGame = it.addGame.copy(adding = true)) }
        viewModelScope.launch {
            var readOnly = false
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val file = checkNotNull(deps.emulatorSaves.importManualSave(uri, emulator)) {
                        tr("No se pudo abrir el archivo elegido.")
                    }
                    if (current.games.any { RealPaths.identity(it.realPath) == RealPaths.identity(file.path) }) return@runCatching null
                    val contents = checkNotNull(deps.inspectSave(file.path)) {
                        tr("SaveDex no reconoce este archivo como una partida.")
                    }
                    val game = deps.createGame(
                        title = contents.gameName.ifBlank { file.fileName },
                        generation = contents.generation.coerceAtLeast(1),
                        sourceEmulator = file.emulator,
                        realPath = file.path,
                    )
                    rememberContents(game.id, contents)
                    readOnly = !file.writable
                    game
                }
            }
            mutableState.update { it.copy(addGame = it.addGame.copy(adding = false)) }
            result.onSuccess { game ->
                if (game == null) {
                    showInfo(tr("Partida ya añadida"), tr("Ese archivo ya está en tu biblioteca."))
                } else {
                    highlightGame(game.id)
                    if (current.currentRoute == AppRoute.AddGame) navigateBack()
                    emitSfx(Sfx.Success)
                    showToast(tr("{0} añadida", game.title))
                    if (readOnly) {
                        showInfo(
                            tr("Solo lectura"),
                            tr("Este origen no deja escribir en el archivo: podrás ver la partida y copiarla, pero " +
                                "no modificarla. Para editarla, cópiala a la memoria del dispositivo y añádela desde allí."),
                        )
                    }
                }
            }.onFailure { showError(tr("No se pudo añadir el archivo"), friendlyStorageError(it)) }
        }
    }

    // ---- Settings and icons ----

    fun updateSettings(block: (AppSettings) -> AppSettings) {
        deps.settings.update(block)
    }

    fun downloadAllSprites() {
        deps.sprites.downloadAll()
    }

    fun cancelSpriteDownload() {
        deps.sprites.cancelDownload()
    }

    fun requestClearSpriteCache() {
        mutableState.update { it.copy(dialog = AppDialog.ClearCacheConfirm) }
        emitSfx(Sfx.Open)
    }

    fun confirmClearSpriteCache() {
        dismissDialog()
        deps.sprites.clearCache()
        emitSfx(Sfx.Success)
        showToast(tr("Iconos borrados"))
    }
}
