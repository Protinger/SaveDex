package com.savedex.core.domain.usecase

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PATH = "/real/save.sav"

class RestoreSaveVersionUseCaseTest {

    private val f = Fixture()

    @Test
    fun `restoring leaves the live file identical and keeps what was there`() = runTest {
        val game = f.addGame(PATH, toySave(4))
        val slot = f.activeSlot(game)
        val version = f.repository.snapshotVersions(slot.id).single()
        f.real.seed(PATH, toySave(9))

        f.restore(version.id, PATH)

        assertArrayEquals(toySave(4), f.real.peek(PATH))
        assertArrayEquals(toySave(9), f.latestBytes(slot))
    }

    @Test
    fun `restoring another slot's version makes that slot active`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val first = f.activeSlot(game)
        val other = f.addSlot(game, toySave(2))
        val version = f.repository.snapshotVersions(other.id).single()

        f.restore(version.id, PATH)

        assertEquals(other.id, f.activeSlot(game).id)
        assertArrayEquals(toySave(1), f.latestBytes(first))
    }

    @Test
    fun `a damaged backup is refused before touching the live file`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val version = f.repository.snapshotVersions(f.activeSlot(game).id).single()
        f.backups.damage(version.backupPath)

        assertThrows(IllegalStateException::class.java) { runBlocking { f.restore(version.id, PATH) } }

        assertTrue(f.real.writes.isEmpty())
    }

    @Test
    fun `a failed verification puts the original back`() = runTest {
        val game = f.addGame(PATH, toySave(1))
        val version = f.repository.snapshotVersions(f.activeSlot(game).id).single()
        f.real.seed(PATH, toySave(9))
        f.real.failWrites(PATH, WriteFault.CORRUPT)

        assertThrows(SaveVerificationException::class.java) { runBlocking { f.restore(version.id, PATH) } }

        assertArrayEquals(toySave(9), f.real.peek(PATH))
    }

    @Test(expected = IllegalStateException::class)
    fun `fails fast when the requested version does not exist`() = runTest {
        f.restore("missing-version", PATH)
    }
}
