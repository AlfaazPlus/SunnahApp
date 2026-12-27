package com.alfaazplus.sunnah

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.alfaazplus.sunnah.api.DownloadSourceUtils
import com.alfaazplus.sunnah.api.RetrofitInstance
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.helpers.DeviceTier
import com.alfaazplus.sunnah.backup.AutoBackup
import com.alfaazplus.sunnah.backup.BackupPreferences
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.theme.FontPackManager
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.app.UpdateManager
import com.alfaazplus.sunnah.ui.utils.app.appLocaleFlow
import com.alfaazplus.sunnah.ui.utils.app.refreshAppLocale
import com.alfaazplus.sunnah.ui.utils.extended.ExceptionHandler
import com.alfaazplus.sunnah.ui.utils.notification.NotificationUtils
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferencesRepairer
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import com.alfaazplus.sunnah.ui.widgets.HotdWidgetUpdater
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File
import javax.inject.Inject


@HiltAndroidApp
class SunnahApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {
    companion object {
        lateinit var appFilesDir: File
    }

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var readerPreferencesRepairer: ReaderPreferencesRepairer

    @Inject
    lateinit var fontPackManager: FontPackManager

    @Inject
    lateinit var hadithRepository: HadithRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        ResourceUpdateManager.init(
            context = this,
            fontPackManager = fontPackManager,
            hadithRepository = hadithRepository,
        )
        UpdateManager.init(this)
        NotificationUtils.createNotificationChannels(this)

        updateTheme()

        HotdWidgetUpdater.startObserver(this)

        // Handler for uncaught exceptions
        Thread.setDefaultUncaughtExceptionHandler(ExceptionHandler(this))


        runBlocking {
            readerPreferencesRepairer.repairIfNeeded()
        }

        appScope.launch {
            appLocaleFlow
                .map { it.platformLocale.language }
                .distinctUntilChanged()
                .collect { langCode ->
                    readerPreferencesRepairer.syncWithAppLanguage(langCode)
                }
        }

        appScope.launch {
            if (!BackupPreferences.isEnabled()) return@launch

            AutoBackup.ensureAvailable(this@SunnahApp)
            AutoBackup.schedule(this@SunnahApp)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val tier = DeviceProfile.of(context).tier
        val memoryPercent = when (tier) {
            DeviceTier.LOW -> 0.08
            DeviceTier.MEDIUM -> 0.12
            DeviceTier.HIGH -> 0.15
        }
        val diskBytes = when (tier) {
            DeviceTier.LOW -> 10L * 1024L * 1024L
            DeviceTier.MEDIUM -> 20L * 1024L * 1024L
            DeviceTier.HIGH -> 32L * 1024L * 1024L
        }

        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { RetrofitInstance.client }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, memoryPercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "image_cache").toOkioPath())
                    .maxSizeBytes(diskBytes)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration
            .Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
