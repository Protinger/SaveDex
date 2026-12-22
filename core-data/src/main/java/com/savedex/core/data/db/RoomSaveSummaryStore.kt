package com.savedex.core.data.db

import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveSummaryStore
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

class RoomSaveSummaryStore internal constructor(
    private val dao: GameSummaryDao,
    private val encode: (SaveContents) -> String,
    private val decode: (String) -> SaveContents,
) : SaveSummaryStore {

    @Inject
    constructor(dao: GameSummaryDao) : this(dao, SaveContentsJson::encode, SaveContentsJson::decode)

    override fun observeAll(): Flow<Map<String, SaveContents>> = flow {
        // Writing one row emits all of them: only the one that changed is decoded again.
        var known = emptyMap<String, Pair<String, SaveContents>>()
        dao.observeAll().collect { rows ->
            val next = HashMap<String, Pair<String, SaveContents>>()
            rows.forEach { row ->
                // An unreadable cache row is only a missing summary.
                val decoded = known[row.gameId]?.takeIf { it.first == row.contentsJson }
                    ?: runCatching { row.contentsJson to decode(row.contentsJson) }.getOrNull()
                if (decoded != null) next[row.gameId] = decoded
            }
            known = next
            emit(rows.mapNotNull { row -> next[row.gameId]?.let { row.gameId to it.second } }.toMap())
        }
    }
            // Decoding every cached summary is JSON work: keep it off the collector's (main) thread.
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    override suspend fun put(gameId: String, contents: SaveContents) {
        dao.upsertIfGameExists(GameSummaryEntity(gameId, encode(contents.copy(boxes = emptyList()))))
    }
}
