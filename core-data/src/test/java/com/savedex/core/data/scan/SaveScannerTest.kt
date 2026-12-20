package com.savedex.core.data.scan

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.ExportedPokemon
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SlotRef
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SaveScannerTest {

    /** Recognises files whose first byte is 1. */
    private val editor = object : SaveEditor {
        override suspend fun inspect(save: ByteArray): SaveContents? =
            if (save[0] == 1.toByte()) {
                SaveContents("T", "Toy", 1, "FK1", "Ana", "1", "0:00", 0L, 0, 0, emptyList(), emptyList())
            } else {
                null
            }

        override suspend fun export(save: ByteArray, slot: SlotRef): ExportedPokemon? = null

        override suspend fun edit(save: ByteArray, edits: List<SaveEdit>): EditResult =
            EditResult.Failure("UNSUPPORTED", "")
    }

    private val access = object : RealSaveAccess {
        override suspend fun read(path: String): ByteArray? = when {
            "broken" in path -> throw IOException("unreadable")
            "other" in path -> byteArrayOf(2)
            else -> byteArrayOf(1)
        }

        override suspend fun write(path: String, bytes: ByteArray) {
            error("the scanner must not write")
        }
    }

    private fun candidate(name: String, size: Long = 32_768, modified: Long = 0) =
        SaveCandidate(Emulator.MGBA, name, size, modified, "content://$name")

    private fun scanner(vararg candidates: SaveCandidate) = SaveScanner(
        object : SaveCandidateSource {
            override fun candidates() = candidates.toList()
        },
        access,
        editor,
    )

    @Test
    fun `returns only recognised saves, newest first, once each`() = runTest {
        val result = scanner(
            candidate("old", modified = 1),
            candidate("new", modified = 9),
            candidate("new", modified = 9),
            candidate("other"),
            candidate("broken"),
        ).scan()

        assertEquals(listOf("new", "old"), result.map { it.fileName })
    }

    @Test
    fun `skips files that are too small or too large to be a save`() = runTest {
        val result = scanner(
            candidate("tiny", size = 8 * 1024 - 1),
            candidate("huge", size = 16L * 1024 * 1024 + 1),
            candidate("fine", size = 8 * 1024),
        ).scan()

        assertEquals(listOf("fine"), result.map { it.fileName })
    }
}
