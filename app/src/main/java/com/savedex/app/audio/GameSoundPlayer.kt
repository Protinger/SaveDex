package com.savedex.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.savedex.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread

private const val MUSIC_RETRY_MILLIS = 1_000L

/** Main-thread API. Effects go through [SoundPool]; music loops sample-accurately in [MusicVoice]. */
@Singleton
class GameSoundPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) : SoundPlayer {

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val musicAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private val pool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attributes).build()
    private val ready = ConcurrentHashMap<Sfx, Int>()
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var sfxVolume = 0.8f
    private var musicVolume = 0.5f
    private var wanted = MusicTrack.None
    private var foreground = false
    private var hasFocus = false
    private var interrupted = false
    private var ducked = false
    private var lastFocusSound = 0L
    private var voice: MusicVoice? = null
    private var voiceTrack = MusicTrack.None

    private val handler = Handler(Looper.getMainLooper())
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> { hasFocus = true; interrupted = false; ducked = false }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> ducked = true
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> interrupted = true
            AudioManager.AUDIOFOCUS_LOSS -> { hasFocus = false; interrupted = true }
        }
        refreshMusic()
    }
    private val retryMusic = Runnable { refreshMusic() }
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(musicAttributes)
        .setOnAudioFocusChangeListener(focusListener, handler)
        .build()

    init {
        val pending = HashMap<Int, Sfx>()
        pool.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) synchronized(pending) { pending[id] }?.let { ready[it] = id }
        }
        thread(name = "savedex-sfx-load", isDaemon = true) {
            Sfx.entries.forEach { sfx ->
                // Same lock as the listener: a load can complete before its id is recorded.
                synchronized(pending) { pending[pool.load(context, sfx.resource(), 1)] = sfx }
            }
        }
    }

    override fun play(sfx: Sfx) {
        if (sfxVolume <= 0.01f || !foreground) return
        val id = ready[sfx] ?: return
        if (sfx == Sfx.Focus) {
            val now = SystemClock.uptimeMillis()
            if (now - lastFocusSound < 45) return
            lastFocusSound = now
        }
        pool.play(id, sfxVolume, sfxVolume, if (sfx == Sfx.Focus) 0 else 1, 0, 1f)
    }

    override fun music(track: MusicTrack) {
        wanted = track
        refreshMusic()
    }

    override fun setVolumes(sfx: Float, music: Float) {
        sfxVolume = sfx.coerceIn(0f, 1f)
        musicVolume = music.coerceIn(0f, 1f)
        refreshMusic()
    }

    override fun onForeground() {
        foreground = true
        interrupted = false
        ducked = false
        pool.autoResume()
        refreshMusic()
    }

    override fun onBackground() {
        foreground = false
        pool.autoPause()
        refreshMusic()
        if (hasFocus) {
            audioManager.abandonAudioFocusRequest(focusRequest)
            hasFocus = false
        }
    }

    private fun refreshMusic() {
        handler.removeCallbacks(retryMusic)
        val enabled = wanted != MusicTrack.None && musicVolume > 0.01f
        if (!enabled) {
            voice?.stop()
            voice = null
            voiceTrack = MusicTrack.None
            return
        }
        if (!foreground || interrupted || !ensureFocus()) {
            voice?.setPaused(true)
            // Launchers with their own music need a moment to go quiet after SaveDex comes to the front.
            if (foreground && !interrupted) handler.postDelayed(retryMusic, MUSIC_RETRY_MILLIS)
            return
        }
        if (voiceTrack != wanted) {
            voice?.stop()
            voice = MusicVoice(context, wanted.resource(), musicAttributes).also { it.start() }
            voiceTrack = wanted
        }
        voice?.setPaused(false)
        // Perceived loudness is roughly quadratic.
        voice?.setTarget(musicVolume * musicVolume * if (ducked) 0.25f else 1f)
    }

    /** Never interrupts music the user already has playing in another app. */
    private fun ensureFocus(): Boolean {
        if (hasFocus) return true
        if (audioManager.isMusicActive) return false
        hasFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasFocus
    }

    private fun MusicTrack.resource(): Int = if (this == MusicTrack.Boxes) R.raw.music_boxes else R.raw.music_home

    private fun Sfx.resource(): Int = when (this) {
        Sfx.Tap -> R.raw.sfx_tap
        Sfx.Focus -> R.raw.sfx_focus
        Sfx.Back -> R.raw.sfx_back
        Sfx.Confirm -> R.raw.sfx_confirm
        Sfx.Error -> R.raw.sfx_error
        Sfx.Pickup -> R.raw.sfx_pickup
        Sfx.Drop -> R.raw.sfx_drop
        Sfx.Open -> R.raw.sfx_open
        Sfx.Close -> R.raw.sfx_close
        Sfx.Success -> R.raw.sfx_success
        Sfx.Page -> R.raw.sfx_page
        Sfx.Sparkle -> R.raw.sfx_sparkle
        Sfx.Boot -> R.raw.sfx_boot
    }
}
