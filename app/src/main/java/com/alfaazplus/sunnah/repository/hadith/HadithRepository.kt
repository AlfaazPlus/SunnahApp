package com.alfaazplus.sunnah.repository.hadith

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.db.dao.ScholarsDao
import com.alfaazplus.sunnah.db.databases.HadithDatabase
import com.alfaazplus.sunnah.db.entities.scholars.Scholar
import com.alfaazplus.sunnah.db.entities.v2.ChapterEntity
import com.alfaazplus.sunnah.db.entities.v2.CollectionEntity
import com.alfaazplus.sunnah.db.entities.v2.CollectionTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithBlocksCodec
import com.alfaazplus.sunnah.db.entities.v2.HadithEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.db.entities.v2.IdCodes
import com.alfaazplus.sunnah.db.entities.v2.toQueryArgs
import com.alfaazplus.sunnah.db.relations.BookWithHadithCount
import com.alfaazplus.sunnah.db.relations.BookWithTranslation
import com.alfaazplus.sunnah.db.relations.ChapterWithTranslation
import com.alfaazplus.sunnah.db.relations.CollectionWithTranslation
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.helpers.PagingProfile
import com.alfaazplus.sunnah.ui.misc.EmptyPagingSource
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.search.BookSearchQuickResult
import com.alfaazplus.sunnah.ui.search.BooksSearchResult
import com.alfaazplus.sunnah.ui.search.HadithSearchQuickResult
import com.alfaazplus.sunnah.ui.search.HadithSearchRow
import com.alfaazplus.sunnah.ui.search.SearchIndexSourceRow
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest

class HadithRepository(
    private val database: HadithDatabase,
    private val scholarsDao: ScholarsDao,
    private val pagingProfile: PagingProfile = DeviceProfile.DEFAULT_PAGING,
) {
    val dao get() = database.hadithDao
    val searchDao get() = database.searchDao
    val importDao get() = database.importDao

    suspend fun isAnyCollectionDownloaded(): Boolean {
        return dao
            .getCollections()
            .isNotEmpty()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getAllCollectionsFlow(): Flow<List<CollectionWithTranslation>> {
        return ReaderPreferences
            .hadithTranslationFlow()
            .flatMapLatest { langCode ->
                combine(
                    dao.getCollectionsFlow(),
                    dao.getCollectionTranslationsFlow(TranslationUtils.metadataLangCodes(langCode).map(IdCodes::langCode)),
                ) { collections, translations ->
                    collections.withCollectionTranslations(translations.groupBy { it.collectionId })
                }
            }
    }

    suspend fun getCollectionName(collectionId: Int, langCode: String): String {
        return getCollectionById(collectionId, langCode)
            ?.getTitle(langCode)
            .orEmpty()
    }

    suspend fun getCollectionById(id: Int, langCode: String): CollectionWithTranslation? {
        return dao
            .getCollectionById(id)
            ?.withCollectionTranslations(langCode)
    }

    suspend fun getCollectionByKey(key: String, langCode: String): CollectionWithTranslation? {
        return dao
            .getCollectionByKey(key)
            ?.withCollectionTranslations(langCode)
    }

    suspend fun getCollectionsByIds(collectionIds: List<Int>, langCode: String): List<CollectionWithTranslation> {
        if (collectionIds.isEmpty()) return emptyList()

        return collectionIds
            .chunkedQuery { chunk -> dao.getCollectionsByIds(chunk) }
            .withCollectionTranslations(langCode)
    }

    suspend fun getCollectionByBookId(bookId: Int, langCode: String): CollectionWithTranslation? {
        return dao
            .getCollectionByBookId(bookId)
            ?.withCollectionTranslations(langCode)
    }

    suspend fun loadBooks(collectionId: Int, langCode: String): List<BookWithTranslation> {
        return dao
            .getBooksForCollection(collectionId)
            .withBookTranslations(langCode)
    }

    suspend fun getBookById(bookId: Int, langCode: String): BookWithTranslation? {
        return dao
            .getBookById(bookId)
            ?.withBookTranslations(langCode)
    }

    suspend fun getBooksByIds(bookIds: List<Int>, langCode: String): List<BookWithTranslation> {
        if (bookIds.isEmpty()) return emptyList()
        return dao
            .getBooksByIds(bookIds)
            .withBookTranslations(langCode)
    }

    suspend fun loadSisterBooksFromBookId(bookId: Int, langCode: String): List<BookWithTranslation> {
        val collectionId = dao.getCollectionByBookId(bookId)?.id ?: return emptyList()
        return loadBooks(collectionId, langCode)
    }

    // ─────────────────────────────────────────────────────────────────────────

    suspend fun getHadithById(id: Int, langCode: String): HadithWithContents? {
        return dao
            .getHadithById(id)
            ?.withContents(langCode)
    }

    suspend fun getHadithReferenceLabel(hadithId: Int, langCode: String): String? {
        val entity = dao.getHadithById(hadithId) ?: return null
        val collectionName = getCollectionName(entity.collectionId, langCode)
        if (collectionName.isBlank()) return null

        return ReaderItemsBuilder.buildNumbering(
            collectionName = collectionName,
            number = entity.number,
            langCode = langCode,
        ).text
    }

    suspend fun getHadithsByIds(ids: List<Int>, langCode: String): List<HadithWithContents> {
        if (ids.isEmpty()) return emptyList()

        return ids
            .chunkedQuery { chunk -> dao.getHadithsByIds(chunk) }
            .withContents(langCode)
    }

    suspend fun getHadithsByUrns(urns: List<Long>, langCode: String): List<HadithWithContents> {
        if (urns.isEmpty()) return emptyList()

        val orderedIds = urns.map { it.toInt() }.distinct()
        val hadithById = HashMap<Int, HadithEntity>(orderedIds.size)

        orderedIds.forEachIdChunk { chunk ->
            for (entity in dao.getHadithsByIds(chunk)) {
                hadithById[entity.id] = entity
            }
        }

        return orderedIds
            .mapNotNull(hadithById::get)
            .withContents(langCode)
    }

    suspend fun getRelatedHadiths(hadithId: Int, langCode: String): List<HadithWithContents> {
        val relatedIds = dao.getRelatedHadithIds(hadithId)
        if (relatedIds.isEmpty()) return emptyList()

        val hadithsById = relatedIds
            .chunkedQuery { chunk -> dao.getHadithsByIds(chunk) }
            .associateBy { it.id }

        return relatedIds.mapNotNull(hadithsById::get)
            .withContents(langCode)
    }

    suspend fun getHadithIdsWithNarrators(hadithIds: List<Int>): IntArray {
        val ids = hadithIds.chunkedQuery { chunk ->
            dao.getHadithIdsWithNarrators(chunk)
        }

        if (ids.isEmpty()) return IntArray(0)

        return ids.toIntArray().also { it.sort() }
    }

    suspend fun getHadithIdsWithRelated(hadithIds: List<Int>): IntArray {
        val ids = hadithIds.chunkedQuery { chunk ->
            dao.getHadithIdsWithRelated(chunk)
        }

        if (ids.isEmpty()) return IntArray(0)

        return ids.toIntArray().also { it.sort() }
    }

    suspend fun getHadithsForBookPage(
        bookId: Int,
        limit: Int,
        offset: Int,
        langCode: String,
        gradeFilter: Set<HadithGradeCategory> = emptySet(),
    ): List<HadithWithContents> {
        val entities = if (gradeFilter.isEmpty()) {
            dao.getHadithsForBookPage(bookId, limit, offset)
        } else {
            val args = gradeFilter.toQueryArgs()
            dao.getHadithsForBookPageFiltered(
                bookId = bookId,
                limit = limit,
                offset = offset,
                gradeIds = args.gradeIds,
                hasGradeFilter = args.hasGradeFilter,
                includeUngraded = args.includeUngraded,
            )
        }

        return entities.withContents(langCode)
    }

    suspend fun getHadithCountForBook(
        bookId: Int,
        gradeFilter: Set<HadithGradeCategory> = emptySet(),
    ): Int {
        if (gradeFilter.isEmpty()) {
            return dao.getHadithCountForBook(bookId)
        }

        val args = gradeFilter.toQueryArgs()
        return dao.getHadithCountForBookFiltered(
            bookId = bookId,
            gradeIds = args.gradeIds,
            hasGradeFilter = args.hasGradeFilter,
            includeUngraded = args.includeUngraded,
        )
    }

    suspend fun getBookGradeCounts(bookId: Int): Map<HadithGradeCategory, Int> {
        val counts = mutableMapOf<HadithGradeCategory, Int>()

        HadithGradeCategory.entries.forEach { category ->
            val count = if (category == HadithGradeCategory.UNGRADED) {
                dao.getBookUngradedCount(bookId)
            } else {
                dao.getHadithCountForBookFiltered(
                    bookId = bookId,
                    gradeIds = category.gradeIds.toList(),
                    hasGradeFilter = true,
                    includeUngraded = false,
                )
            }
            counts[category] = count
        }

        return counts
    }

    suspend fun getChaptersForBook(bookId: Int, langCode: String): List<ChapterWithTranslation> {
        return dao
            .getChaptersForBook(bookId)
            .withChapterTranslations(langCode)
    }

    suspend fun getNarratorsOfHadith(hadithId: Int): List<Scholar> {
        val ids = dao.getNarratorIdsForHadith(hadithId)

        if (ids.isEmpty()) return emptyList()

        val byId = scholarsDao
            .getScholars(ids)
            .associateBy { it.id }

        return ids.mapNotNull { byId[it] }
    }

    suspend fun getDownloadedTranslations(langCodes: List<String>): List<String> {
        if (langCodes.isEmpty()) return emptyList()
        val intCodes = langCodes.mapNotNull { IdCodes.langCode(it).takeIf { c -> c > 0 } }
        if (intCodes.isEmpty()) return emptyList()
        return importDao.getDownloadedTranslations(intCodes).map(IdCodes::langString)
    }

    suspend fun getSearchIndexLangCodes(): List<String> {
        return dao.getSearchIndexLangCodes().map(IdCodes::langString).filter { it.isNotEmpty() }
    }

    suspend fun getSearchIndexSourceRows(
        langCode: String,
        afterHadithId: Int,
        limit: Int,
    ): List<SearchIndexSourceRow> {
        return dao.getSearchIndexSourceRows(IdCodes.langCode(langCode), afterHadithId, limit)
    }

    suspend fun getSearchIndexFingerprint(langCode: String): String {
        return dao.getSearchIndexFingerprint(IdCodes.langCode(langCode))
    }

    suspend fun getHadithSearchRowsByIds(
        hadithIds: List<Int>,
        matchedLangCode: String,
        displayLangCode: String,
    ): List<HadithSearchRow> {
        if (hadithIds.isEmpty()) return emptyList()
        return searchDao.getHadithSearchRowsByIds(
            hadithIds = hadithIds,
            matchedLangCode = matchedLangCode,
            displayLangId = IdCodes.langCode(displayLangCode),
        )
    }

    suspend fun getPlainSearchTextByIds(
        hadithIds: List<Int>,
        langCode: String,
    ): Map<Int, String> {
        if (hadithIds.isEmpty()) return emptyMap()

        return dao
            .getHadithContents(hadithIds, listOf(IdCodes.langCode(langCode)))
            .associate { it.hadithId to HadithBlocksCodec.decodePlainSearchText(it.blocksBlob) }
    }

    suspend fun deleteTranslationData(lang: String) {
        importDao.deleteTranslationData(IdCodes.langCode(lang))
    }

    fun searchBooks(
        query: String,
        collectionIds: Set<Int>?,
        displayLangCode: String,
    ): Flow<PagingData<BooksSearchResult>> {
        Logger.d("Searching for books with query: $query", "CollectionIds: $collectionIds")

        return Pager(
            config = PagingConfig(
                pageSize = pagingProfile.listPageSize,
                initialLoadSize = pagingProfile.listPageSize,
                enablePlaceholders = false,
                prefetchDistance = pagingProfile.listPrefetchDistance,
            ),
            pagingSourceFactory = {
                if (query.isBlank()) {
                    EmptyPagingSource()
                } else {
                    val ids = collectionIds?.toList().orEmpty()
                    searchDao.searchBooks(
                        query = query,
                        collectionIds = ids,
                        collectionCount = ids.size,
                        displayLangId = IdCodes.langCode(displayLangCode),
                    )
                }
            },
        ).flow
    }

    fun searchScholars(query: String): Flow<PagingData<Scholar>> {
        Logger.d("Searching for scholars with query: $query")

        return Pager(
            config = PagingConfig(
                pageSize = pagingProfile.listPageSize,
                initialLoadSize = pagingProfile.listPageSize,
                enablePlaceholders = false,
                prefetchDistance = pagingProfile.listPrefetchDistance,
            ),
            pagingSourceFactory = {
                if (query.isBlank()) {
                    EmptyPagingSource()
                } else {
                    scholarsDao.searchScholars(query)
                }
            },
        ).flow
    }

    suspend fun getQuickHadithSearchResults(
        query: String,
        collectionIds: Set<Int>?,
        displayLangCode: String,
    ): List<HadithSearchQuickResult> {
        val ids = collectionIds.orEmpty().toList()
        val normalizedQuery = StringUtils
            .normalizeDigitsToAscii(query)
            .replace('\uFF1A', ':')
        val parts = normalizedQuery.split(":")

        if (parts.size > 1) {
            val bookNumber = parseSearchNumber(parts[0]) ?: return emptyList()
            val hadithOrder = parseSearchNumber(parts[1]) ?: return emptyList()
            val offset = (hadithOrder.second - 1).coerceAtLeast(0)

            return searchDao.searchQuickHadithByBookOrder(
                bookNumber = bookNumber.first,
                offset = offset,
                collectionIds = ids,
                collectionCount = ids.size,
                displayLangId = IdCodes.langCode(displayLangCode),
            )
        }

        val hadithNumber = parseSearchNumber(normalizedQuery)?.first ?: return emptyList()
        return searchDao.searchQuickHadithsByHadithNumber(
            hadithNumber = hadithNumber,
            collectionIds = ids,
            collectionCount = ids.size,
            displayLangId = IdCodes.langCode(displayLangCode),
        )
    }

    suspend fun getQuickBookSearchResults(
        query: String,
        collectionIds: Set<Int>?,
        displayLangCode: String,
    ): List<BookSearchQuickResult> {
        val ids = collectionIds.orEmpty().toList()
        val bookNumber = parseSearchNumber(query)?.first ?: return emptyList()
        return searchDao.searchQuickBooks(
            bookNumber = bookNumber,
            collectionIds = ids,
            collectionCount = ids.size,
            displayLangId = IdCodes.langCode(displayLangCode),
        )
    }

    suspend fun getScholarInfo(scholarId: Int): Scholar? {
        Logger.d("Fetching scholar info for ID: $scholarId")

        return scholarsDao
            .getScholarById(scholarId)
            ?.apply {
                this.fatherName = fatherName?.fetchScholarNames()
                this.motherName = motherName?.fetchScholarNames()
                this.spouses = spouses?.fetchScholarNames()
                this.children = children?.fetchScholarNames()
                this.siblings = siblings?.fetchScholarNames()
                this.teachers = teachers?.fetchScholarNames()
                this.students = students?.fetchScholarNames()
            }
    }

    private suspend fun String.fetchScholarNames(): String {
        val bullet = "\u2022"
        var names = mutableSetOf<String>()
        val ids = mutableSetOf<Int>()

        this
            .split(",")
            .forEach { childId ->
                childId
                    .toIntOrNull()
                    ?.let { id ->
                        ids.add(id)
                    } ?: names.add(childId)
            }

        if (ids.isNotEmpty()) {
            val scholars = scholarsDao.getScholarsByIds(ids.toList())
            names = LinkedHashSet<String>().apply {
                addAll(scholars.map { it.shortName ?: "" })
                addAll(names)
            }
        }

        if (names.size <= 1) {
            return names.firstOrNull() ?: ""
        }

        return names.joinToString(separator = "\n") { name ->
            "$bullet\t\t$name"
        }
    }

    private suspend fun CollectionEntity.withCollectionTranslations(langCode: String): CollectionWithTranslation {
        return listOf(this)
            .withCollectionTranslations(langCode)
            .first()
    }

    private suspend fun List<CollectionEntity>.withCollectionTranslations(langCode: String): List<CollectionWithTranslation> {
        if (isEmpty()) return emptyList()

        val translations = dao
            .getCollectionTranslations(
                collectionIds = map { it.id }.distinct(),
                langCodes = TranslationUtils.metadataLangCodes(langCode).map(IdCodes::langCode),
            )
            .groupBy { it.collectionId }

        return withCollectionTranslations(translations)
    }

    private fun List<CollectionEntity>.withCollectionTranslations(
        translationsByCollectionId: Map<Int, List<CollectionTranslationEntity>>,
    ): List<CollectionWithTranslation> {
        return map { collection ->
            CollectionWithTranslation(
                collection = collection,
                translations = translationsByCollectionId[collection.id].orEmpty(),
            )
        }
    }

    private suspend fun BookWithHadithCount.withBookTranslations(langCode: String): BookWithTranslation {
        return listOf(this)
            .withBookTranslations(langCode)
            .first()
    }

    private suspend fun List<BookWithHadithCount>.withBookTranslations(langCode: String): List<BookWithTranslation> {
        if (isEmpty()) return emptyList()

        val translations = dao
            .getBookTranslations(
                bookIds = map { it.book.id }.distinct(),
                langCodes = TranslationUtils.metadataLangCodes(langCode).map(IdCodes::langCode),
            )
            .groupBy { it.bookId }

        return map { item ->
            BookWithTranslation(
                book = item.book,
                translations = translations[item.book.id].orEmpty(),
                hadithCount = item.hadithCount,
            )
        }
    }

    private suspend fun HadithEntity.withContents(langCode: String): HadithWithContents {
        return listOf(this)
            .withContents(langCode)
            .first()
    }

    private suspend fun List<HadithEntity>.withContents(langCode: String): List<HadithWithContents> {
        if (isEmpty()) return emptyList()

        val hadithIds = map { it.id }.distinct()
        val contentLangCodes = TranslationUtils.contentLangCodes(langCode).map(IdCodes::langCode)
        val contentChunkSize = (SQLITE_BIND_LIMIT - contentLangCodes.size).coerceAtLeast(1)

        val contents = hadithIds
            .chunkedQuery(contentChunkSize) { chunk ->
                dao.getHadithContents(
                    hadithIds = chunk,
                    langCodes = contentLangCodes,
                )
            }
            .groupBy { it.hadithId }

        val gradeLangCodes = TranslationUtils.gradeLangCodes(langCode).map(IdCodes::langCode)
        val gradeChunkSize = (SQLITE_BIND_LIMIT - gradeLangCodes.size).coerceAtLeast(1)

        val grades = hadithIds
            .chunkedQuery(gradeChunkSize) { chunk ->
                dao.getHadithGrades(
                    hadithIds = chunk,
                    langCodes = gradeLangCodes,
                )
            }
            .groupBy { it.hadithId }

        return map { hadith ->
            HadithWithContents(
                hadith = hadith,
                contents = contents[hadith.id].orEmpty(),
                grades = grades[hadith.id].orEmpty(),
            )
        }
    }

    private suspend fun List<ChapterEntity>.withChapterTranslations(langCode: String): List<ChapterWithTranslation> {
        if (isEmpty()) return emptyList()

        val translations = dao
            .getChapterTranslations(
                chapterIds = map { it.id }.distinct(),
                langCodes = TranslationUtils.metadataLangCodes(langCode).map(IdCodes::langCode),
            )
            .groupBy { it.chapterId }

        return map { chapter ->
            ChapterWithTranslation(
                chapter = chapter,
                translations = translations[chapter.id].orEmpty(),
            )
        }
    }
}

private const val SQLITE_BIND_LIMIT = 900

private inline fun List<Int>.forEachIdChunk(
    maxBindArgs: Int = SQLITE_BIND_LIMIT,
    block: (List<Int>) -> Unit,
) {
    if (isEmpty()) return

    if (size <= maxBindArgs) {
        block(this)
        return
    }

    var start = 0
    while (start < size) {
        val end = (start + maxBindArgs).coerceAtMost(size)
        block(subList(start, end))
        start = end
    }
}

private inline fun <T> List<Int>.chunkedQuery(
    maxBindArgs: Int = SQLITE_BIND_LIMIT,
    query: (List<Int>) -> List<T>,
): List<T> {
    if (isEmpty()) return emptyList()

    if (size <= maxBindArgs) {
        return query(this)
    }

    val result = ArrayList<T>(size)

    forEachIdChunk(maxBindArgs) { chunk ->
        result.addAll(query(chunk))
    }

    return result
}

internal fun parseSearchNumber(query: String): Pair<String, Int>? {
    val cleaned = StringUtils
        .normalizeDigitsToAscii(query)
        .lowercase()
        .replace("\\s+".toRegex(), "")
    val match = Regex("(\\d+)([a-zA-Z]?)").find(cleaned) ?: return null
    val number = match.groupValues[1]
    val suffix = match.groupValues
        .getOrNull(2)
        ?.firstOrNull()
    val numString = if (suffix != null) "$number$suffix" else number
    val numInt = number.toIntOrNull() ?: return null
    return numString to numInt
}
