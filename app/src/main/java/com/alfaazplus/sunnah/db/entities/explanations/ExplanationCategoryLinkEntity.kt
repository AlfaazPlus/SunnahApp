package com.alfaazplus.sunnah.db.entities.explanations

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

@Entity(
    tableName = "explanation_category_links",
    primaryKeys = ["category_id", "explanation_id"],
    foreignKeys = [
        ForeignKey(
            entity = ExplanationCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExplanationEntity::class,
            parentColumns = ["id"],
            childColumns = ["explanation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["explanation_id"], name = "idx_exp_cat_links_exp"),
    ],
)
data class ExplanationCategoryLinkEntity(
    @ColumnInfo(name = "category_id")
    val categoryId: Int,
    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,
)
