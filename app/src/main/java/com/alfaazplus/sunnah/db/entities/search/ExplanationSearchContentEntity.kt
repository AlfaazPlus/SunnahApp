package com.alfaazplus.sunnah.db.entities.search

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "explanation_search_content",
    indices = [
        Index(value = ["explanation_id", "lang"], unique = true),
    ],
)
data class ExplanationSearchContentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,

    @ColumnInfo(name = "lang")
    val lang: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "body")
    val body: String,
)
