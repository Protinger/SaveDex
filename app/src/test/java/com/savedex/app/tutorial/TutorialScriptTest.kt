package com.savedex.app.tutorial

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorialScriptTest {
    @Test
    fun doingWhatTheStepAsksMovesOn() {
        assertEquals(TutorialStep.MOVE, TutorialStep.OPEN_GAME.after(TutorialEvent.GAME_OPENED))
        assertEquals(TutorialStep.PLAY, TutorialStep.SLOTS.next?.next)
    }

    @Test
    fun anythingElseLeavesTheStepWhereItIs() {
        TutorialStep.entries.forEach { step ->
            TutorialEvent.entries.filter { it != step.waitsFor }.forEach { event ->
                assertEquals(step, step.after(event))
            }
        }
    }

    @Test
    fun everyEventIsTaughtExactlyOnce() {
        assertEquals(TutorialEvent.entries.sorted(), TutorialStep.entries.mapNotNull { it.waitsFor }.sorted())
    }

    @Test
    fun theTourEndsWithTheUsersOwnGames() {
        val last = TutorialStep.entries.last()
        assertEquals(TutorialStep.ADD_OWN, last)
        assertNull(last.next)
        assertFalse(TutorialUiState(last).usesExamples)
        assertTrue(TutorialStep.entries.dropLast(1).all { TutorialUiState(it).usesExamples })
    }

    @Test
    fun onlyTheExamplesAreEverTreatedAsExamples() {
        val folder = File("data", "tutorial").path
        assertTrue(TutorialSaves.isExamplePath(File(folder, "platino.sav").path, folder))
        assertFalse(TutorialSaves.isExamplePath(File("data", "tutorial2/platino.sav").path, folder))
        assertFalse(TutorialSaves.isExamplePath("/storage/emulated/0/Roms/Platino.sav", folder))
        assertTrue(TutorialSaves.isExampleTitle("Platino (ejemplo)"))
        assertFalse(TutorialSaves.isExampleTitle("Platino"))
    }
}
