package com.savedex.core.data.db

import com.savedex.core.domain.SaveContents
import com.savedex.core.domain.SaveSummaryStore
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class RoomSaveSummaryStore internal constructor(
    private val dao: GameSummaryDao,
    private val encode: (SaveContents) -> String,
    private val decode: (String) -> SaveContents,
) : SaveSummaryStore {

    @Inject
    constructor(dao: GameSummaryDao) : this(dao, SaveContentsJson::encode, SaveContentsJson::decode)

    override fun observeAll(): Flow<Map<String, SaveContents>> =
        dao.observeAll().map { rows ->
            // An unreadable cache row is only a missing summary.
            rows.mapNotNull { row -> runCatching { row.gameId to decode(row.contentsJson) }.getOrNull() }.toMap()
        }
            // Decoding every cached summary is JSON work: keep it off the collector's (main) thread.
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    override suspend fun put(gameId: String, contents: SaveContents) {
        dao.upsertIfGameExists(GameSummaryEntity(gameId, encode(contents.copy(boxes = emptyList()))))
    }
}
