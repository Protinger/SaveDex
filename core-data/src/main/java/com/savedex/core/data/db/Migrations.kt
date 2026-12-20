package com.savedex.core.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Saves are irreplaceable: every schema change needs a migration here, never a destructive fallback. */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Version 1 never recorded where a game's live save was; empty means "unknown".
        db.execSQL("ALTER TABLE `games` ADD COLUMN `realPath` TEXT NOT NULL DEFAULT ''")
    }
}

internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Existing versions count as manual, so they are never pruned.
        db.execSQL("ALTER TABLE `save_versions` ADD COLUMN `automatic` INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bank_entries` (`id` TEXT NOT NULL, `box` INTEGER NOT NULL, " +
                "`slot` INTEGER NOT NULL, `pkm` BLOB NOT NULL, `format` TEXT NOT NULL, `infoJson` TEXT NOT NULL, " +
                "`originGame` TEXT NOT NULL, `depositedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_bank_entries_box_slot` ON `bank_entries` (`box`, `slot`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_summaries` (`gameId` TEXT NOT NULL, `contentsJson` TEXT NOT NULL, " +
                "PRIMARY KEY(`gameId`), FOREIGN KEY(`gameId`) REFERENCES `games`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
    }
}

internal val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
