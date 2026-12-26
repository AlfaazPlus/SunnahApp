package com.alfaazplus.sunnah.ui.viewModels

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.widget.Toast
import androidx.lifecycle.ViewModel
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.databases.ExplanationsDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabaseLegacy
import com.alfaazplus.sunnah.db.databases.UserDatabase
import com.alfaazplus.sunnah.db.databases.UserDatabaseLegacy
import com.alfaazplus.sunnah.helpers.DatabaseHelper
import com.alfaazplus.sunnah.helpers.HadithHelper
import com.alfaazplus.sunnah.helpers.UserDataMigrator
import com.alfaazplus.sunnah.ui.search.SearchIndexScheduler
import com.alfaazplus.sunnah.ui.utils.managers.ResourceDownloadStatus
import com.alfaazplus.sunnah.ui.utils.managers.TranslationDownloadManager
import com.alfaazplus.sunnah.ui.utils.message.MessageUtils
import com.alfaazplus.sunnah.ui.utils.network.NetworkStateMonitor
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import com.alfaazplus.sunnah.ui.utils.shared_preference.SPAppActions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class HadithSetupViewModel @Inject constructor(
    private val database: HadithDatabase,
    private val explanationsDatabase: ExplanationsDatabase,
    private val legacy: HadithDatabaseLegacy,
    private val legacyUserDatabase: UserDatabaseLegacy,
    private val userDatabaseV2: UserDatabase,
) : ViewModel() {
    private val _isSetUp = MutableStateFlow(false)
    private val _isSettingUp = MutableStateFlow(false)
    val isSettingUp = _isSettingUp.asStateFlow()

    private val _setupOverlay = MutableStateFlow<SetupOverlayState?>(null)
    val setupOverlay = _setupOverlay.asStateFlow()

    private val initMutex = Mutex()
    private var pendingTranslationApplied = false

    suspend fun initializeHadiths(context: Context) {
        initMutex.withLock {
            if (_isSetUp.value && pendingTranslationApplied) {
                return
            }

            val currentVersion = HadithHelper.PREBUILT_HADITHS_VERSION
            val storedVersion = AppPreferences.getAssetHadithsImportedVersion()
            val currentExplanationsVersion = HadithHelper.PREBUILT_EXPLANATIONS_VERSION
            val storedExplanationsVersion = AppPreferences.getAssetExplanationsImportedVersion()
            val userDataMigrated = AppPreferences.getUserDataV2MigratedVersion()

            Logger.d("sunnahapp.db, current:$currentVersion, stored:$storedVersion")

            val needsHadithImport = storedVersion != currentVersion
            val needsExplanationsImport = storedExplanationsVersion != currentExplanationsVersion
            val needsUserDataMigration = !userDataMigrated

            if (needsHadithImport || needsExplanationsImport || needsUserDataMigration) {
                updateSetupProgress(0, null)
                _isSettingUp.value = true

                try {
                    if (needsHadithImport) {
                        DatabaseHelper.populateHadithDataFromAssets(
                            context = context,
                            database = database,
                            onProgress = ::updateSetupProgress,
                        )
                    }

                    if (needsExplanationsImport) {
                        DatabaseHelper.populateExplanationsDataFromAssets(
                            context = context,
                            explanationsDatabase = explanationsDatabase,
                        )
                    }

                    if (needsUserDataMigration) {
                        UserDataMigrator.migrate(
                            legacyUserDao = legacyUserDatabase.dao,
                            legacyHadithDao = legacy.hadithDao,
                            hadithDaoV2 = database.hadithDao,
                            userDatabaseV2 = userDatabaseV2,
                        )

                        AppPreferences.setUserDataV2MigratedVersion(true)
                    }
                } catch (e: SQLiteFullException) {
                    Logger.d("HadithSetupViewModel: storage full during setup: ${e.message}")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.hadith_setup_storage_full),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                    return
                } finally {
                    _isSettingUp.value = false
                    _setupOverlay.value = null
                }
            }

            if (!pendingTranslationApplied) {
                applyPendingOnboardingTranslation(context)
                pendingTranslationApplied = SPAppActions.getPendingHadithTranslation(context).isNullOrBlank()
            }

            if (needsHadithImport) {
                redownloadSelectedTranslationIfNeeded(context)
            }

            SearchIndexScheduler.scheduleSearchIndexIfNeeded(
                context,
                AppPreferences.getAssetHadithsImportedVersion(),
            )

            _isSetUp.value = true
        }
    }

    private suspend fun applyPendingOnboardingTranslation(context: Context) {
        val pendingId = SPAppActions.getPendingHadithTranslation(context)

        if (pendingId.isNullOrBlank()) {
            return
        }

        val isValid = TranslationUtils.getAvailableTranslations().any {
            it.id == pendingId && !it.isComingSoon
        }

        if (!isValid) {
            SPAppActions.clearPendingHadithTranslation(context)
            return
        }

        if (TranslationUtils.isBuiltInTranslation(pendingId)) {
            ReaderPreferences.setHadithTranslation(pendingId)
            SPAppActions.clearPendingHadithTranslation(context)
            return
        }

        if (!NetworkStateMonitor.isNetworkConnected(context)) {
            ReaderPreferences.setHadithTranslation(TranslationUtils.DEFAULT_TRANSLATION.langCode)
            MessageUtils.showToast(context, R.string.noInternetConnection, Toast.LENGTH_LONG)
            return
        }

        _setupOverlay.value = SetupOverlayState(
            messageRes = R.string.downloadingTranslationProgress,
            progress = 0,
        )
        _isSettingUp.value = true

        try {
            val status = TranslationDownloadManager.awaitDownload(
                context = context,
                translationId = pendingId,
                onProgress = { progress ->
                    _setupOverlay.value = SetupOverlayState(
                        messageRes = R.string.downloadingTranslationProgress,
                        progress = progress,
                    )
                },
            )
            if (status is ResourceDownloadStatus.Completed) {
                ReaderPreferences.setHadithTranslation(pendingId)
                SPAppActions.clearPendingHadithTranslation(context)
            } else {
                Logger.d("Onboarding translation download failed for $pendingId: $status")
                ReaderPreferences.setHadithTranslation(TranslationUtils.DEFAULT_TRANSLATION.langCode)
                SPAppActions.clearPendingHadithTranslation(context)
            }
        } finally {
            _isSettingUp.value = false
            _setupOverlay.value = null
        }
    }

    private suspend fun redownloadSelectedTranslationIfNeeded(context: Context) {
        val selected = ReaderPreferences.getHadithTranslation()
        if (selected.isBlank() || TranslationUtils.isBuiltInTranslation(selected)) return

        val isAvailable = TranslationUtils.getAvailableTranslations().any {
            it.id == selected && !it.isComingSoon
        }
        if (!isAvailable || !NetworkStateMonitor.isNetworkConnected(context)) return

        _setupOverlay.value = SetupOverlayState(
            messageRes = R.string.downloadingTranslationProgress,
            progress = 0,
        )
        _isSettingUp.value = true

        try {
            val status = TranslationDownloadManager.awaitDownload(
                context = context,
                translationId = selected,
                onProgress = { progress ->
                    _setupOverlay.value = SetupOverlayState(
                        messageRes = R.string.downloadingTranslationProgress,
                        progress = progress,
                    )
                },
            )

            if (status !is ResourceDownloadStatus.Completed) {
                Logger.d("Skipped failed selected translation restore '$selected': $status")
            }
        } finally {
            _isSettingUp.value = false
            _setupOverlay.value = null
        }
    }

    private fun updateSetupProgress(progress: Int, collectionName: String? = null) {
        _setupOverlay.value = SetupOverlayState(
            messageRes = R.string.setting_up,
            progress = progress.coerceIn(0, 100),
            collectionName = collectionName,
        )
    }
}
