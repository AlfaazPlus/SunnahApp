package com.alfaazplus.sunnah

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.alfaazplus.sunnah.api.DownloadSourceUtils
import com.alfaazplus.sunnah.ui.theme.FontPackManager
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.app.refreshAppLocale
import com.alfaazplus.sunnah.ui.utils.extended.ExceptionHandler
import com.alfaazplus.sunnah.ui.utils.notification.NotificationUtils
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferencesRepairer
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.inject.Inject


@HiltAndroidApp
class SunnahApp : Application(), Configuration.Provider {
    companion object {
        lateinit var appFilesDir: File
    }

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var readerPreferencesRepairer: ReaderPreferencesRepairer

    @Inject
    lateinit var fontPackManager: FontPackManager

    override fun attachBaseContext(base: Context) {
        beforeAttachBaseContext(base)
        super.attachBaseContext(base)
    }

    private fun beforeAttachBaseContext(base: Context) {
        appFilesDir = base.filesDir
    }

    private fun updateTheme() {
        AppCompatDelegate.setDefaultNightMode(ThemeUtils.resolveThemeModeForDelegate())
    }

    override fun onCreate() {
        super.onCreate()

        DataStoreManager.init(this)

        refreshAppLocale(applicationContext)

        DownloadSourceUtils.resetDownloadSourceBaseUrl()
        ResourceUpdateManager.init(fontPackManager)
        NotificationUtils.createNotificationChannels(this)

        updateTheme()

        // Handler for uncaught exceptions
        Thread.setDefaultUncaughtExceptionHandler(ExceptionHandler(this))


        runBlocking {
            readerPreferencesRepairer.repairIfNeeded()
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration
            .Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
