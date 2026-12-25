package com.alfaazplus.sunnah.db.entities.v2

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

enum class CollectionType(val type: String) {
    COLLECTION("collection"),
    SELECTION("selection");

    companion object {
        private val byType: Map<String, CollectionType> = CollectionType.entries.associateBy { it.type }
        fun fromType(type: String): CollectionType = byType[type] ?: error("Unknown hadith reference type: $type")
    }
}

@Entity(
    tableName = "collections",
    indices = [
        Index(value = ["key"], unique = true),
    ],
)
data class CollectionEntity(
    /**
     * Global unique collection id.
     */
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int,
    /**
     * Stable string key (e.g. "bukhari", "muslim") for icons, assets, and deep links.
     */
    @ColumnInfo(name = "key")
    val key: String,
    @ColumnInfo(name = "type")
    val type: CollectionType,
    @ColumnInfo(name = "has_volumes")
    val hasVolumes: Boolean,
    @ColumnInfo(name = "has_books")
    val hasBooks: Boolean,
    @ColumnInfo(name = "has_chapters")
    val hasChapters: Boolean,
    @ColumnInfo(name = "numbering_source")
    val numberingSource: String?,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "collection_translations",
    primaryKeys = ["collection_id", "lang"],
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collection_id"],
        ),
    ],
)
data class CollectionTranslationEntity(
    @ColumnInfo(name = "collection_id")
    val collectionId: Int,
    @ColumnInfo(name = "lang")
    val lang: Int,
    @ColumnInfo(name = "title")
    val title: String?,
    @ColumnInfo(name = "intro")
    val intro: String?,
    @ColumnInfo(name = "description")
    val description: String?,
)
