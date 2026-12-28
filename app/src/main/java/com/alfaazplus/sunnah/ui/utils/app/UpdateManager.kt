/*
 * Copyright (c) Faisal Khan (https://github.com/faisalcodes)
 * Created on 1/3/2022.
 * All rights reserved.
 */
package com.alfaazplus.sunnah.ui.utils.app

import android.content.Context
import androidx.core.content.edit
import com.alfaazplus.sunnah.BuildConfig
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.api.JsonHelper
import com.alfaazplus.sunnah.api.RetrofitInstance
import com.alfaazplus.sunnah.api.models.AppUpdate
import com.alfaazplus.sunnah.ui.utils.getOtherDirectory
import com.alfaazplus.sunnah.ui.utils.readFileText
import com.alfaazplus.sunnah.ui.utils.writeFileTextAtomic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class UpdateBannerDecision(
    val priority: Int,
    val showCriticalDialog: Boolean,
    val showMajorDialog: Boolean,
    val showInlineBanner: Boolean,
    val availableUpdates: List<AppUpdate> = emptyList(),
) {
    val latestUpdate: AppUpdate? = availableUpdates.firstOrNull()
    val hasNotes: Boolean = availableUpdates.any { it.hasNotes }
}

object UpdateManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    const val CRITICAL = 5
    const val MAJOR = 4
    const val MODERATE = 3
    const val MINOR = 2
    const val COSMETIC = 1
    const val NONE = 0

    private const val PREFS_NAME = "sp_app_updates"
    private const val KEY_LAST_CHECKED_AT = "app_updates.last_checked_at"
    private const val KEY_DISMISSED_MAJOR_VERSION = "app_updates.dismissed_major_version"
    private const val AUTO_REFRESH_COOLDOWN_MS = 15 * 60 * 1000L

    @Volatile
    private var appContext: Context? = null

    private val _bannerDecision = MutableStateFlow(
        UpdateBannerDecision(
            priority = NONE,
            showCriticalDialog = false,
            showMajorDialog = false,
            showInlineBanner = false,
        )
    )
    val bannerDecision: StateFlow<UpdateBannerDecision> = _bannerDecision.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        // Runs for every process start, including onboarding and deep links.
        ensureAppUpdatesRefreshed()
    }

    fun ensureAppUpdatesRefreshed(force: Boolean = false) {
        scope.launch {
            refreshAppUpdatesJson(force)
        }
    }

    fun dismissMajorDialog() {
        val latestVersion = _bannerDecision.value.latestUpdate?.version ?: return

        if (!MockUpdateManager.enabled) {
            sp()?.edit {
                putLong(KEY_DISMISSED_MAJOR_VERSION, latestVersion)
            }
        }

        _bannerDecision.value = _bannerDecision.value.copy(showMajorDialog = false)
    }

    private suspend fun refreshAppUpdatesJson(force: Boolean) = withContext(Dispatchers.IO) {
        if (!refreshMutex.tryLock()) return@withContext

        try {
            val cachedDecision = getBannerDecision()
            _bannerDecision.value = cachedDecision

            val now = System.currentTimeMillis()
            val lastChecked = sp()?.getLong(KEY_LAST_CHECKED_AT, 0L) ?: 0L
            val elapsed = now - lastChecked

            // Never skip a network check via cooldown when a cached CRITICAL update would block the user,
            // so a server-side rollback takes effect immediately on the next launch.
            val bypassCooldown = force || cachedDecision.showCriticalDialog

            if (!bypassCooldown && lastChecked > 0L && elapsed in 0L until AUTO_REFRESH_COOLDOWN_MS) {
                // Cooldown skips the app-updates request; the manifest check still runs.
                ResourceUpdateManager.checkAndPerformUpdates(force = false)
                return@withContext
            }

            fetchAndSaveUpdates(now)
        } finally {
            refreshMutex.unlock()
        }
    }

    private suspend fun fetchAndSaveUpdates(checkedAt: Long) {
        try {
            val updates = RetrofitInstance.github.getAppUpdates()
            val updatesString = JsonHelper.json.encodeToString(updates)
            Logger.d("updatesString: $updatesString")

            val updatesFile = getAppUpdatesFile()
            updatesFile?.writeFileTextAtomic(updatesString)

            sp()?.edit {
                putLong(KEY_LAST_CHECKED_AT, checkedAt)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logger.saveError(e, "UpdateManager.fetchAndSaveUpdates")
        }

        _bannerDecision.value = getBannerDecision()

        ResourceUpdateManager.checkAndPerformUpdates(force = false)
    }

    fun getBannerDecision(): UpdateBannerDecision {
        val currentAppVersion = BuildConfig.VERSION_CODE.toLong()
        val newerUpdates = getAvailableUpdates()
            .filter { it.version > currentAppVersion }
            .sortedByDescending { it.version }

        val priority = newerUpdates.maxOfOrNull { it.priority } ?: NONE
        val latestVersion = newerUpdates.firstOrNull()?.version ?: 0L
        val dismissedMajorVersion = sp()?.getLong(KEY_DISMISSED_MAJOR_VERSION, 0L) ?: 0L

        return UpdateBannerDecision(
            priority = priority,
            showCriticalDialog = priority >= CRITICAL,
            showMajorDialog = priority == MAJOR && latestVersion > dismissedMajorVersion,
            showInlineBanner = priority in COSMETIC..MAJOR,
            availableUpdates = newerUpdates,
        )
    }

    private fun getAvailableUpdates(): List<AppUpdate> {
        MockUpdateManager.mockUpdates()?.let { return it }

        return try {
            val file = getAppUpdatesFile()

            if (file != null && file.exists() && file.length() > 0L) {
                JsonHelper.json.decodeFromString(file.readFileText())
            } else {
                emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun sp() = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAppUpdatesFile(): File? {
        return getOtherDirectory()?.let { File(it, "app_updates_v2.json") }
    }
}
