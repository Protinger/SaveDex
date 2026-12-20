package com.savedex.core.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bank_entries",
    indices = [
        Index(value = ["box", "slot"], unique = true),
    ],
)
data class BankEntryEntity(
    @PrimaryKey val id: String,
    val box: Int,
    val slot: Int,
    val pkm: ByteArray,
    val format: String,
    val infoJson: String,
    val originGame: String,
    val depositedAtEpochMillis: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BankEntryEntity) return false
        return id == other.id &&
            box == other.box &&
            slot == other.slot &&
            pkm.contentEquals(other.pkm) &&
            format == other.format &&
            infoJson == other.infoJson &&
            originGame == other.originGame &&
            depositedAtEpochMillis == other.depositedAtEpochMillis
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + box
        result = 31 * result + slot
        result = 31 * result + pkm.contentHashCode()
        result = 31 * result + format.hashCode()
        result = 31 * result + infoJson.hashCode()
        result = 31 * result + originGame.hashCode()
        result = 31 * result + depositedAtEpochMillis.hashCode()
        return result
    }
}
