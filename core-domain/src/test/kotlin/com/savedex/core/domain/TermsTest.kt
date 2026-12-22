package com.savedex.core.domain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class TermsTest {
    @After
    fun spanish() = Term.install(emptySequence())

    @Test
    fun `later means when the first name is asked for, and only once`() {
        var reads = 0
        Term.installLater { install ->
            reads++
            install(sequenceOf("m\tPlacaje\tTackle", "t\tFuego\tFire"))
        }
        assertEquals(0, reads)

        assertEquals("Tackle", Term.MOVE.of("Placaje"))
        assertEquals("Fire", Term.TYPE.of("Fuego"))
        Term.prepare()

        assertEquals(1, reads)
    }

    @Test
    fun `terms that cannot be read leave the names in Spanish`() {
        Term.installLater { }
        assertEquals("Placaje", Term.MOVE.of("Placaje"))
    }
}
