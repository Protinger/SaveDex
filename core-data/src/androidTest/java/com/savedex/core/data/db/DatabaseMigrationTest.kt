package com.savedex.core.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val NAME = "migration-test.db"

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    @After
    fun clean() {
        context.deleteDatabase(NAME)
    }

    @Test
    fun aVersion1DatabaseKeepsItsHistory() = runBlocking {
        createVersion1()

        val database = Room.databaseBuilder(context, SaveDexDatabase::class.java, NAME)
            .addMigrations(*ALL_MIGRATIONS)
            .build()
        try {
            assertEquals("", database.gameDao().get("g")?.realPath)
            val version = database.saveVersionDao().getLatest("s")
            assertEquals("hash", version?.hash)
            assertFalse(version!!.automatic)
        } finally {
            database.close()
        }
    }

    @Test
    fun cachedJsonRoundTrips() {
        val info = PokemonInfo(
            species = 25, form = 1, speciesName = "Especie", nickname = "Ñu \"é\"", level = 50, shiny = true,
            egg = false, gender = 1, types = listOf("Fuego"), nature = "Firme", ability = "A", heldItem = "B",
            originalTrainer = "Ana", trainerId = "000123", moves = listOf("x", "y"), stats = listOf(1, 2, 3, 4, 5, 6),
            ivs = listOf(31, 0, 31, 0, 31, 0), evs = listOf(252, 0, 0, 252, 4, 0), friendship = 70,
            metLocation = "C", metLevel = 5,
        )
        val contents = SaveContents(
            "B2", "Juego", 5, "PK5", "Ana", "123", "10:00", 3_000_000_000L, 10, 5, listOf(info), emptyList(),
        )

        assertEquals(info, PokemonInfoJson.decode(PokemonInfoJson.encode(info)))
        assertEquals(contents, SaveContentsJson.decode(SaveContentsJson.encode(contents)))
    }

    private fun createVersion1() {
        val file = context.getDatabasePath(NAME)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE `games` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `generation` INTEGER NOT NULL, " +
                    "`sourceEmulator` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE `save_slots` (`id` TEXT NOT NULL, `gameId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                    "`isActive` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`gameId`) REFERENCES `games`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX `index_save_slots_gameId` ON `save_slots` (`gameId`)")
            db.execSQL(
                "CREATE TABLE `save_versions` (`id` TEXT NOT NULL, `slotId` TEXT NOT NULL, " +
                    "`timestampEpochMillis` INTEGER NOT NULL, `hash` TEXT NOT NULL, `backupPath` TEXT NOT NULL, " +
                    "PRIMARY KEY(`id`), FOREIGN KEY(`slotId`) REFERENCES `save_slots`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX `index_save_versions_slotId` ON `save_versions` (`slotId`)")
            db.execSQL("INSERT INTO games VALUES ('g', 'Juego', 4, 'MELONDS')")
            db.execSQL("INSERT INTO save_slots VALUES ('s', 'g', 'Partida principal', 1)")
            db.execSQL("INSERT INTO save_versions VALUES ('v', 's', 1, 'hash', '/backup')")
            db.version = 1
        }
    }
}
