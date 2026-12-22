package com.alfaazplus.sunnah.db.entities.explanations

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "explanations")
data class ExplanationEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int,
    @ColumnInfo(name = "grade_id")
    val gradeId: String,
    @ColumnInfo(name = "references_raw")
    val referencesRaw: String,
)
