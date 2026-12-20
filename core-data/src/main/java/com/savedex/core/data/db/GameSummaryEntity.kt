package com.savedex.core.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** Last known contents of a game's save (no boxes), so the library never needs the native bridge. */
@Entity(
    tableName = "game_summaries",
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class GameSummaryEntity(
    @PrimaryKey val gameId: String,
    val contentsJson: String,
)
