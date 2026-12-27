package com.alfaazplus.sunnah.ui.navigation

import android.net.Uri
import androidx.navigation3.runtime.NavKey
import com.alfaazplus.sunnah.repository.explanations.ExploreFilterMode
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import kotlinx.serialization.Serializable
import androidx.core.net.toUri

@Serializable
sealed interface MainTab : NavKey {
    @Serializable
    data object Home : MainTab

    @Serializable
    data object Explore : MainTab

    @Serializable
    data object Library : MainTab

    @Serializable
    data object Search : MainTab
}

@Serializable
sealed interface AppRoute : NavKey {
    @Serializable
    data object Main : AppRoute

    @Serializable
    data class Search(
        val initialQuery: String? = null,
        val initialTab: Int = 0,
    ) : AppRoute

    @Serializable
    data class Settings(
        val showReaderSettingsOnly: Boolean = false,
    ) : AppRoute

    @Serializable
    data object SettingsTheme : AppRoute

    @Serializable
    data object SettingsAdvanced : AppRoute

    @Serializable
    data object Backup : AppRoute

    @Serializable
    data object SettingsLanguage : AppRoute

    @Serializable
    data object SettingsTranslations : AppRoute

    @Serializable
    data object AppLogs : AppRoute

    @Serializable
    data class BooksIndex(
        val collectionId: Int,
    ) : AppRoute

    @Serializable
    data class Reader(
        val bookId: Int,
        val hadithId: Int? = null,
    ) : AppRoute

    @Serializable
    data class ScholarInfo(
        val scholarId: Int,
    ) : AppRoute

    @Serializable
    data object ReadingHistory : AppRoute

    @Serializable
    data object Bookmarks : AppRoute

    @Serializable
    data object Collections : AppRoute

    @Serializable
    data class SingleCollection(
        val userCollectionId: Long,
        val userCollectionName: String,
    ) : AppRoute

    @Serializable
    data class RelatedHadiths(
        val hadithId: Int,
    ) : AppRoute

    @Serializable
    data class Reference(
        val refKey: String,
    ) : AppRoute

    @Serializable
    data class ExploreCategory(
        val categoryId: Int,
        val filterMode: String = ExploreFilterMode.CATEGORY.value,
    ) : AppRoute

    @Serializable
    data class ExplanationDetail(
        val explanationId: Int,
    ) : AppRoute

    @Serializable
    data object AboutUs : AppRoute

    companion object {
        const val DEEP_LINK_SETTINGS_TRANSLATIONS = "settings_translations"
        private const val DEEP_LINK_EXPLANATION_PREFIX = "explanation_detail/"
        private const val DEEP_LINK_READER_PREFIX = "reader?"

        fun explanationDetailDeepLink(explanationId: Int): String =
            "$DEEP_LINK_EXPLANATION_PREFIX$explanationId"

        fun fromDeepLink(raw: String): AppRoute? {
            if (raw == DEEP_LINK_SETTINGS_TRANSLATIONS) {
                return SettingsTranslations
            }

            if (raw.startsWith(DEEP_LINK_EXPLANATION_PREFIX)) {
                val id = raw.removePrefix(DEEP_LINK_EXPLANATION_PREFIX).toIntOrNull() ?: return null

                return ExplanationDetail(explanationId = id)
            }

            if (raw.startsWith(DEEP_LINK_READER_PREFIX)) {
                val uri = "sunnahapp://$raw".toUri()
                val bookId = uri.getQueryParameter(Keys.BOOK_ID)?.toIntOrNull() ?: return null
                val hadithId = uri.getQueryParameter(Keys.HADITH_ID)?.toIntOrNull()

                return Reader(bookId = bookId, hadithId = hadithId)
            }

            return null
        }
    }
}
