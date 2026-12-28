package com.alfaazplus.sunnah.ui.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.application
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.helpers.BundleErrorCode
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateState
import com.alfaazplus.sunnah.ui.utils.app.appPlatformLocale
import com.alfaazplus.sunnah.ui.utils.app.normalizedLanguageCode
import com.alfaazplus.sunnah.ui.utils.managers.ResourceDownloadStatus
import com.alfaazplus.sunnah.ui.utils.managers.TranslationDownloadManager
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.search.SearchIndexScheduler
import com.alfaazplus.sunnah.ui.theme.FontPackManager
import com.alfaazplus.sunnah.ui.utils.reader.TranslationManager
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils.DEFAULT_TRANSLATION
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class TranslationUiModel(
    val id: String,
    val title: String,
    val isDownloaded: Boolean,
    val hasUpdate: Boolean,
    val hasMissingFonts: Boolean = false,
    val isComingSoon: Boolean = false,
    val requiresAppUpdate: Boolean = false,
) {
    val isReadyForSelection: Boolean
        get() = !isComingSoon &&
            !requiresAppUpdate &&
            (isDownloaded || TranslationUtils.isBuiltInTranslation(id))
}


data class TranslationDownloadError(
    val translationId: String,
    val errorCode: BundleErrorCode,
)


data class TranslationDownloadUiState(
    val rows: List<TranslationUiModel> = emptyList(),
    val selectedTranslation: String? = null,
    val followAppLanguage: Boolean = true,
    val isRefreshing: Boolean = false,
    val downloadStates: Map<String, ResourceDownloadStatus> = emptyMap(),
    val downloadError: TranslationDownloadError? = null,
)

internal object PendingFollowAppLanguageSelection {
    @Volatile
    var translationId: String? = null
}


@HiltViewModel
class TranslationDownloadViewModel @Inject constructor(
    application: Application,
    private val repo: HadithRepository,
    private val explanationsRepo: ExplanationsRepository,
    private val fontPackManager: FontPackManager,
) : AndroidViewModel(application) {
    private val context get() = application

    private val _uiState = MutableStateFlow(TranslationDownloadUiState())
    val uiState = _uiState.asStateFlow()

    init {
        TranslationDownloadManager.initialize(context)
        observeSelection()
        observeDownloads()

        viewModelScope.launch {
            refreshRows()
        }
        ResourceUpdateManager.ensureUpdatesChecked()

        viewModelScope.launch {
            ResourceUpdateManager.updateState.collect { state ->
                val isChecking = state == ResourceUpdateState.CHECKING
                _uiState.update { it.copy(isRefreshing = isChecking) }

                if (state == ResourceUpdateState.COMPLETED || state == ResourceUpdateState.IDLE) {
                    refreshRows()
                }
            }
        }
    }

    private fun observeSelection() {
        viewModelScope.launch {
            ReaderPreferences
                .hadithTranslationFlow()
                .collect { selected ->
                    _uiState.update { it.copy(selectedTranslation = selected) }
                }
        }

        viewModelScope.launch {
            ReaderPreferences
                .followAppLanguageFlow()
                .collect { follow ->
                    _uiState.update { it.copy(followAppLanguage = follow) }
                }
        }
    }

    private fun observeDownloads() {
        viewModelScope.launch {
            TranslationDownloadManager
                .observeDownloadsAsFlow()
                .collect { (id, status) ->
                    _uiState.update { state ->
                        val next = state.downloadStates.toMutableMap()
                        var nextError = state.downloadError

                        when (status) {
                            is ResourceDownloadStatus.Completed,
                            is ResourceDownloadStatus.Cancelled,
                                -> next.remove(id)

                            is ResourceDownloadStatus.Failed -> {
                                next[id] = status
                                nextError = TranslationDownloadError(
                                    translationId = id,
                                    errorCode = status.errorCode,
                                )
                            }

                            else -> next[id] = status
                        }
                        state.copy(
                            downloadStates = next,
                            downloadError = nextError,
                        )
                    }

                    if (status is ResourceDownloadStatus.Completed) {
                        refreshRows()
                        applyPendingFollowAppLanguage()
                    } else if (
                        status is ResourceDownloadStatus.Failed ||
                        status is ResourceDownloadStatus.Cancelled
                    ) {
                        if (PendingFollowAppLanguageSelection.translationId == id) {
                            PendingFollowAppLanguageSelection.translationId = null
                        }
                    }
                }
        }
    }

    private suspend fun refreshRows() {
        val languages = TranslationUtils.getAvailableTranslations()

        val items = withContext(Dispatchers.IO) {
            val downloadedCodes = repo
                .getDownloadedTranslations(languages.map { it.id })
                .toSet()

            val manifest = ResourceUpdateManager.getLocalManifest()
            languages.map { translation ->
                val id = translation.id
                val isDownloaded = downloadedCodes.contains(id)
                val pack = ResourceUpdateManager.getTranslationPack(id)
                val requiresAppUpdate = pack != null && TranslationManager.requiresAppUpdate(pack)
                val hasUpdate =
                    isDownloaded && !TranslationUtils.isBuiltInTranslation(id) && !requiresAppUpdate &&
                        pack != null && TranslationManager.isUpdateAvailable(context, pack)
                val hasMissingFonts =
                    isDownloaded && pack != null && manifest != null &&
                        fontPackManager.getMissingFontIds(pack, manifest).isNotEmpty()

                TranslationUiModel(
                    id = id,
                    title = translation.label,
                    isDownloaded = isDownloaded,
                    hasUpdate = hasUpdate,
                    hasMissingFonts = hasMissingFonts,
                    isComingSoon = translation.isComingSoon,
                    requiresAppUpdate = requiresAppUpdate,
                )
            }
        }

        _uiState.update {
            it.copy(
                rows = items,
            )
        }

        applyPendingFollowAppLanguage()
        repairFollowAppLanguageIfNeeded()
    }


    fun refreshCatalog() {
        ResourceUpdateManager.ensureUpdatesChecked(force = true)
    }

    fun matchingAppLanguageRow(): TranslationUiModel? {
        val appLang = appPlatformLocale().language.normalizedLanguageCode()

        return _uiState.value.rows.firstOrNull {
            it.id.normalizedLanguageCode() == appLang && !it.isComingSoon
        }
    }

    fun isFollowAppLanguageReady(): Boolean {
        val matchingRow = matchingAppLanguageRow() ?: return _uiState.value.rows.isNotEmpty()

        return matchingRow.isReadyForSelection
    }

    fun selectLanguage(id: String) {
        val selectedRow = _uiState.value.rows.firstOrNull { it.id == id } ?: return
        if (!selectedRow.isReadyForSelection) return

        viewModelScope.launch {
            ReaderPreferences.setFollowAppLanguage(false)
            ReaderPreferences.setHadithTranslation(id)
        }
    }

    fun selectFollowAppLanguage() {
        if (!isFollowAppLanguageReady()) return

        val matchingRow = matchingAppLanguageRow()?.takeIf { it.isReadyForSelection }
        val resolved = matchingRow?.id ?: DEFAULT_TRANSLATION.langCode

        viewModelScope.launch {
            ReaderPreferences.setFollowAppLanguage(true)
            ReaderPreferences.setHadithTranslation(resolved)
        }
    }

    fun useEnglishFallback() {
        PendingFollowAppLanguageSelection.translationId = null

        viewModelScope.launch {
            ReaderPreferences.setFollowAppLanguage(false)
            ReaderPreferences.setHadithTranslation(DEFAULT_TRANSLATION.langCode)
        }
    }

    fun downloadAndSelectFollowAppLanguage() {
        val matchingRow = matchingAppLanguageRow() ?: run {
            selectFollowAppLanguage()
            return
        }

        if (matchingRow.isReadyForSelection && !matchingRow.hasMissingFonts) {
            selectFollowAppLanguage()
            return
        }

        if (matchingRow.isComingSoon || matchingRow.requiresAppUpdate) return

        PendingFollowAppLanguageSelection.translationId = matchingRow.id

        if (!matchingRow.isDownloaded) {
            startDownload(matchingRow.id)
        } else if (matchingRow.hasMissingFonts) {
            retryFonts(matchingRow.id)
        }
    }

    private fun applyPendingFollowAppLanguage() {
        val pendingId = PendingFollowAppLanguageSelection.translationId ?: return
        val pendingRow = _uiState.value.rows.firstOrNull { it.id == pendingId } ?: return

        if (!pendingRow.isReadyForSelection || pendingRow.hasMissingFonts) return

        PendingFollowAppLanguageSelection.translationId = null
        selectFollowAppLanguage()
    }

    private suspend fun repairFollowAppLanguageIfNeeded() {
        if (_uiState.value.rows.isEmpty()) return
        if (!ReaderPreferences.isFollowAppLanguage()) return
        if (isFollowAppLanguageReady()) return

        val matchingId = matchingAppLanguageRow()?.id
        val pendingId = PendingFollowAppLanguageSelection.translationId
        if (pendingId != null && pendingId == matchingId) return

        val downloading = matchingId != null && _uiState.value.downloadStates[matchingId] != null
        if (downloading) return

        ReaderPreferences.setFollowAppLanguage(false)
        if (!TranslationUtils.isBuiltInTranslation(ReaderPreferences.getHadithTranslation())) {
            ReaderPreferences.setHadithTranslation(DEFAULT_TRANSLATION.langCode)
        }
    }

    fun startDownload(id: String) {
        val row = _uiState.value.rows.firstOrNull { it.id == id } ?: return
        if (row.isComingSoon || row.requiresAppUpdate) return
        val id = row.id

        TranslationDownloadManager.startDownload(context, id)

        _uiState.update {
            it.copy(
                downloadStates = it.downloadStates + (id to ResourceDownloadStatus.Started),
                downloadError = if (it.downloadError?.translationId == id) null else it.downloadError,
            )
        }
    }

    fun dismissDownloadError() {
        _uiState.update { it.copy(downloadError = null) }
    }

    fun cancelDownload(id: String) {
        TranslationDownloadManager.stopDownload(context, id)

        if (PendingFollowAppLanguageSelection.translationId == id) {
            PendingFollowAppLanguageSelection.translationId = null
        }

        _uiState.update {
            it.copy(downloadStates = it.downloadStates - id)
        }
    }

    fun retryFonts(id: String) {
        val pack = ResourceUpdateManager.getTranslationPack(id) ?: return
        val manifest = ResourceUpdateManager.getLocalManifest() ?: return

        viewModelScope.launch {
            fontPackManager.ensureFontsForPack(pack, manifest)
            refreshRows()
        }
    }

    fun deleteTranslation(id: String) {
        if (TranslationUtils.isBuiltInTranslation(id)) {
            return
        }

        viewModelScope.launch {
            repo.deleteTranslationData(id)
            explanationsRepo.deleteTranslationData(id)
            TranslationManager.clearPackState(context, id)
            fontPackManager.cleanupUnusedFonts(id, ResourceUpdateManager.getLocalManifest())
            ResourceUpdateManager.reconcileOutdatedState()
            SearchIndexScheduler.enqueueRemoveLang(context, id)
            ReaderPreferences.setHadithTranslation(DEFAULT_TRANSLATION.langCode)
            refreshRows()
        }
    }
}
