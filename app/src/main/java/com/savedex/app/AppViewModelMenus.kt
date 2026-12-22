package com.savedex.app

import com.savedex.core.domain.tr

/** What the in-game quick-action menu can do; the view model supplies the behaviour. */
internal class GameMenuHandlers(
    val details: () -> Unit,
    val move: () -> Unit,
    val transfer: () -> Unit,
    val copyToGame: () -> Unit,
    val sendToBank: () -> Unit,
    val copyToBank: () -> Unit,
    val edit: () -> Unit,
    val create: () -> Unit,
    val reload: () -> Unit,
    val goToBank: () -> Unit,
    val removeGame: () -> Unit,
)

/** Menu for a selected creature, in the order the user asked for. [canMove] and [canEdit] need a slot in the save. */
internal fun creatureMenu(advancedMode: Boolean, canMove: Boolean, handlers: GameMenuHandlers): List<QuickActionItem> =
    buildList {
        add(QuickActionItem(tr("Ver detalles"), onSelect = handlers.details))
        if (canMove) add(QuickActionItem(tr("Mover"), onSelect = handlers.move))
        add(QuickActionItem(tr("Transferir a otra partida"), onSelect = handlers.transfer))
        add(QuickActionItem(tr("Copiar a otra partida"), onSelect = handlers.copyToGame))
        add(QuickActionItem(tr("Enviar al banco"), onSelect = handlers.sendToBank))
        add(QuickActionItem(tr("Copiar al banco"), onSelect = handlers.copyToBank))
        if (advancedMode && canMove) add(QuickActionItem(tr("Editar Pokémon"), onSelect = handlers.edit))
    }

/** Menu with nothing selected: creation (advanced mode) plus the game-level actions. */
internal fun emptySlotMenu(
    advancedMode: Boolean,
    canReload: Boolean,
    handlers: GameMenuHandlers,
    /** True on an empty box slot, where a new creature can go exactly there. */
    onEmptySlot: Boolean = true,
): List<QuickActionItem> =
    buildList {
        if (advancedMode) add(QuickActionItem(if (onEmptySlot) tr("Crear Pokémon aquí") else tr("Crear Pokémon"), onSelect = handlers.create))
        if (canReload) add(QuickActionItem(tr("Recargar partida"), onSelect = handlers.reload))
        add(QuickActionItem(tr("Ir al banco"), onSelect = handlers.goToBank))
        add(QuickActionItem(tr("Quitar de SaveDex"), destructive = true, onSelect = handlers.removeGame))
    }
