package com.savedex.core.domain.usecase

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import com.savedex.core.domain.Hashing
import com.savedex.core.domain.RealPaths
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSlot
import com.savedex.core.domain.SaveSummaryStore
import com.savedex.core.domain.msg
import com.savedex.core.domain.tr
import java.util.UUID
import kotlinx.coroutines.flow.first

/**
 * Registers the save at `realPath` as a [Game] with a first, active [SaveSlot]
 * seeded from its current content.
 *
 * A path that is already registered returns the existing game. The id comes
 * from the content, so a moved file keeps its game, while an identical copy
 * living elsewhere (the old file still exists) gets a game of its own.
 */
class CreateGameUseCase(
    private val repository: SaveRepository,
    private val realSaveAccess: RealSaveAccess,
    private val backupStore: SaveBackupStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val writeLock: SaveWriteLock = SaveWriteLock.Shared,
    private val summaries: SaveSummaryStore? = null,
) {
    suspend operator fun invoke(
        title: String,
        generation: Int,
        sourceEmulator: Emulator,
        realPath: String,
        initialSlotName: String = msg("Partida principal"),
        contents: SaveContents? = null,
    ): Game = writeLock.withLock {
        val path = RealPaths.identity(realPath)
        val registered = repository.observeGames().first()
            .firstOrNull { RealPaths.identity(it.realPath) == path }
            ?.let { reachThrough(it, realPath) }
        val game = registered
            ?: register(title, generation, sourceEmulator, realPath, initialSlotName)
        if (contents != null) {
            runCatching { summaries?.put(game.id, contents) }
        }
        game
    }

    private suspend fun register(
        title: String,
        generation: Int,
        sourceEmulator: Emulator,
        realPath: String,
        initialSlotName: String,
    ): Game {
        val bytes = checkNotNull(realSaveAccess.read(realPath)) {
            tr("No se encontró ningún archivo de guardado en {0}", realPath)
        }
        check(bytes.isNotEmpty()) { tr("El archivo de guardado está vacío.") }
        val hash = Hashing.sha256(bytes)

        val sameContent = repository.getGame(hash)
        var id = hash
        if (sameContent != null) {
            if (isGone(sameContent.realPath)) {
                val moved = sameContent.copy(realPath = realPath)
                repository.upsertGame(moved)
                return moved
            }
            id = hash + "-" + Hashing.sha256(RealPaths.canonical(realPath).toByteArray()).take(12)
        }

        val game = Game(
            id = id,
            title = title,
            generation = generation,
            sourceEmulator = sourceEmulator,
            realPath = realPath,
        )
        val slot = SaveSlot(id = UUID.randomUUID().toString(), gameId = id, name = initialSlotName, isActive = false)
        try {
            repository.upsertGame(game)
            repository.upsertSlot(slot)
            storeVersion(repository, backupStore, slot.id, bytes, clock, automatic = false)
            repository.setActiveSlot(id, slot.id)
        } catch (e: Exception) {
            // Never leave a half-registered game that blocks adding the file again.
            runCatching { repository.deleteGame(id) }
            throw e
        }
        return game
    }

    /** The same file found by another way: keep the way that has just worked. */
    private suspend fun reachThrough(game: Game, realPath: String): Game {
        if (RealPaths.canonical(game.realPath) == RealPaths.canonical(realPath)) return game
        return game.copy(realPath = realPath).also { repository.upsertGame(it) }
    }

    private suspend fun isGone(path: String): Boolean =
        path.isBlank() || runCatching { realSaveAccess.read(path) == null }.getOrDefault(false)
}
