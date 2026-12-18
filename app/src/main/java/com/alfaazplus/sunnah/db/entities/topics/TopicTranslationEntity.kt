package com.alfaazplus.sunnah.db.entities.topics

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

@Entity(
    tableName = "topic_translations",
    primaryKeys = ["topic_id", "lang"],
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
            value = ["lang", "name"],
            name = "idx_topic_translations_lang_name",
        ),
    ],
)
data class TopicTranslationEntity(
    @ColumnInfo(name = "topic_id")
    val topicId: Int,
    @ColumnInfo(name = "lang")
    val lang: String,
    @ColumnInfo(name = "name")
    val name: String,
)
