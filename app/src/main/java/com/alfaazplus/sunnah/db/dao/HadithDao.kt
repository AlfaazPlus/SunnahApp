package com.alfaazplus.sunnah.db.dao

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Query
import com.alfaazplus.sunnah.db.entities.migration.HadithIdUrnLookup
import com.alfaazplus.sunnah.db.entities.v2.BookTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.ChapterEntity
import com.alfaazplus.sunnah.db.entities.v2.ChapterTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.CollectionEntity
import com.alfaazplus.sunnah.db.entities.v2.CollectionTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithContentEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithReferenceEntity
import com.alfaazplus.sunnah.db.relations.BookWithHadithCount
import com.alfaazplus.sunnah.db.relations.HadithNavigationItem
import com.alfaazplus.sunnah.deliverable.v2.NarratorSource
import com.alfaazplus.sunnah.ui.search.SearchIndexSourceRow
import kotlinx.coroutines.flow.Flow

data class HadithRefMeta(
    @ColumnInfo(name = "urn")
    val urn: Long,
    @ColumnInfo(name = "id")
    val hadithId: Int,
    @ColumnInfo(name = "collection_id")
    val collectionId: Int,
)

@Dao
interface HadithDao {
    @Query("SELECT * FROM collections ORDER BY sort_order")
    suspend fun getCollections(): List<CollectionEntity>

    @Query("SELECT * FROM collections ORDER BY sort_order")
    fun getCollectionsFlow(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun getCollectionById(id: Int): CollectionEntity?

    @Query("SELECT * FROM collections WHERE `key` = :key LIMIT 1")
    suspend fun getCollectionByKey(key: String): CollectionEntity?

    @Query("SELECT * FROM collections WHERE id IN (:collectionIds)")
    suspend fun getCollectionsByIds(collectionIds: List<Int>): List<CollectionEntity>

    @Query(
        """
            SELECT c.* FROM collections as c
            INNER JOIN books ON books.collection_id = c.id
            WHERE books.id = :bookId
            """
    )
    suspend fun getCollectionByBookId(bookId: Int): CollectionEntity?

    @Query("SELECT * FROM collection_translations WHERE collection_id IN (:collectionIds) AND lang IN (:langCodes)")
    suspend fun getCollectionTranslations(
        collectionIds: List<Int>,
        langCodes: List<Int>,
    ): List<CollectionTranslationEntity>

    @Query("SELECT * FROM collection_translations WHERE lang IN (:langCodes)")
    fun getCollectionTranslationsFlow(langCodes: List<Int>): Flow<List<CollectionTranslationEntity>>

    @Query(
        """
            SELECT books.*, COUNT(hadiths.id) AS hadith_count
            FROM books
            LEFT JOIN hadiths
                ON hadiths.book_id = books.id
            WHERE books.collection_id = :collectionId
            GROUP BY books.id
            ORDER BY books.number + 0
        """
    )
    suspend fun getBooksForCollection(collectionId: Int): List<BookWithHadithCount>

    @Query(
        """
            SELECT books.*, COUNT(hadiths.id) AS hadith_count
            FROM books
            LEFT JOIN hadiths
                ON hadiths.book_id = books.id
            WHERE books.id = :bookId
        """
    )
    suspend fun getBookById(bookId: Int): BookWithHadithCount?

    @Query(
        """
            SELECT books.*, COUNT(hadiths.id) AS hadith_count
            FROM books
            LEFT JOIN hadiths
                ON hadiths.book_id = books.id
            WHERE books.id IN (:bookIds)
            GROUP BY books.id
        """
    )
    suspend fun getBooksByIds(bookIds: List<Int>): List<BookWithHadithCount>

    @Query("SELECT * FROM book_translations WHERE book_id IN (:bookIds) AND lang IN (:langCodes)")
    suspend fun getBookTranslations(
        bookIds: List<Int>,
        langCodes: List<Int>,
    ): List<BookTranslationEntity>

    @Query("SELECT * FROM hadiths WHERE hadiths.id = :id")
    suspend fun getHadithById(id: Int): HadithEntity?

    @Query("SELECT id FROM hadiths ORDER BY id")
    suspend fun getAllHadithIds(): IntArray

    @Query("SELECT id FROM hadiths WHERE id = :urn LIMIT 1")
    suspend fun getHadithIdByUrn(urn: Int): Int?

    @Query("SELECT * FROM hadiths WHERE hadiths.id IN (:ids)")
    suspend fun getHadithsByIds(ids: List<Int>): List<HadithEntity>

    @Query("SELECT related_hadith_id FROM hadith_related WHERE hadith_id = :hadithId")
    suspend fun getRelatedHadithIds(hadithId: Int): List<Int>

    @Query("SELECT hadith_id FROM hadith_related WHERE hadith_id IN (:hadithIds) GROUP BY hadith_id")
    suspend fun getHadithIdsWithRelated(hadithIds: List<Int>): List<Int>

    @Query("SELECT COUNT(*) FROM hadith_related WHERE hadith_id = :hadithId")
    suspend fun countRelatedHadiths(hadithId: Int): Int

    @Query("SELECT * FROM hadith_contents WHERE hadith_id IN (:hadithIds) AND lang IN (:langCodes)")
    suspend fun getHadithContents(
        hadithIds: List<Int>,
        langCodes: List<Int>,
    ): List<HadithContentEntity>

    @Query("SELECT * FROM hadith_grades WHERE hadith_id IN (:hadithIds) AND lang IN (:langCodes)")
    suspend fun getHadithGrades(
        hadithIds: List<Int>,
        langCodes: List<Int>,
    ): List<HadithGradeEntity>

    @Query("SELECT id AS urn, id FROM hadiths WHERE id IN (:urns)")
    suspend fun getHadithIdsByUrns(urns: List<Int>): List<HadithIdUrnLookup>

    @Query("SELECT id AS urn, id, collection_id FROM hadiths WHERE id IN (:urns)")
    suspend fun getHadithRefMetaByUrns(urns: List<Int>): List<HadithRefMeta>

    @Query("SELECT id AS urn, id, collection_id FROM hadiths WHERE id IN (:ids)")
    suspend fun getHadithRefMetaByIds(ids: List<Int>): List<HadithRefMeta>

    @Query("SELECT id FROM hadiths WHERE collection_id = :collectionId")
    suspend fun getHadithIdsForCollection(collectionId: Int): List<Int>

    @Query("SELECT DISTINCT lang FROM hadith_contents ORDER BY lang")
    suspend fun getSearchIndexLangCodes(): List<Int>

    @Query(
        """
        SELECT
            h.id AS hadith_id,
            h.collection_id AS collection_id,
            hc.lang AS lang_code,
            hc.blocks AS blocks
        FROM hadith_contents AS hc
        INNER JOIN hadiths AS h ON h.id = hc.hadith_id
        WHERE hc.lang = :langCode AND hc.hadith_id > :afterHadithId
        ORDER BY hc.hadith_id ASC
        LIMIT :limit
        """
    )
    suspend fun getSearchIndexSourceRows(
        langCode: Int,
        afterHadithId: Int,
        limit: Int,
    ): List<SearchIndexSourceRow>

    @Query(
        """
        SELECT COUNT(*) || ':' || COALESCE(SUM(LENGTH(blocks)), 0)
        FROM hadith_contents
        WHERE lang = :langCode
        """
    )
    suspend fun getSearchIndexFingerprint(langCode: Int): String

    @Query("SELECT * FROM hadiths WHERE book_id = :bookId ORDER BY id")
    suspend fun getHadithsForBook(bookId: Int): List<HadithEntity>

    @Query(
        """
            SELECT
                hadiths.id AS hadithId,
                hadiths.book_id AS bookId,
                hadiths.number AS number
            FROM hadiths
            WHERE hadiths.book_id = :bookId
            ORDER BY hadiths.id
        """
    )
    suspend fun getHadithNavigationItemsForBook(bookId: Int): List<HadithNavigationItem>

    @Query("SELECT COUNT(*) FROM hadiths WHERE book_id = :bookId")
    suspend fun getHadithCountForBook(bookId: Int): Int

    @Query("SELECT id FROM hadiths WHERE book_id = :bookId ORDER BY id DESC LIMIT 1")
    suspend fun getLastHadithIdForBook(bookId: Int): Int?

    @Query(
        """
            SELECT COUNT(*)
            FROM hadiths AS h
            WHERE h.book_id = :bookId
                AND (
                    (:hasGradeFilter = 1 AND EXISTS (
                        SELECT 1 FROM hadith_grades AS g
                        WHERE g.hadith_id = h.id AND g.grade_id IN (:gradeIds)
                    ))
                    OR (:includeUngraded = 1 AND NOT EXISTS (
                        SELECT 1 FROM hadith_grades AS g
                        WHERE g.hadith_id = h.id
                    ))
                )
        """
    )
    suspend fun getHadithCountForBookFiltered(
        bookId: Int,
        gradeIds: List<String>,
        hasGradeFilter: Boolean,
        includeUngraded: Boolean,
    ): Int

    @Query(
        """
            SELECT COUNT(*)
            FROM hadiths
            WHERE book_id = :bookId
                AND id < :hadithId
        """
    )
    suspend fun getHadithOffsetInBook(bookId: Int, hadithId: Int): Int

    @Query(
        """
            SELECT COUNT(*)
            FROM hadiths AS h
            WHERE h.book_id = :bookId
                AND h.id < :hadithId
                AND (
                    (:hasGradeFilter = 1 AND EXISTS (
                        SELECT 1 FROM hadith_grades AS g
                        WHERE g.hadith_id = h.id AND g.grade_id IN (:gradeIds)
                    ))
                    OR (:includeUngraded = 1 AND NOT EXISTS (
                        SELECT 1 FROM hadith_grades AS g
                        WHERE g.hadith_id = h.id
                    ))
                )
        """
    )
    suspend fun getHadithOffsetInBookFiltered(
        bookId: Int,
        hadithId: Int,
        gradeIds: List<String>,
        hasGradeFilter: Boolean,
        includeUngraded: Boolean,
    ): Int

    @Query("SELECT * FROM hadiths WHERE book_id = :bookId ORDER BY id LIMIT :limit OFFSET :offset")
    suspend fun getHadithsForBookPage(
        bookId: Int,
        limit: Int,
        offset: Int,
    ): List<HadithEntity>

    @Query(
        """
            SELECT h.*
            FROM hadiths AS h
            WHERE h.book_id = :bookId
                AND (
                    (:hasGradeFilter = 1 AND EXISTS (
                        SELECT 1 FROM hadith_grades AS g
                        WHERE g.hadith_id = h.id AND g.grade_id IN (:gradeIds)
                    ))
                    OR (:includeUngraded = 1 AND NOT EXISTS (
                        SELECT 1 FROM hadith_grades AS g
                        WHERE g.hadith_id = h.id
                    ))
                )
            ORDER BY h.id
            LIMIT :limit OFFSET :offset
        """
    )
    suspend fun getHadithsForBookPageFiltered(
        bookId: Int,
        limit: Int,
        offset: Int,
        gradeIds: List<String>,
        hasGradeFilter: Boolean,
        includeUngraded: Boolean,
    ): List<HadithEntity>

    @Query(
        """
            SELECT EXISTS(
                SELECT 1
                FROM hadiths AS h
                WHERE h.id = :hadithId
                    AND h.book_id = :bookId
                    AND (
                        (:hasGradeFilter = 1 AND EXISTS (
                            SELECT 1 FROM hadith_grades AS g
                            WHERE g.hadith_id = h.id AND g.grade_id IN (:gradeIds)
                        ))
                        OR (:includeUngraded = 1 AND NOT EXISTS (
                            SELECT 1 FROM hadith_grades AS g
                            WHERE g.hadith_id = h.id
                        ))
                    )
            )
        """
    )
    suspend fun hadithMatchesGradeFilter(
        bookId: Int,
        hadithId: Int,
        gradeIds: List<String>,
        hasGradeFilter: Boolean,
        includeUngraded: Boolean,
    ): Boolean

    @Query(
        """
            SELECT
                hadiths.id AS hadithId,
                hadiths.book_id AS bookId,
                hadiths.number AS number
            FROM hadiths
            WHERE hadiths.book_id = :bookId
                AND (
                    (:hasGradeFilter = 1 AND EXISTS (
                        SELECT 1 FROM hadith_grades AS g
                        WHERE g.hadith_id = hadiths.id AND g.grade_id IN (:gradeIds)
                    ))
                    OR (:includeUngraded = 1 AND NOT EXISTS (
                        SELECT 1 FROM hadith_grades AS g
                        WHERE g.hadith_id = hadiths.id
                    ))
                )
            ORDER BY hadiths.id
        """
    )
    suspend fun getHadithNavigationItemsForBookFiltered(
        bookId: Int,
        gradeIds: List<String>,
        hasGradeFilter: Boolean,
        includeUngraded: Boolean,
    ): List<HadithNavigationItem>

    @Query(
        """
            SELECT COUNT(*)
            FROM hadiths AS h
            WHERE h.book_id = :bookId
                AND NOT EXISTS (
                    SELECT 1 FROM hadith_grades AS g WHERE g.hadith_id = h.id
                )
        """
    )
    suspend fun getBookUngradedCount(bookId: Int): Int

    @Query("SELECT * FROM chapters WHERE book_id = :bookId")
    suspend fun getChaptersForBook(bookId: Int): List<ChapterEntity>

    @Query("SELECT * FROM chapter_translations WHERE chapter_id IN (:chapterIds) AND lang IN (:langCodes)")
    suspend fun getChapterTranslations(
        chapterIds: List<Int>,
        langCodes: List<Int>,
    ): List<ChapterTranslationEntity>

    @Query("SELECT * FROM hadith_references WHERE hadith_id IN (:hadithIds) AND type = 'sunnahcom_reference'")
    suspend fun getPrimaryReferencesForHadiths(hadithIds: List<Int>): List<HadithReferenceEntity>

    @Query("SELECT * FROM hadith_references WHERE hadith_id = :hadithId")
    suspend fun getReferencesForHadith(hadithId: Int): List<HadithReferenceEntity>

    @Query("SELECT COUNT(*) FROM hadith_narrators WHERE hadith_id = :hadithId")
    suspend fun countNarratorsForHadith(hadithId: Int): Int

    @Query("SELECT hadith_id FROM hadith_narrators WHERE hadith_id IN (:hadithIds) GROUP BY hadith_id")
    suspend fun getHadithIdsWithNarrators(hadithIds: List<Int>): List<Int>

    @Query(
        """
            SELECT narrator_id FROM hadith_narrators
            WHERE hadith_id = :hadithId AND source = :source
            ORDER BY position DESC
        """
    )
    suspend fun getNarratorIdsForHadith(
        hadithId: Int,
        source: Int = NarratorSource.NARRATOR_SOURCE_SCHOLARS.number,
    ): List<Int>

    // ────────────────────────────────────────────────────────────────────────

    @Query(
        """
        SELECT h.id FROM hadiths AS h
        WHERE NOT EXISTS (
            SELECT 1 FROM hadith_grades AS g WHERE g.hadith_id = h.id
        )
        OR EXISTS (
            SELECT 1 FROM hadith_grades AS g
            WHERE g.hadith_id = h.id AND g.grade_id LIKE 'sahih%'
        )
        ORDER BY RANDOM()
        LIMIT 1
        """
    )
    suspend fun getRandomSahihHadithId(): Int?
}
