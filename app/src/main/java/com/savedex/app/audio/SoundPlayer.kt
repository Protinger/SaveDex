package com.savedex.app.audio

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf

enum class Sfx { Tap, Focus, Back, Confirm, Error, Pickup, Drop, Open, Close, Success, Page, Sparkle, Boot }

interface SoundPlayer {
    fun play(sfx: Sfx)

    /** The background song: one for the whole app, so moving between screens never restarts it. */
    fun music(on: Boolean)
    fun setVolumes(sfx: Float, music: Float)
    fun onForeground()
    fun onBackground()
}

object SilentSoundPlayer : SoundPlayer {
    override fun play(sfx: Sfx) = Unit
    override fun music(on: Boolean) = Unit
    override fun setVolumes(sfx: Float, music: Float) = Unit
    override fun onForeground() = Unit
    override fun onBackground() = Unit
}

val LocalSoundPlayer: ProvidableCompositionLocal<SoundPlayer> = staticCompositionLocalOf { SilentSoundPlayer }
