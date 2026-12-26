package com.alfaazplus.sunnah.ui.utils.preferences

import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.app.normalizedLanguageCode
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils.DEFAULT_TRANSLATION
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils.isBuiltInTranslation
import javax.inject.Inject

class ReaderPreferencesRepairer @Inject constructor(
    private val repository: HadithRepository,
) {
    suspend fun repairIfNeeded() {
        if (ThemeUtils.getThemeColor() == "amoled") {
            ThemeUtils.setAmoled(true)
            ThemeUtils.setThemeColor(ThemeUtils.THEME_COLOR_DEFAULT)
        }

        val selectedTranslation = ReaderPreferences.getHadithTranslation()
        if (isBuiltInTranslation(selectedTranslation)) return

        val isDownloaded = repository
            .getDownloadedTranslations(listOf(selectedTranslation))
            .isNotEmpty()

        if (!isDownloaded) {
            ReaderPreferences.setHadithTranslation(DEFAULT_TRANSLATION.langCode)
        }
    }

    suspend fun syncWithAppLanguage(langCode: String) {
        if (!ReaderPreferences.isFollowAppLanguage()) return

        val normalized = langCode.normalizedLanguageCode()
        val resolved = if (isBuiltInTranslation(normalized)) {
            normalized
        } else {
            val isDownloaded = repository
                .getDownloadedTranslations(listOf(normalized))
                .isNotEmpty()

            if (isDownloaded) normalized else DEFAULT_TRANSLATION.langCode
        }

        if (ReaderPreferences.getHadithTranslation() != resolved) {
            ReaderPreferences.setHadithTranslation(resolved)
        }
    }
}
