package com.savedex.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.savedex.app.i18n.Languages
import com.savedex.app.settings.SettingsStore
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** WorkManager is initialised on demand with Hilt's factory; its default initializer is removed in the manifest. */
@HiltAndroidApp
class SaveDexApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var settings: SettingsStore

    override fun onCreate() {
        super.onCreate()
        applyLanguage()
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
