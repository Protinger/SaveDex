package com.savedex.core.domain.usecase

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Hashing
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreateGameUseCaseTest {

    @Test
    fun `registers the game with a content-derived id and an active first slot`() = runTest {
        val repository = FakeSaveRepository()
        val realSaveAccess = FakeRealSaveAccess().apply { seed("/real/save.sav", byteArrayOf(1, 2, 3)) }
        val useCase = CreateGameUseCase(repository, realSaveAccess, FakeSaveBackupStore(), clock = { 1000L })

        val game = useCase(
            title = "Pokemon Platinum",
            generation = 4,
            sourceEmulator = Emulator.MELONDS,
            realPath = "/real/save.sav",
        )

        assertEquals(Hashing.sha256(byteArrayOf(1, 2, 3)), game.id)
        assertEquals("/real/save.sav", game.realPath)

        val slots = repository.snapshotSlots(game.id)
        assertEquals(1, slots.size)
        assertTrue(slots.single().isActive)
        assertEquals(1, repository.snapshotVersions(slots.single().id).size)
    }

    @Test(expected = IllegalStateException::class)
    fun `fails fast when there is nothing at the real path yet`() = runTest {
        val useCase = CreateGameUseCase(FakeSaveRepository(), FakeRealSaveAccess(), FakeSaveBackupStore())

        useCase(title = "Empty", generation = 1, sourceEmulator = Emulator.MGBA, realPath = "/nowhere.sav")
    }
}
