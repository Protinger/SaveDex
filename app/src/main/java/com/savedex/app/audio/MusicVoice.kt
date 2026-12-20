package com.savedex.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * One looping piece of music on its own thread. The file is decoded to PCM once and the loop point is
 * crossed inside a single buffer write, so there is no gap (MediaPlayer's looping can leave one).
 */
internal class MusicVoice(
    private val context: Context,
    private val resource: Int,
    private val attributes: AudioAttributes,
) {
    private val lock = Object()
    private var target = 0f
    private var paused = false
    private var stopping = false

    fun start() {
        thread(name = "savedex-music", isDaemon = true) {
            try {
                run()
            } catch (e: Exception) {
                Log.w("SaveDexAudio", "Music playback failed", e)
            }
        }
    }

    fun setTarget(volume: Float) = synchronized(lock) { target = volume }

    fun setPaused(value: Boolean) = synchronized(lock) {
        paused = value
        lock.notifyAll()
    }

    /** Fades out, then releases everything. */
    fun stop() = synchronized(lock) {
        stopping = true
        lock.notifyAll()
    }

    private class Pcm(val data: ByteArray, val sampleRate: Int, val channels: Int)

    private fun run() {
        val pcm = decode() ?: return
        val mask = if (pcm.channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val minimum = AudioTrack.getMinBufferSize(pcm.sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(pcm.sampleRate)
                    .setChannelMask(mask)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minimum, pcm.sampleRate * pcm.channels * 2 / 5))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            val chunk = pcm.sampleRate / 50 * pcm.channels * 2
            val step = 1f / (FADE_MS / 20f)
            var position = 0
            var gain = 0f
            track.setVolume(0f)
            track.play()
            while (true) {
                val goal = synchronized(lock) { if (stopping || paused) 0f else target }
                gain = if (abs(goal - gain) <= step) goal else if (goal > gain) gain + step else gain - step
                track.setVolume(gain)
                if (gain == 0f) {
                    val finished = synchronized(lock) {
                        if (paused && !stopping) {
                            track.pause()
                            while (paused && !stopping) lock.wait()
                            if (!stopping) track.play()
                        }
                        stopping
                    }
                    if (finished) return
                }
                val count = minOf(chunk, pcm.data.size - position)
                val written = track.write(pcm.data, position, count)
                if (written <= 0) return
                position = (position + written) % pcm.data.size
            }
        } finally {
            runCatching { track.pause() }
            track.release()
        }
    }

    private fun decode(): Pcm? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            context.resources.openRawResourceFd(resource).use {
                extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            val format = extractor.getTrackFormat(0)
            extractor.selectTrack(0)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val durationUs = format.getLong(MediaFormat.KEY_DURATION)
            val out = ByteArrayOutputStream((durationUs / 1_000_000.0 * rate * channels * 2).toInt() + 8192)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            while (true) {
                if (synchronized(lock) { stopping }) return null
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(5_000)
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
                val index = codec.dequeueOutputBuffer(info, 5_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (index >= 0) {
                    val bytes = ByteArray(info.size)
                    codec.getOutputBuffer(index)!!.apply { position(info.offset) }.get(bytes)
                    out.write(bytes)
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            val frame = channels * 2
            val exact = Math.round(durationUs / 1_000_000.0 * rate).toInt() * frame
            val data = out.toByteArray()
            val length = minOf(exact, data.size / frame * frame)
            return if (length <= 0) null else Pcm(data.copyOf(length), rate, channels)
        } finally {
            runCatching { codec?.stop() }
            codec?.release()
            extractor.release()
        }
    }

    private companion object {
        const val FADE_MS = 600f
    }
}
