package com.alfaazplus.sunnah.backup

import kotlinx.serialization.json.JsonObject
import kotlin.time.Instant

const val BACKUP_SCHEMA = "https://schema.alfaazplus.com/sunnah/backup-v1.schema.json"
const val BACKUP_SCHEMA_ASSET = "schemas/backup-v1.schema.json"
const val BACKUP_FORMAT_VERSION = 1
const val BACKUP_FILE_NAME = "sunnahapp-backup.json.gz"
const val BACKUP_MIME_TYPE = "application/gzip"

enum class BackupReadFailure {
    UNREADABLE,
    INVALID,
    UNSUPPORTED_VERSION,
    TOO_LARGE,
}

class BackupReadException(
    val failure: BackupReadFailure,
    message: String? = null,
) : Exception(message)

data class BackupBookmark(
    val id: String?,
    val hadithId: Int,
    val remark: String,
    val createdAt: Instant?,
    val updatedAt: Instant?,
)

data class BackupCollectionItem(
    val hadithId: Int,
    val remark: String,
    val createdAt: Instant?,
    val updatedAt: Instant?,
)

data class BackupCollection(
    val id: String?,
    val name: String,
    val description: String?,
    val iconKey: String?,
    val color: String?,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val timestampsTrusted: Boolean,
    val items: List<BackupCollectionItem>,
)

data class BackupDocument(
    val bookmarks: List<BackupBookmark>?,
    val settings: JsonObject?,
    val collections: List<BackupCollection>?,
)

data class MergeCounts(
    val inserted: Int = 0,
    val updated: Int = 0,
    val unchanged: Int = 0,
    val skipped: Int = 0,
    val conflicts: Int = 0,
) {
    operator fun plus(other: MergeCounts) = MergeCounts(
        inserted + other.inserted,
        updated + other.updated,
        unchanged + other.unchanged,
        skipped + other.skipped,
        conflicts + other.conflicts,
    )
}

enum class BookmarkChange { UPDATE, UNCHANGED, CONFLICT }

/**
 * Newest-wins only when both modification times are known.
 * Identical content is unchanged. Unknown times never overwrite local content.
 */
fun bookmarkChange(
    localUpdatedAt: Instant?,
    incomingUpdatedAt: Instant?,
    sameContent: Boolean,
): BookmarkChange {
    if (localUpdatedAt != null && incomingUpdatedAt != null) {
        val comparison = incomingUpdatedAt.compareTo(localUpdatedAt)
        if (comparison > 0) return if (sameContent) BookmarkChange.UNCHANGED else BookmarkChange.UPDATE
        if (comparison < 0) return BookmarkChange.UNCHANGED
        return if (sameContent) BookmarkChange.UNCHANGED else BookmarkChange.CONFLICT
    }

    return if (sameContent) BookmarkChange.UNCHANGED else BookmarkChange.CONFLICT
}

object ExportKeys {
    const val BOOKMARKS = "bookmarks"
    const val COLLECTIONS = "collections"
    const val SETTINGS = "settings"
}

data class ImportResult(
    val counts: MergeCounts,
    val unsupportedSettings: List<String>,
    val settingsImported: Boolean,
    val localeChanged: Boolean,
)
