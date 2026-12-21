package com.savedex.app

/** The confirmation shown when Back is pressed on the library root. Cancel is the first button, so it has the default focus. */
internal fun exitConfirmDialog(onExit: () -> Unit): AppDialog.Confirm = AppDialog.Confirm(
    title = "¿Salir de SaveDex?",
    message = "Cierra la aplicación. Tus partidas y copias guardadas no se modifican.",
    confirmLabel = "Salir",
    destructive = false,
    onConfirm = onExit,
)
