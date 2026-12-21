package com.savedex.core.domain.usecase

import com.savedex.core.domain.RealSaveAccess
import java.io.IOException

/** What the next write to a path does instead of succeeding. */
enum class WriteFault {
    /** Throws without touching the file. */
    FAIL,

    /** Stores garbage and reports success. */
    CORRUPT,

    /** Stores garbage, then throws. */
    PARTIAL,
}

/** In-memory stand-in for the emulator's real save path — no filesystem or SAF involved. */
class FakeRealSaveAccess : RealSaveAccess {
    private val files = mutableMapOf<String, ByteArray>()
    private val faults = mutableMapOf<String, MutableList<WriteFault>>()

    val writes = mutableListOf<String>()
    val unreadable = mutableSetOf<String>()

    /** Runs before each read, to simulate the emulator saving in the middle of an operation. */
    var beforeRead: (String) -> Unit = {}

    fun seed(path: String, bytes: ByteArray) {
        files[path] = bytes
    }

    fun remove(path: String) {
        files.remove(path)
    }

    fun peek(path: String): ByteArray? = files[path]

    fun failWrites(path: String, vararg next: WriteFault) {
        faults[path] = next.toMutableList()
    }

    override suspend fun read(path: String): ByteArray? {
        beforeRead(path)
        if (path in unreadable) throw IOException("unreadable")
        return files[path]?.copyOf()
    }

    override suspend fun write(path: String, bytes: ByteArray) {
        writes += path
        when (faults[path]?.removeFirstOrNull()) {
            WriteFault.FAIL -> throw IOException("disk full")
            WriteFault.CORRUPT -> files[path] = byteArrayOf(0x7F)
            WriteFault.PARTIAL -> {
                files[path] = byteArrayOf(0x7F)
                throw IOException("interrupted")
            }
            null -> files[path] = bytes.copyOf()
        }
    }
}
