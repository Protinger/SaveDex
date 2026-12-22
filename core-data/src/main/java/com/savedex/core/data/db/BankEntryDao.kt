package com.savedex.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.savedex.core.domain.tr
import kotlinx.coroutines.flow.Flow

data class BoxSlot(val box: Int, val slot: Int)

@Dao
interface BankEntryDao {
    @Query("SELECT * FROM bank_entries ORDER BY box ASC, slot ASC")
    fun observeAll(): Flow<List<BankEntryEntity>>

    @Query("SELECT * FROM bank_entries WHERE id = :id")
    suspend fun get(id: String): BankEntryEntity?

    @Query("SELECT * FROM bank_entries WHERE box = :box AND slot = :slot LIMIT 1")
    suspend fun getByPosition(box: Int, slot: Int): BankEntryEntity?

    @Query("SELECT box, slot FROM bank_entries ORDER BY box ASC, slot ASC")
    suspend fun getOccupiedPositions(): List<BoxSlot>

    @Upsert
    suspend fun upsert(entry: BankEntryEntity)

    /**
     * Upsert alone turns a clash on the (box, slot) index into an update of nothing,
     * silently dropping the entry, so an occupied position is refused here.
     */
    @Transaction
    suspend fun upsertAtFreePosition(entry: BankEntryEntity) {
        val occupant = getByPosition(entry.box, entry.slot)
        check(occupant == null || occupant.id == entry.id) { tr("Ese hueco del banco ya está ocupado.") }
        upsert(entry)
    }

    @Query("UPDATE bank_entries SET box = :box, slot = :slot WHERE id = :id")
    suspend fun updatePosition(id: String, box: Int, slot: Int)

    @Query("DELETE FROM bank_entries WHERE id = :id")
    suspend fun delete(id: String)

    /**
     * Moves [id] to ([targetBox], [targetSlot]), swapping atomically with any
     * occupant so the UNIQUE(box, slot) index never rejects the swap mid-flight.
     */
    @Transaction
    suspend fun moveAndSwap(id: String, targetBox: Int, targetSlot: Int) {
        val source = get(id) ?: return
        if (source.box == targetBox && source.slot == targetSlot) return
        val occupant = getByPosition(targetBox, targetSlot)
        if (occupant == null) {
            updatePosition(source.id, targetBox, targetSlot)
        } else {
            updatePosition(occupant.id, TEMP_BOX, TEMP_SLOT)
            updatePosition(source.id, targetBox, targetSlot)
            updatePosition(occupant.id, source.box, source.slot)
        }
    }

    companion object {
        private const val TEMP_BOX = -1
        private const val TEMP_SLOT = -1
    }
}
