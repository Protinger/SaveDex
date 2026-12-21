package com.savedex.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.savedex.app.audio.Sfx
import com.savedex.app.settings.AppSettings
import com.savedex.app.ui.screens.friendlyStorageError
import com.savedex.core.data.access.StorageAccess
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.Hashing
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SlotRef
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
) : PlayViewModelLayer(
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

    init {
        viewModelScope.launch {
            deps.settings.settings.collect { settings -> mutableState.update { it.copy(settings = settings) } }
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
            deps.saveRepository.observeGames().collect { games ->
                mutableState.update { state ->
                    val highlighted = state.highlightedGameId?.takeIf { id -> games.any { it.id == id } }
                        ?: games.firstOrNull()?.id
                    state.copy(games = games, gamesLoaded = true, highlightedGameId = highlighted)
                }
            }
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
            deps.bankRepository.observeEntries().collect { entries ->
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
                        val bytes = deps.realSaveAccess.read(game.realPath) ?: return@withContext
                        val fingerprint = "${bytes.size}:${Hashing.sha256(bytes)}"
                        val known = summaryPrefs.getString(fingerprintKey(game.id), null)
                        if (summary != null && !summary.lacksNewFields() && known == fingerprint) return@withContext
                        val contents = deps.inspectSave(game.realPath) ?: return@withContext
                        rememberContents(game.id, contents)
                        summaryPrefs.edit().putString(fingerprintKey(game.id), fingerprint).apply()
                    }
                }
            }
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
            is AppRoute.GameDetail -> if (current.gameScreen.gameId != route.gameId) {
                openGameScreen(route.gameId, GameTab.BOXES)
            }
            AppRoute.AddGame -> {
                refreshStorageAccess()
                mutableState.update { it.copy(addGame = AddGameUiState(manualEmulator = it.addGame.manualEmulator)) }
                if (current.storageAccess != StorageAccess.Unavailable) scanForSaves()
            }
            AppRoute.Settings -> refreshStorageAccess()
            AppRoute.Bank -> {
                lastSparkledKey = null
                onBankCellFocused(current.bank.focusedSlot)
            }
            AppRoute.Home -> {
                closeGameScreen()
                closeTransfer()
                mutableState.update { it.copy(navStack = listOf(AppRoute.Home)) }
            }
            AppRoute.Transfer, is AppRoute.Create -> Unit
        }
    }

    override fun navigateBack(): Boolean {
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
                        title = "¿Descartar los cambios?",
                        message = "Has modificado este Pokémon y todavía no has guardado. Si sales, los cambios se pierden.",
                        confirmLabel = "Descartar",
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
            add(QuickActionItem("Jugar") {
                dismissDialog()
                openPlayPicker(game.id)
            })
            add(QuickActionItem("Abrir") {
                dismissDialog()
                openGame(game.id)
            })
            add(QuickActionItem("Partidas y copias") {
                dismissDialog()
                openGameSlots(game.id)
            })
            if (current.settings.advancedMode) {
                add(QuickActionItem("Crear criatura") {
                    dismissDialog()
                    openCreate(game.id)
                })
            }
            add(QuickActionItem("Quitar de SaveDex", destructive = true) {
                mutableState.update { it.copy(dialog = AppDialog.DeleteGame(game)) }
            })
        }
        mutableState.update { it.copy(dialog = AppDialog.QuickActions(game.title, actions)) }
        emitSfx(Sfx.Open)
    }

    fun confirmDeleteGame(game: Game) {
        dismissDialog()
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { deps.deleteGame(game.id) } }
                .onSuccess {
                    if (current.gameScreen.gameId == game.id) {
                        closeGameScreen()
                        closeTransfer()
                        clearSelection()
                        mutableState.update { it.copy(navStack = listOf(AppRoute.Home)) }
                    }
                    emitSfx(Sfx.Success)
                    showToast("Quitado de SaveDex. El archivo del emulador sigue en su sitio.")
                }
                .onFailure { showError("No se pudo quitar el juego", friendlyStorageError(it)) }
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
                showToast("Carpeta añadida")
                if (current.currentRoute == AppRoute.AddGame) scanForSaves()
            }
            .onFailure { showError("Error de permisos", friendlyStorageError(it)) }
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
                    scanProgressText = "Buscando partidas de tus emuladores…",
                ),
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { deps.scanner.scan() } }
            result.onSuccess { detected ->
                val known = current.games.map { it.realPath }.toSet()
                mutableState.update {
                    it.copy(
                        addGame = it.addGame.copy(
                            scanning = false,
                            scanProgressText = null,
                            detectedSaves = detected,
                            selectedPaths = detected.map { save -> save.realPath }.filterNot { p -> p in known }.toSet(),
                            highlightedPath = detected.firstOrNull()?.realPath,
                        ),
                    )
                }
                if (detected.isNotEmpty()) emitSfx(Sfx.Success)
            }.onFailure { error ->
                mutableState.update {
                    it.copy(addGame = it.addGame.copy(scanning = false, scanProgressText = null))
                }
                showError("Error al buscar", friendlyStorageError(error))
            }
        }
    }

    fun toggleDetectedSelection(realPath: String) {
        if (current.games.any { it.realPath == realPath }) return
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
        val known = current.games.map { it.realPath }.toSet()
        val toAdd = addGame.detectedSaves.filter { it.realPath in addGame.selectedPaths && it.realPath !in known }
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
                showToast(if (added == 1) "1 partida añadida" else "$added partidas añadidas")
            }
            firstError?.let { showError("No se pudieron añadir todas", friendlyStorageError(it)) }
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
                        "No se pudo abrir el archivo elegido."
                    }
                    if (current.games.any { it.realPath == file.path }) return@runCatching null
                    val contents = checkNotNull(deps.inspectSave(file.path)) {
                        "SaveDex no reconoce este archivo como una partida."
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
                    showInfo("Partida ya añadida", "Ese archivo ya está en tu biblioteca.")
                } else {
                    highlightGame(game.id)
                    if (current.currentRoute == AppRoute.AddGame) navigateBack()
                    emitSfx(Sfx.Success)
                    showToast("${game.title} añadida")
                    if (readOnly) {
                        showInfo(
                            "Solo lectura",
                            "Este origen no deja escribir en el archivo: podrás ver la partida y copiarla, pero " +
                                "no modificarla. Para editarla, cópiala a la memoria del dispositivo y añádela desde allí.",
                        )
                    }
                }
            }.onFailure { showError("No se pudo añadir el archivo", friendlyStorageError(it)) }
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
        showToast("Iconos borrados")
    }
}
