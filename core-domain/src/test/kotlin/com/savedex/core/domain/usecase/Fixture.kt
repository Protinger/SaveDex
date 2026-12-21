package com.savedex.core.domain.usecase

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveSummaryStore
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSummaryStore : SaveSummaryStore {
    val all = MutableStateFlow<Map<String, SaveContents>>(emptyMap())

    override fun observeAll() = all

    override suspend fun put(gameId: String, contents: SaveContents) {
        all.value = all.value + (gameId to contents)
    }
}

/** All use cases over one set of fakes and one lock. */
class Fixture {
    val repository = FakeSaveRepository()
    val real = FakeRealSaveAccess()
    val backups = FakeSaveBackupStore()
    val bank = FakeBankRepository()
    val editor = FakeSaveEditor()
    val advanced = FakeAdvancedTools()
    val summaries = FakeSummaryStore()
    private val lock = SaveWriteLock()
    private var now = 1_000L
    private val clock = { now++ }

    val createGame = CreateGameUseCase(repository, real, backups, clock, lock, summaries)
    val createSlot = CreateSaveSlotUseCase(repository, real, backups, clock, lock)
    val activate = ActivateSaveSlotUseCase(repository, real, backups, clock, lock)
    val backup = BackupSaveUseCase(repository, real, backups, clock, lock)
    val restore = RestoreSaveVersionUseCase(repository, real, backups, clock, lock)
    val edit = EditSaveUseCase(repository, real, backups, editor, clock, lock)
    val editPokemon = EditPokemonUseCase(repository, real, backups, editor, advanced, clock, lock, summaries)
    val deposit = DepositPokemonUseCase(repository, real, backups, editor, bank, clock, lock)
    val withdraw = WithdrawPokemonUseCase(repository, real, backups, editor, bank, clock, lock, summaries)
    val transfer = TransferPokemonUseCase(repository, real, backups, editor, clock, lock, summaries)
    val delete = DeleteGameUseCase(repository, backups, lock)
    val deleteSlot = DeleteSaveSlotUseCase(repository, backups, lock)
    val autoBackup = AutoBackupUseCase(repository, real, backups, clock, lock)

    suspend fun addGame(path: String, save: ByteArray): Game {
        real.seed(path, save)
        return createGame("Juego", 1, Emulator.MGBA, path)
    }

    /** A second slot of [game] holding [save], leaving the live file as it was. */
    suspend fun addSlot(game: Game, save: ByteArray): SaveSlot {
        real.seed("seed", save)
        return createSlot(game.id, "Otro", "seed")
    }

    suspend fun activeSlot(game: Game): SaveSlot = checkNotNull(repository.getActiveSlot(game.id))

    suspend fun latestBytes(slot: SaveSlot): ByteArray =
        checkNotNull(backups.read(checkNotNull(repository.latestVersion(slot.id)).backupPath))

    /** Every backup held by any version of [slot]. */
    suspend fun history(slot: SaveSlot): List<List<Byte>> =
        repository.snapshotVersions(slot.id).map { checkNotNull(backups.read(it.backupPath)).toList() }
}
