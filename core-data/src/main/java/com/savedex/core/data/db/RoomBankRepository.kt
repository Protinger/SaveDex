package com.savedex.core.data.db

import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.tr
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

class RoomBankRepository internal constructor(
    private val bankEntryDao: BankEntryDao,
    private val encodeInfo: (PokemonInfo) -> String,
    private val decodeInfo: (String) -> PokemonInfo,
) : BankRepository {

    @Inject
    constructor(bankEntryDao: BankEntryDao) : this(
        bankEntryDao = bankEntryDao,
        encodeInfo = PokemonInfoJson::encode,
        decodeInfo = PokemonInfoJson::decode,
    )

    override fun observeEntries(): Flow<List<BankEntry>> = flow {
        // Every change emits the whole bank: only the creatures that changed are decoded again.
        var known = emptyMap<String, Pair<String, PokemonInfo>>()
        bankEntryDao.observeAll().collect { entities ->
            val next = HashMap<String, Pair<String, PokemonInfo>>()
            // One unreadable row must not hide the rest of the bank; its position stays taken.
            val entries = entities.mapNotNull { entity ->
                runCatching {
                    val decoded = known[entity.id]?.takeIf { it.first == entity.infoJson }
                        ?: (entity.infoJson to decodeInfo(entity.infoJson))
                    next[entity.id] = decoded
                    toDomain(entity, decoded.second)
                }.getOrNull()
            }
            known = next
            emit(entries)
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun get(id: String): BankEntry? =
        bankEntryDao.get(id)?.let { toDomain(it, decodeInfo(it.infoJson)) }

    override suspend fun firstFreePosition(): Pair<Int, Int> {
        val occupied = bankEntryDao.getOccupiedPositions().asSequence().map { it.box to it.slot }.toHashSet()
        for (box in 0 until BankRepository.BOXES) {
            for (slot in 0 until BankRepository.SLOTS_PER_BOX) {
                if ((box to slot) !in occupied) return box to slot
            }
        }
        throw IllegalStateException(
            tr("El banco está lleno ({0} criaturas).", BankRepository.BOXES * BankRepository.SLOTS_PER_BOX),
        )
    }

    override suspend fun upsert(entry: BankEntry) {
        validatePosition(entry.box, entry.slot)
        bankEntryDao.upsertAtFreePosition(toEntity(entry))
    }

    override suspend fun move(id: String, box: Int, slot: Int) {
        validatePosition(box, slot)
        bankEntryDao.moveAndSwap(id, box, slot)
    }

    override suspend fun delete(id: String) = bankEntryDao.delete(id)

    private fun validatePosition(box: Int, slot: Int) {
        require(box in 0 until BankRepository.BOXES) { tr("Caja del banco fuera de rango: {0}", box) }
        require(slot in 0 until BankRepository.SLOTS_PER_BOX) { tr("Hueco del banco fuera de rango: {0}", slot) }
    }

    private fun toDomain(entity: BankEntryEntity, info: PokemonInfo): BankEntry = BankEntry(
        id = entity.id,
        box = entity.box,
        slot = entity.slot,
        pkm = entity.pkm,
        format = entity.format,
        info = info,
        originGame = entity.originGame,
        depositedAtEpochMillis = entity.depositedAtEpochMillis,
    )

    private fun toEntity(entry: BankEntry): BankEntryEntity = BankEntryEntity(
        id = entry.id,
        box = entry.box,
        slot = entry.slot,
        pkm = entry.pkm,
        format = entry.format,
        infoJson = encodeInfo(entry.info),
        originGame = entry.originGame,
        depositedAtEpochMillis = entry.depositedAtEpochMillis,
    )
}
