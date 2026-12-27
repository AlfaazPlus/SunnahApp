package com.alfaazplus.sunnah.backup

import androidx.room3.withWriteTransaction
import com.alfaazplus.sunnah.db.dao.UserDataDao
import com.alfaazplus.sunnah.db.databases.UserDatabase
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserBookmark
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollection
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionItem
import com.alfaazplus.sunnah.db.entities.userdata.v2.newStableId
import kotlin.time.Instant

class BackupMerger(
    private val dao: UserDataDao,
    private val database: UserDatabase,
) {
    suspend fun apply(
        bookmarks: List<BackupBookmark>?,
        collections: List<BackupCollection>?,
    ): MergeCounts {
        return database.withWriteTransaction {
            val bookmarkCounts = bookmarks?.let { mergeBookmarks(it) } ?: MergeCounts()
            val collectionCounts = collections?.let { mergeCollections(it) } ?: MergeCounts()
            bookmarkCounts + collectionCounts
        }
    }

    private suspend fun mergeBookmarks(bookmarks: List<BackupBookmark>): MergeCounts {
        val locals = dao.getAllUserBookmarks()
        val byStableId = locals.associateByTo(HashMap(locals.size)) { it.stableId }
        val byHadithId = locals.associateByTo(HashMap(locals.size)) { it.hadithId }
        var inserted = 0
        var updated = 0
        var unchanged = 0
        var skipped = 0
        var conflicts = 0

        for (incoming in bookmarks) {
            if (incoming.hadithId < 1) {
                skipped += 1
                continue
            }

            val remark = incoming.remark.trim()
            val byId = incoming.id?.let { byStableId[it] }
            val byHadith = byHadithId[incoming.hadithId]
            val local = byId ?: byHadith

            if (local == null) {
                val created = insertBookmark(incoming, remark)
                byStableId[created.stableId] = created
                byHadithId[created.hadithId] = created
                inserted += 1
                continue
            }

            val same = local.hadithId == incoming.hadithId && local.remark.trim() == remark
            val blocked = byHadith != null && byHadith.id != local.id
            val change = if (blocked) {
                BookmarkChange.CONFLICT
            } else {
                bookmarkChange(local.updatedAt.toBackupInstant(), incoming.updatedAt, same)
            }

            when (change) {
                BookmarkChange.UNCHANGED -> unchanged += 1
                BookmarkChange.CONFLICT -> conflicts += 1
                BookmarkChange.UPDATE -> {
                    val next = local.copy(
                        hadithId = incoming.hadithId,
                        remark = remark,
                        updatedAt = incoming.updatedAt?.toDate() ?: local.updatedAt,
                    )
                    dao.updateUserBookmark(next)
                    if (local.hadithId != next.hadithId) byHadithId.remove(local.hadithId)
                    byStableId[next.stableId] = next
                    byHadithId[next.hadithId] = next
                    updated += 1
                }
            }
        }

        return MergeCounts(inserted, updated, unchanged, skipped, conflicts)
    }

    private suspend fun mergeCollections(collections: List<BackupCollection>): MergeCounts {
        val locals = dao.getAllUserCollections()
        val byStableId = locals.associateByTo(HashMap(locals.size)) { it.stableId }
        val byName = locals.associateByTo(HashMap(locals.size)) { it.name }
        val itemsByCollection = dao.getAllUserCollectionItems()
            .groupByTo(HashMap()) { it.userCollectionId }
            .mapValuesTo(HashMap()) { (_, items) ->
                items.associateByTo(HashMap(items.size)) { it.hadithId }
            }
        var inserted = 0
        var updated = 0
        var unchanged = 0
        var skipped = 0
        var conflicts = 0

        for (incoming in collections) {
            val name = incoming.name.trim()
            if (name.isEmpty()) {
                skipped += 1
                continue
            }

            val local = incoming.id?.let { byStableId[it] } ?: byName[name]

            if (local == null) {
                val created = insertCollection(incoming, name)
                byStableId[created.stableId] = created
                byName[created.name] = created
                itemsByCollection[created.id] = insertCollectionItems(created.id, incoming.items)
                inserted += 1
                continue
            }

            val relation = timeRelation(
                local.updatedAt.toBackupInstant(),
                incoming.updatedAt,
                incoming.timestampsTrusted,
            )
            var changed = false
            var conflict = false

            when (relation) {
                TimeRelation.NEWER -> {
                    val next = local.copy(
                        name = name,
                        description = cleanText(incoming.description),
                        color = cleanText(incoming.color),
                        iconKey = cleanText(incoming.iconKey),
                        updatedAt = requireNotNull(incoming.updatedAt).toDate(),
                    )
                    if (next != local) {
                        dao.updateUserCollection(next)
                        if (local.name != next.name) byName.remove(local.name)
                        byStableId[next.stableId] = next
                        byName[next.name] = next
                        changed = true
                    }
                }
                TimeRelation.UNKNOWN -> {
                    val description = mergeText(local.description, incoming.description)
                    val icon = preferExisting(local.iconKey, incoming.iconKey)
                    val color = preferExisting(local.color, incoming.color)
                    if (description != local.description || icon != local.iconKey || color != local.color) {
                        val next = local.copy(description = description, iconKey = icon, color = color)
                        dao.updateUserCollection(next)
                        byStableId[next.stableId] = next
                        byName[next.name] = next
                        changed = true
                    }
                }
                TimeRelation.SAME -> {
                    if (collectionContentDiffers(local, incoming)) conflict = true
                }
                TimeRelation.OLDER -> Unit
            }

            val items = itemsByCollection.getOrPut(local.id) { HashMap() }
            val itemResult = mergeCollectionItems(
                collectionId = local.id,
                items = incoming.items,
                localItems = items,
                replaceNotes = relation == TimeRelation.NEWER,
                mergeNotes = relation == TimeRelation.UNKNOWN,
            )
            changed = changed || itemResult.changed
            conflict = conflict || itemResult.conflicts > 0

            if (changed && relation != TimeRelation.NEWER) {
                dao.updateUserCollectionsTimestamp(listOf(local.id), nowInstant().toDate())
            }

            when {
                conflict && !changed -> conflicts += 1
                changed && conflict -> {
                    updated += 1
                    conflicts += 1
                }
                changed -> updated += 1
                conflict -> conflicts += 1
                else -> unchanged += 1
            }
        }

        return MergeCounts(inserted, updated, unchanged, skipped, conflicts)
    }

    private suspend fun insertBookmark(incoming: BackupBookmark, remark: String): UserBookmark {
        val now = nowInstant()
        val bookmark = UserBookmark(
            hadithId = incoming.hadithId,
            remark = remark,
            createdAt = (incoming.createdAt ?: now).toDate(),
            updatedAt = (incoming.updatedAt ?: incoming.createdAt ?: now).toDate(),
            stableId = incoming.id ?: newStableId(),
        )
        val id = dao.createUserBookmark(bookmark)

        return bookmark.copy(id = id)
    }

    private suspend fun insertCollection(incoming: BackupCollection, name: String): UserCollection {
        val createdAt = incoming.createdAt ?: nowInstant()
        val collection = UserCollection(
            name = name,
            description = cleanText(incoming.description),
            color = cleanText(incoming.color),
            iconKey = cleanText(incoming.iconKey),
            createdAt = createdAt.toDate(),
            updatedAt = (incoming.updatedAt ?: createdAt).toDate(),
            stableId = incoming.id ?: newStableId(),
        )
        val id = dao.createUserCollection(collection)

        return collection.copy(id = id)
    }

    private suspend fun insertCollectionItems(
        collectionId: Long,
        items: List<BackupCollectionItem>,
    ): HashMap<Int, UserCollectionItem> {
        val stored = HashMap<Int, UserCollectionItem>(items.size)

        for (item in items) {
            stored[item.hadithId] = insertCollectionItem(collectionId, item)
        }

        return stored
    }

    private suspend fun mergeCollectionItems(
        collectionId: Long,
        items: List<BackupCollectionItem>,
        localItems: MutableMap<Int, UserCollectionItem>,
        replaceNotes: Boolean,
        mergeNotes: Boolean,
    ): ItemMerge {
        var changed = false
        var conflicts = 0

        for (item in items) {
            val local = localItems[item.hadithId]
            val remark = item.remark.trim()

            if (local == null) {
                localItems[item.hadithId] = insertCollectionItem(collectionId, item)
                changed = true
            } else if (replaceNotes && local.remark.trim() != remark) {
                val next = local.copy(
                    remark = remark,
                    updatedAt = (item.updatedAt ?: nowInstant()).toDate(),
                )
                dao.updateUserCollectionItem(next)
                localItems[item.hadithId] = next
                changed = true
            } else if (mergeNotes) {
                val merged = mergeText(local.remark, remark).orEmpty()
                if (merged != local.remark) {
                    val next = local.copy(remark = merged, updatedAt = nowInstant().toDate())
                    dao.updateUserCollectionItem(next)
                    localItems[item.hadithId] = next
                    changed = true
                }
            } else if (local.remark.trim() != remark && remark.isNotEmpty()) {
                conflicts += 1
            }
        }

        return ItemMerge(changed, conflicts)
    }

    private suspend fun insertCollectionItem(
        collectionId: Long,
        item: BackupCollectionItem,
    ): UserCollectionItem {
        val now = nowInstant()
        val stored = UserCollectionItem(
            userCollectionId = collectionId,
            hadithId = item.hadithId,
            remark = item.remark.trim(),
            createdAt = (item.createdAt ?: now).toDate(),
            updatedAt = (item.updatedAt ?: item.createdAt ?: now).toDate(),
        )
        val id = dao.createUserCollectionItem(stored)

        return stored.copy(id = id)
    }

    private fun collectionContentDiffers(
        local: UserCollection,
        incoming: BackupCollection,
    ): Boolean {
        return local.name != incoming.name.trim() ||
            cleanText(local.description) != cleanText(incoming.description) ||
            cleanText(local.iconKey) != cleanText(incoming.iconKey) ||
            cleanText(local.color) != cleanText(incoming.color)
    }

    private fun cleanText(value: String?) = value?.trim()?.ifBlank { null }

    private fun preferExisting(local: String?, incoming: String?): String? {
        if (!local.isNullOrBlank()) return local
        return cleanText(incoming)
    }

    private fun mergeText(local: String?, incoming: String?): String? {
        if (local.isNullOrBlank() && incoming.isNullOrBlank()) return null
        if (local.isNullOrBlank()) return incoming!!.trim()
        if (incoming.isNullOrBlank()) return local

        val incomingTrimmed = incoming.trim()
        if (local.contains(incomingTrimmed)) return local

        return local.trimEnd() + "\n\n" + incomingTrimmed
    }

    private fun timeRelation(
        local: Instant,
        incoming: Instant?,
        trusted: Boolean,
    ): TimeRelation {
        if (!trusted || incoming == null) return TimeRelation.UNKNOWN

        return when {
            incoming > local -> TimeRelation.NEWER
            incoming < local -> TimeRelation.OLDER
            else -> TimeRelation.SAME
        }
    }

    private data class ItemMerge(val changed: Boolean, val conflicts: Int)

    private enum class TimeRelation { NEWER, OLDER, SAME, UNKNOWN }
}
