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

data class ExplanationSearchMatchRow(
    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,
    @ColumnInfo(name = "matched_lang")
    val matchedLang: String,
)

@Dao
interface SearchIndexDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContent(entities: List<SearchContentEntity>): List<Long>

    @Upsert
    suspend fun upsertMeta(meta: SearchIndexMetaEntity)

    @Query("SELECT fingerprint FROM search_index_meta WHERE `key` = :key")
    suspend fun getFingerprint(key: String): String?

    @Query("SELECT DISTINCT langCode FROM search_content")
    suspend fun getIndexedHadithLangs(): List<String>

    @Query("SELECT DISTINCT lang FROM explanation_search_content")
    suspend fun getIndexedExplanationLangs(): List<String>

    @Query("SELECT id FROM search_content WHERE langCode = :langCode")
    suspend fun getRowIdsForLang(langCode: String): List<Long>

    @Query("DELETE FROM search_content WHERE langCode = :langCode")
    suspend fun deleteContentForLang(langCode: String)

    @Query("DELETE FROM search_index_meta WHERE `key` = :key")
    suspend fun deleteMeta(key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExplanationContent(entities: List<ExplanationSearchContentEntity>): List<Long>

    @Query("SELECT id FROM explanation_search_content WHERE lang = :langCode")
    suspend fun getExplanationRowIdsForLang(langCode: String): List<Long>

    @Query("DELETE FROM explanation_search_content WHERE lang = :langCode")
    suspend fun deleteExplanationContentForLang(langCode: String)

    @Transaction
    suspend fun removeExplanationLangMeta(langCode: String) {
        deleteExplanationContentForLang(langCode)
        deleteMeta(explanationMetaKey(langCode))
    }

    @Transaction
    suspend fun removeLangMeta(langCode: String) {
        deleteContentForLang(langCode)
        deleteMeta(metaKey(langCode))
    }

    companion object {
        fun metaKey(langCode: String): String = "lang:$langCode"
        fun explanationMetaKey(langCode: String): String = "exp:$langCode"
    }
}
