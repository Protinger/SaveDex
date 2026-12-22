package com.savedex.app

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.savedex.app.i18n.Languages
import com.savedex.app.settings.SettingsStore
import com.savedex.app.sprites.BadgePictures
import com.savedex.app.sprites.BattleImages
import com.savedex.app.sprites.BoxIconRepository
import com.savedex.app.sprites.SpriteRepository
import com.savedex.app.ui.background.PlacePictures
import com.savedex.app.ui.theme.RenderBudget
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** WorkManager is initialised on demand with Hilt's factory; its default initializer is removed in the manifest. */
@HiltAndroidApp
class SaveDexApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var sprites: Lazy<SpriteRepository>

    @Inject
    lateinit var settings: SettingsStore

    override fun onCreate() {
        super.onCreate()
        RenderBudget.init(this)
        applyLanguage()
    }

    /** Decoded pictures are rebuilt from their files in a moment; the system asking for memory comes first. */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Out of sight for a while, or in front with the device running out.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            PlacePictures.trim()
            BadgePictures.trim()
            BattleImages.trim()
            BoxIconRepository.trimIfCreated()
            sprites.get().trim()
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        applyLanguage()
    }

    /** Before any screen or worker produces a text. */
    private fun applyLanguage() = Languages.apply(this, settings.settings.value.language)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
