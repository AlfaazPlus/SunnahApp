package com.alfaazplus.sunnah.repository.userdata

import com.alfaazplus.sunnah.db.dao.HadithDao
import com.alfaazplus.sunnah.db.dao.UserDataDao
import com.alfaazplus.sunnah.db.databases.UserDatabase
import com.alfaazplus.sunnah.db.entities.userdata.v2.ReadHistory
import com.alfaazplus.sunnah.db.entities.userdata.v2.SearchHistory
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserBookmark
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollection
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionItem
import com.alfaazplus.sunnah.db.entities.userdata.v2.withStableId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.util.Date
import java.util.Locale

class UserRepository(
    val hadithDao: HadithDao,
    val dao: UserDataDao,
    val database: UserDatabase,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUserCollectionById(id: Long): Flow<UserCollection?> {
        return dao
            .observeUserCollectionById(id)
            .distinctUntilChanged()
            .flatMapLatest { collection ->
                if (collection == null) return@flatMapLatest flowOf(null)

                collection.itemsCount = dao.getUserCollectionItemsCount(collection.id)
                flowOf(collection)
            }
    }

    fun loadCollectionsForHadith(hadithId: Int): Flow<List<UserCollection>> {
        return dao.getUserCollectionsForHadith(hadithId)
    }

    suspend fun addUserCollection(userCollection: UserCollection) {
        dao.createUserCollection(userCollection.withStableId())
    }

    suspend fun updateUserCollection(userCollection: UserCollection) {
        dao.updateUserCollection(userCollection)
    }

    suspend fun deleteUserCollection(id: Long) {
        dao.deleteUserCollection(id)
    }

    suspend fun addUserCollectionItem(userCollectionItem: UserCollectionItem): UserCollectionItem {
        val existingItem = dao.getUserCollectionItem(
            userCollectionItem.userCollectionId,
            userCollectionItem.hadithId,
        )

        if (existingItem != null) {
            dao.updateUserCollectionItem(
                existingItem.copy(
                    remark = userCollectionItem.remark,
                    updatedAt = Date(),
                )
            )
            return dao.getUserCollectionItemById(existingItem.id)
        }

        val id = dao.createUserCollectionItem(userCollectionItem)
        return dao.getUserCollectionItemById(id)
    }

    suspend fun updateUserCollectionItem(userCollectionItem: UserCollectionItem) {
        dao.updateUserCollectionItem(userCollectionItem)
    }

    suspend fun deleteUserCollectionItem(id: Long) {
        dao.deleteUserCollectionItem(id)
    }

    suspend fun removeItemFromUserCollections(
        userCollectionIds: List<Long>,
        hadithId: Int,
    ) {
        val uCollectionIds = userCollectionIds
            .distinct()
            .takeIf { it.isNotEmpty() } ?: return

        dao.removeItemFromUserCollections(uCollectionIds, hadithId)
    }

    suspend fun clearUserCollectionItems(collectionId: Long) {
        dao.clearUserCollectionItems(collectionId)
    }

    fun observeUserBookmark(hadithId: Int): Flow<UserBookmark?> {
        return dao.observeUserBookmark(hadithId)
    }

    suspend fun addUserBookmark(userBookmark: UserBookmark): UserBookmark {
        val id = dao.createUserBookmark(userBookmark.withStableId())
        return dao.getUserBookmarkById(id)
    }

    suspend fun updateUserBookmark(userBookmark: UserBookmark) {
        dao.updateUserBookmark(userBookmark)
    }

    suspend fun deleteUserBookmark(id: Long) {
        dao.deleteUserBookmark(id)
    }

    suspend fun clearUserBookmarks() {
        dao.clearUserBookmarks()
    }

    suspend fun saveReadHistoryItem(hadithId: Int) {
        dao.upsertReadHistory(
            ReadHistory(
                hadithId = hadithId,
                createdAt = Date(),
            )
        )

        dao.deleteOldReadHistory(100)
    }

    suspend fun deleteReadHistoryItem(hadithId: Int) {
        dao.deleteReadHistoryForHadithIds(listOf(hadithId))
    }

    suspend fun clearReadHistory() {
        dao.clearReadHistory()
    }

    fun observeSearchHistory(limit: Int = MAX_SEARCH_HISTORY): Flow<List<SearchHistory>> {
        return dao.observeSearchHistory(limit)
    }

    suspend fun saveSearchHistory(
        rawQuery: String,
        replaceId: Long? = null,
    ): Long? {
        val normalized = rawQuery
            .trim()
            .replace(WHITESPACE_REGEX, " ")

        if (normalized.isEmpty()) return null

        val queryKey = normalized.lowercase(Locale.ROOT)
        val now = Date()
        val existing = dao.getSearchHistoryByKey(queryKey)

        if (existing != null) {
            if (replaceId != null && replaceId != existing.id) {
                dao.deleteSearchHistory(replaceId)
            }

            dao.updateSearchHistory(existing.id, normalized, queryKey, now)
            return existing.id
        }

        if (replaceId != null) {
            val updatedRows = dao.updateSearchHistory(replaceId, normalized, queryKey, now)
            if (updatedRows > 0) {
                return replaceId
            }
        }

        val insertedId = dao.insertSearchHistory(
            SearchHistory(
                query = normalized,
                queryKey = queryKey,
                createdAt = now,
            )
        )
        dao.deleteOldSearchHistory(MAX_SEARCH_HISTORY)

        return if (insertedId != -1L) insertedId else dao.getSearchHistoryByKey(queryKey)?.id
    }

    suspend fun deleteSearchHistory(id: Long) {
        dao.deleteSearchHistory(id)
    }

    suspend fun clearSearchHistory() {
        dao.clearSearchHistory()
    }

    companion object {
        const val MAX_SEARCH_HISTORY = 50
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}
