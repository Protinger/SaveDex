package com.savedex.core.pkhexbridge

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// PKHeX keeps global state, so the bridge runs one call at a time.
private val bridgeMutex = Mutex()

/** Runs [block], the only place allowed to touch [NativeBridge], off the main thread. */
internal suspend fun <T> bridgeCall(block: () -> T): T =
    bridgeMutex.withLock { withContext(Dispatchers.Default) { block() } }
