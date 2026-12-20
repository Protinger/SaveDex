package com.savedex.core.domain.usecase

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Serialises every operation that writes to an emulator save file or its
 * history, so concurrent actions can never interleave.
 *
 * Waiting for the lock can be cancelled; once the block has started it runs
 * to completion, so a closed screen never leaves a half-done save operation.
 *
 * Not reentrant: a block must never call another use case that takes it.
 */
class SaveWriteLock(private val mutex: Mutex = Mutex()) {
    suspend fun <T> withLock(block: suspend () -> T): T =
        mutex.withLock { withContext(NonCancellable) { block() } }

    companion object {
        val Shared: SaveWriteLock = SaveWriteLock()
    }
}
