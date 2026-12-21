package com.savedex.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ExitConfirmTest {
    @Test
    fun dialogAsksInSpanishAndOnlyConfirmExits() {
        var exited = 0
        val dialog = exitConfirmDialog { exited++ }
        assertEquals("¿Salir de SaveDex?", dialog.title)
        assertEquals("Salir", dialog.confirmLabel)
        assertFalse(dialog.destructive)
        assertEquals(0, exited)
        dialog.onConfirm()
        assertEquals(1, exited)
    }
}
