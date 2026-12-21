package com.savedex.app.sprites

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpriteLoadingTest {
    private fun loaded(vararg b: Int) = RemoteFiles.Result.Loaded(ByteArray(b.size) { b[it].toByte() })

    @Test
    fun cachedPictureIsReadyOnTheFirstFrameAndHomeNeverShowsWhileLoading() {
        assertEquals(PicturePhase.Ready, initialPhase(cached = true, knownAbsent = false))
        assertEquals(PicturePhase.Ready, initialPhase(cached = true, knownAbsent = true))
        assertEquals(PicturePhase.Loading, initialPhase(cached = false, knownAbsent = false))
        assertEquals(PicturePhase.Fallback, initialPhase(cached = false, knownAbsent = true))
        assertEquals(PicturePhase.Ready, phaseAfterLoad(true))
        assertEquals(PicturePhase.Fallback, phaseAfterLoad(false))
    }

    @Test
    fun firstExistingCandidateWins() = runBlocking {
        val seen = ArrayList<String>()
        val pick = firstAvailable(
            listOf("a", "b", "c"),
            stopOnTrouble = true,
            fetch = { url ->
                seen += url
                if (url == "a") RemoteFiles.Result.Missing else loaded(1)
            },
            decode = { url, _ -> url },
        )
        assertEquals("b", (pick as Pick.Found).value)
        assertEquals(listOf("a", "b"), seen)
    }

    @Test
    fun allMissingIsDefinitiveButTroubleIsNot() = runBlocking {
        val missing = firstAvailable<String>(listOf("a", "b"), true, { RemoteFiles.Result.Missing }, { _, _ -> "x" })
        assertTrue(missing is Pick.Missing)
        val offline = firstAvailable<String>(listOf("a", "b"), true, { RemoteFiles.Result.Unavailable }, { _, _ -> "x" })
        assertTrue(offline is Pick.Unavailable)
    }

    @Test
    fun stopOnTroubleDecidesWhetherALaterCandidateIsTried() = runBlocking {
        val fetch: suspend (String) -> RemoteFiles.Result = { if (it == "a") RemoteFiles.Result.Unavailable else loaded(1) }
        val strict = firstAvailable(listOf("a", "b"), true, fetch) { url, _ -> url }
        assertTrue(strict is Pick.Unavailable)
        val lenient = firstAvailable(listOf("a", "b"), false, fetch) { url, _ -> url }
        assertEquals("b", (lenient as Pick.Found).value)
        // Trouble followed by only missing files is still not definitive.
        val mixed = firstAvailable<String>(
            listOf("a", "b"), false,
            { if (it == "a") RemoteFiles.Result.Unavailable else RemoteFiles.Result.Missing },
            { _, _ -> "x" },
        )
        assertTrue(mixed is Pick.Unavailable)
    }

    @Test
    fun undecodableFileCountsAsMissing() = runBlocking {
        val pick = firstAvailable<String>(listOf("a"), true, { loaded(1) }, { _, _ -> null })
        assertTrue(pick is Pick.Missing)
    }
}
