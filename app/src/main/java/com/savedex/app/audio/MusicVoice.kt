package com.savedex.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import android.util.Log
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * One looping piece of music on its own thread. It is read a moment ahead of what is heard, so the whole song never sits
 * in memory, and the loop is crossed sample by sample, so there is no gap (MediaPlayer's looping can leave one).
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

    private fun run() {
        var started = 0L
        while (true) {
            val song = PcmFile.open(context, resource) { synchronized(lock) { stopping } } ?: return
            try {
                return play(song)
            } catch (e: IllegalStateException) {
                // The system may take the decoder back during a long pause. One that fails at once is really broken.
                if (SystemClock.elapsedRealtime() - started < RESTART_MILLIS) throw e
                started = SystemClock.elapsedRealtime()
            } finally {
                song.release()
            }
        }
    }

    private fun play(song: LoopingPcm) {
        // The first samples come before the track is built: only then is the format certain.
        val pcm = ByteArray(song.sampleRate / 2 * song.channels * 2)
        var filled = song.fill(pcm)
        var position = 0
        if (filled <= 0) return
        val rate = song.sampleRate
        val mask = if (song.channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val minimum = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setChannelMask(mask)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            // Long enough to decode the next half second, or start the song again, on a slow device.
            .setBufferSizeInBytes(maxOf(minimum, rate * song.channels * 2 * 2 / 5))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            val chunk = rate / 50 * song.channels * 2
            val step = 1f / (FADE_MS / 20f)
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
                if (position == filled) {
                    filled = song.fill(pcm)
                    position = 0
                    if (filled <= 0) return
                }
                val written = track.write(pcm, position, minOf(chunk, filled - position))
                if (written <= 0) return
                position += written
            }
        } finally {
            runCatching { track.pause() }
            track.release()
        }
    }

    private companion object {
        const val FADE_MS = 600f
        const val RESTART_MILLIS = 5_000L
    }
}
