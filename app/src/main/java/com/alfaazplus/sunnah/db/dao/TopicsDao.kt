package com.alfaazplus.sunnah.db.dao

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.alfaazplus.sunnah.db.entities.topics.TopicEntity
import com.alfaazplus.sunnah.db.entities.topics.TopicTranslationEntity

data class TopicHadithCountRow(
    @ColumnInfo(name = "topic_id")
    val topicId: Int,
    @ColumnInfo(name = "hadith_count")
    val hadithCount: Int,
)

@Dao
interface TopicsDao {
    @Query("SELECT * FROM topics ORDER BY id ASC")
    suspend fun getAllTopics(): List<TopicEntity>

    @Query("SELECT * FROM topic_translations WHERE lang IN (:langCodes)")
    suspend fun getTranslationsForLanguages(langCodes: List<String>): List<TopicTranslationEntity>

    @Query("SELECT topic_id, COUNT(*) AS hadith_count FROM topic_hadiths GROUP BY topic_id")
    suspend fun getDirectHadithCounts(): List<TopicHadithCountRow>

    @Query("SELECT hadith_urn FROM topic_hadiths WHERE topic_id = :topicId ORDER BY hadith_urn ASC")
    suspend fun getHadithUrnsForTopic(topicId: Int): List<Long>

    @Query(
        "SELECT hadith_urn FROM topic_hadiths WHERE topic_id = :topicId " +
            "ORDER BY hadith_urn ASC LIMIT :limit OFFSET :offset"
    )
    suspend fun getHadithUrnsForTopicPaged(topicId: Int, limit: Int, offset: Int): List<Long>

    @Query("SELECT topic_id FROM topic_hadiths WHERE hadith_urn = :hadithUrn ORDER BY topic_id ASC")
    suspend fun getTopicIdsForHadithUrn(hadithUrn: Long): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTranslations(translations: List<TopicTranslationEntity>)

    @Query("DELETE FROM topic_translations WHERE lang = :lang")
    suspend fun deleteTranslationsForLanguage(lang: String)
}
