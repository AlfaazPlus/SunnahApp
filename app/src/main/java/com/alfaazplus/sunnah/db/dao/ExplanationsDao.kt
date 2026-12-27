package com.alfaazplus.sunnah.db.dao

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Ignore
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryLinkEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryTranslationEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationHadithLinkEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.db.entities.v2.HadithBlocksCodec

data class ExplanationSummaryRow(
    @ColumnInfo(name = "id")
    val id: Int,
    @ColumnInfo(name = "grade_id")
    val gradeId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "lang")
    val lang: String,
    @ColumnInfo(name = "grade_label")
    val gradeLabel: String,
)

data class ExplanationSearchSourceRow(
    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,
    @ColumnInfo(name = "lang")
    val lang: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "blocks")
    val blocksBlob: ByteArray,
    @ColumnInfo(name = "explanation")
    val explanation: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExplanationSearchSourceRow) return false

        return explanationId == other.explanationId &&
            lang == other.lang &&
            title == other.title &&
            blocksBlob.contentEquals(other.blocksBlob) &&
            explanation == other.explanation
    }

    override fun hashCode(): Int {
        var result = explanationId
        result = 31 * result + lang.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + blocksBlob.contentHashCode()
        result = 31 * result + explanation.hashCode()

        return result
    }
}

data class ExplanationSearchSnippetRow(
    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,
    @ColumnInfo(name = "snippet_body")
    val snippetBody: String,
)

data class ExplanationHotdRow(
    @ColumnInfo(name = "id")
    val id: Int,
    @ColumnInfo(name = "lang")
    val lang: String,
    @ColumnInfo(name = "grade_id")
    val gradeId: String,
    @ColumnInfo(name = "blocks")
    val blocksBlob: ByteArray,
) {
    @get:Ignore
    val blocks: List<HadithBlock> by lazy {
        HadithBlocksCodec.decode(blocksBlob)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExplanationHotdRow) return false

        return id == other.id &&
            lang == other.lang &&
            gradeId == other.gradeId &&
            blocksBlob.contentEquals(other.blocksBlob)
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + lang.hashCode()
        result = 31 * result + gradeId.hashCode()
        result = 31 * result + blocksBlob.contentHashCode()

        return result
    }
}

@Dao
interface ExplanationsDao {
    // --- Queries ---

    @Query("SELECT * FROM explanation_categories ORDER BY id ASC")
    suspend fun getAllCategories(): List<ExplanationCategoryEntity>

    @Query("SELECT id FROM explanation_categories ORDER BY id ASC")
    suspend fun getAllCategoryIds(): IntArray

    @Query(
        "SELECT l.explanation_id " +
            "FROM explanation_category_links l " +
            "INNER JOIN explanations e ON e.id = l.explanation_id " +
            "WHERE l.category_id = :categoryId " +
            "AND (:hasGradeFilter = 0 OR e.grade_id IN (:gradeIds))"
    )
    suspend fun getExplanationIdsForCategory(
        categoryId: Int,
        gradeIds: List<String>,
        hasGradeFilter: Int,
    ): IntArray

    @Query(
        "SELECT e.id " +
            "FROM explanations e " +
            "WHERE EXISTS (SELECT 1 FROM explanation_hadith_links hl WHERE hl.explanation_id = e.id) " +
            "AND (:hasGradeFilter = 0 OR e.grade_id IN (:gradeIds))"
    )
    suspend fun getHadithLinkedExplanationIds(
        gradeIds: List<String>,
        hasGradeFilter: Int,
    ): IntArray

    @Query("SELECT id FROM explanations ORDER BY id ASC")
    suspend fun getAllExplanationIds(): IntArray

    @Query("SELECT * FROM explanation_category_translations WHERE lang IN (:langCodes)")
    suspend fun getCategoryTranslationsForLanguages(langCodes: List<String>): List<ExplanationCategoryTranslationEntity>

    @Query("SELECT * FROM explanations WHERE id = :explanationId LIMIT 1")
    suspend fun getExplanationById(explanationId: Int): ExplanationEntity?

    @Query("SELECT * FROM explanation_translations WHERE explanation_id = :explanationId AND lang IN (:langCodes)")
    suspend fun getTranslationsForExplanation(
        explanationId: Int,
        langCodes: List<String>,
    ): List<ExplanationTranslationEntity>

    @Query("SELECT COUNT(*) FROM explanations")
    suspend fun getTotalExplanationCount(): Int

    @Query("SELECT id FROM explanations ORDER BY id ASC LIMIT 1 OFFSET :offset")
    suspend fun getExplanationIdByOffset(offset: Int): Int?

    @Query(
        "SELECT COUNT(*) " +
            "FROM explanation_translations t " +
            "INNER JOIN explanations e ON e.id = t.explanation_id " +
            "WHERE t.lang = :lang AND e.grade_id IN (:gradeIds) " +
            "AND EXISTS (SELECT 1 FROM explanation_hadith_links hl WHERE hl.explanation_id = e.id)"
    )
    suspend fun countHotdCandidates(
        lang: String,
        gradeIds: List<String>,
    ): Int

    @Query(
        "SELECT e.id, t.lang, e.grade_id, t.blocks " +
            "FROM explanation_translations t " +
            "INNER JOIN explanations e ON e.id = t.explanation_id " +
            "WHERE t.lang = :lang AND e.grade_id IN (:gradeIds) " +
            "AND EXISTS (SELECT 1 FROM explanation_hadith_links hl WHERE hl.explanation_id = e.id) " +
            "LIMIT 1 OFFSET :offset"
    )
    suspend fun getHotdCandidateByOffset(
        lang: String,
        gradeIds: List<String>,
        offset: Int,
    ): ExplanationHotdRow?

    @Query(
        "SELECT e.id, t.lang, e.grade_id, t.blocks " +
            "FROM explanation_translations t " +
            "INNER JOIN explanations e ON e.id = t.explanation_id " +
            "WHERE e.id = :explanationId AND t.lang = :lang " +
            "AND EXISTS (SELECT 1 FROM explanation_hadith_links hl WHERE hl.explanation_id = e.id) " +
            "LIMIT 1"
    )
    suspend fun getHotdByIdAndLang(
        explanationId: Int,
        lang: String,
    ): ExplanationHotdRow?

    @Query(
        "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM explanations e " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id AND t.lang = (" +
            "  SELECT t2.lang FROM explanation_translations t2 " +
            "  WHERE t2.explanation_id = e.id AND t2.lang IN (:preferredLang, :fallbackLang, 'ar') " +
            "  ORDER BY CASE t2.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END " +
            "  LIMIT 1" +
            ") " +
            "WHERE e.id = :explanationId LIMIT 1"
    )
    suspend fun getSummaryById(
        explanationId: Int,
        preferredLang: String,
        fallbackLang: String,
    ): ExplanationSummaryRow?

    @Query(
        "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM explanations e " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id AND t.lang = (" +
            "  SELECT t2.lang FROM explanation_translations t2 " +
            "  WHERE t2.explanation_id = e.id AND t2.lang IN (:preferredLang, :fallbackLang, 'ar') " +
            "  ORDER BY CASE t2.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END " +
            "  LIMIT 1" +
            ") " +
            "WHERE e.id IN (:explanationIds)"
    )
    suspend fun getSummariesByIdsWithFallback(
        explanationIds: List<Int>,
        preferredLang: String,
        fallbackLang: String,
    ): List<ExplanationSummaryRow>

    @Query(
        "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM explanation_category_links l " +
            "INNER JOIN explanations e ON e.id = l.explanation_id " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id AND t.lang = (" +
            "  SELECT t2.lang FROM explanation_translations t2 " +
            "  WHERE t2.explanation_id = e.id AND t2.lang IN (:preferredLang, :fallbackLang, 'ar') " +
            "  ORDER BY CASE t2.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END " +
            "  LIMIT 1" +
            ") " +
            "WHERE l.category_id = :categoryId " +
            "AND (:hasGradeFilter = 0 OR e.grade_id IN (:gradeIds)) " +
            "AND (:hasSearch = 0 OR t.title LIKE :searchPattern OR t.explanation LIKE :searchPattern) " +
            "ORDER BY e.id ASC " +
            "LIMIT :limit OFFSET :offset"
    )
    suspend fun getSummariesForCategoryPagedFiltered(
        categoryId: Int,
        preferredLang: String,
        fallbackLang: String,
        gradeIds: List<String>,
        hasGradeFilter: Int,
        hasSearch: Int,
        searchPattern: String,
        limit: Int,
        offset: Int,
    ): List<ExplanationSummaryRow>

    @Query(
        "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM explanations e " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id AND t.lang = (" +
            "  SELECT t2.lang FROM explanation_translations t2 " +
            "  WHERE t2.explanation_id = e.id AND t2.lang IN (:preferredLang, :fallbackLang, 'ar') " +
            "  ORDER BY CASE t2.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END " +
            "  LIMIT 1" +
            ") " +
            "WHERE (EXISTS (" +
            "  SELECT 1 FROM explanation_hadith_links hl WHERE hl.explanation_id = e.id" +
            ")) " +
            "AND (:hasGradeFilter = 0 OR e.grade_id IN (:gradeIds)) " +
            "AND (:hasSearch = 0 OR t.title LIKE :searchPattern OR t.explanation LIKE :searchPattern) " +
            "ORDER BY e.id ASC " +
            "LIMIT :limit OFFSET :offset"
    )
    suspend fun getAllSummariesPagedFiltered(
        preferredLang: String,
        fallbackLang: String,
        gradeIds: List<String>,
        hasGradeFilter: Int,
        hasSearch: Int,
        searchPattern: String,
        limit: Int,
        offset: Int,
    ): List<ExplanationSummaryRow>

    @Query(
        "WITH " +
            "cat_scores AS (" +
            "  SELECT l.explanation_id, SUM(1.0 / (c.count + 1.0)) AS cat_score " +
            "  FROM explanation_category_links l " +
            "  INNER JOIN explanation_categories c ON c.id = l.category_id " +
            "  WHERE l.category_id IN (" +
            "    SELECT l2.category_id FROM explanation_category_links l2 " +
            "    WHERE l2.explanation_id = :explanationId" +
            "  ) " +
            "  AND l.explanation_id != :explanationId " +
            "  GROUP BY l.explanation_id" +
            "), " +
            "hadith_scores AS (" +
            "  SELECT h.explanation_id, COUNT(*) AS hadith_matches " +
            "  FROM explanation_hadith_links h " +
            "  WHERE h.explanation_id != :explanationId " +
            "  AND h.hadith_id IN (" +
            "    SELECT h2.hadith_id FROM explanation_hadith_links h2 " +
            "    WHERE h2.explanation_id = :explanationId" +
            "  ) " +
            "  GROUP BY h.explanation_id" +
            "), " +
            "candidates AS (" +
            "  SELECT explanation_id, 0.0 AS hadith_score, cat_score FROM cat_scores " +
            "  UNION ALL " +
            "  SELECT explanation_id, hadith_matches * 100.0 AS hadith_score, 0.0 AS cat_score FROM hadith_scores" +
            "), " +
            "ranked AS (" +
            "  SELECT explanation_id, SUM(hadith_score + cat_score) AS total_score " +
            "  FROM candidates " +
            "  GROUP BY explanation_id" +
            ") " +
            "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM ranked r " +
            "INNER JOIN explanations e ON e.id = r.explanation_id " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id AND t.lang = (" +
            "  SELECT t2.lang FROM explanation_translations t2 " +
            "  WHERE t2.explanation_id = e.id AND t2.lang IN (:preferredLang, :fallbackLang, 'ar') " +
            "  ORDER BY CASE t2.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END " +
            "  LIMIT 1" +
            ") " +
            "ORDER BY " +
            "  r.total_score DESC, " +
            "  CASE t.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END ASC, " +
            "  ABS(e.id - :explanationId) ASC " +
            "LIMIT :limit"
    )
    suspend fun getRelatedSummaries(
        explanationId: Int,
        preferredLang: String,
        fallbackLang: String,
        limit: Int,
    ): List<ExplanationSummaryRow>

    @Query("SELECT id FROM explanations WHERE id < :explanationId ORDER BY id DESC LIMIT 1")
    suspend fun getPreviousExplanationId(explanationId: Int): Int?

    @Query("SELECT id FROM explanations WHERE id > :explanationId ORDER BY id ASC LIMIT 1")
    suspend fun getNextExplanationId(explanationId: Int): Int?

    @Query("SELECT * FROM explanation_hadith_links WHERE hadith_id IN (:hadithIds)")
    suspend fun getHadithLinksMatching(
        hadithIds: List<Int>,
    ): List<ExplanationHadithLinkEntity>

    @Query(
        "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM explanation_category_links l " +
            "INNER JOIN explanations e ON e.id = l.explanation_id " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id AND t.lang = (" +
            "  SELECT t2.lang FROM explanation_translations t2 " +
            "  WHERE t2.explanation_id = e.id AND t2.lang IN (:preferredLang, :fallbackLang, 'ar') " +
            "  ORDER BY CASE t2.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END " +
            "  LIMIT 1" +
            ") " +
            "WHERE l.category_id = :categoryId " +
            "ORDER BY e.id ASC LIMIT :limit OFFSET :offset"
    )
    suspend fun getSummariesForCategoryPaged(
        categoryId: Int,
        preferredLang: String,
        fallbackLang: String,
        limit: Int,
        offset: Int,
    ): List<ExplanationSummaryRow>

    @Query(
        "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM explanation_hadith_links l " +
            "INNER JOIN explanations e ON e.id = l.explanation_id " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id AND t.lang = (" +
            "  SELECT t2.lang FROM explanation_translations t2 " +
            "  WHERE t2.explanation_id = e.id AND t2.lang IN (:preferredLang, :fallbackLang, 'ar') " +
            "  ORDER BY CASE t2.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END " +
            "  LIMIT 1" +
            ") " +
            "WHERE l.hadith_id = :hadithId " +
            "GROUP BY e.id " +
            "ORDER BY e.id ASC"
    )
    suspend fun getSummariesForHadith(
        hadithId: Int,
        preferredLang: String,
        fallbackLang: String,
    ): List<ExplanationSummaryRow>

    @Query("SELECT * FROM explanation_hadith_links WHERE explanation_id = :explanationId ORDER BY hadith_id ASC")
    suspend fun getHadithLinksForExplanation(explanationId: Int): List<ExplanationHadithLinkEntity>

    @Query("SELECT hadith_id FROM explanation_hadith_links WHERE explanation_id = :explanationId ORDER BY hadith_id ASC LIMIT 1")
    suspend fun getFirstHadithLinkId(explanationId: Int): Int?

    @Query(
        "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM explanations e " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id " +
            "WHERE t.lang IN (:preferredLang, :fallbackLang, 'ar') " +
            "AND (t.title LIKE :pattern OR t.explanation LIKE :pattern) " +
            "GROUP BY e.id " +
            "ORDER BY CASE t.lang WHEN :preferredLang THEN 0 WHEN :fallbackLang THEN 1 ELSE 2 END, e.id ASC " +
            "LIMIT :limit OFFSET :offset"
    )
    suspend fun searchExplanationsPaged(
        pattern: String,
        preferredLang: String,
        fallbackLang: String,
        limit: Int,
        offset: Int,
    ): List<ExplanationSummaryRow>

    @Query("SELECT DISTINCT lang FROM explanation_translations ORDER BY lang ASC")
    suspend fun getAvailableLanguages(): List<String>

    @Query(
        "SELECT COUNT(*) || ':' || COALESCE(SUM(LENGTH(title) + LENGTH(explanation)), 0) " +
            "FROM explanation_translations WHERE lang = :lang"
    )
    suspend fun getSearchIndexFingerprint(lang: String): String

    @Query(
        "SELECT explanation_id, lang, title, blocks, explanation " +
            "FROM explanation_translations " +
            "WHERE lang = :lang AND explanation_id > :afterExplanationId " +
            "ORDER BY explanation_id ASC LIMIT :limit"
    )
    suspend fun getSearchIndexSourceRows(
        lang: String,
        afterExplanationId: Int,
        limit: Int,
    ): List<ExplanationSearchSourceRow>

    @Query(
        "SELECT e.id, e.grade_id, t.title, t.lang, t.grade_label " +
            "FROM explanations e " +
            "INNER JOIN explanation_translations t ON t.explanation_id = e.id AND t.lang = :matchedLang " +
            "WHERE e.id IN (:ids)"
    )
    suspend fun getSummariesByIds(
        ids: List<Int>,
        matchedLang: String,
    ): List<ExplanationSummaryRow>

    @Query(
        "SELECT explanation_id, explanation AS snippet_body " +
            "FROM explanation_translations " +
            "WHERE lang = :matchedLang AND explanation_id IN (:ids)"
    )
    suspend fun getSearchSnippetsByIds(
        ids: List<Int>,
        matchedLang: String,
    ): List<ExplanationSearchSnippetRow>

    // --- Streaming import ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(rows: List<ExplanationCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategoryTranslations(rows: List<ExplanationCategoryTranslationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExplanations(rows: List<ExplanationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranslations(rows: List<ExplanationTranslationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategoryLinks(rows: List<ExplanationCategoryLinkEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHadithLinks(rows: List<ExplanationHadithLinkEntity>)

    // --- Cleanup ---

    @Query("DELETE FROM explanation_category_translations WHERE lang = :lang")
    suspend fun deleteCategoryTranslationsForLang(lang: String)

    @Query("DELETE FROM explanation_translations WHERE lang = :lang")
    suspend fun deleteTranslationsForLang(lang: String)

    suspend fun deleteTranslationData(lang: String) {
        deleteCategoryTranslationsForLang(lang)
        deleteTranslationsForLang(lang)
    }

    @Query("DELETE FROM explanation_hadith_links")
    suspend fun deleteAllHadithLinks()

    @Query("DELETE FROM explanation_category_links")
    suspend fun deleteAllCategoryLinks()

    @Query("DELETE FROM explanation_translations")
    suspend fun deleteAllTranslations()

    @Query("DELETE FROM explanation_category_translations")
    suspend fun deleteAllCategoryTranslations()

    @Query("DELETE FROM explanations")
    suspend fun deleteAllExplanations()

    @Query("DELETE FROM explanation_categories")
    suspend fun deleteAllCategories()

    suspend fun deleteAllBaseData() {
        deleteAllHadithLinks()
        deleteAllCategoryLinks()
        deleteAllTranslations()
        deleteAllCategoryTranslations()
        deleteAllExplanations()
        deleteAllCategories()
    }
}
