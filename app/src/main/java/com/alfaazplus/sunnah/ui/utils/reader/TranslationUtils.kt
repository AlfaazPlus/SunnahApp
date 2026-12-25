package com.alfaazplus.sunnah.ui.utils.reader

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.app.normalizedLanguageTag
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences.observeHadithTranslation
import java.util.Locale


data class TranslationCatalogItem(
    val id: String,
    val label: String,
    val isComingSoon: Boolean = false,
)

enum class HadithTranslation(val langCode: String, val label: String, val isComingSoon: Boolean = false) {
    ENGLISH("en", "English"),
    URDU("ur", "اردو"),
    BENGALI("bn", "বাংলা"),
    FRENCH("fr", "Française");

    companion object {
        fun fromLangCode(langCode: String): HadithTranslation {
            return entries.find { it.langCode == langCode } ?: ENGLISH
        }
    }
}


object TranslationUtils {
    const val ARABIC_LANG = "ar"
    const val ENGLISH_LANG = "en"

    val DEFAULT_TRANSLATION = HadithTranslation.ENGLISH

    val AVAILABLE_TRANSLATIONS = HadithTranslation.entries

    /**
     * Returns available translations from the cached v2 manifest with built-in English prepended.
     * Falls back to [AVAILABLE_TRANSLATIONS] when no manifest has been cached yet (e.g. offline first launch).
     */
    fun getAvailableTranslations(): List<TranslationCatalogItem> {
        val manifestPacks = ResourceUpdateManager.getTranslationPacks()
        if (manifestPacks.isEmpty()) {
            return AVAILABLE_TRANSLATIONS
                .map {
                    TranslationCatalogItem(
                        id = it.langCode,
                        label = it.label,
                        isComingSoon = it.isComingSoon,
                    )
                }
                .sortedBy { it.isComingSoon }
        }

        val items = ArrayList<TranslationCatalogItem>(manifestPacks.size + 1)
        val seenIds = HashSet<String>(manifestPacks.size + 1)

        // Built-in English is always available even if omitted from the remote manifest.
        items.add(
            TranslationCatalogItem(
                id = DEFAULT_TRANSLATION.langCode,
                label = DEFAULT_TRANSLATION.label,
                isComingSoon = false,
            )
        )
        seenIds.add(DEFAULT_TRANSLATION.langCode)

        for (pack in manifestPacks) {
            if (seenIds.add(pack.id)) {
                items.add(
                    TranslationCatalogItem(
                        id = pack.id,
                        label = pack.displayLabel,
                        isComingSoon = pack.isComingSoon,
                    )
                )
            }
        }

        items.sortBy { it.isComingSoon }

        return items
    }

    fun resolveTranslationLabel(id: String): String {
        return ResourceUpdateManager.getTranslationPack(id)?.displayLabel
            ?: getHadithTranslation(id).label
    }

    fun isBuiltInTranslation(id: String): Boolean {
        return id == ENGLISH_LANG
    }

    fun getHadithTranslation(langCode: String): HadithTranslation {
        return HadithTranslation.fromLangCode(langCode)
    }

    @Composable
    fun resolveHadithTranslationLabel(): String {
        return resolveTranslationLabel(observeHadithTranslation())
    }

    private data class NoTranslationCache(
        val displayLocale: Locale,
        val langCode: String,
        val message: AnnotatedString,
    )

    private val NO_TRANSLATION_SPAN_STYLE = SpanStyle(fontStyle = FontStyle.Italic)

    @Volatile
    private var noTranslationCache: NoTranslationCache? = null

    fun getNoTranslationMessage(context: Context, langCode: String): AnnotatedString {
        val displayLocale = context.resources.configuration.locales[0] ?: Locale.getDefault()

        noTranslationCache?.let { cached ->
            if (cached.displayLocale == displayLocale && cached.langCode == langCode) {
                return cached.message
            }
        }

        val languageName = Locale.forLanguageTag(langCode.normalizedLanguageTag())
            .getDisplayLanguage(displayLocale)
            .replaceFirstChar { it.uppercase(displayLocale) }
            .ifBlank { resolveTranslationLabel(langCode) }

        val formatted = context.getString(R.string.no_translation_available, languageName)
        val message = buildAnnotatedString {
            withStyle(NO_TRANSLATION_SPAN_STYLE) {
                append(formatted)
            }
        }

        noTranslationCache = NoTranslationCache(displayLocale, langCode, message)

        return message
    }

    fun langCodeFromId(translationId: String): String {
        // Currently the id is itself the language code
        return translationId
    }

    fun contentLangCodes(preferredId: String): List<String> {
        return listOf(ARABIC_LANG, langCodeFromId(preferredId)).distinct()
    }

    fun metadataLangCodes(preferredLangCode: String): List<String> {
        return listOf(ARABIC_LANG, preferredLangCode).distinct()
    }

    fun gradeLangCodes(preferredLangCode: String): List<String> {
        return listOf(ENGLISH_LANG, langCodeFromId(preferredLangCode)).distinct()
    }
}
