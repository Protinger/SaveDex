package com.savedex.app.sprites

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TABLE = "dex/move_types.tsv"

/**
 * A move's type and the types it had in earlier generations. [earlier] holds (last generation, type) pairs sorted by
 * generation: the type applies in every generation up to and including that one.
 */
data class MoveType(val type: String, val earlier: List<Pair<Int, String>>) {
    /** The type in [generation]; null means the current type. */
    fun typeIn(generation: Int?): String {
        if (generation == null) return type
        return earlier.firstOrNull { (last, _) -> generation <= last }?.second ?: type
    }
}

/**
 * Pure parsing and lookup of the move table (`dex/move_types.tsv`, written by tools/gen_move_types.py), so it runs
 * in unit tests without Android. Lines are `id TAB name TAB type TAB earlier`, where earlier is `gen:type,gen:type`.
 */
object MoveTypes {
    fun parse(text: String): Map<String, MoveType> {
        val table = LinkedHashMap<String, MoveType>()
        text.lineSequence().drop(1).filter { it.isNotBlank() }.forEach { line ->
            val cells = line.split('\t')
            require(cells.size >= 3) { "Bad move row: $line" }
            val earlier = cells.getOrNull(3).orEmpty().split(',').filter { it.isNotBlank() }.map { pair ->
                val (generation, kind) = pair.split(':', limit = 2)
                generation.toInt() to kind
            }.sortedBy { it.first }
            table.putIfAbsent(cells[1], MoveType(cells[2], earlier))
        }
        return table
    }

    /** The type of a move by its Spanish name in [generation] (null for the current type), or null if unknown. */
    fun typeOf(table: Map<String, MoveType>, name: String, generation: Int?): String? =
        table[name.trim()]?.typeIn(generation)
}

/** The move table, read from assets once and then kept. Only [load] touches the disk. */
object MoveTypeTable {
    @Volatile
    private var table: Map<String, MoveType>? = null

    /** Off the main thread. The first call reads the asset; later calls return the same map. */
    suspend fun load(context: Context): Map<String, MoveType> = withContext(Dispatchers.IO) {
        table ?: context.applicationContext.assets.open(TABLE).bufferedReader(Charsets.UTF_8)
            .use { MoveTypes.parse(it.readText()) }
            .also { table = it }
    }
}
