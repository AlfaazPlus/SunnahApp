package com.alfaazplus.sunnah.repository.hadith

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.map
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.db.dao.ExplanationSearchMatchRow
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.dao.SearchFtsStore
import com.alfaazplus.sunnah.db.dao.SearchIndexDao
import com.alfaazplus.sunnah.db.databases.SearchIndexDatabase
import com.alfaazplus.sunnah.db.entities.search.ExplanationSearchContentEntity
import com.alfaazplus.sunnah.db.entities.search.SearchContentEntity
import com.alfaazplus.sunnah.db.entities.search.SearchIndexMetaEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithBlocksCodec
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.helpers.PagingProfile
import com.alfaazplus.sunnah.helpers.SearchIndexConfig
import com.alfaazplus.sunnah.helpers.checkpointAndOptimize
import com.alfaazplus.sunnah.helpers.vacuumAndOptimize
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.ui.search.HadithSearchResult
import com.alfaazplus.sunnah.ui.search.HadithSearchRow
import com.alfaazplus.sunnah.ui.search.SearchIndexMatchRow
import com.alfaazplus.sunnah.ui.search.SearchMatchingStrategy
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import com.alfaazplus.sunnah.ui.utils.text.textStyleForLang
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ExplanationSearchResult(
    val summary: ExplanationSummaryRow,
    val snippet: AnnotatedString?,
    val highlightedTitle: AnnotatedString? = null,
)

class SearchRepository(
    private val database: SearchIndexDatabase,
    private val hadithRepo: HadithRepository,
    private val explanationsRepo: ExplanationsRepository,
    private val searchIndexConfig: SearchIndexConfig = DeviceProfile.DEFAULT_SEARCH_INDEX,
    private val pagingProfile: PagingProfile = DeviceProfile.DEFAULT_PAGING,
) {
    private val dao get() = database.searchIndexDao
    private val fts = SearchFtsStore(database)

    suspend fun buildIndexForLangIfNeeded(langCode: String, rebuildFts: Boolean = true): Boolean {
        val fingerprint = hadithRepo.getSearchIndexFingerprint(langCode)
        var updated = false

        if (dao.getFingerprint(SearchIndexDao.metaKey(langCode)) != fingerprint) {
            buildIndexForLang(langCode, fingerprint)

            if (rebuildFts) {
                fts.optimizeHadithFts()
            }

            updated = true
        }

        if (buildExplanationIndexForLangIfNeeded(langCode, rebuildFts = rebuildFts)) {
            updated = true
        }

        if (updated && rebuildFts) {
            database.checkpointAndOptimize("search_index:$langCode")
        }

        return updated
    }

    suspend fun buildExplanationIndexForLangIfNeeded(
        langCode: String,
        rebuildFts: Boolean = true,
    ): Boolean {
        val fingerprint = explanationsRepo.getSearchIndexFingerprint(langCode)
        if (fingerprint.startsWith("0:")) {
            removeExplanationLang(langCode)
            return false
        }
        if (dao.getFingerprint(SearchIndexDao.explanationMetaKey(langCode)) == fingerprint) {
            return false
        }

        buildExplanationIndexForLang(langCode, fingerprint)

        if (rebuildFts) {
            fts.optimizeExplanationFts()
        }

        return true
    }

    suspend fun buildAllIndexes() {
        val activeHadithLangs = hadithRepo.getSearchIndexLangCodes()
        val activeHadithSet = activeHadithLangs.toSet()
        var anyHadithPruned = false
        var anyHadithUpdated = false

        for (indexedLang in dao.getIndexedHadithLangs()) {
            if (indexedLang !in activeHadithSet) {
                removeHadithLang(indexedLang)
                anyHadithPruned = true
            }
        }

        for (langCode in activeHadithLangs) {
            val fingerprint = hadithRepo.getSearchIndexFingerprint(langCode)
            if (dao.getFingerprint(SearchIndexDao.metaKey(langCode)) != fingerprint) {
                buildIndexForLang(langCode, fingerprint)
                anyHadithUpdated = true
            }
        }

        if (anyHadithUpdated || anyHadithPruned) {
            fts.optimizeHadithFts()
        }

        val activeExpLangs = explanationsRepo.getAvailableLanguages()
        val activeExpSet = activeExpLangs.toSet()
        var anyExpPruned = false
        var anyExpUpdated = false

        for (indexedLang in dao.getIndexedExplanationLangs()) {
            if (indexedLang !in activeExpSet) {
                removeExplanationLang(indexedLang)
                anyExpPruned = true
            }
        }

        for (langCode in activeExpLangs) {
            if (buildExplanationIndexForLangIfNeeded(langCode, rebuildFts = false)) {
                anyExpUpdated = true
            }
        }

        if (anyExpUpdated || anyExpPruned) {
            fts.optimizeExplanationFts()
        }

        if (anyHadithPruned || anyExpPruned) {
            database.vacuumAndOptimize("search_index:prune")
        } else if (anyHadithUpdated || anyExpUpdated) {
            database.checkpointAndOptimize("search_index:all")
        }
    }

    suspend fun removeLang(langCode: String) {
        removeHadithLang(langCode)
        removeExplanationLang(langCode)
        fts.optimizeHadithFts()
        fts.optimizeExplanationFts()
        database.vacuumAndOptimize("search_index:remove:$langCode")
    }

    private suspend fun removeHadithLang(langCode: String) {
        val rowIds = dao.getRowIdsForLang(langCode)
        if (rowIds.isNotEmpty()) {
            fts.deleteHadithTokens(rowIds)
        }
        dao.removeLangMeta(langCode)
    }

    private suspend fun removeExplanationLang(langCode: String) {
        val rowIds = dao.getExplanationRowIdsForLang(langCode)
        if (rowIds.isNotEmpty()) {
            fts.deleteExplanationTokens(rowIds)
        }
        dao.removeExplanationLangMeta(langCode)
    }

    fun searchExplanations(
        query: String,
        matchingStrategy: SearchMatchingStrategy,
        displayLangCode: String,
        highlightColor: Color = Color.Unspecified,
    ): Flow<PagingData<ExplanationSearchResult>> {
        val matchQuery = query.toFtsMatchQuery(matchingStrategy) ?: return flow {
            emit(
                PagingData.empty()
            )
        }

        return Pager(
            config = PagingConfig(
                pageSize = pagingProfile.searchPageSize,
                initialLoadSize = pagingProfile.searchPageSize,
                enablePlaceholders = true,
                prefetchDistance = pagingProfile.searchPrefetchDistance,
            ),
            pagingSourceFactory = {
                ExplanationFtsPagingSource(
                    searchRepo = this,
                    matchQuery = matchQuery,
                    rawQuery = query,
                    matchingStrategy = matchingStrategy,
                    displayLangCode = displayLangCode,
                    highlightColor = highlightColor,
                )
            },
        ).flow
    }

    suspend fun searchExplanationsInScope(
        query: String,
        allowedIds: IntArray?,
        displayLangCode: String,
        highlightColor: Color = Color.Unspecified,
        limit: Int,
        offset: Int,
    ): List<ExplanationSearchResult> {
        val matchQuery = query.toFtsMatchQuery(SearchMatchingStrategy.ALL_WORDS) ?: return emptyList()
        val matches = fts.searchExplanationMatches(
            matchQuery = matchQuery,
            displayLangCode = displayLangCode,
            limit = limit,
            offset = offset,
            allowedIds = allowedIds,
        )
        if (matches.isEmpty()) return emptyList()

        return getExplanationSearchResults(
            matches = matches,
            rawQuery = query,
            matchingStrategy = SearchMatchingStrategy.ALL_WORDS,
            highlightColor = highlightColor,
        )
    }

    suspend fun getExplanationMatches(
        matchQuery: String,
        displayLangCode: String,
        limit: Int,
        offset: Int,
    ): List<ExplanationSearchMatchRow> {
        return fts.searchExplanationMatches(
            matchQuery = matchQuery,
            displayLangCode = displayLangCode,
            limit = limit,
            offset = offset,
        )
    }

    suspend fun countExplanationMatches(matchQuery: String): Int {
        return fts.countExplanationMatches(matchQuery)
    }

    suspend fun getExplanationSearchResults(
        matches: List<ExplanationSearchMatchRow>,
        rawQuery: String,
        matchingStrategy: SearchMatchingStrategy,
        highlightColor: Color,
    ): List<ExplanationSearchResult> {
        if (matches.isEmpty()) return emptyList()

        val grouped = matches.groupBy { it.matchedLang }
        val effectiveHighlight = if (highlightColor != Color.Unspecified) highlightColor else null
        val highlightTerms = extractHighlightTerms(rawQuery, matchingStrategy)
        val plainBuffer = StringBuilder(512)
        val resultsByKey = HashMap<Pair<Int, String>, ExplanationSearchResult>(matches.size)

        for ((matchedLang, group) in grouped) {
            val ids = group.map { it.explanationId }
            val rowsById = explanationsRepo
                .getSummariesByIds(ids, matchedLang)
                .associateBy { it.id }

            // Process and discard raw explanation bodies one language group at a time.
            val rawBodiesById = explanationsRepo.getSearchSnippetsByIds(ids, matchedLang)

            for (match in group) {
                val row = rowsById[match.explanationId] ?: continue
                val cleanTitle = row.title
                    .stripHtml()
                    .trim()
                val cleanSummary = row.copy(title = cleanTitle)
                val highlightedTitle = if (effectiveHighlight != null && highlightTerms.isNotEmpty()) {
                    highlightText(cleanTitle, highlightTerms, effectiveHighlight)
                } else {
                    null
                }
                val snippet = rawBodiesById[match.explanationId]
                    ?.let { rawHtml ->
                        buildExplanationSnippetFromHtml(
                            html = rawHtml,
                            plainBuffer = plainBuffer,
                            highlightTerms = highlightTerms,
                            highlightColor = effectiveHighlight,
                        )
                    }

                resultsByKey[match.explanationId to match.matchedLang] = ExplanationSearchResult(
                    summary = cleanSummary,
                    snippet = snippet,
                    highlightedTitle = highlightedTitle,
                )
            }
        }

        return matches.mapNotNull { match -> resultsByKey[match.explanationId to match.matchedLang] }
    }

    private suspend fun buildExplanationIndexForLang(langCode: String, fingerprint: String) {
        val startTime = System.currentTimeMillis()
        removeExplanationLang(langCode)

        val batchSize = searchIndexConfig.explanationBatchSize
        val parallelism = searchIndexConfig.parallelism
        var afterExplanationId = Int.MIN_VALUE
        var indexedCount = 0

        while (true) {
            val rows = explanationsRepo.getSearchIndexSourceRows(langCode, afterExplanationId, batchSize)
            if (rows.isEmpty()) break

            val prepared = mapNotNullParallel(rows, parallelism) { row ->
                val title = StringUtils.normalizeArabicForSearch(
                    row.title
                        .stripHtml()
                        .trim(),
                )
                val blocksPlain = HadithBlocksCodec.decodePlainSearchText(row.blocksBlob)
                val expPlain = row.explanation
                    .stripHtml()
                    .trim()
                val body = StringUtils.normalizeArabicForSearch(
                    buildString {
                        if (blocksPlain.isNotBlank()) append(blocksPlain)
                        if (expPlain.isNotBlank()) {
                            if (isNotEmpty()) append(' ')
                            append(expPlain)
                        }
                    },
                )
                if (title.isBlank() && body.isBlank()) null
                else Triple(
                    ExplanationSearchContentEntity(
                        explanationId = row.explanationId,
                        lang = row.lang,
                    ),
                    title,
                    body,
                )
            }

            if (prepared.isNotEmpty()) {
                val entities = prepared.map { it.first }
                val rowIds = dao.insertExplanationContent(entities)
                fts.insertExplanationTokens(
                    rowIds = rowIds,
                    titles = prepared.map { it.second },
                    bodies = prepared.map { it.third },
                )
                indexedCount += prepared.size
            }

            afterExplanationId = rows.last().explanationId
            if (rows.size < batchSize) break
        }

        dao.upsertMeta(
            SearchIndexMetaEntity(
                SearchIndexDao.explanationMetaKey(langCode),
                fingerprint,
            )
        )

        Logger.d(
            "SearchRepository: indexed $indexedCount explanations for lang=$langCode " + "in ${System.currentTimeMillis() - startTime} ms (batch=$batchSize, p=$parallelism)"
        )
    }

    fun searchHadiths(
        query: String,
        collectionIds: Set<Int>?,
        matchingStrategy: SearchMatchingStrategy,
        color: Color,
        displayLangCode: String,
    ): Flow<PagingData<HadithSearchResult>> {
        Logger.d("Searching FTS hadiths with query: $query", "CollectionIds: $collectionIds")

        val matchQuery = query.toFtsMatchQuery(matchingStrategy) ?: return flow { emit(PagingData.empty()) }

        return Pager(
            config = PagingConfig(
                pageSize = pagingProfile.searchPageSize,
                initialLoadSize = pagingProfile.searchPageSize,
                enablePlaceholders = true,
                prefetchDistance = pagingProfile.searchPrefetchDistance,
            ),
            pagingSourceFactory = {
                HadithFtsPagingSource(
                    searchRepo = this,
                    matchQuery = matchQuery,
                    collectionIds = collectionIds
                        .orEmpty()
                        .toList(),
                    displayLangCode = displayLangCode,
                )
            },
        ).flow.map { pagingData ->
            pagingData.map { row ->
                row.toSearchResult(query, matchingStrategy, color, displayLangCode)
            }
        }
    }

    fun searchBooks(
        query: String,
        collectionIds: Set<Int>?,
        displayLangCode: String,
    ) = hadithRepo.searchBooks(query, collectionIds, displayLangCode)

    suspend fun getHadithMatches(
        matchQuery: String,
        collectionIds: List<Int>,
        displayLangCode: String,
        limit: Int,
        offset: Int,
    ): List<SearchIndexMatchRow> {
        return fts.searchHadithMatches(
            matchQuery = matchQuery,
            collectionIds = collectionIds,
            displayLangCode = displayLangCode,
            limit = limit,
            offset = offset,
        )
    }

    suspend fun countHadithMatches(
        matchQuery: String,
        collectionIds: List<Int>,
    ): Int {
        return fts.countHadithMatches(
            matchQuery = matchQuery,
            collectionIds = collectionIds,
        )
    }

    suspend fun getHadithSearchRows(
        matches: List<SearchIndexMatchRow>,
        displayLangCode: String,
    ): List<HadithSearchRow> {
        if (matches.isEmpty()) return emptyList()

        val grouped = matches.groupBy { it.matchedLang }
        val rowsById = grouped
            .flatMap { [matchedLang, langMatches] ->
                hadithRepo.getHadithSearchRowsByIds(
                    hadithIds = langMatches.map { it.hadithId },
                    matchedLangCode = matchedLang,
                    displayLangCode = displayLangCode,
                )
            }
            .associateBy { it.hadithId }

        val snippetsByKey = HashMap<Pair<Int, String>, String>(matches.size)
        for ((matchedLang, langMatches) in grouped) {
            val ids = langMatches.map { it.hadithId }
            for ((hadithId, plainText) in hadithRepo.getPlainSearchTextByIds(ids, matchedLang)) {
                snippetsByKey[hadithId to matchedLang] = plainText
            }
        }

        return matches.mapNotNull { match ->
            rowsById[match.hadithId]?.copy(
                blocksJson = snippetsByKey[match.hadithId to match.matchedLang].orEmpty(),
                matchedLang = match.matchedLang,
            )
        }
    }

    private suspend fun buildIndexForLang(langCode: String, fingerprint: String) {
        val startTime = System.currentTimeMillis()
        removeHadithLang(langCode)

        val batchSize = searchIndexConfig.hadithBatchSize
        val parallelism = searchIndexConfig.parallelism
        var afterHadithId = Int.MIN_VALUE
        var indexedCount = 0

        while (true) {
            val rows = hadithRepo.getSearchIndexSourceRows(langCode, afterHadithId, batchSize)
            if (rows.isEmpty()) break

            val prepared = mapNotNullParallel(rows, parallelism) { row ->
                val text = StringUtils.normalizeArabicForSearch(
                    HadithBlocksCodec.decodePlainSearchText(row.blocks),
                )

                if (text.isBlank()) null
                else SearchContentEntity(
                    hadithId = row.hadithId,
                    collectionId = row.collectionId,
                    langCode = langCode,
                ) to text
            }

            if (prepared.isNotEmpty()) {
                val rowIds = dao.insertContent(prepared.map { it.first })
                fts.insertHadithTokens(
                    rowIds = rowIds,
                    texts = prepared.map { it.second },
                )
                indexedCount += prepared.size
            }

            afterHadithId = rows.last().hadithId
            if (rows.size < batchSize) break
        }

        dao.upsertMeta(
            SearchIndexMetaEntity(
                SearchIndexDao.metaKey(langCode),
                fingerprint,
            )
        )

        Logger.d(
            "SearchRepository: indexed $indexedCount hadiths for lang=$langCode " + "in ${System.currentTimeMillis() - startTime} ms (batch=$batchSize, p=$parallelism)"
        )
    }

    private suspend fun <T, R : Any> mapNotNullParallel(
        items: List<T>,
        parallelism: Int,
        transform: (T) -> R?,
    ): List<R> {
        if (parallelism <= 1 || items.size < 64) {
            return withContext(Dispatchers.Default) {
                items.mapNotNull(transform)
            }
        }

        val chunkSize = (items.size + parallelism - 1) / parallelism
        val sliceCount = (items.size + chunkSize - 1) / chunkSize

        return coroutineScope {
            val parts = ArrayList<Deferred<List<R>>>(sliceCount)
            var start = 0

            while (start < items.size) {
                val end = minOf(start + chunkSize, items.size)
                val slice = items.subList(start, end)

                parts.add(
                    async(Dispatchers.Default) {
                        slice.mapNotNull(transform)
                    })
                start = end
            }

            val resolved = parts.awaitAll()
            val total = resolved.sumOf { it.size }
            val merged = ArrayList<R>(total)

            for (part in resolved) {
                merged.addAll(part)
            }

            merged
        }
    }

    private fun HadithSearchRow.toSearchResult(
        query: String,
        matchingStrategy: SearchMatchingStrategy,
        highlightColor: Color,
        displayLangCode: String,
    ): HadithSearchResult {
        return HadithSearchResult(
            hadithId = hadithId,
            bookId = bookId,
            collectionId = collectionId,
            collectionKey = collectionKey,
            numbering = ReaderItemsBuilder.buildNumbering(
                collectionName,
                hadithNumber,
                displayLangCode,
            ),
            matchedLang = matchedLang,
            snippetText = blocksJson.toSearchSnippet(query, matchingStrategy, highlightColor, matchedLang),
        )
    }
}

private class ExplanationFtsPagingSource(
    private val searchRepo: SearchRepository,
    private val matchQuery: String,
    private val rawQuery: String,
    private val matchingStrategy: SearchMatchingStrategy,
    private val displayLangCode: String,
    private val highlightColor: Color,
) : PagingSource<Int, ExplanationSearchResult>() {
    override fun getRefreshKey(state: PagingState<Int, ExplanationSearchResult>): Int? {
        val anchor = state.anchorPosition ?: return null
        val page = state.closestPageToPosition(anchor) ?: return null
        return page.prevKey?.plus(page.data.size) ?: page.nextKey?.minus(page.data.size)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, ExplanationSearchResult> {
        return try {
            val offset = params.key ?: 0
            val limit = params.loadSize
            val matches = searchRepo.getExplanationMatches(
                matchQuery = matchQuery,
                displayLangCode = displayLangCode,
                limit = limit,
                offset = offset,
            )
            val rows = searchRepo.getExplanationSearchResults(
                matches = matches,
                rawQuery = rawQuery,
                matchingStrategy = matchingStrategy,
                highlightColor = highlightColor,
            )
            val totalCount = searchRepo.countExplanationMatches(matchQuery)

            LoadResult.Page(
                data = rows,
                prevKey = if (offset == 0) null else (offset - limit).coerceAtLeast(0),
                nextKey = if (offset + rows.size >= totalCount || rows.size < limit) null else offset + rows.size,
                itemsBefore = offset,
                itemsAfter = (totalCount - (offset + rows.size)).coerceAtLeast(0),
            )
        } catch (e: Exception) {
            Logger.e(e, "Explanation FTS search failed", "matchQuery=$matchQuery")
            LoadResult.Error(e)
        }
    }
}

private val WORD_TOKEN_REGEX = Regex("""[\p{L}\p{N}\p{M}_]+""")
private val QUOTED_PHRASE_REGEX = Regex("\"([^\"]+)\"")
private val NEAR_TOKEN_REGEX = Regex("""(?i)\bNEAR(?:[/:]\d+)?\b""")
private val FTS_TOKEN_REGEX = Regex("""("[^"]+"|\bNEAR(?:[/:]\d+)?\b|[\p{L}\p{N}\p{M}_]+)""", RegexOption.IGNORE_CASE)

internal data class HighlightTerm(
    val normalized: String,
    val exactWordEnd: Boolean,
)

internal fun extractHighlightTerms(
    query: String,
    strategy: SearchMatchingStrategy,
): List<HighlightTerm> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return emptyList()

    if (strategy == SearchMatchingStrategy.EXACT_PHRASE) {
        val phrase = normalizePhraseForHighlight(trimmed)
        return if (phrase.isNotEmpty()) listOf(HighlightTerm(phrase, exactWordEnd = true)) else emptyList()
    }

    val terms = ArrayList<HighlightTerm>()
    val seen = HashSet<String>()

    for (match in QUOTED_PHRASE_REGEX.findAll(trimmed)) {
        val phrase = normalizePhraseForHighlight(match.groupValues.getOrNull(1).orEmpty())
        if (phrase.isNotEmpty() && seen.add("p:$phrase")) {
            terms.add(HighlightTerm(phrase, exactWordEnd = true))
        }
    }

    val cleanedUnquoted = trimmed
        .replace(QUOTED_PHRASE_REGEX, " ")
        .replace(NEAR_TOKEN_REGEX, " ")

    for (match in WORD_TOKEN_REGEX.findAll(cleanedUnquoted)) {
        val normalized = StringUtils
            .normalizeArabicForSearch(match.value)
            .lowercase()

        if (normalized.isNotEmpty() && seen.add("w:$normalized")) {
            terms.add(HighlightTerm(normalized, exactWordEnd = false))
        }
    }

    return terms
}

private fun normalizePhraseForHighlight(phrase: String): String {
    return WORD_TOKEN_REGEX
        .findAll(StringUtils.normalizeArabicForSearch(phrase))
        .joinToString(" ") { it.value.lowercase() }
}

private fun buildSearchSnippet(
    source: String,
    query: String,
    strategy: SearchMatchingStrategy,
    highlightColor: Color?,
    langCode: String,
    maxUnmatchedLength: Int,
    prePadding: Int,
    postPadding: Int,
    ellipsis: String,
    includeSpanStyle: Boolean,
): AnnotatedString {
    val terms = extractHighlightTerms(query, strategy)
    val earliestMatch = findEarliestHighlightMatch(source, terms)

    val snippetBody = buildWindowedSnippet(
        source = source,
        matchStart = earliestMatch?.first ?: -1,
        matchEnd = earliestMatch?.second ?: -1,
        maxUnmatchedLength = maxUnmatchedLength,
        prePadding = prePadding,
        postPadding = postPadding,
        ellipsis = ellipsis,
    )

    val textStyle = textStyleForLang(langCode)

    return buildAnnotatedString {
        withStyle(textStyle.toParagraphStyle()) {
            if (includeSpanStyle) {
                withStyle(textStyle.toSpanStyle()) {
                    append(snippetBody)
                }
            } else {
                append(snippetBody)
            }
        }

        if (highlightColor != null && terms.isNotEmpty()) {
            applyHighlights(this, snippetBody, terms, highlightColor)
        }
    }
}

private fun buildWindowedSnippet(
    source: CharSequence,
    matchStart: Int,
    matchEnd: Int,
    maxUnmatchedLength: Int,
    prePadding: Int,
    postPadding: Int,
    ellipsis: String,
): String {
    val len = source.length
    if (len == 0) return ""

    if (len <= maxUnmatchedLength) {
        return source.toString()
    }

    val rawStart: Int
    val rawEnd: Int

    if (matchStart != -1) {
        rawStart = (matchStart - prePadding).coerceAtLeast(0)
        rawEnd = (matchEnd + postPadding).coerceAtMost(len)
    } else {
        rawStart = 0
        rawEnd = maxUnmatchedLength.coerceAtMost(len)
    }

    var start = snapWindowStart(source, rawStart, matchStart)
    var end = snapWindowEnd(source, rawEnd, if (matchEnd != -1) matchEnd else 0)

    while (start < end && source[start].isWhitespace()) start++
    while (end > start && source[end - 1].isWhitespace()) end--

    if (start >= end) return ""

    val hasPrefix = start > 0
    val hasSuffix = end < len

    return buildString((end - start) + 2) {
        if (hasPrefix) append(ellipsis)
        append(source, start, end)
        if (hasSuffix) append(ellipsis)
    }
}

private fun snapWindowStart(
    source: CharSequence,
    rawStart: Int,
    matchStart: Int,
): Int {
    if (rawStart <= 0) return 0
    if (source[rawStart].isWhitespace() || source[rawStart - 1].isWhitespace()) return rawStart

    // Prefer advancing to the start of the next word unless doing so would eat the match.
    val maxForward = if (matchStart != -1) matchStart else (rawStart + 24).coerceAtMost(source.length)
    var forward = rawStart

    while (forward < maxForward && !source[forward].isWhitespace()) {
        forward++
    }

    if (forward < maxForward && source[forward].isWhitespace()) {
        return forward
    }

    var backward = rawStart
    val minBackward = (rawStart - 24).coerceAtLeast(0)

    while (backward > minBackward && !source[backward - 1].isWhitespace()) {
        backward--
    }

    return if (backward == 0 || source[backward - 1].isWhitespace()) backward else rawStart
}

private fun snapWindowEnd(
    source: CharSequence,
    rawEnd: Int,
    minEnd: Int,
): Int {
    val len = source.length
    if (rawEnd >= len) return len
    if (source[rawEnd].isWhitespace() || source[rawEnd - 1].isWhitespace()) return rawEnd

    // Prefer stepping back to the end of the previous full word without cutting off the match.
    val floor = minEnd.coerceAtLeast((rawEnd - 24).coerceAtLeast(0))
    var backward = rawEnd

    while (backward > floor && !source[backward].isWhitespace()) {
        backward--
    }

    if (backward > floor && source[backward].isWhitespace()) {
        return backward
    }

    var forward = rawEnd
    val ceiling = (rawEnd + 24).coerceAtMost(len)

    while (forward < ceiling && !source[forward].isWhitespace()) {
        forward++
    }

    return if (forward == len || source[forward].isWhitespace()) forward else rawEnd
}

private fun findEarliestHighlightMatch(
    source: CharSequence,
    terms: List<HighlightTerm>,
): Pair<Int, Int>? {
    if (terms.isEmpty() || source.isEmpty()) return null

    var bestStart = -1
    var bestEnd = -1

    for (term in terms) {
        val found = findNormalizedTermRange(source, term, startIndex = 0)
        if (found != null && (bestStart == -1 || found.first < bestStart)) {
            bestStart = found.first
            bestEnd = found.second
        }
    }

    return if (bestStart != -1) bestStart to bestEnd else null
}

private fun highlightText(
    source: String,
    terms: List<HighlightTerm>,
    highlightColor: Color,
): AnnotatedString = buildAnnotatedString {
    append(source)
    applyHighlights(this, source, terms, highlightColor)
}

private fun applyHighlights(
    builder: AnnotatedString.Builder,
    source: CharSequence,
    terms: List<HighlightTerm>,
    highlightColor: Color,
) {
    val highlightStyle = SpanStyle(
        color = highlightColor,
        fontWeight = FontWeight.Bold,
        background = highlightColor.alpha(0.15f),
    )

    for (term in terms) {
        var searchFrom = 0

        while (searchFrom < source.length) {
            val found = findNormalizedTermRange(source, term, startIndex = searchFrom) ?: break
            builder.addStyle(highlightStyle, found.first, found.second)
            searchFrom = found.second.coerceAtLeast(searchFrom + 1)
        }
    }
}

private const val EXPLANATION_SNIPPET_PRE_PADDING = 80
private const val EXPLANATION_SNIPPET_POST_PADDING = 160
private const val EXPLANATION_SNIPPET_FALLBACK_LENGTH = 220

private fun buildExplanationSnippetFromHtml(
    html: String,
    plainBuffer: StringBuilder,
    highlightTerms: List<HighlightTerm>,
    highlightColor: Color?,
): AnnotatedString? {
    if (html.isEmpty()) return null

    // Single-pass HTML strip into a page-scoped reusable buffer (no regex, no full intermediate copy).
    stripHtmlInto(html, plainBuffer)

    if (plainBuffer.isEmpty()) return null

    val earliestMatch = findEarliestHighlightMatch(plainBuffer, highlightTerms)
    val window = buildWindowedSnippet(
        source = plainBuffer,
        matchStart = earliestMatch?.first ?: -1,
        matchEnd = earliestMatch?.second ?: -1,
        maxUnmatchedLength = EXPLANATION_SNIPPET_FALLBACK_LENGTH,
        prePadding = EXPLANATION_SNIPPET_PRE_PADDING,
        postPadding = EXPLANATION_SNIPPET_POST_PADDING,
        ellipsis = StringUtils.ELLIPSIS,
    )

    if (window.isEmpty()) return null

    return buildAnnotatedString {
        append(window)

        if (highlightColor != null && highlightTerms.isNotEmpty()) {
            applyHighlights(this, window, highlightTerms, highlightColor)
        }
    }
}

private fun stripHtmlInto(source: String, out: StringBuilder) {
    out.setLength(0)

    var inTag = false
    var i = 0
    val n = source.length

    while (i < n) {
        val c = source[i]

        if (c == '<') {
            inTag = true
            i++
            continue
        }

        if (c == '>') {
            inTag = false
            if (out.isNotEmpty() && !out[out.length - 1].isWhitespace()) {
                out.append(' ')
            }
            i++
            continue
        }

        if (inTag) {
            i++
            continue
        }

        if (c == '&') {
            val end = source.indexOf(';', i + 1)
            if (end != -1 && end - i < 10) {
                val decoded = decodeHtmlEntity(source, i + 1, end)
                if (decoded != null) {
                    out.append(decoded)
                    i = end + 1
                    continue
                }
            }
        }

        out.append(c)
        i++
    }
}

private fun decodeHtmlEntity(source: String, start: Int, end: Int): Char? {
    val len = end - start
    if (len <= 0) return null

    if (source[start] == '#') {
        val isHex = len > 1 && (source[start + 1] == 'x' || source[start + 1] == 'X')
        val numStart = if (isHex) start + 2 else start + 1
        if (numStart >= end) return null

        return try {
            source.substring(numStart, end).toInt(if (isHex) 16 else 10).toChar()
        } catch (_: NumberFormatException) {
            null
        }
    }

    return when {
        len == 3 && source.regionMatches(start, "amp", 0, 3) -> '&'
        len == 2 && source.regionMatches(start, "lt", 0, 2) -> '<'
        len == 2 && source.regionMatches(start, "gt", 0, 2) -> '>'
        len == 4 && source.regionMatches(start, "quot", 0, 4) -> '"'
        len == 4 && source.regionMatches(start, "apos", 0, 4) -> '\''
        len == 4 && source.regionMatches(start, "nbsp", 0, 4) -> ' '
        else -> null
    }
}

internal fun findNormalizedTermRange(
    text: CharSequence,
    term: HighlightTerm,
    startIndex: Int = 0,
): Pair<Int, Int>? {
    val normalizedTerm = term.normalized
    val textLen = text.length
    val termLen = normalizedTerm.length
    if (termLen == 0 || textLen == 0 || startIndex >= textLen) return null

    val firstTarget = normalizedTerm[0]
    var i = startIndex.coerceAtLeast(0)

    while (i < textLen) {
        val mapped = StringUtils.mapArabicSearchChar(text[i])
        if (mapped == '\u0000' || mapped.lowercaseChar() != firstTarget || !isWordStartBoundary(text, i)) {
            i++
            continue
        }

        var ti = i + 1
        var qi = 1
        var matched = true

        while (qi < termLen) {
            val target = normalizedTerm[qi]

            if (target == ' ') {
                var sawSeparator = false

                while (ti < textLen) {
                    val ch = text[ti]
                    val nextMapped = StringUtils.mapArabicSearchChar(ch)
                    if (nextMapped == '\u0000') {
                        ti++
                        continue
                    }

                    if (!isSearchWordChar(ch)) {
                        sawSeparator = true
                        ti++
                        continue
                    }

                    break
                }

                if (!sawSeparator) {
                    matched = false
                    break
                }

                qi++
                continue
            }

            while (ti < textLen && StringUtils.mapArabicSearchChar(text[ti]) == '\u0000') {
                ti++
            }

            if (ti >= textLen) {
                matched = false
                break
            }

            val nextMapped = StringUtils.mapArabicSearchChar(text[ti])
            if (nextMapped.lowercaseChar() != target) {
                matched = false
                break
            }

            ti++
            qi++
        }

        if (matched) {
            // Include trailing Arabic combining marks/tashkeel so vocalized letters highlight fully.
            while (ti < textLen && isTrailingArabicMark(text[ti])) {
                ti++
            }

            if (!term.exactWordEnd || ti >= textLen || !isSearchWordChar(text[ti])) {
                return i to ti
            }
        }

        i++
    }

    return null
}

private fun isWordStartBoundary(text: CharSequence, index: Int): Boolean {
    var prev = index - 1

    while (prev >= 0 && StringUtils.mapArabicSearchChar(text[prev]) == '\u0000') {
        prev--
    }

    return prev < 0 || !isSearchWordChar(text[prev])
}

private fun isSearchWordChar(c: Char): Boolean {
    if (c.isLetterOrDigit() || c == '_') return true
    val type = Character.getType(c)
    return type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt()
}

private fun isTrailingArabicMark(c: Char): Boolean {
    return c in '\u064B'..'\u065F' || c == '\u0670'
}

private class HadithFtsPagingSource(
    private val searchRepo: SearchRepository,
    private val matchQuery: String,
    private val collectionIds: List<Int>,
    private val displayLangCode: String,
) : PagingSource<Int, HadithSearchRow>() {
    override fun getRefreshKey(state: PagingState<Int, HadithSearchRow>): Int? {
        val anchor = state.anchorPosition ?: return null
        val page = state.closestPageToPosition(anchor) ?: return null
        return page.prevKey?.plus(page.data.size) ?: page.nextKey?.minus(page.data.size)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, HadithSearchRow> {
        return try {
            val offset = params.key ?: 0
            val limit = params.loadSize
            val matches = searchRepo.getHadithMatches(
                matchQuery = matchQuery,
                collectionIds = collectionIds,
                displayLangCode = displayLangCode,
                limit = limit,
                offset = offset,
            )
            val rows = searchRepo.getHadithSearchRows(matches, displayLangCode)

            LoadResult.Page(
                data = rows,
                prevKey = if (offset == 0) null else (offset - limit).coerceAtLeast(0),
                nextKey = if (rows.size < limit) null else offset + rows.size,
                itemsBefore = offset,
                itemsAfter = searchRepo
                    .countHadithMatches(matchQuery, collectionIds)
                    .minus(offset + rows.size)
                    .coerceAtLeast(0),
            )
        } catch (e: Exception) {
            Logger.e(e, "Hadith FTS search failed", "matchQuery=$matchQuery")
            LoadResult.Error(e)
        }
    }
}

internal fun String.toFtsMatchQuery(strategy: SearchMatchingStrategy): String? {
    if (strategy == SearchMatchingStrategy.EXACT_PHRASE) {
        return normalizeSearchPhrase()
            .takeIf { it.isNotBlank() }
            ?.let { phrase -> "\"${phrase.replace("\"", "\"\"")}\"" }
    }

    val matches = FTS_TOKEN_REGEX
        .findAll(this)
        .toList()

    val tokens = matches.mapNotNull { match ->
        val text = match.value

        if (text.startsWith("\"") && text.endsWith("\"") && text.length > 2) {
            val inner = text.substring(1, text.length - 1)
            val normalized = inner.normalizeSearchPhrase()
            if (normalized.isNotBlank()) {
                QueryToken.Term("\"${normalized.replace("\"", "\"\"")}\"")
            } else {
                null
            }
        } else if (text.equals("NEAR", ignoreCase = true) || text.startsWith(
                "NEAR/", ignoreCase = true
            ) || text.startsWith(
                "NEAR:", ignoreCase = true
            )
        ) {
            val distance = text
                .substring(4)
                .removePrefix("/")
                .removePrefix(":")
                .toIntOrNull()
            QueryToken.Near(distance)
        } else {
            val normalized = StringUtils
                .normalizeArabicForSearch(text)
                .lowercase()
            if (normalized.isNotBlank()) {
                QueryToken.Term("$normalized*")
            } else {
                null
            }
        }
    }

    if (tokens.isEmpty()) return null

    val result = mutableListOf<String>()
    val currentNearGroup = mutableListOf<String>()
    var currentNearDistance: Int? = null

    var i = 0
    while (i < tokens.size) {
        val token = tokens[i]

        if (token is QueryToken.Near) {
            val hasPrev = currentNearGroup.isNotEmpty() || result.isNotEmpty()
            val nextToken = tokens.getOrNull(i + 1)
            val hasNext = nextToken is QueryToken.Term

            if (hasPrev && hasNext) {
                if (currentNearGroup.isEmpty() && result.isNotEmpty()) {
                    val prevTerm = result.removeAt(result.size - 1)
                    currentNearGroup.add(prevTerm)
                }
                if (token.distance != null) {
                    currentNearDistance =
                        if (currentNearDistance == null) token.distance else minOf(currentNearDistance, token.distance)
                }
                val nextTerm = tokens[i + 1] as QueryToken.Term
                currentNearGroup.add(nextTerm.text)
                i += 2
            } else {
                if (currentNearGroup.isNotEmpty()) {
                    result.add(formatNearGroup(currentNearGroup, currentNearDistance))
                    currentNearGroup.clear()
                    currentNearDistance = null
                }
                result.add("near*")
                i++
            }
        } else if (token is QueryToken.Term) {
            if (currentNearGroup.isNotEmpty()) {
                result.add(formatNearGroup(currentNearGroup, currentNearDistance))
                currentNearGroup.clear()
                currentNearDistance = null
            }

            result.add(token.text)

            i++
        }
    }

    if (currentNearGroup.isNotEmpty()) {
        result.add(formatNearGroup(currentNearGroup, currentNearDistance))
    }

    val operator = when (strategy) {
        SearchMatchingStrategy.ANY_WORD -> " OR "
        SearchMatchingStrategy.ALL_WORDS -> " "
    }

    return result
        .takeIf { it.isNotEmpty() }
        ?.joinToString(operator)
}

private sealed interface QueryToken {
    data class Term(val text: String) : QueryToken
    data class Near(val distance: Int?) : QueryToken
}

private fun formatNearGroup(terms: List<String>, distance: Int?): String {
    val joined = terms.joinToString(" ")
    return if (distance != null) "NEAR($joined, $distance)" else "NEAR($joined)"
}

private fun String.normalizeSearchPhrase(): String {
    return WORD_TOKEN_REGEX
        .findAll(StringUtils.normalizeArabicForSearch(this))
        .joinToString(" ") { it.value.lowercase() }
}

private fun String.toSearchSnippet(
    query: String,
    strategy: SearchMatchingStrategy,
    highlightColor: Color,
    langCode: String,
): AnnotatedString {
    if (isBlank() || query.isBlank()) return buildAnnotatedString { }

    return buildSearchSnippet(
        source = this,
        query = query,
        strategy = strategy,
        highlightColor = highlightColor,
        langCode = langCode,
        maxUnmatchedLength = 260,
        prePadding = 80,
        postPadding = 160,
        ellipsis = StringUtils.ELLIPSIS,
        includeSpanStyle = true,
    )
}

internal fun getHighlightPatterns(query: String, strategy: SearchMatchingStrategy): List<Regex> {
    if (query.isBlank()) return emptyList()

    return when (strategy) {
        SearchMatchingStrategy.EXACT_PHRASE -> {
            val words = WORD_TOKEN_REGEX
                .findAll(query)
                .map { it.value }
                .toList()
            if (words.isEmpty()) return emptyList()
            val pattern = "(?i)\\b" + words.joinToString(separator = "\\W+") { Regex.escape(it) } + "\\b"
            listOf(Regex(pattern))
        }

        SearchMatchingStrategy.ANY_WORD, SearchMatchingStrategy.ALL_WORDS -> {
            val quotedPhrases = QUOTED_PHRASE_REGEX
                .findAll(query)
                .mapNotNull { match ->
                    val phrase = match.groupValues.getOrNull(1)
                    if (phrase.isNullOrBlank()) null else phrase
                }
                .toList()

            val unquoted = query.replace(QUOTED_PHRASE_REGEX, " ")
            val cleanedUnquoted = unquoted.replace(NEAR_TOKEN_REGEX, " ")
            val terms = WORD_TOKEN_REGEX
                .findAll(cleanedUnquoted)
                .map { it.value }
                .filter { it.isNotBlank() }
                .distinct()
                .toList()

            val patterns = mutableListOf<Regex>()

            quotedPhrases.forEach { phrase ->
                val words = WORD_TOKEN_REGEX
                    .findAll(phrase)
                    .map { it.value }
                    .toList()
                if (words.isNotEmpty()) {
                    val pattern = "(?i)\\b" + words.joinToString(separator = "\\W+") { Regex.escape(it) } + "\\b"
                    patterns.add(Regex(pattern))
                }
            }

            terms.forEach { term ->
                val pattern = "(?i)\\b" + Regex.escape(term)
                patterns.add(Regex(pattern))
            }

            patterns
        }
    }
}
