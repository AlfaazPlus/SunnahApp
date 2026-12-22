package com.alfaazplus.sunnah.db.entities.explanations

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "explanation_categories",
    foreignKeys = [
        ForeignKey(
            entity = ExplanationCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["parent_id", "id"], name = "idx_exp_categories_parent"),
    ],
)
data class ExplanationCategoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int,
    @ColumnInfo(name = "parent_id")
    val parentId: Int?,
    @ColumnInfo(name = "count")
    val count: Int,
)
