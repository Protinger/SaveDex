package com.savedex.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankSaveTest {
    @Test
    fun `empty, all FF and all zero are blank`() {
        assertTrue(BlankSave.isBlank(ByteArray(0)))
        assertTrue(BlankSave.isBlank(ByteArray(64) { 0xFF.toByte() }))
        assertTrue(BlankSave.isBlank(ByteArray(64)))
    }

    @Test
    fun `any other content is not blank`() {
        assertFalse(BlankSave.isBlank(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 1)))
        assertFalse(BlankSave.isBlank(byteArrayOf(0, 0, 1)))
        assertFalse(BlankSave.isBlank(byteArrayOf(5)))
    }

    @Test
    fun `standard sizes per generation`() {
        assertEquals(32 * 1024, BlankSave.standardSize(2))
        assertEquals(128 * 1024, BlankSave.standardSize(3))
        assertEquals(512 * 1024, BlankSave.standardSize(5))
        assertEquals(0, BlankSave.standardSize(7))
        assertEquals(0, BlankSave.create(null, 7).size)
        assertEquals(10, BlankSave.create(ByteArray(10), 3).size)
    }
}
