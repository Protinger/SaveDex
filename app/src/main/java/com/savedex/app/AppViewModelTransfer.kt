package com.savedex.app

import androidx.lifecycle.viewModelScope
import com.savedex.app.audio.Sfx
import com.savedex.app.i18n.gameTitle
import com.savedex.app.tutorial.TutorialEvent
import com.savedex.app.ui.screens.friendlyStorageError
import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.EditResult
import com.savedex.core.domain.ExportedPokemon
import com.savedex.core.domain.Game
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SlotRef
import com.savedex.core.domain.slotLabel
import com.savedex.core.domain.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything that moves creatures out of one place into another: bank, transfers and created creatures. */
class CreatorShortcuts(val legalize: () -> Unit, val save: () -> Unit)

abstract class TransferViewModelLayer(
    deps: AppDependencies,
    initialState: AppUiState,
) : GameViewModelLayer(deps, initialState) {

    private var transferSlotsJob: Job? = null

    /** Bank positions taken by entries the screen is not showing: the user's own, during the guided tour. */
    protected var hiddenBankPositions: Set<Pair<Int, Int>> = emptySet()

    // ---- Bank ----

    fun changeBankBox(delta: Int) {
        val index = current.bank.boxIndex
        val next = (index + delta).mod(BankRepository.BOXES)
        if (next == index) return
        mutableState.update {
            it.copy(
                bank = it.bank.copy(
                    boxIndex = next,
                    boxSlideDirection = if (delta >= 0) 1 else -1,
                    focusedSlot = 0,
                ),
            )
        }
        emitSfx(Sfx.Page)
        onBankCellFocused(0)
    }

    fun onBankCellFocused(slotIndex: Int) {
        mutableState.update { it.copy(bank = it.bank.copy(focusedSlot = slotIndex)) }
        val entry = bankEntryAt(current.bank.boxIndex, slotIndex)
        if (entry != null) {
            selectPokemon(
                SelectedPokemon(
                    info = entry.info,
                    originLabel = tr("Banco · Caja {0} · {1}", entry.box + 1, gameTitle(entry.originGame)),
                    bankEntryId = entry.id,
                ),
            )
        } else if (current.bank.heldEntryId == null) {
            clearSelection()
        }
    }

    fun onBankCellTapped(slotIndex: Int) {
        val heldId = current.bank.heldEntryId
        if (heldId == null) {
            val entry = bankEntryAt(current.bank.boxIndex, slotIndex)
            // A second tap opens the menu, as in a game's boxes.
            if (entry != null && current.selectedPokemon?.bankEntryId == entry.id) {
                showBankQuickActions()
            } else {
                onBankCellFocused(slotIndex)
            }
            return
        }
        dropBankEntry(heldId, current.bank.boxIndex, slotIndex)
    }

    fun toggleBankPickup(box: Int, slot: Int) {
        val heldId = current.bank.heldEntryId
        if (heldId != null) {
            dropBankEntry(heldId, box, slot)
            return
        }
        val entry = bankEntryAt(box, slot) ?: return
        mutableState.update {
            it.copy(bank = it.bank.copy(heldEntryId = entry.id, heldInfo = entry.info))
        }
        emitSfx(Sfx.Pickup)
    }

    fun cancelBankPickup() {
        mutableState.update { it.copy(bank = it.bank.copy(heldEntryId = null, heldInfo = null)) }
        emitSfx(Sfx.Close)
    }

    protected fun bankEntryAt(box: Int, slot: Int): BankEntry? =
        current.bank.entries.firstOrNull { it.box == box && it.slot == slot }

    private fun dropBankEntry(entryId: String, box: Int, slot: Int) {
        val entry = current.bank.entries.firstOrNull { it.id == entryId }
        if (entry != null && entry.box == box && entry.slot == slot) {
            cancelBankPickup()
            return
        }
        mutableState.update { it.copy(bank = it.bank.copy(heldEntryId = null, heldInfo = null)) }
        if (inTutorial && (box to slot) in hiddenBankPositions) {
            showToast(tr("Ese hueco está ocupado. Prueba con otro."))
            return
        }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { deps.bankRepository.move(entryId, box, slot) } }
                .onSuccess { emitSfx(Sfx.Drop) }
                .onFailure { showError(tr("Error en el banco"), friendlyStorageError(it)) }
        }
    }

    fun openWithdrawDialog() {
        val entryId = current.selectedPokemon?.bankEntryId ?: return
        val entry = current.bank.entries.firstOrNull { it.id == entryId } ?: return
        if (current.games.isEmpty()) {
            showInfo(tr("Sin partidas"), tr("Añade primero una partida para enviar Pokémon desde el banco."))
            return
        }
        mutableState.update { it.copy(dialog = AppDialog.WithdrawToGame(entry), detailSheetOpen = false) }
        emitSfx(Sfx.Open)
    }

    fun findFirstFreeSlot(game: Game, onResult: (SlotRef?) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { inspectAndRemember(game) } }
            val contents = result.getOrNull()
            if (contents == null) {
                showError(
                    tr("No se pudo leer"),
                    result.exceptionOrNull()?.let(::friendlyStorageError)
                        ?: tr("SaveDex no pudo leer la partida {0}.", game.title),
                )
                onResult(null)
                return@launch
            }
            val free = firstFreeBoxSlot(contents)
            if (free == null) {
                showError(tr("Cajas llenas"), tr("No quedan huecos libres en las cajas de {0}.", game.title))
            }
            onResult(free)
        }
    }

    private fun SaveContents.isFree(ref: SlotRef): Boolean {
        val slots = boxes.firstOrNull { it.index == ref.box }?.slots ?: return false
        return ref.slot in slots.indices && slots[ref.slot] == null
    }

    /** Moves the cursor of the open game to [ref], so the user sees where the new creature landed. */
    private fun focusBoxSlot(gameId: String, ref: SlotRef) {
        val screen = current.gameScreen
        val page = screen.contents?.boxes?.indexOfFirst { it.index == ref.box } ?: -1
        if (screen.gameId != gameId || page < 0) return
        mutableState.update { it.copy(gameScreen = it.gameScreen.copy(boxIndex = page, focusedBoxSlot = ref.slot)) }
    }

    private fun firstFreeBoxSlot(contents: SaveContents): SlotRef? {
        for (box in contents.boxes) {
            val index = box.slots.indexOfFirst { it == null }
            if (index >= 0) return SlotRef(box.index, index)
        }
        return null
    }

    private fun setBankBusy(message: String?) {
        mutableState.update { it.copy(bank = it.bank.copy(busy = message != null, busyMessage = message)) }
    }

    fun withdrawToFirstFree(entry: BankEntry, game: Game) {
        dismissDialog()
        withWriteWarning {
            if (current.bank.busy) return@withWriteWarning
            setBankBusy(tr("Buscando hueco libre…"))
            findFirstFreeSlot(game) { slot ->
                if (slot == null) setBankBusy(null) else executeWithdraw(entry, game, slot)
            }
        }
    }

    fun withdrawToSlot(entry: BankEntry, game: Game, slotRef: SlotRef) {
        dismissDialog()
        withWriteWarning {
            if (!current.bank.busy) executeWithdraw(entry, game, slotRef)
        }
    }

    private fun executeWithdraw(entry: BankEntry, game: Game, slotRef: SlotRef) {
        setBankBusy(tr("Enviando a {0}…", game.title))
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { deps.withdraw(entry.id, game.id, slotRef) }
            }
            setBankBusy(null)
            result.onSuccess { editResult ->
                when (editResult) {
                    is EditResult.Success -> {
                        clearSelection()
                        afterWrite(game)
                        emitSfx(Sfx.Success)
                        showToast(tr("{0} enviado a {1}", entry.info.shortName(), game.title))
                        onTutorialEvent(TutorialEvent.WITHDRAWN)
                    }
                    is EditResult.Failure ->
                        showError(tr("No se pudo enviar"), editErrorText(editResult))
                }
            }.onFailure { showError(tr("No se pudo enviar"), friendlyStorageError(it)) }
        }
    }

    protected fun showBankQuickActions() {
        val entryId = current.selectedPokemon?.bankEntryId
        val entry = current.bank.entries.firstOrNull { it.id == entryId }
        val actions = buildList {
            if (entry != null) {
                add(QuickActionItem(tr("Ver detalles")) {
                    dismissDialog()
                    openDetailSheet()
                })
                add(QuickActionItem(tr("Mover")) {
                    dismissDialog()
                    toggleBankPickup(entry.box, entry.slot)
                })
                add(QuickActionItem(tr("Enviar a una partida")) {
                    dismissDialog()
                    openWithdrawDialog()
                })
                add(QuickActionItem(tr("Liberar"), destructive = true) { requestReleaseFromBank(entry) })
            } else {
                add(QuickActionItem(tr("Caja anterior")) {
                    dismissDialog()
                    changeBankBox(-1)
                })
                add(QuickActionItem(tr("Caja siguiente")) {
                    dismissDialog()
                    changeBankBox(1)
                })
            }
        }
        mutableState.update {
            it.copy(dialog = AppDialog.QuickActions(entry?.info?.shortName() ?: tr("Banco SaveDex"), actions))
        }
        emitSfx(Sfx.Open)
    }

    /** Deletes a creature from the bank for good; games are never touched. */
    fun requestReleaseFromBank(entry: BankEntry) {
        if (current.bank.busy) return
        val name = entry.info.shortName()
        mutableState.update {
            it.copy(
                dialog = AppDialog.Confirm(
                    title = tr("¿Liberar a {0}?", name),
                    message = tr("Se borrará del banco para siempre. No hay forma de recuperarlo."),
                    confirmLabel = tr("Liberar"),
                    destructive = true,
                    onConfirm = {
                        dismissDialog()
                        viewModelScope.launch {
                            runCatching { withContext(Dispatchers.IO) { deps.bankRepository.delete(entry.id) } }
                                .onSuccess {
                                    clearSelection()
                                    emitSfx(Sfx.Drop)
                                    showToast(tr("Adiós, {0}", name))
                                }
                                .onFailure { error -> showError(tr("No se pudo liberar"), friendlyStorageError(error)) }
                        }
                    },
                ),
            )
        }
        emitSfx(Sfx.Open)
    }

    // ---- Transfer between games ----

    override fun startTransfer() = beginTransfer(copy = false)

    /** Same screen as a transfer, but the original stays and the destination may be the same game. */
    override fun startCopy() = beginTransfer(copy = true)

    private fun beginTransfer(copy: Boolean) {
        val selected = current.selectedPokemon ?: return
        if (selected.bankEntryId != null) {
            openWithdrawDialog()
            return
        }
        val gameId = selected.sourceGameId ?: return
        val from = selected.slotRef ?: return
        if (!copy && current.games.none { it.id != gameId }) {
            showInfo(
                tr("Falta otra partida"),
                tr("Añade una segunda partida para transferir entre juegos. Mientras tanto puedes usar el banco."),
            )
            return
        }
        transferSlotsJob?.cancel()
        mutableState.update {
            it.copy(
                transfer = TransferUiState(fromGameId = gameId, from = from, info = selected.info, copy = copy),
                detailSheetOpen = false,
                gameScreen = it.gameScreen.copy(heldFrom = null, heldInfo = null),
            )
        }
        emitSfx(Sfx.Open)
        navigateTo(AppRoute.Transfer)
    }

    fun chooseTransferGame(gameId: String) {
        val transfer = current.transfer ?: return
        if (transfer.busy || (gameId == transfer.fromGameId && !transfer.copy) || gameId == transfer.toGameId) return
        mutableState.update {
            it.copy(transfer = transfer.copy(toGameId = gameId, toSlotId = null, slots = emptyList()))
        }
        transferSlotsJob?.cancel()
        transferSlotsJob = viewModelScope.launch {
            deps.saveRepository.observeSlots(gameId).collect { slots ->
                mutableState.update { state ->
                    val latest = state.transfer
                    if (latest == null || latest.toGameId != gameId) return@update state
                    val chosen = latest.toSlotId?.takeIf { id -> slots.any { it.id == id } }
                        ?: slots.firstOrNull { it.isActive }?.id
                    state.copy(transfer = latest.copy(slots = slots, toSlotId = chosen))
                }
            }
        }
    }

    fun chooseTransferSlot(slotId: String) {
        val transfer = current.transfer ?: return
        if (transfer.busy || transfer.slots.none { it.id == slotId }) return
        mutableState.update { it.copy(transfer = transfer.copy(toSlotId = slotId)) }
    }

    fun confirmTransfer() {
        val transfer = current.transfer ?: return
        if (transfer.busy) return
        val game = current.games.firstOrNull { it.id == transfer.toGameId } ?: return
        val slot = transfer.slots.firstOrNull { it.id == transfer.toSlotId }
        if (slot == null || slot.isActive) {
            withWriteWarning { performTransfer() }
            return
        }
        mutableState.update {
            it.copy(
                dialog = AppDialog.Confirm(
                    title = if (transfer.copy) tr("Activar y copiar") else tr("Activar y transferir"),
                    message = if (transfer.copy) {
                        tr("\"{0}\" no es la partida activa de {1}. SaveDex guardará la activa, activará \"{0}\" y " +
                            "colocará allí una copia de {2}.", slotLabel(slot.name), game.title, transfer.info.shortName())
                    } else {
                        tr("\"{0}\" no es la partida activa de {1}. SaveDex guardará la activa, activará \"{0}\" y " +
                            "colocará allí a {2}.", slotLabel(slot.name), game.title, transfer.info.shortName())
                    },
                    confirmLabel = if (transfer.copy) tr("Activar y copiar") else tr("Activar y transferir"),
                    onConfirm = {
                        dismissDialog()
                        withWriteWarning { performTransfer() }
                    },
                ),
            )
        }
        emitSfx(Sfx.Open)
    }

    private fun performTransfer() {
        val transfer = current.transfer ?: return
        if (transfer.busy) return
        val from = current.games.firstOrNull { it.id == transfer.fromGameId } ?: return
        val to = current.games.firstOrNull { it.id == transfer.toGameId } ?: return
        mutableState.update { it.copy(transfer = transfer.copy(busy = true)) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { deps.transferPokemon(from.id, transfer.from, to.id, transfer.toSlotId, keepOriginal = transfer.copy) }
            }
            mutableState.update { it.copy(transfer = it.transfer?.copy(busy = false)) }
            result.onSuccess { editResult ->
                when (editResult) {
                    is EditResult.Success -> {
                        clearSelection()
                        if (current.currentRoute == AppRoute.Transfer) navigateBack()
                        if (!transfer.copy && from.id != to.id) afterWrite(from)
                        afterWrite(to)
                        emitSfx(Sfx.Success)
                        onTutorialEvent(TutorialEvent.TRANSFERRED)
                        // The game screen plays a celebration that already says it.
                        if (current.currentRoute !is AppRoute.GameDetail) {
                            showToast(
                                if (transfer.copy) {
                                    tr("{0} copiado a {1}. El original sigue en {2}.", transfer.info.shortName(), to.title, from.title)
                                } else {
                                    tr("{0} ya está en {1}", transfer.info.shortName(), to.title)
                                },
                            )
                        }
                    }
                    is EditResult.Failure ->
                        showError(
                            if (transfer.copy) tr("No se pudo copiar") else tr("No se pudo transferir"),
                            editErrorText(editResult, alsoDetailed = setOf("OCCUPIED", "UNSUPPORTED")),
                        )
                }
            }.onFailure {
                showError(if (transfer.copy) tr("No se pudo copiar") else tr("No se pudo transferir"), friendlyStorageError(it))
            }
        }
    }

    protected fun closeTransfer() {
        transferSlotsJob?.cancel()
        mutableState.update { it.copy(transfer = null) }
    }

    // ---- Advanced mode ----

    /** What X and Y do while the creator form is on screen; the form sets it and clears it. */
    var creatorShortcuts: CreatorShortcuts? = null

    override fun openCreate(gameId: String, into: SlotRef?) {
        if (!current.settings.advancedMode || current.games.none { it.id == gameId }) return
        mutableState.update { it.copy(dialog = null, detailSheetOpen = false) }
        emitSfx(Sfx.Open)
        navigateTo(AppRoute.Create(gameId, into = into))
    }

    override fun openEdit(gameId: String, slot: SlotRef) {
        if (!current.settings.advancedMode || current.games.none { it.id == gameId }) return
        mutableState.update { it.copy(dialog = null, detailSheetOpen = false, creatorDirty = false) }
        emitSfx(Sfx.Open)
        navigateTo(AppRoute.Create(gameId, slot))
    }

    /** Called by the creator form so that leaving with unsaved changes asks first. */
    fun setCreatorDirty(dirty: Boolean) {
        if (current.creatorDirty != dirty) mutableState.update { it.copy(creatorDirty = dirty) }
    }

    /** Writes [draft] over the creature in [slot] of [gameId], keeping everything the form does not touch. */
    fun saveEdited(gameId: String, slot: SlotRef, draft: PokemonDraft, name: String) {
        if (!current.settings.advancedMode) return
        val game = current.games.firstOrNull { it.id == gameId } ?: return
        withWriteWarning {
            if (current.creating) return@withWriteWarning
            mutableState.update { it.copy(creating = true) }
            viewModelScope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { deps.editPokemon(game.id, slot, draft) } }
                mutableState.update { it.copy(creating = false) }
                result.onSuccess { editResult ->
                    when (editResult) {
                        is EditResult.Success -> {
                            mutableState.update { it.copy(creatorDirty = false) }
                            if (current.currentRoute is AppRoute.Create) navigateBack()
                            afterWrite(game)
                            emitSfx(Sfx.Success)
                            showToast(tr("{0} guardado con los cambios", name))
                        }
                        is EditResult.Failure ->
                            showError(tr("No se pudo guardar"), editErrorText(editResult, alsoDetailed = setOf("UNSUPPORTED")))
                    }
                }.onFailure { showError(tr("No se pudo guardar"), friendlyStorageError(it)) }
            }
        }
    }

    fun putCreated(gameId: String, pokemon: ExportedPokemon) {
        if (!current.settings.advancedMode) return
        val game = current.games.firstOrNull { it.id == gameId } ?: return
        val wanted = (current.currentRoute as? AppRoute.Create)?.into
        withWriteWarning {
            if (current.creating) return@withWriteWarning
            mutableState.update { it.copy(creating = true) }
            viewModelScope.launch {
                var target: SlotRef? = null
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val contents = inspectAndRemember(game)
                        if (contents == null) {
                            EditResult.Failure("UNRECOGNISED", "")
                        } else {
                            val free = wanted?.takeIf { contents.isFree(it) } ?: firstFreeBoxSlot(contents)
                            target = free
                            if (free == null) {
                                EditResult.Failure("BOXES_FULL", tr("No quedan huecos libres en las cajas de {0}.", game.title))
                            } else {
                                deps.editSave(game.id, listOf(SaveEdit.Put(pokemon.pkm, pokemon.format, free)))
                            }
                        }
                    }
                }
                mutableState.update { it.copy(creating = false) }
                result.onSuccess { editResult ->
                    when (editResult) {
                        is EditResult.Success -> {
                            if (current.currentRoute is AppRoute.Create) navigateBack()
                            target?.let { focusBoxSlot(game.id, it) }
                            afterWrite(game)
                            emitSfx(Sfx.Success)
                            val box = target?.let { tr(" (caja {0})", it.box + 1) }.orEmpty()
                            showToast(tr("{0} ya está en {1}{2}", pokemon.info.shortName(), game.title, box))
                            onTutorialEvent(TutorialEvent.CREATED)
                        }
                        is EditResult.Failure ->
                            showError(tr("No se pudo guardar"), editErrorText(editResult))
                    }
                }.onFailure { showError(tr("No se pudo guardar"), friendlyStorageError(it)) }
            }
        }
    }
}
