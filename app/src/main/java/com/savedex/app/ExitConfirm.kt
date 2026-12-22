package com.savedex.app

import com.savedex.core.domain.tr

/** The confirmation shown when Back is pressed on the library root. Cancel is the first button, so it has the default focus. */
internal fun exitConfirmDialog(onExit: () -> Unit): AppDialog.Confirm = AppDialog.Confirm(
    title = tr("¿Salir de SaveDex?"),
    message = tr("Cierra la aplicación. Tus partidas y copias guardadas no se modifican."),
    confirmLabel = tr("Salir"),
    destructive = false,
    onConfirm = onExit,
)
