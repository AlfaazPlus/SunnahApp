package com.alfaazplus.sunnah.db.entities.v2

import androidx.core.text.parseAsHtml
import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Ignore
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.alfaazplus.sunnah.api.JsonHelper
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Entity(
    tableName = "hadiths",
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
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapter_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["collection_id"]),
        Index(value = ["book_id"]),
        Index(value = ["chapter_id"]),
        Index(value = ["number"]),
    ],
)
data class HadithEntity(
    /**
     * Canonical hadith URN (unique positive int32 across all corpora).
     */
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int,
    @ColumnInfo(name = "collection_id")
    val collectionId: Int,
    @ColumnInfo(name = "book_id")
    val bookId: Int,
    @ColumnInfo(name = "chapter_id")
    val chapterId: Int?,
    @ColumnInfo(name = "number")
    val number: String?,
) {
    @get:Ignore
    val urn: Long get() = id.toLong()
}

enum class HadithBlockType(val type: String) {
    NARRATOR("narrator"),
    SANAD("sanad"),
    MATN("matn"),
    COMMENTARY("commentary"),
    NOTE("note"),
    TRANSLATION("translation"),
    UNKNOWN("unknown");

    companion object {
        fun fromValue(value: String): HadithBlockType = entries.find { it.type == value } ?: UNKNOWN
    }
}

@Serializable
data class HadithBlock(
    @SerialName("type")
    private val _type: String,
    @SerialName("text")
    val text: String? = null,
) {
    @Transient
    val type = HadithBlockType.fromValue(_type)
}

@Entity(
    tableName = "hadith_contents",
    primaryKeys = ["hadith_id", "lang"],
    foreignKeys = [
        ForeignKey(
            entity = HadithEntity::class,
            parentColumns = ["id"],
            childColumns = ["hadith_id"],
        ),
    ],
)
data class HadithContentEntity(
    @ColumnInfo(name = "hadith_id")
    val hadithId: Int,
    @ColumnInfo(name = "lang")
    val lang: Int,
    @ColumnInfo(name = "blocks")
    val blocksBlob: ByteArray,
) {
    @get:Ignore
    val blocks: List<HadithBlock> by lazy {
        HadithBlocksCodec.decode(blocksBlob)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HadithContentEntity) return false

        return hadithId == other.hadithId &&
            lang == other.lang &&
            blocksBlob.contentEquals(other.blocksBlob)
    }

    override fun hashCode(): Int {
        var result = hadithId
        result = 31 * result + lang
        result = 31 * result + blocksBlob.contentHashCode()
        return result
    }
}
