package com.savedex.core.pkhexbridge

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.savedex.core.domain.EditResult
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.PokemonDraft
import com.savedex.core.domain.SlotRef
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs real saves through the native library on a device. The desktop tests cannot replace this: there, hashing and
 * encryption come from the PC, while on Android they come from `android_crypto.c`.
 *
 * Saves are not in the repository: `adb push <saves>/. /data/local/tmp/savedex-saves/`. Skipped without them.
 * Nothing is written to disk.
 */
@RunWith(AndroidJUnit4::class)
class BridgeOnDeviceTest {
    private val editor = PkhexSaveEditor()
    private val advanced = PkhexAdvancedTools()

    private val saves: Map<String, ByteArray> by lazy {
        File("/data/local/tmp/savedex-saves").listFiles().orEmpty()
            .filter { it.length() > 0 }.sortedBy { it.name }.associate { it.name to it.readBytes() }
    }

    @Test
    fun everySaveCanBeReadEditedAndReopened() = runBlocking {
        assumeTrue("No saves pushed", saves.isNotEmpty())
        for ((name, save) in saves) {
            val contents = editor.inspect(save)
            assertNotNull("$name is not recognised", contents)
            contents!!
            assertNotNull("$name: options", advanced.options(save))

            val renamed = editor.edit(save, listOf(SaveEdit.RenameBox(0, "Prueba")))
            log("$name: ${contents.gameName}, stored ${contents.storedCount}, rename ${renamed.describe()}")

            val from = contents.firstStored() ?: continue
            val to = contents.firstFree() ?: continue
            assertNotNull("$name: legality", advanced.check(save, from))
            val moved = editor.edit(save, listOf(SaveEdit.Move(from, to)))
            assertTrue("$name: ${moved.describe()}", moved is EditResult.Success)
            val reopened = editor.inspect((moved as EditResult.Success).save)!!
            assertEquals(name, contents.storedCount, reopened.storedCount)
            assertEquals(name, contents.at(from), reopened.at(to))
        }
    }

    @Test
    fun creaturesMoveForwardBetweenEveryPairOfSaves() = runBlocking {
        assumeTrue("No saves pushed", saves.size > 1)
        val all = saves.mapNotNull { (name, save) -> editor.inspect(save)?.let { Triple(name, save, it) } }
        for ((fromName, source, sourceContents) in all) {
            val slot = sourceContents.firstStored() ?: continue
            val creature = editor.export(source, slot)!!
            for ((toName, target, targetContents) in all) {
                if (fromName == toName) continue
                val free = targetContents.firstFree() ?: continue
                val result = editor.edit(target, listOf(SaveEdit.Put(creature.pkm, creature.format, free)))
                log("${creature.info.speciesName}: $fromName -> $toName ${result.describe()}")
                when (result) {
                    is EditResult.Success -> {
                        val after = editor.inspect(result.save)!!
                        assertEquals(creature.info.species, after.at(free)?.species)
                        assertEquals(targetContents.storedCount + 1, after.storedCount)
                    }
                    is EditResult.Failure -> assertEquals("$fromName -> $toName", "INCOMPATIBLE", result.code)
                }
            }
        }
    }

    @Test
    fun checkBoxMatchesTheIndividualChecks() = runBlocking {
        assumeTrue("No saves pushed", saves.isNotEmpty())
        for ((name, save) in saves) {
            val contents = editor.inspect(save) ?: continue
            val box = contents.boxes.firstOrNull { b -> b.slots.any { it != null } } ?: continue
            val started = System.nanoTime()
            val verdicts = advanced.checkBox(save, box.index)
            log("$name: checkBox ${(System.nanoTime() - started) / 1_000_000} ms for ${verdicts?.size} creatures")
            assertNotNull("$name: checkBox", verdicts)
            assertEquals(name, box.slots.indices.filter { box.slots[it] != null }.toSet(), verdicts!!.keys)
            for ((slot, verdict) in verdicts) {
                assertEquals("$name box ${box.index}/$slot", advanced.check(save, SlotRef(box.index, slot))?.verdict, verdict)
            }
        }
    }

    @Test
    fun anUntouchedDraftReturnsTheSameBytes() = runBlocking {
        assumeTrue("No saves pushed", saves.isNotEmpty())
        for ((name, save) in saves) {
            val contents = editor.inspect(save) ?: continue
            val slot = contents.firstStored() ?: continue
            val original = editor.export(save, slot)!!
            val draft = advanced.draftOf(save, slot)
            assertNotNull("$name: draftOf", draft)
            val untouched = advanced.modify(save, slot, draft!!)
            assertNotNull("$name: modify", untouched)
            assertArrayEquals(name, original.pkm, untouched!!.pokemon.pkm)

            val renamed = advanced.modify(save, slot, draft.copy(nickname = "Prueba"))!!
            assertEquals(name, "Prueba", renamed.pokemon.info.nickname)
            assertEquals(name, original.info.level, renamed.pokemon.info.level)
            assertEquals(name, original.info.nature, renamed.pokemon.info.nature)
            val replaced = editor.edit(save, listOf(SaveEdit.Replace(renamed.pokemon.pkm, renamed.pokemon.format, slot)))
            assertTrue("$name: ${replaced.describe()}", replaced is EditResult.Success)
            val after = editor.inspect((replaced as EditResult.Success).save)!!
            assertEquals(name, "Prueba", after.at(slot)?.nickname)
            assertEquals(name, contents.storedCount, after.storedCount)
        }
    }

    @Test
    fun replacingAnEmptySlotIsRefused() = runBlocking {
        assumeTrue("No saves pushed", saves.isNotEmpty())
        for ((name, save) in saves) {
            val contents = editor.inspect(save) ?: continue
            val stored = contents.firstStored() ?: continue
            val free = contents.firstFree() ?: continue
            val creature = editor.export(save, stored)!!
            val result = editor.edit(save, listOf(SaveEdit.Replace(creature.pkm, creature.format, free)))
            assertTrue("$name: ${result.describe()}", result is EditResult.Failure && result.code == "EMPTY_SOURCE")
        }
    }

    @Test
    fun trainerCardAndPlaceAreReported() = runBlocking {
        assumeTrue("No saves pushed", saves.isNotEmpty())
        for ((name, save) in saves) {
            val contents = editor.inspect(save) ?: continue
            log("$name: gender ${contents.trainerGender}, badges ${contents.badges}, stars ${contents.stars}/${contents.maxStars}, place ${contents.place}")
            assertTrue("$name: gender", contents.trainerGender in -1..1)
            assertTrue("$name: card", (contents.stars == null) == (contents.maxStars == null))
        }
        val withPlace = saves.values.mapNotNull { editor.inspect(it) }.count { it.place != null }
        assertTrue("no save reported a place", withPlace > 0)
        val withBadges = saves.values.mapNotNull { editor.inspect(it) }.count { it.badges.isNotEmpty() }
        assertTrue("no save reported badges", withBadges > 0)
    }

    private fun SaveContents.firstStored(): SlotRef? = find { it != null }

    private fun SaveContents.firstFree(): SlotRef? = find { it == null }

    private fun SaveContents.find(wanted: (Any?) -> Boolean): SlotRef? = boxes.firstNotNullOfOrNull { box ->
        box.slots.indexOfFirst(wanted).takeIf { it >= 0 }?.let { SlotRef(box.index, it) }
    }

    private fun SaveContents.at(slot: SlotRef) = boxes.first { it.index == slot.box }.slots[slot.slot]

    private fun EditResult.describe(): String = when (this) {
        is EditResult.Success -> "ok"
        is EditResult.Failure -> "$code ($message)"
    }

    private fun log(text: String) {
        Log.i("BridgeOnDeviceTest", text)
    }
}
