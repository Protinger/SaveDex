package com.savedex.core.domain.usecase

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveVersion
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeDuplicateGamesTest {
    private val plain = "/storage/emulated/0/Roms/DS/Pokémon Negro 2.sav"
    private val document = "content://com.android.externalstorage.documents/tree/primary%3ARoms%2FDS/document/" +
        "primary%3ARoms%2FDS%2FPok%C3%A9mon%20Negro%202.sav"

    @Test
    fun `a linked document and the plain path are the same file`() {
        assertEquals(plain, RealPaths.plainPath(document))
        assertEquals(RealPaths.identity(plain), RealPaths.identity(document))
        assertEquals(
            "/storage/1A2B-3C4D/a+b.sav",
            RealPaths.plainPath("content://com.android.externalstorage.documents/document/1A2B-3C4D%3Aa+b.sav"),
        )
        assertNull(RealPaths.plainPath("content://com.android.providers.downloads.documents/document/12"))
        assertNotEquals(RealPaths.identity(plain), RealPaths.identity("/storage/emulated/0/Roms/DS/Otro.sav"))
    }

    @Test
    fun `the entry with more history keeps every slot and version`() = runTest {
        val f = Fixture()
        f.real.seed(plain, byteArrayOf(9))
        f.repository.upsertGame(Game("old", "Negra 2", 5, Emulator.MELONDS, document))
        f.repository.upsertGame(Game("new", "Negra 2", 5, Emulator.MELONDS, plain))
        f.repository.upsertSlot(SaveSlot("old-active", "old", "Principal", true))
        f.repository.upsertSlot(SaveSlot("old-other", "old", "Prueba", false))
        f.repository.upsertSlot(SaveSlot("new-active", "new", "Principal", true))
        f.repository.upsertSlot(SaveSlot("new-other", "new", "Otra", false))
        f.repository.upsertVersion(SaveVersion("v1", "old-active", 1, "a", "p1"))
        f.repository.upsertVersion(SaveVersion("v2", "old-other", 2, "b", "p2"))
        f.repository.upsertVersion(SaveVersion("v3", "new-active", 3, "c", "p3"))
        f.repository.upsertVersion(SaveVersion("v4", "new-other", 4, "d", "p4"))
        f.repository.upsertVersion(SaveVersion("v5", "old-active", 5, "e", "p5"))

        assertEquals(mapOf("new" to "old"), MergeDuplicateGamesUseCase(f.repository, f.real, SaveWriteLock())())

        assertNull(f.repository.getGame("new"))
        assertEquals(plain, f.repository.getGame("old")?.realPath)
        assertEquals(setOf("old-active", "old-other", "new-other"), f.repository.snapshotSlots("old").map { it.id }.toSet())
        assertEquals("old-active", f.repository.getActiveSlot("old")?.id)
        assertEquals(1, f.repository.snapshotSlots("old").count { it.isActive })
        assertEquals(setOf("v1", "v3", "v5"), f.repository.snapshotVersions("old-active").map { it.id }.toSet())
        assertEquals(listOf("v4"), f.repository.snapshotVersions("new-other").map { it.id })
        assertTrue(MergeDuplicateGamesUseCase(f.repository, f.real, SaveWriteLock())().isEmpty())
    }

    @Test
    fun `an unreadable plain path does not replace the linked document`() = runTest {
        val f = Fixture()
        f.repository.upsertGame(Game("a", "X", 5, Emulator.MELONDS, document))
        f.repository.upsertGame(Game("b", "X", 5, Emulator.MELONDS, plain))
        f.repository.upsertSlot(SaveSlot("s", "a", "Principal", true))
        MergeDuplicateGamesUseCase(f.repository, f.real, SaveWriteLock())()
        assertEquals(document, f.repository.getGame("a")?.realPath)
    }

    @Test
    fun `adding a linked file again by its path does not register it twice`() = runTest {
        val f = Fixture()
        val first = f.addGame(document, byteArrayOf(1, 2))
        val again = f.addGame(plain, byteArrayOf(1, 2, 3))
        assertEquals(first.id, again.id)
        assertEquals(plain, f.repository.getGame(first.id)?.realPath)
    }
}
