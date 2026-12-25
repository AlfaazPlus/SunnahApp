package com.alfaazplus.sunnah.repository.explanations

import com.alfaazplus.sunnah.db.dao.ExplanationSearchSourceRow
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.dao.ExplanationsDao
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationHadithLinkEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory

data class ExplanationCategoryModel(
    val id: Int,
    val parentId: Int?,
    val title: String,
    val lang: String,
    val count: Int,
    val subcategoryCount: Int = 0,
    val arabicTitle: String? = null,
)

enum class ExploreFilterMode(val value: String) {
    CATEGORY("category"),
    ALL("all"),
    SAHIH("sahih");

    companion object {
        fun fromValue(value: String?): ExploreFilterMode {
            return entries.firstOrNull { it.value == value } ?: CATEGORY
        }
    }
}

data class ExplanationDetailModel(
    val id: Int,
    val lang: String,
    val title: String,
    val blocks: List<HadithBlock>,
    val explanation: String,
    val hintsJson: String,
    val gradeId: String,
    val gradeLabel: String,
    val attribution: String,
    val referencesRaw: String,
    val linkedHadiths: List<ExplanationHadithLinkEntity>,
)

data class ExplanationDetailPair(
    val primary: ExplanationDetailModel,
    val arabic: ExplanationDetailModel?,
)

class ExplanationsRepository(
    private val dao: ExplanationsDao,
) {
    suspend fun getCategories(preferredLang: String, fallbackLang: String = "en"): List<ExplanationCategoryModel> {
        val langCodes = listOf(preferredLang, fallbackLang, "ar").distinct()
        val categories = dao.getAllCategories()
        val titlesByCat = HashMap<Int, HashMap<String, String>>(categories.size)
        val childCounts = HashMap<Int, Int>(categories.size)

        for (cat in categories) {
            val parentId = cat.parentId ?: continue
            childCounts[parentId] = (childCounts[parentId] ?: 0) + 1
        }

        for ((categoryId, lang, title) in dao.getCategoryTranslationsForLanguages(langCodes)) {
            titlesByCat.getOrPut(categoryId) { HashMap() }[lang] = title
        }

        return categories.map { cat ->
            val localized = titlesByCat[cat.id]
            val [pickedLang, title] = when {
                localized?.get(preferredLang) != null -> preferredLang to localized.getValue(preferredLang)
                localized?.get(fallbackLang) != null -> fallbackLang to localized.getValue(fallbackLang)
                localized?.get("ar") != null -> "ar" to localized.getValue("ar")
                else -> preferredLang to ""
            }
            val arabicTitle = localized
                ?.get("ar")
                ?.takeIf { pickedLang != "ar" && it.isNotBlank() && it != title }

            ExplanationCategoryModel(
                id = cat.id,
                parentId = cat.parentId,
                title = title,
                lang = pickedLang,
                count = cat.count,
                subcategoryCount = childCounts[cat.id] ?: 0,
                arabicTitle = arabicTitle,
            )
        }
    }

    suspend fun getSummaryById(
        explanationId: Int,
        preferredLang: String,
        fallbackLang: String = "en",
    ): ExplanationSummaryRow? {
        return dao.getSummaryById(explanationId, preferredLang, fallbackLang)
    }

    suspend fun getSummariesForCategoryPaged(
        categoryId: Int,
        preferredLang: String,
        fallbackLang: String = "en",
        gradeFilter: HadithGradeCategory? = null,
        searchQuery: String = "",
        limit: Int = 30,
        offset: Int = 0,
    ): List<ExplanationSummaryRow> {
        val filter = SummaryFilterArgs.of(gradeFilter, searchQuery)

        return dao.getSummariesForCategoryPagedFiltered(
            categoryId = categoryId,
            preferredLang = preferredLang,
            fallbackLang = fallbackLang,
            gradeIds = filter.gradeIds,
            hasGradeFilter = filter.hasGradeFilter,
            hasSearch = filter.hasSearch,
            searchPattern = filter.searchPattern,
            limit = limit,
            offset = offset,
        )
    }

    suspend fun getAllSummariesPaged(
        preferredLang: String,
        fallbackLang: String = "en",
        gradeFilter: HadithGradeCategory? = null,
        searchQuery: String = "",
        limit: Int = 30,
        offset: Int = 0,
    ): List<ExplanationSummaryRow> {
        val filter = SummaryFilterArgs.of(gradeFilter, searchQuery)

        return dao.getAllSummariesPagedFiltered(
            preferredLang = preferredLang,
            fallbackLang = fallbackLang,
            gradeIds = filter.gradeIds,
            hasGradeFilter = filter.hasGradeFilter,
            hasSearch = filter.hasSearch,
            searchPattern = filter.searchPattern,
            limit = limit,
            offset = offset,
        )
    }

    suspend fun getRelatedSummaries(
        explanationId: Int,
        preferredLang: String,
        fallbackLang: String = "en",
        limit: Int = 5,
    ): List<ExplanationSummaryRow> {
        return dao.getRelatedSummaries(
            explanationId = explanationId,
            preferredLang = preferredLang,
            fallbackLang = fallbackLang,
            limit = limit,
        )
    }

    suspend fun getPreviousExplanationId(explanationId: Int): Int? {
        return dao.getPreviousExplanationId(explanationId)
    }

    suspend fun getNextExplanationId(explanationId: Int): Int? {
        return dao.getNextExplanationId(explanationId)
    }

    suspend fun getHadithLinksMatching(
        hadithIds: List<Int>,
    ): List<ExplanationHadithLinkEntity> {
        if (hadithIds.isEmpty()) return emptyList()

        return dao.getHadithLinksMatching(hadithIds = hadithIds)
    }

    suspend fun getSummariesForHadith(
        hadithId: Int,
        preferredLang: String,
        fallbackLang: String = "en",
    ): List<ExplanationSummaryRow> {
        return dao.getSummariesForHadith(
            hadithId = hadithId,
            preferredLang = preferredLang,
            fallbackLang = fallbackLang,
        )
    }

    suspend fun getDetailPair(
        explanationId: Int,
        preferredLang: String,
        fallbackLang: String = "en",
    ): ExplanationDetailPair? {
        val base = dao.getExplanationById(explanationId) ?: return null
        val isArabicLocale = preferredLang == "ar"
        val langCodes = if (isArabicLocale) {
            listOf("ar")
        } else {
            listOf(preferredLang, fallbackLang, "ar").distinct()
        }

        val translations = dao.getTranslationsForExplanation(explanationId, langCodes)
        val picked = if (isArabicLocale) {
            translations.firstOrNull { it.lang == "ar" }
        } else {
            translations.firstOrNull { it.lang == preferredLang } ?: translations.firstOrNull { it.lang == fallbackLang } ?: translations.firstOrNull { it.lang == "ar" } ?: translations.firstOrNull()
        } ?: return null

        val arabicRow = if (isArabicLocale || picked.lang == "ar") {
            null
        } else {
            translations.firstOrNull { it.lang == "ar" }
        }

        val linkedHadiths = dao.getHadithLinksForExplanation(explanationId)

        fun toModel(row: ExplanationTranslationEntity) =
            ExplanationDetailModel(
                id = base.id,
                lang = row.lang,
                title = row.title,
                blocks = row.blocks,
                explanation = row.explanation,
                hintsJson = row.hintsJson,
                gradeId = base.gradeId,
                gradeLabel = row.gradeLabel,
                attribution = row.attribution,
                referencesRaw = base.referencesRaw,
                linkedHadiths = linkedHadiths,
            )

        return ExplanationDetailPair(
            primary = toModel(picked),
            arabic = arabicRow?.let(::toModel),
        )
    }

    suspend fun searchPaged(
        query: String,
        preferredLang: String,
        fallbackLang: String = "en",
        limit: Int = 30,
        offset: Int = 0,
    ): List<ExplanationSummaryRow> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return dao.searchExplanationsPaged(
            pattern = "%$trimmed%",
            preferredLang = preferredLang,
            fallbackLang = fallbackLang,
            limit = limit,
            offset = offset,
        )
    }

    suspend fun getAvailableLanguages(): List<String> = dao.getAvailableLanguages()

    suspend fun getSearchIndexFingerprint(lang: String): String = dao.getSearchIndexFingerprint(lang)

    suspend fun getSearchIndexSourceRows(
        lang: String,
        afterExplanationId: Int,
        limit: Int,
    ): List<ExplanationSearchSourceRow> = dao.getSearchIndexSourceRows(lang, afterExplanationId, limit)

    suspend fun getSummariesByIds(
        ids: List<Int>,
        matchedLang: String,
    ): List<ExplanationSummaryRow> {
        if (ids.isEmpty()) return emptyList()
        return dao.getSummariesByIds(ids, matchedLang)
    }

    suspend fun getExplanationIdsForCategory(
        categoryId: Int,
        gradeFilter: HadithGradeCategory?,
    ): IntArray {
        val filter = SummaryFilterArgs.of(gradeFilter, "")

        return dao.getExplanationIdsForCategory(
            categoryId = categoryId,
            gradeIds = filter.gradeIds,
            hasGradeFilter = filter.hasGradeFilter,
        )
    }

    suspend fun getHadithLinkedExplanationIds(
        gradeFilter: HadithGradeCategory?,
    ): IntArray {
        val filter = SummaryFilterArgs.of(gradeFilter, "")

        return dao.getHadithLinkedExplanationIds(
            gradeIds = filter.gradeIds,
            hasGradeFilter = filter.hasGradeFilter,
        )
    }

    suspend fun getSearchSnippetsByIds(
        ids: List<Int>,
        matchedLang: String,
    ): Map<Int, String> {
        if (ids.isEmpty()) return emptyMap()

        return dao
            .getSearchSnippetsByIds(ids, matchedLang)
            .associate { it.explanationId to it.snippetBody }
    }

    suspend fun deleteTranslationData(lang: String) {
        dao.deleteTranslationData(lang)
    }

    companion object {
        fun sourceUrl(id: Int, displayedLang: String): String =
            "https://hadeethenc.com/$displayedLang/browse/hadith/$id"

        fun categorySourceUrl(id: Int, displayedLang: String): String =
            "https://hadeethenc.com/$displayedLang/browse/category/$id"
    }
}

private class SummaryFilterArgs(
    val gradeIds: List<String>,
    val hasGradeFilter: Int,
    val hasSearch: Int,
    val searchPattern: String,
) {
    companion object {
        private val EMPTY_GRADE_IDS = listOf("")

        fun of(gradeFilter: HadithGradeCategory?, searchQuery: String): SummaryFilterArgs {
            val gradeIds = gradeFilter?.gradeIds?.toList()
            val trimmedQuery = searchQuery.trim()

            return SummaryFilterArgs(
                gradeIds = if (gradeIds.isNullOrEmpty()) EMPTY_GRADE_IDS else gradeIds,
                hasGradeFilter = if (gradeFilter != null) 1 else 0,
                hasSearch = if (trimmedQuery.isNotEmpty()) 1 else 0,
                searchPattern = if (trimmedQuery.isNotEmpty()) "%$trimmedQuery%" else "",
            )
        }
    }
}
