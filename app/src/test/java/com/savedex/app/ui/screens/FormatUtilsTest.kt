package com.savedex.app.ui.screens

import java.io.FileNotFoundException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatUtilsTest {
    @Test
    fun ownErrorsReachTheUserAsWritten() {
        val text = "No hay permiso para leer este guardado. Vuelve a importarlo."
        assertEquals(text, friendlyStorageError(IOException(text)))
    }

    @Test
    fun systemErrorsAreNeverShownRaw() {
        val raw = listOf(
            FileNotFoundException("/x/a.sav: open failed: ENOENT (No such file or directory)"),
            IOException("write failed: ENOSPC (No space left on device)"),
            IOException("/x/a.sav: open failed: EACCES (Permission denied)"),
            IllegalStateException("Attempt to invoke virtual method on a null object reference"),
            RuntimeException(),
        )
        raw.forEach { error ->
            val shown = friendlyStorageError(error)
            assertTrue(shown, shown.endsWith("."))
            assertTrue(shown, error.message == null || shown != error.message)
        }
        assertTrue(friendlyStorageError(raw[0]).startsWith("No se encontró"))
        assertTrue(friendlyStorageError(raw[1]).startsWith("No queda espacio"))
        assertTrue(friendlyStorageError(raw[2]).startsWith("No hay permiso"))
    }
}
