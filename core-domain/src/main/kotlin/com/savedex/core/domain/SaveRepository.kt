package com.savedex.core.domain

import kotlinx.coroutines.flow.Flow

/**
 * Local-only persistence for the Game → SaveSlot → SaveVersion hierarchy.
 * Every member here is expected to work fully offline — no network call on
 * any path.
 */
interface SaveRepository {
    fun observeGames(): Flow<List<Game>>
    fun observeSlots(gameId: String): Flow<List<SaveSlot>>
    /** How many slots each game has, by game id. */
    fun observeSlotCounts(): Flow<Map<String, Int>>
    fun observeVersions(slotId: String): Flow<List<SaveVersion>>

    suspend fun getGame(gameId: String): Game?
    suspend fun getSlot(slotId: String): SaveSlot?
    suspend fun getActiveSlot(gameId: String): SaveSlot?
    suspend fun getVersion(versionId: String): SaveVersion?
    suspend fun latestVersion(slotId: String): SaveVersion?

    suspend fun upsertGame(game: Game)
    suspend fun upsertSlot(slot: SaveSlot)
    suspend fun upsertVersion(version: SaveVersion)

    /** Removes one version record; its backup file is the caller's job. */
    suspend fun deleteVersion(versionId: String)

    /** Removes one slot record; its versions cascade. Backup files are the caller's job. */
    suspend fun deleteSlot(slotId: String)

    /** Activates [slotId] within [gameId] and deactivates every other slot of that game, atomically. */
    suspend fun setActiveSlot(gameId: String, slotId: String)

    /** Removes SaveDex's records for [gameId] (slots and versions cascade). Never touches files on disk. */
    suspend fun deleteGame(gameId: String)
}
