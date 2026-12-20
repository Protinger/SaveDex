package com.savedex.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

// Schema history: 1 games/slots/versions, 2 games.realPath, 3 bank, summaries, versions.automatic.
// See Migrations.kt.
@Database(
    entities = [
        GameEntity::class,
        SaveSlotEntity::class,
        SaveVersionEntity::class,
        BankEntryEntity::class,
        GameSummaryEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class SaveDexDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun saveSlotDao(): SaveSlotDao
    abstract fun saveVersionDao(): SaveVersionDao
    abstract fun bankEntryDao(): BankEntryDao
    abstract fun gameSummaryDao(): GameSummaryDao
}
