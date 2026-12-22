package com.savedex.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class SlotCount(val gameId: String, val slots: Int)

@Dao
interface SaveSlotDao {
    @Query("SELECT * FROM save_slots WHERE gameId = :gameId")
    fun observeForGame(gameId: String): Flow<List<SaveSlotEntity>>

    @Query("SELECT gameId, COUNT(*) AS slots FROM save_slots GROUP BY gameId")
    fun observeCounts(): Flow<List<SlotCount>>

    @Query("SELECT * FROM save_slots WHERE id = :slotId")
    suspend fun get(slotId: String): SaveSlotEntity?

    @Query("SELECT * FROM save_slots WHERE gameId = :gameId AND isActive = 1 LIMIT 1")
    suspend fun getActive(gameId: String): SaveSlotEntity?

    @Upsert
    suspend fun upsert(slot: SaveSlotEntity)

    @Query("DELETE FROM save_slots WHERE id = :slotId")
    suspend fun delete(slotId: String)

    /** Single-statement flip so no other slot of [gameId] can observe itself as active mid-switch. */
    @Query("UPDATE save_slots SET isActive = (id = :slotId) WHERE gameId = :gameId")
    suspend fun setActive(gameId: String, slotId: String)
}
