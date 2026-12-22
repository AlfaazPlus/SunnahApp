package com.alfaazplus.sunnah.db.entities.search

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Fts5
import androidx.room3.FtsOptions

@Fts5(
    contentEntity = ExplanationSearchContentEntity::class,
    contentRowId = "id",
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    tokenizerArgs = ["remove_diacritics", "2"],
    notIndexed = ["lang", "explanation_id"],
    hasColumnSize = false,
    // COLUMN detail skips per-position offsets to keep the index compact while preserving
    // column-weighted bm25 ranking (title > body).
    detail = FtsOptions.Detail.COLUMN,
)
@Entity(tableName = "explanation_search_fts")
data class ExplanationSearchFtsEntity(
    @ColumnInfo(name = "lang")
    val lang: String,

    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "body")
    val body: String,
)
