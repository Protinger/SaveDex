package com.savedex.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE id = :gameId")
    suspend fun get(gameId: String): GameEntity?

    @Upsert
    suspend fun upsert(game: GameEntity)

    @Query("DELETE FROM games WHERE id = :gameId")
    suspend fun delete(gameId: String)
}
