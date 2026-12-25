package com.alfaazplus.sunnah.ui.search

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.text.AnnotatedString
import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import com.alfaazplus.sunnah.db.entities.v2.BookEntity



/** Room paging projection; mapped to [HadithSearchResult] in the repository. */
data class HadithSearchRow(
    @ColumnInfo(name = "hadith_id") val hadithId: Int,
    @ColumnInfo(name = "book_id") val bookId: Int,
    @ColumnInfo(name = "collection_id") val collectionId: Int,
    @ColumnInfo(name = "collection_key") val collectionKey: String,
    @ColumnInfo(name = "hadith_number") val hadithNumber: String?,
    @ColumnInfo(name = "collection_name") val collectionName: String,
    @ColumnInfo(name = "blocks_json") val blocksJson: String,
    @ColumnInfo(name = "matched_lang") val matchedLang: String,
)

data class SearchIndexSourceRow(
    @ColumnInfo(name = "hadith_id") val hadithId: Int,
    @ColumnInfo(name = "collection_id") val collectionId: Int,
    @ColumnInfo(name = "lang_code") val langCode: Int,
    @ColumnInfo(name = "blocks") val blocks: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SearchIndexSourceRow) return false

        return hadithId == other.hadithId &&
            collectionId == other.collectionId &&
            langCode == other.langCode &&
            blocks.contentEquals(other.blocks)
    }

    override fun hashCode(): Int {
        var result = hadithId
        result = 31 * result + collectionId
        result = 31 * result + langCode
        result = 31 * result + blocks.contentHashCode()
        return result
    }
}

data class SearchIndexMatchRow(
    @ColumnInfo(name = "hadith_id") val hadithId: Int,
    @ColumnInfo(name = "matched_lang") val matchedLang: String,
    @ColumnInfo(name = "matched_text") val matchedText: String,
)

data class HadithSearchResult(
    val hadithId: Int,
    val bookId: Int,
    val collectionId: Int,
    val collectionKey: String,
    val numbering: AnnotatedString,
    val matchedLang: String,
    val snippetText: AnnotatedString,
) {
    override fun equals(other: Any?) =
        this === other || (other is HadithSearchResult && hadithId == other.hadithId)

    override fun hashCode(): Int = hadithId
}

data class BooksSearchResult(
    @Embedded val book: BookEntity,
    @ColumnInfo(name = "collection_key") val collectionKey: String,
    @ColumnInfo(name = "collection_name") val collectionName: String,
    @ColumnInfo(name = "lang_code") val langCode: Int,
    @ColumnInfo(name = "title") val title: String?,
    @ColumnInfo(name = "title_ar") val titleAr: String?,
    @ColumnInfo(name = "hadith_count") val hadithCount: Int,
)

data class HadithSearchQuickResult(
    @ColumnInfo(name = "hadith_id") val hadithId: Int,
    @ColumnInfo(name = "book_id") val bookId: Int,
    @ColumnInfo(name = "collection_id") val collectionId: Int,
    @ColumnInfo(name = "collection_key") val collectionKey: String,
    @ColumnInfo(name = "hadith_number") val hadithNumber: String?,
    @ColumnInfo(name = "collection_name") val collectionName: String,
    @ColumnInfo(name = "book_number") val bookNumber: String?,
    @ColumnInfo(name = "book_title") val bookTitle: String?,
    @ColumnInfo(name = "hadith_order") val hadithOrder: Int,
)

data class BookSearchQuickResult(
    @ColumnInfo(name = "book_id") val bookId: Int,
    @ColumnInfo(name = "collection_id") val collectionId: Int,
    @ColumnInfo(name = "collection_key") val collectionKey: String,
    @ColumnInfo(name = "book_number") val bookNumber: String?,
    @ColumnInfo(name = "collection_name") val collectionName: String,
    @ColumnInfo(name = "book_title") val bookTitle: String?,
)
