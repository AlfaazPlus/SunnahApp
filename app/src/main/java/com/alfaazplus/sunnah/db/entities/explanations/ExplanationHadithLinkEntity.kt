package com.alfaazplus.sunnah.db.entities.explanations

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

@Entity(
    tableName = "explanation_hadith_links",
    primaryKeys = ["explanation_id", "hadith_id"],
    foreignKeys = [
        ForeignKey(
            entity = ExplanationEntity::class,
            parentColumns = ["id"],
            childColumns = ["explanation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["hadith_id"], name = "idx_exp_hadith_links_hadith"),
    ],
)
data class ExplanationHadithLinkEntity(
    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,
    @ColumnInfo(name = "hadith_id")
    val hadithId: Int,
)
