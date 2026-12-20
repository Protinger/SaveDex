package com.savedex.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GameSummaryDao {
    @Query("SELECT * FROM game_summaries")
    fun observeAll(): Flow<List<GameSummaryEntity>>

    @Query("SELECT COUNT(*) FROM games WHERE id = :gameId")
    suspend fun countGames(gameId: String): Int

    @Upsert
    suspend fun upsert(summary: GameSummaryEntity)

    /** A summary arriving after its game was deleted is dropped instead of breaking the foreign key. */
    @Transaction
    suspend fun upsertIfGameExists(summary: GameSummaryEntity) {
        if (countGames(summary.gameId) > 0) upsert(summary)
    }
}
