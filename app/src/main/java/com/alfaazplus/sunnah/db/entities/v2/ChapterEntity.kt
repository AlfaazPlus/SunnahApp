package com.alfaazplus.sunnah.db.entities.v2

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collection_id"],
        ),
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["book_id"],
        ),
    ],
    indices = [Index(value = ["collection_id"]), Index(value = ["book_id"])],
)
data class ChapterEntity(
    /**
     * Global unique chapter id.
     */
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int,
    @ColumnInfo(name = "collection_id")
    val collectionId: Int,
    @ColumnInfo(name = "book_id")
    val bookId: Int,
    @ColumnInfo(name = "number")
    val number: String?,
)

@Entity(
    tableName = "chapter_translations", primaryKeys = ["chapter_id", "lang"], foreignKeys = [ForeignKey(
        entity = ChapterEntity::class, parentColumns = ["id"], childColumns = ["chapter_id"]
    )]
)
data class ChapterTranslationEntity(
    @ColumnInfo(name = "chapter_id")
    val chapterId: Int,
    @ColumnInfo(name = "lang")
    val lang: Int,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "intro")
    val intro: String?,
)
