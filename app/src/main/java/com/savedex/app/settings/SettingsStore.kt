package com.savedex.app.settings

import android.content.Context
import android.content.SharedPreferences
import com.savedex.app.i18n.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val _settings = MutableStateFlow(readFromPrefs())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(block: (AppSettings) -> AppSettings) {
        synchronized(lock) {
            val updated = block(_settings.value).clamped()
            if (updated == _settings.value) return
            _settings.value = updated
            writeToPrefs(updated)
        }
    }

    private fun readFromPrefs(): AppSettings {
        val defaults = AppSettings()
        val screenMode = runCatching {
            val raw = prefs.getString(KEY_SCREEN_MODE, null)
            if (raw != null) ScreenMode.valueOf(raw) else defaults.screenMode
        }.getOrDefault(defaults.screenMode)

        val swapScreens = readBoolean(KEY_SWAP_SCREENS, defaults.swapScreens)
        val sfxVolume = readFloat(KEY_SFX_VOLUME, defaults.sfxVolume)
        val musicVolume = readFloat(KEY_MUSIC_VOLUME, defaults.musicVolume)
        val reduceMotion = readBoolean(KEY_REDUCE_MOTION, defaults.reduceMotion)
        val onlineSprites = readBoolean(KEY_ONLINE_SPRITES, defaults.onlineSprites)

        return AppSettings(
            screenMode = screenMode,
            swapScreens = swapScreens,
            sfxVolume = sfxVolume,
            musicVolume = musicVolume,
            reduceMotion = reduceMotion,
            onlineSprites = onlineSprites,
            advancedMode = readBoolean(KEY_ADVANCED_MODE, defaults.advancedMode),
            autoBackupHours = runCatching { prefs.getInt(KEY_AUTO_BACKUP_HOURS, defaults.autoBackupHours) }
                .getOrDefault(defaults.autoBackupHours),
            language = runCatching { AppLanguage.ofTag(prefs.getString(KEY_LANGUAGE, null)) }.getOrNull(),
        ).clamped()
    }

    private fun writeToPrefs(value: AppSettings) {
        prefs.edit()
            .putString(KEY_SCREEN_MODE, value.screenMode.name)
            .putBoolean(KEY_SWAP_SCREENS, value.swapScreens)
            .putFloat(KEY_SFX_VOLUME, value.sfxVolume)
            .putFloat(KEY_MUSIC_VOLUME, value.musicVolume)
            .putBoolean(KEY_REDUCE_MOTION, value.reduceMotion)
            .putBoolean(KEY_ONLINE_SPRITES, value.onlineSprites)
            .putBoolean(KEY_ADVANCED_MODE, value.advancedMode)
            .putInt(KEY_AUTO_BACKUP_HOURS, value.autoBackupHours)
            .putString(KEY_LANGUAGE, value.language?.tag)
            .apply()
    }

    private fun readBoolean(key: String, default: Boolean): Boolean =
        runCatching { prefs.getBoolean(key, default) }.getOrDefault(default)

    private fun readFloat(key: String, default: Float): Float =
        runCatching { prefs.getFloat(key, default) }.getOrDefault(default)

    private companion object {
        const val PREFS_NAME = "savedex_settings"
        const val KEY_SCREEN_MODE = "screen_mode"
        const val KEY_SWAP_SCREENS = "swap_screens"
        const val KEY_SFX_VOLUME = "sfx_volume"
        const val KEY_MUSIC_VOLUME = "music_volume"
        const val KEY_REDUCE_MOTION = "reduce_motion"
        const val KEY_ONLINE_SPRITES = "online_sprites"
        const val KEY_ADVANCED_MODE = "advanced_mode"
        const val KEY_AUTO_BACKUP_HOURS = "auto_backup_hours"
        const val KEY_LANGUAGE = "language"
    }
}
