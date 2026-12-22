package com.savedex.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

private const val P = "/saves/a.sav"

/** A save that nobody has touched is not read again, and nothing else may hide behind that. */
class AutoBackupStampTest {
    private val f = Fixture()
    private var reads = 0

    private fun countReads() {
        reads = 0
        f.real.beforeRead = { reads++ }
    }

    @Test
    fun `an untouched save is read once and then left alone`() = runTest {
        f.addGame(P, toySave(1))
        f.real.stamps[P] = "a"
        f.autoBackup()
        countReads()

        assertEquals(0, f.autoBackup().backedUp)

        assertEquals(0, reads)
    }

    @Test
    fun `a new mark is read and stored`() = runTest {
        val game = f.addGame(P, toySave(1))
        f.real.stamps[P] = "a"
        f.autoBackup()
        f.real.seed(P, toySave(9))
        f.real.stamps[P] = "b"

        assertEquals(1, f.autoBackup().backedUp)

        assertArrayEquals(toySave(9), f.latestBytes(f.activeSlot(game)))
    }

    @Test
    fun `without a mark every run reads, as before`() = runTest {
        f.addGame(P, toySave(1))
        f.autoBackup()
        countReads()

        f.autoBackup()

        assertEquals(2, reads)
    }

    @Test
    fun `losing the latest version makes it look again although the file has not changed`() = runTest {
        val game = f.addGame(P, toySave(1))
        f.real.stamps[P] = "a"
        f.autoBackup()
        val slot = f.activeSlot(game)
        f.repository.deleteVersion(checkNotNull(f.repository.latestVersion(slot.id)).id)

        assertEquals(1, f.autoBackup().backedUp)

        assertNotNull(f.repository.latestVersion(slot.id))
    }

    @Test
    fun `changing the active slot makes it look again`() = runTest {
        val game = f.addGame(P, toySave(1))
        val other = f.addSlot(game, toySave(2))
        f.real.stamps[P] = "a"
        f.autoBackup()
        f.activate(game.id, other.id, P)
        countReads()

        f.autoBackup()

        assertEquals(2, reads)
    }
}
