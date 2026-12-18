package com.alfaazplus.sunnah.db.entities.topics

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

@Entity(
    tableName = "topic_hadiths",
    primaryKeys = ["topic_id", "hadith_urn"],
    foreignKeys = [
        ForeignKey(
            entity = TopicEntity::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(
            value = ["hadith_urn"],
            name = "idx_topic_hadiths_urn",
        ),
    ],
)
data class TopicHadithEntity(
    @ColumnInfo(name = "topic_id")
    val topicId: Int,
    @ColumnInfo(name = "hadith_urn")
    val hadithUrn: Long,
)
