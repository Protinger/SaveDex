package com.savedex.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SaveVersionDao {
    @Query("SELECT * FROM save_versions WHERE slotId = :slotId ORDER BY timestampEpochMillis DESC, rowid DESC")
    fun observeForSlot(slotId: String): Flow<List<SaveVersionEntity>>

    @Query("SELECT * FROM save_versions WHERE id = :versionId")
    suspend fun get(versionId: String): SaveVersionEntity?

    @Query("SELECT * FROM save_versions WHERE slotId = :slotId ORDER BY timestampEpochMillis DESC, rowid DESC LIMIT 1")
    suspend fun getLatest(slotId: String): SaveVersionEntity?

    @Upsert
    suspend fun upsert(version: SaveVersionEntity)

    @Query("DELETE FROM save_versions WHERE id = :versionId")
    suspend fun delete(versionId: String)
}
