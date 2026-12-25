package com.alfaazplus.sunnah.repository.explanations

import com.alfaazplus.sunnah.db.dao.ExplanationHotdRow
import com.alfaazplus.sunnah.db.dao.ExplanationSearchSourceRow
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.dao.ExplanationsDao
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationHadithLinkEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.db.entities.v2.HadithBlockType
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.ui.models.HadithOfTheDayHolder
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import kotlin.random.Random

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

    suspend fun getRecentSummariesByIds(
        explanationIds: List<Int>,
        preferredLang: String,
        fallbackLang: String = "en",
    ): List<ExplanationSummaryRow> {
        if (explanationIds.isEmpty()) return emptyList()

        val byId = dao
            .getSummariesByIdsWithFallback(explanationIds, preferredLang, fallbackLang)
            .associateBy { it.id }

        return explanationIds.mapNotNull { byId[it] }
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

    suspend fun getFirstHadithLinkId(explanationId: Int): Int? {
        return dao.getFirstHadithLinkId(explanationId)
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

    suspend fun getHotdByIdAndLang(
        explanationId: Int,
        lang: String,
    ): ExplanationHotdRow? {
        return dao.getHotdByIdAndLang(explanationId, lang)
    }

    suspend fun pickOptimalHotdCandidate(
        lang: String,
        excludeIds: IntArray = HadithOfTheDayHolder.EMPTY_INT_ARRAY,
        minChars: Int = HOTD_MIN_CHARS,
        maxChars: Int = HOTD_MAX_CHARS,
        maxAttempts: Int = HOTD_MAX_ATTEMPTS,
    ): ExplanationHotdRow? {
        val total = dao.countHotdCandidates(lang, HASAN_AND_ABOVE_GRADE_IDS)
        if (total <= 0) return null

        val attempts = minOf(total, maxAttempts)
        val linearScan = total <= maxAttempts
        val startOffset = if (linearScan) Random.nextInt(total) else 0
        val visited = if (linearScan) HadithOfTheDayHolder.EMPTY_INT_ARRAY else IntArray(attempts)
        var visitedCount = 0

        var bestFresh: ExplanationHotdRow? = null
        var bestFreshDistance = Int.MAX_VALUE
        var bestAny: ExplanationHotdRow? = null
        var bestAnyDistance = Int.MAX_VALUE

        for (i in 0 until attempts) {
            val offset = if (linearScan) {
                (startOffset + i) % total
            } else {
                var candidateOffset = Random.nextInt(total)
                var retries = 0

                while (retries < 4 && HadithOfTheDayHolder.containsInt(visited, visitedCount, candidateOffset)) {
                    candidateOffset = (candidateOffset + 1) % total
                    retries++
                }

                if (HadithOfTheDayHolder.containsInt(visited, visitedCount, candidateOffset)) {
                    continue
                }

                visited[visitedCount++] = candidateOffset
                candidateOffset
            }

            val candidate = dao.getHotdCandidateByOffset(lang, HASAN_AND_ABOVE_GRADE_IDS, offset) ?: continue
            val len = measureMainHadithLengthSafe(candidate)

            if (len <= 0) continue

            val isExcluded = excludeIds.isNotEmpty() && HadithOfTheDayHolder.containsInt(excludeIds, value = candidate.id)
            if (!isExcluded && len in minChars..maxChars) {
                return candidate
            }

            val distance = when {
                len < minChars -> minChars - len
                len > maxChars -> len - maxChars
                else -> 0
            }

            if (!isExcluded && distance < bestFreshDistance) {
                bestFreshDistance = distance
                bestFresh = candidate
            }

            if (distance < bestAnyDistance) {
                bestAnyDistance = distance
                bestAny = candidate
            }
        }

        return bestFresh ?: bestAny
    }

    fun measureMainHadithLengthSafe(row: ExplanationHotdRow): Int {
        val blocks = runCatching { row.blocks }.getOrNull() ?: return 0
        var total = 0

        for (block in blocks) {
            if (block.type == HadithBlockType.MATN ||
                block.type == HadithBlockType.NARRATOR ||
                block.type == HadithBlockType.TRANSLATION
            ) {
                val text = block.text ?: continue
                total += text.stripHtml().length
            }
        }

        return total
    }

    suspend fun deleteTranslationData(lang: String) {
        dao.deleteTranslationData(lang)
    }

    companion object {
        private const val HOTD_MIN_CHARS = 60
        private const val HOTD_MAX_CHARS = 280
        private const val HOTD_MAX_ATTEMPTS = 24

        private val HASAN_AND_ABOVE_GRADE_IDS: List<String> = buildList {
            addAll(HadithGradeCategory.SAHIH.gradeIds)
            addAll(HadithGradeCategory.HASAN.gradeIds)
        }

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
