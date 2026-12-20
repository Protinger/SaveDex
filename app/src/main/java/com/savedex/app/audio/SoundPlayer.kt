package com.savedex.app.audio

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

enum class Sfx { Tap, Focus, Back, Confirm, Error, Pickup, Drop, Open, Close, Success, Page, Sparkle, Boot }

enum class MusicTrack { Home, Boxes, None }

interface SoundPlayer {
    fun play(sfx: Sfx)
    fun music(track: MusicTrack)
    fun setVolumes(sfx: Float, music: Float)
    fun onForeground()
    fun onBackground()
}

object SilentSoundPlayer : SoundPlayer {
    override fun play(sfx: Sfx) = Unit
    override fun music(track: MusicTrack) = Unit
    override fun setVolumes(sfx: Float, music: Float) = Unit
    override fun onForeground() = Unit
    override fun onBackground() = Unit
}

val LocalSoundPlayer: ProvidableCompositionLocal<SoundPlayer> = staticCompositionLocalOf { SilentSoundPlayer }
