package com.savedex.app.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat

/**
 * The PCM of an audio resource, over and over, a piece at a time. Every turn has exactly the samples the file says it
 * lasts: what the codec adds at the end is cut, so the last sample is followed by the first one.
 */
internal class LoopingDecoder(context: Context, resource: Int) : LoopingPcm {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private val durationUs: Long

    override var sampleRate: Int
        private set
    override var channels: Int
        private set

    /** Bytes of the current turn already given. */
    private var given = 0L
    private var inputDone = false
    private var outputDone = false

    /** Output buffer partly given, or -1. */
    private var pending = -1
    private var pendingAt = 0
    private var pendingLeft = 0

    init {
        context.resources.openRawResourceFd(resource).use {
            extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
        }
        val format = extractor.getTrackFormat(0)
        extractor.selectTrack(0)
        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        durationUs = format.getLong(MediaFormat.KEY_DURATION)
        codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
    }

    private val turnBytes: Long get() = Math.round(durationUs / 1_000_000.0 * sampleRate) * channels * 2

    override fun fill(target: ByteArray): Int = fill(target, loop = true)

    /** The same without starting again: 0 once the turn is over. */
    fun fillTurn(target: ByteArray): Int = fill(target, loop = false)

    private fun fill(target: ByteArray, loop: Boolean): Int {
        var written = 0
        var emptyTurns = 0
        while (written < target.size) {
            if (pendingLeft == 0) {
                if (outputDone || given >= turnBytes) {
                    if (!loop || given == 0L && ++emptyTurns > 1) break
                    rewind()
                }
                advance()
                continue
            }
            val count = minOf(pendingLeft.toLong(), (target.size - written).toLong(), turnBytes - given).toInt()
            if (count > 0) {
                val buffer = codec.getOutputBuffer(pending)!!
                buffer.position(pendingAt)
                buffer.get(target, written, count)
                written += count
                given += count
                pendingAt += count
                pendingLeft -= count
            }
            // The rest is what the codec added after the end.
            if (given >= turnBytes) pendingLeft = 0
            if (pendingLeft == 0) letGo()
        }
        return written
    }

    /** One step of the codec: hands it some of the file and takes whatever is ready. */
    private fun advance() {
        if (!inputDone) {
            val index = codec.dequeueInputBuffer(0)
            if (index >= 0) {
                val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                if (size < 0) {
                    codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                    extractor.advance()
                }
            }
        }
        val index = codec.dequeueOutputBuffer(info, WAIT_US)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            sampleRate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else if (index >= 0) {
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            pending = index
            pendingAt = info.offset
            pendingLeft = info.size
            if (pendingLeft == 0) letGo()
        }
    }

    private fun letGo() {
        if (pending >= 0) codec.releaseOutputBuffer(pending, false)
        pending = -1
        pendingLeft = 0
    }

    private fun rewind() {
        letGo()
        codec.flush()
        extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        given = 0
        inputDone = false
        outputDone = false
    }

    override fun release() {
        runCatching { codec.stop() }
        codec.release()
        extractor.release()
    }

    private companion object {
        const val WAIT_US = 5_000L
    }
}
