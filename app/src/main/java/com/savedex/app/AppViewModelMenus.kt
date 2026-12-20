package com.savedex.app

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
        add(QuickActionItem("Ver detalles", onSelect = handlers.details))
        if (canMove) add(QuickActionItem("Mover", onSelect = handlers.move))
        add(QuickActionItem("Transferir a otra partida", onSelect = handlers.transfer))
        add(QuickActionItem("Copiar a otra partida", onSelect = handlers.copyToGame))
        add(QuickActionItem("Enviar al banco", onSelect = handlers.sendToBank))
        add(QuickActionItem("Copiar al banco", onSelect = handlers.copyToBank))
        if (advancedMode && canMove) add(QuickActionItem("Editar Pokémon", onSelect = handlers.edit))
    }

/** Menu with nothing selected: creation (advanced mode) plus the game-level actions. */
internal fun emptySlotMenu(advancedMode: Boolean, canReload: Boolean, handlers: GameMenuHandlers): List<QuickActionItem> =
    buildList {
        if (advancedMode) add(QuickActionItem("Crear Pokémon aquí", onSelect = handlers.create))
        if (canReload) add(QuickActionItem("Recargar partida", onSelect = handlers.reload))
        add(QuickActionItem("Ir al banco", onSelect = handlers.goToBank))
        add(QuickActionItem("Quitar de SaveDex", destructive = true, onSelect = handlers.removeGame))
    }
