package com.savedex.core.data.scan

import com.savedex.core.domain.Emulator
import com.savedex.core.domain.EmulatorProfile
import com.savedex.core.domain.EmulatorProfiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorScannerTest {

    private val melonDsProfile = EmulatorProfile(
        emulator = Emulator.MELONDS,
        packageNames = listOf("me.magnum.melonds"),
        saveDirectories = listOf("Android/data/me.magnum.melonds/files/saves"),
        saveFileExtensions = listOf(".sav"),
    )

    @Test
    fun `finds a save file matching the profile extension inside its known directory`() {
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile(
                "Android/data/me.magnum.melonds/files/saves/Pokemon Platinum.sav",
                sizeBytes = 512,
                lastModifiedEpochMillis = 1000,
            )
            addFile("Android/data/me.magnum.melonds/files/saves/readme.txt")
        }

        val result = EmulatorScanner(fileSystem, profiles = listOf(melonDsProfile)).scan()

        val save = result.single()
        assertEquals(Emulator.MELONDS, save.emulator)
        assertEquals("Pokemon Platinum.sav", save.fileName)
        assertEquals(512L, save.sizeBytes)
        assertEquals(1000L, save.lastModifiedEpochMillis)
    }

    @Test
    fun `recurses into subdirectories under the known save directory`() {
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile("Android/data/me.magnum.melonds/files/saves/subdir/Pokemon Diamond.sav")
        }

        val result = EmulatorScanner(fileSystem, profiles = listOf(melonDsProfile)).scan()

        assertEquals("Pokemon Diamond.sav", result.single().fileName)
    }

    @Test
    fun `returns nothing for a profile whose save directory does not exist`() {
        val result = EmulatorScanner(FakeEmulatorFileSystem(), profiles = listOf(melonDsProfile)).scan()

        assertTrue(result.isEmpty())
    }

    @Test
    fun `scans every candidate directory for a profile`() {
        val retroArchProfile = EmulatorProfile(
            emulator = Emulator.RETROARCH,
            packageNames = listOf("com.retroarch"),
            saveDirectories = listOf("RetroArch/saves", "Android/data/com.retroarch/files/RetroArch/saves"),
            saveFileExtensions = listOf(".srm"),
        )
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile("RetroArch/saves/game1.srm")
            addFile("Android/data/com.retroarch/files/RetroArch/saves/game2.srm")
        }

        val result = EmulatorScanner(fileSystem, profiles = listOf(retroArchProfile)).scan()

        assertEquals(setOf("game1.srm", "game2.srm"), result.map { it.fileName }.toSet())
    }

    @Test
    fun `matches extensions case-insensitively`() {
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile("Android/data/me.magnum.melonds/files/saves/Pokemon.SAV")
        }

        val result = EmulatorScanner(fileSystem, profiles = listOf(melonDsProfile)).scan()

        assertEquals(1, result.size)
    }

    @Test
    fun `does not descend into a sibling directory outside the profile's own path`() {
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile("Android/data/me.magnum.melonds/files/saves/Pokemon.sav")
            addFile("Android/data/some.other.app/files/saves/Pokemon.sav")
        }

        val result = EmulatorScanner(fileSystem, profiles = listOf(melonDsProfile)).scan()

        assertEquals(1, result.size)
    }

    @Test
    fun `matches extensionless save names and skips backups`() {
        val eden = "Android/data/dev.eden.eden_emulator/files/nand/user/save/0000000000000000/user/title"
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile("$eden/main")
            addFile("$eden/backup")
            addFile("Azahar/sdmc/Nintendo 3DS/000/000/title/00040000/0011/data/00000001/main")
        }

        val result = EmulatorScanner(fileSystem).scan()

        assertEquals(listOf("main", "main"), result.map { it.fileName })
        assertEquals(setOf(Emulator.AZAHAR, Emulator.EDEN), result.map { it.emulator }.toSet())
    }

    @Test
    fun `ignores other tools' backup folders`() {
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile("RetroArch/saves/core/game.srm")
            addFile("RetroArch/saves/PKSM/game.sav")
            addFile("RetroArch/saves/Backups/game.sav")
            addFile("RetroArch/saves/ctgp-7/game.sav")
        }

        val result = EmulatorScanner(fileSystem).scan()

        assertEquals(listOf("RetroArch/saves/core/game.srm"), result.map { it.path })
    }

    @Test
    fun `matches directory names case-insensitively`() {
        val fileSystem = FakeEmulatorFileSystem().apply { addFile("roms/gba/game.sav") }

        val result = EmulatorScanner(fileSystem).scan()

        assertEquals(Emulator.MYBOY, result.single().emulator)
        assertEquals("roms/gba/game.sav", result.single().path)
    }

    @Test
    fun `finds saves inside a picked folder that is above or below the profile directory`() {
        val above = FakeEmulatorFileSystem().apply { addFile("DS/game.sav") }
        val below = FakeEmulatorFileSystem().apply { addFile("game.sav") }

        val fromAbove = EmulatorScanner(above, treeRoot = SavePath.parse("Roms")).scan()
        val fromBelow = EmulatorScanner(below, treeRoot = SavePath.parse("Roms/DS/mine")).scan()

        assertEquals(listOf("DS/game.sav"), fromAbove.map { it.path })
        assertEquals(listOf("game.sav"), fromBelow.map { it.path })
    }

    @Test
    fun `searches a picked folder whole and guesses the emulator`() {
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile("saves/Platinum.sav", sizeBytes = 512L * 1024)
            addFile("saves/Platinum.nds")
            addFile("gba v1.2/Emerald.sav", sizeBytes = 128L * 1024)
            addFile("RetroArch/Red.srm", sizeBytes = 32L * 1024)
            addFile("backups/Old.sav", sizeBytes = 512L * 1024)
        }

        val result = EmulatorScanner(
            fileSystem,
            treeRoot = SavePath.parse("Mis juegos"),
            looseDirectories = listOf(""),
        ).scan()

        assertEquals(
            mapOf(
                "saves/Platinum.sav" to Emulator.MELONDS,
                "gba v1.2/Emerald.sav" to Emulator.MGBA,
                "RetroArch/Red.srm" to Emulator.RETROARCH,
            ),
            result.associate { it.path to it.emulator },
        )
    }

    @Test
    fun `a save in a profile folder keeps that emulator and is reported once`() {
        val fileSystem = FakeEmulatorFileSystem().apply {
            addFile("Roms/Gba/Emerald.sav", sizeBytes = 128L * 1024)
            addFile("Roms/nds/Black.sav", sizeBytes = 512L * 1024)
            addFile("Documents/other.sav", sizeBytes = 512L * 1024)
        }

        val result = EmulatorScanner(fileSystem, looseDirectories = LooseSaves.COMMON_DIRECTORIES).scan()

        assertEquals(
            listOf("Roms/Gba/Emerald.sav" to Emulator.MYBOY, "Roms/nds/Black.sav" to Emulator.MELONDS),
            result.map { it.path to it.emulator },
        )
    }

    @Test
    fun `scans every default profile without crashing on an empty filesystem`() {
        val result = EmulatorScanner(FakeEmulatorFileSystem(), profiles = EmulatorProfiles.all).scan()

        assertTrue(result.isEmpty())
    }
}
