package com.savedex.core.domain.usecase

import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.BankRepository
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeBankRepository : BankRepository {
    private val entries = MutableStateFlow<Map<String, BankEntry>>(emptyMap())

    var failUpsert = false
    var failDelete = false

    /** Accepts writes but never returns them, like a store that silently dropped the row. */
    var dropUpserts = false

    val all: List<BankEntry> get() = entries.value.values.toList()

    override fun observeEntries() = entries.map { it.values.toList() }

    override suspend fun get(id: String): BankEntry? = entries.value[id]

    override suspend fun firstFreePosition(): Pair<Int, Int> =
        0 to generateSequence(0) { it + 1 }.first { slot -> entries.value.values.none { it.slot == slot } }

    override suspend fun upsert(entry: BankEntry) {
        if (failUpsert) throw IOException("bank full")
        if (!dropUpserts) entries.value = entries.value + (entry.id to entry)
    }

    override suspend fun move(id: String, box: Int, slot: Int) = Unit

    override suspend fun delete(id: String) {
        if (failDelete) throw IOException("locked")
        entries.value = entries.value - id
    }
}
