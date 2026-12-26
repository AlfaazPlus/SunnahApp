package com.alfaazplus.sunnah.db.entities.userdata.v2

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import java.util.Date

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["query_key"], unique = true)],
)
data class SearchHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "query")
    val query: String,
    @ColumnInfo(name = "query_key")
    val queryKey: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Date = Date(),
)
