package com.savedex.core.data.db

import com.savedex.core.domain.BankEntry
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.PokemonInfo
import com.savedex.core.domain.tr
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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

    override fun observeEntries(): Flow<List<BankEntry>> =
        bankEntryDao.observeAll().map { entities ->
            // One unreadable row must not hide the rest of the bank; its position stays taken.
            entities.mapNotNull { runCatching { toDomain(it) }.getOrNull() }
        }

    override suspend fun get(id: String): BankEntry? =
        bankEntryDao.get(id)?.let(::toDomain)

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

    private fun toDomain(entity: BankEntryEntity): BankEntry = BankEntry(
        id = entity.id,
        box = entity.box,
        slot = entity.slot,
        pkm = entity.pkm,
        format = entity.format,
        info = decodeInfo(entity.infoJson),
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
