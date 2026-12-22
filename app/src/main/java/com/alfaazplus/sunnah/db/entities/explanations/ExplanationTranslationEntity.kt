package com.alfaazplus.sunnah.db.entities.explanations

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

@Entity(
    tableName = "explanation_translations",
    primaryKeys = ["explanation_id", "lang"],
    foreignKeys = [
        ForeignKey(
            entity = ExplanationEntity::class,
            parentColumns = ["id"],
            childColumns = ["explanation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["lang"], name = "idx_exp_tr_lang"),
    ],
)
data class ExplanationTranslationEntity(
    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,
    @ColumnInfo(name = "lang")
    val lang: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "blocks_json")
    val blocksJson: String,
    @ColumnInfo(name = "explanation")
    val explanation: String,
    @ColumnInfo(name = "hints_json")
    val hintsJson: String,
    @ColumnInfo(name = "grade_label")
    val gradeLabel: String,
    @ColumnInfo(name = "attribution")
    val attribution: String,
)
