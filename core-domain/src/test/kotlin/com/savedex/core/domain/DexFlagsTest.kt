package com.savedex.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DexFlagsTest {

    @Test
    fun `reads one state per species and counts them`() {
        val flags = DexFlags("0120")

        assertEquals(DexState.UNKNOWN, flags[1])
        assertEquals(DexState.SEEN, flags[2])
        assertEquals(DexState.CAUGHT, flags[3])
        assertEquals(DexState.UNKNOWN, flags[4])
        assertEquals(2, flags.seenCount)
        assertEquals(1, flags.caughtCount)
        assertEquals(4, flags.size)
    }

    @Test
    fun `species outside the range or garbage are unknown`() {
        val flags = DexFlags("2x")

        assertEquals(DexState.CAUGHT, flags[1])
        assertEquals(DexState.UNKNOWN, flags[2])
        assertEquals(DexState.UNKNOWN, flags[3])
        assertEquals(DexState.UNKNOWN, flags[0])
        assertEquals(DexState.UNKNOWN, flags[-5])
        assertEquals(DexState.UNKNOWN, DexFlags.EMPTY[1])
    }

    @Test
    fun `merging keeps the best state and the longest save`() {
        val merged = DexFlags.merge(listOf(DexFlags("0120"), DexFlags("21"), DexFlags("00001")))

        assertEquals("21201", merged.raw)
        assertEquals(DexState.CAUGHT, merged[1])
        assertEquals(DexState.SEEN, merged[2])
    }

    @Test
    fun `merging nothing gives an empty dex`() {
        assertEquals(DexFlags.EMPTY, DexFlags.merge(emptyList()))
        assertEquals(DexFlags.EMPTY, DexFlags.merge(listOf(DexFlags.EMPTY)))
    }
}
