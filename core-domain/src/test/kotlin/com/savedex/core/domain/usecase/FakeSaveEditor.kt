package com.savedex.core.domain.usecase

import com.savedex.core.domain.EditResult
import com.savedex.core.domain.ExportedPokemon
import com.savedex.core.domain.PokemonBox
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveEdit
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SlotRef

private const val MAGIC: Byte = 0x53

/** A toy save: magic, a tag to tell saves apart, then one box. 0 is an empty slot. */
fun toySave(vararg slots: Int, tag: Int = 0): ByteArray =
    byteArrayOf(MAGIC, tag.toByte()) + ByteArray(slots.size) { slots[it].toByte() }

fun ByteArray.boxSlots(): List<Int> = drop(2).map { it.toInt() }

fun toyInfo(species: Int) = PokemonInfo(
    species = species, form = 0, speciesName = "S$species", nickname = "", level = 5, shiny = false,
    egg = false, gender = 2, types = emptyList(), nature = "", ability = "", heldItem = "",
    originalTrainer = "", trainerId = "", moves = emptyList(), stats = emptyList(), ivs = emptyList(),
    evs = emptyList(), friendship = 0, metLocation = "", metLevel = 0,
)

class FakeSaveEditor : SaveEditor {
    var rejectPut: String? = null
    var rejectClear: String? = null
    var rejectReplace: String? = null

    override suspend fun inspect(save: ByteArray): SaveContents? {
        if (save.size < 2 || save[0] != MAGIC) return null
        return SaveContents(
            gameCode = "T", gameName = "Toy", generation = 1, format = "FK1", trainerName = "Ana",
            trainerId = "1", playTime = "0:00", money = 0L, seenCount = 0, caughtCount = 0, party = emptyList(),
            boxes = listOf(PokemonBox(0, "Caja 1", save.boxSlots().map { if (it == 0) null else toyInfo(it) })),
        )
    }

    override suspend fun export(save: ByteArray, slot: SlotRef): ExportedPokemon? {
        val species = save.boxSlots().getOrNull(slot.slot) ?: return null
        if (species == 0) return null
        return ExportedPokemon(byteArrayOf(species.toByte()), "FK1", toyInfo(species))
    }

    override suspend fun edit(save: ByteArray, edits: List<SaveEdit>): EditResult {
        val out = save.copyOf()
        for (edit in edits) {
            when (edit) {
                is SaveEdit.Clear -> {
                    rejectClear?.let { return EditResult.Failure(it, "rejected") }
                    out[2 + edit.slot.slot] = 0
                }
                is SaveEdit.Put -> {
                    rejectPut?.let { return EditResult.Failure(it, "rejected") }
                    if (out[2 + edit.to.slot] != 0.toByte()) return EditResult.Failure("OCCUPIED", "occupied")
                    out[2 + edit.to.slot] = edit.pkm[0]
                }
                is SaveEdit.Replace -> {
                    rejectReplace?.let { return EditResult.Failure(it, "rejected") }
                    if (out[2 + edit.at.slot] == 0.toByte()) return EditResult.Failure("EMPTY_SOURCE", "empty")
                    out[2 + edit.at.slot] = edit.pkm[0]
                }
                is SaveEdit.Move -> {
                    val moved = out[2 + edit.from.slot]
                    out[2 + edit.from.slot] = out[2 + edit.to.slot]
                    out[2 + edit.to.slot] = moved
                }
                is SaveEdit.RenameBox -> Unit
            }
        }
        return EditResult.Success(out)
    }
}
