package com.savedex.app.audio

import android.content.Context
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** Sound that starts again when it ends, without a gap. */
internal interface LoopingPcm {
    val sampleRate: Int
    val channels: Int

    /** Fills [target] going round as many times as needed. Returns the bytes written; 0 when there is no sound. */
    fun fill(target: ByteArray): Int

    fun release()
}

/**
 * The song already decoded, in the cache directory. Decoding it while it plays kept a core busy 4 % of the time for as
 * long as the app was open, and holding it in memory took 12 MB; reading it costs nothing that can be measured.
 */
internal class PcmFile private constructor(private val file: RandomAccessFile) : LoopingPcm {
    override val sampleRate: Int = file.readInt()
    override val channels: Int = file.readInt()

    override fun fill(target: ByteArray): Int {
        var written = 0
        var wrapped = false
        while (written < target.size) {
            val count = file.read(target, written, target.size - written)
            if (count > 0) {
                written += count
                wrapped = false
            } else {
                // Nothing between two turns: the file is empty.
                if (wrapped) break
                file.seek(HEADER)
                wrapped = true
            }
        }
        return written
    }

    override fun release() = file.close()

    companion object {
        private const val HEADER = 8L

        /** Opens the decoded song, decoding it the first time. When there is no room for it, decodes as it plays. */
        fun open(context: Context, resource: Int, cancelled: () -> Boolean): LoopingPcm? {
            val length = context.resources.openRawResourceFd(resource).use { it.length }
            val target = File(context.cacheDir, "music-$length.pcm")
            runCatching { if (target.length() > HEADER) return PcmFile(RandomAccessFile(target, "r")) }
            val decoder = LoopingDecoder(context, resource)
            val temp = File(context.cacheDir, "music.tmp")
            try {
                val chunk = ByteArray(64 * 1024)
                RandomAccessFile(temp, "rw").use { out ->
                    out.setLength(0)
                    var count = decoder.fillTurn(chunk)
                    out.writeInt(decoder.sampleRate)
                    out.writeInt(decoder.channels)
                    while (count > 0) {
                        if (cancelled()) return null
                        out.write(chunk, 0, count)
                        count = decoder.fillTurn(chunk)
                    }
                }
                context.cacheDir.listFiles { file -> file.name.startsWith("music-") }?.forEach { it.delete() }
                if (!temp.renameTo(target)) throw IOException("Could not keep the decoded song")
                return PcmFile(RandomAccessFile(target, "r"))
            } catch (_: IOException) {
                return LoopingDecoder(context, resource)
            } finally {
                decoder.release()
                temp.delete()
            }
        }
    }
}
