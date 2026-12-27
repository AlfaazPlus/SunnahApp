package com.alfaazplus.sunnah.backup

import android.content.Context
import com.alfaazplus.sunnah.db.entities.userdata.v2.newStableId
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.repository.userdata.UserRepository

class BackupImportService(
    private val context: Context,
    private val repository: UserRepository,
) {
    private val merger = BackupMerger(repository.dao, repository.database)
    private var cachedSchema: String? = null

    suspend fun exportBytes(scopes: Map<String, Boolean>): ByteArray {
        val profile = DeviceProfile.of(context)
        val bookmarks = if (scopes.includes(ExportKeys.BOOKMARKS)) {
            repository.dao.getAllUserBookmarks().map { bookmark ->
                BackupBookmark(
                    id = bookmark.stableId.ifBlank { newStableId() },
                    hadithId = bookmark.hadithId,
                    remark = bookmark.remark,
                    createdAt = bookmark.createdAt.toBackupInstant(),
                    updatedAt = bookmark.updatedAt.toBackupInstant(),
                )
            }.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        val collections = if (scopes.includes(ExportKeys.COLLECTIONS)) {
            val itemsByCollection = repository.dao.getAllUserCollectionItems()
                .groupBy { it.userCollectionId }

            repository.dao.getAllUserCollections().map { collection ->
                BackupCollection(
                    id = collection.stableId.ifBlank { newStableId() },
                    name = collection.name,
                    description = collection.description,
                    iconKey = collection.iconKey,
                    color = collection.color,
                    createdAt = collection.createdAt.toBackupInstant(),
                    updatedAt = collection.updatedAt.toBackupInstant(),
                    timestampsTrusted = true,
                    items = itemsByCollection[collection.id].orEmpty().map { item ->
                        BackupCollectionItem(
                            hadithId = item.hadithId,
                            remark = item.remark,
                            createdAt = item.createdAt.toBackupInstant(),
                            updatedAt = item.updatedAt.toBackupInstant(),
                        )
                    },
                )
            }.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        val settings = if (scopes.includes(ExportKeys.SETTINGS)) BackupSettings.export(context) else null
        val text = BackupCodec.write(nowInstant(), bookmarks, settings, collections, schema())

        return BackupFiles.gzip(text, profile.ioBufferBytes)
    }

    suspend fun import(bytes: ByteArray, scopes: Map<String, Boolean>): ImportResult {
        val profile = DeviceProfile.of(context)
        val document = BackupCodec.read(
            BackupFiles.decode(bytes, profile.backup, profile.ioBufferBytes),
            schema(),
        )
        val knownIds = repository.hadithDao.getAllHadithIds()
        val bookmarks = if (scopes.includes(ExportKeys.BOOKMARKS)) document.bookmarks else null
        val collections = if (scopes.includes(ExportKeys.COLLECTIONS)) document.collections else null
        val filteredBookmarks = bookmarks?.filter { knownHadith(knownIds, it.hadithId) }
        val filteredCollections = collections?.map { collection ->
            collection.copy(items = collection.items.filter { knownHadith(knownIds, it.hadithId) })
        }
        val skipped = (bookmarks?.size ?: 0) - (filteredBookmarks?.size ?: 0) +
            (collections?.sumOf { it.items.size } ?: 0) -
            (filteredCollections?.sumOf { it.items.size } ?: 0)
        val counts = merger.apply(filteredBookmarks, filteredCollections) + MergeCounts(skipped = skipped)
        val settings = document.settings

        if (!scopes.includes(ExportKeys.SETTINGS) || settings == null) {
            return ImportResult(counts, emptyList(), settingsImported = false, localeChanged = false)
        }

        val applied = BackupSettings.import(context, settings)

        return ImportResult(counts, applied.issues, settingsImported = true, applied.localeChanged)
    }

    private fun schema(): String {
        cachedSchema?.let { return it }

        val text = context.assets.open(BACKUP_SCHEMA_ASSET).bufferedReader().use { it.readText() }
        cachedSchema = text

        return text
    }
}

private fun Map<String, Boolean>.includes(key: String) = this[key] == true

private fun knownHadith(ids: IntArray, hadithId: Int): Boolean {
    return ids.isEmpty() || ids.binarySearch(hadithId) >= 0
}
