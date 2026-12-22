package com.savedex.app.settings

import com.savedex.app.i18n.AppLanguage

enum class ScreenMode {
    AUTO,
    SINGLE,
    DUAL,
}

data class AppSettings(
    val screenMode: ScreenMode = ScreenMode.AUTO,
    val swapScreens: Boolean = false,
    val sfxVolume: Float = 0.8f,
    val musicVolume: Float = 0.5f,
    val reduceMotion: Boolean = false,
    val onlineSprites: Boolean = true,
    val advancedMode: Boolean = false,
    /** 0 turns automatic backups off. */
    val autoBackupHours: Int = 12,
    /** Null follows the device. */
    val language: AppLanguage? = null,
) {
    fun clamped(): AppSettings = copy(
        sfxVolume = sfxVolume.clampUnit(DEFAULT_SFX_VOLUME),
        musicVolume = musicVolume.clampUnit(DEFAULT_MUSIC_VOLUME),
        autoBackupHours = autoBackupHours.coerceIn(0, 168),
    )

    companion object {
        const val DEFAULT_SFX_VOLUME = 0.8f
        const val DEFAULT_MUSIC_VOLUME = 0.5f

        private fun Float.clampUnit(fallback: Float): Float =
            if (isFinite()) coerceIn(0f, 1f) else fallback
    }
}
