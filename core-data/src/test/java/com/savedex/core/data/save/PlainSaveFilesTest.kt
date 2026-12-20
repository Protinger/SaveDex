package com.savedex.core.data.save

import java.io.File
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlainSaveFilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `replaces the file and leaves no temporary behind`() {
        val file = File(folder.root, "game.sav").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        PlainSaveFiles.write(file, byteArrayOf(4, 5))

        assertArrayEquals(byteArrayOf(4, 5), PlainSaveFiles.read(file))
        assertEquals(listOf("game.sav"), folder.root.list()?.toList())
    }

    @Test
    fun `overwrites in place when the file cannot be replaced`() {
        val file = File(folder.root, "game.sav").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        PlainSaveFiles.write(file, byteArrayOf(4, 5)) { _, _ -> throw IOException("no rename") }

        assertArrayEquals(byteArrayOf(4, 5), file.readBytes())
        assertEquals(listOf("game.sav"), folder.root.list()?.toList())
    }

    @Test
    fun `a missing file reads as null`() {
        assertNull(PlainSaveFiles.read(File(folder.root, "absent.sav")))
    }

    @Test
    fun `deleting a backup never reaches outside the backup folder`() {
        val backups = BackupDirectory(folder.newFolder("backups"))
        val emulatorSave = folder.newFile("live.sav")
        val backup = backups.write("slot", byteArrayOf(1), 1L)

        backups.delete(emulatorSave.path)
        backups.delete(File(folder.root, "backups/../live.sav").path)
        backups.delete(backup)

        assertTrue(emulatorSave.exists())
        assertNull(backups.read(backup))
    }
}
