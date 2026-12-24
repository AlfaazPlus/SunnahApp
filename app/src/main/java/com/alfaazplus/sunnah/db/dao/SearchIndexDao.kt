package com.alfaazplus.sunnah.db.dao

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.alfaazplus.sunnah.db.entities.search.ExplanationSearchContentEntity
import com.alfaazplus.sunnah.db.entities.search.SearchContentEntity
import com.alfaazplus.sunnah.db.entities.search.SearchIndexMetaEntity
import com.alfaazplus.sunnah.ui.search.SearchIndexMatchRow

data class ExplanationSearchMatchRow(
    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,
    @ColumnInfo(name = "matched_lang")
    val matchedLang: String,
    @ColumnInfo(name = "matched_body")
    val matchedBody: String,
)

@Dao
interface SearchIndexDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContent(entities: List<SearchContentEntity>)

    @Upsert
    suspend fun upsertMeta(meta: SearchIndexMetaEntity)

    @Query("SELECT fingerprint FROM search_index_meta WHERE `key` = :key")
    suspend fun getFingerprint(key: String): String?

    @Query("DELETE FROM search_fts WHERE rowid IN (SELECT id FROM search_content WHERE langCode = :langCode)")
    suspend fun deleteFtsForLang(langCode: String)

    @Query("DELETE FROM search_content WHERE langCode = :langCode")
    suspend fun deleteContentForLang(langCode: String)

    @Query("DELETE FROM search_index_meta WHERE `key` = :key")
    suspend fun deleteMeta(key: String)

    @Query("INSERT INTO search_fts(search_fts) VALUES('rebuild')")
    suspend fun rebuildFtsIndex()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExplanationContent(entities: List<ExplanationSearchContentEntity>)

    @Query("DELETE FROM explanation_search_fts WHERE rowid IN (SELECT id FROM explanation_search_content WHERE lang = :langCode)")
    suspend fun deleteExplanationFtsForLang(langCode: String)

    @Query("DELETE FROM explanation_search_content WHERE lang = :langCode")
    suspend fun deleteExplanationContentForLang(langCode: String)

    @Query("INSERT INTO explanation_search_fts(explanation_search_fts) VALUES('rebuild')")
    suspend fun rebuildExplanationFtsIndex()

    @Transaction
    suspend fun removeExplanationLang(langCode: String) {
        deleteExplanationFtsForLang(langCode)
        deleteExplanationContentForLang(langCode)
        deleteMeta(explanationMetaKey(langCode))
    }

    @Query(
        """
        SELECT COUNT(*)
        FROM (
            SELECT c.explanation_id
            FROM explanation_search_fts
            INNER JOIN explanation_search_content AS c ON c.id = explanation_search_fts.rowid
            WHERE explanation_search_fts MATCH :matchQuery
            GROUP BY c.explanation_id
        )
        """
    )
    suspend fun countExplanationMatches(matchQuery: String): Int

    @Query(
        """
        SELECT explanation_id, matched_lang, matched_body
        FROM (
            SELECT
                c.explanation_id AS explanation_id,
                c.lang AS matched_lang,
                substr(c.body, 1, 600) AS matched_body,
                explanation_search_fts.rank AS relevance,
                ROW_NUMBER() OVER (
                    PARTITION BY c.explanation_id
                    ORDER BY explanation_search_fts.rank,
                        CASE c.lang
                            WHEN :displayLangCode THEN 0
                            WHEN 'en' THEN 1
                            WHEN 'ar' THEN 2
                            ELSE 3
                        END
                ) AS row_num
            FROM explanation_search_fts
            INNER JOIN explanation_search_content AS c ON c.id = explanation_search_fts.rowid
            WHERE explanation_search_fts MATCH :matchQuery
                AND explanation_search_fts.rank MATCH 'bm25(0.0, 0.0, 5.0, 1.0)'
        ) AS ranked
        WHERE row_num = 1
        ORDER BY relevance,
            CASE matched_lang
                WHEN :displayLangCode THEN 0
                WHEN 'en' THEN 1
                WHEN 'ar' THEN 2
                ELSE 3
            END,
            explanation_id
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun searchExplanationMatches(
        matchQuery: String,
        displayLangCode: String,
        limit: Int,
        offset: Int,
    ): List<ExplanationSearchMatchRow>

    @Transaction
    suspend fun replaceLang(
        langCode: String,
        entities: List<SearchContentEntity>,
        fingerprint: String,
    ) {
        removeLang(langCode)
        if (entities.isNotEmpty()) {
            insertContent(entities)
        }
        upsertMeta(SearchIndexMetaEntity(metaKey(langCode), fingerprint))
    }

    @Transaction
    suspend fun removeLang(langCode: String) {
        deleteFtsForLang(langCode)
        deleteContentForLang(langCode)
        deleteMeta(metaKey(langCode))
    }

    @Query(
        """
        SELECT COUNT(*)
        FROM (
            SELECT c.hadith_id
            FROM search_fts
            INNER JOIN search_content AS c ON c.id = search_fts.rowid
            WHERE search_fts MATCH :matchQuery
                AND (:collectionCount = 0 OR c.collection_id IN (:collectionIds))
            GROUP BY c.hadith_id
        )
        """
    )
    suspend fun countHadithMatches(
        matchQuery: String,
        collectionIds: List<String>,
        collectionCount: Int,
    ): Int

    @Query(
        """
        SELECT hadith_id, matched_lang, matched_text
        FROM (
            SELECT
                c.hadith_id AS hadith_id,
                c.langCode AS matched_lang,
                c.text AS matched_text,
                search_fts.rank AS relevance,
                ROW_NUMBER() OVER (
                    PARTITION BY c.hadith_id
                    ORDER BY search_fts.rank,
                        CASE c.langCode
                            WHEN :displayLangCode THEN 0
                            WHEN 'en' THEN 1
                            WHEN 'ar' THEN 2
                            ELSE 3
                        END
                ) AS row_num
            FROM search_fts
            INNER JOIN search_content AS c ON c.id = search_fts.rowid
            WHERE search_fts MATCH :matchQuery
                AND (:collectionCount = 0 OR c.collection_id IN (:collectionIds))
        ) AS ranked
        WHERE row_num = 1
        ORDER BY relevance,
            CASE matched_lang
                WHEN :displayLangCode THEN 0
                WHEN 'en' THEN 1
                WHEN 'ar' THEN 2
                ELSE 3
            END,
            hadith_id
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun searchHadithMatches(
        matchQuery: String,
        collectionIds: List<String>,
        collectionCount: Int,
        displayLangCode: String,
        limit: Int,
        offset: Int,
    ): List<SearchIndexMatchRow>

    companion object {
        fun metaKey(langCode: String): String = "lang:$langCode"
        fun explanationMetaKey(langCode: String): String = "exp:$langCode"
    }
}
