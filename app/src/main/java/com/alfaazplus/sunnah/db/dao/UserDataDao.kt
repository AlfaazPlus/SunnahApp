package com.alfaazplus.sunnah.db.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import androidx.room3.Upsert
import androidx.paging.PagingSource
import com.alfaazplus.sunnah.db.entities.userdata.v2.ReadHistory
import com.alfaazplus.sunnah.db.entities.userdata.v2.SearchHistory
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserBookmark
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionItem
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollection
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionWithCount
import kotlinx.coroutines.flow.Flow
import java.util.Date

@Dao
interface UserDataDao {
    @Query(
        """
        SELECT uc.*, COUNT(uci.id) AS items_count
        FROM user_collections uc
        LEFT JOIN user_collection_items uci ON uci.collection_id = uc.id
        GROUP BY uc.id
        ORDER BY uc.updated_at DESC
        LIMIT 4
        """
    )
    fun observeRecentUserCollections(): Flow<List<UserCollectionWithCount>>

    @Query(
        """
        SELECT uc.*, COUNT(uci.id) AS items_count
        FROM user_collections uc
        LEFT JOIN user_collection_items uci ON uci.collection_id = uc.id
        WHERE uc.name LIKE '%' || :query || '%'
        GROUP BY uc.id
        ORDER BY uc.updated_at DESC
        LIMIT 100
        """
    )
    fun observeUserCollectionsByName(query: String): Flow<List<UserCollectionWithCount>>

    @Query(
        """
        SELECT uc.*, COUNT(uci.id) AS items_count
        FROM user_collections uc
        LEFT JOIN user_collection_items uci ON uci.collection_id = uc.id
        WHERE uc.name LIKE '%' || :query || '%'
        GROUP BY uc.id
        ORDER BY uc.updated_at DESC
        """
    )
    fun pageUserCollections(query: String): PagingSource<Int, UserCollectionWithCount>

    @Query("SELECT COUNT(id) FROM user_collection_items WHERE collection_id = :collectionId")
    suspend  fun getUserCollectionItemsCount(collectionId: Long): Int

    @Query("SELECT * FROM user_collections WHERE id = :id")
    fun observeUserCollectionById(id: Long): Flow<UserCollection?>

    @Query("SELECT * FROM user_collections")
    suspend fun getAllUserCollections(): List<UserCollection>

    @Query("SELECT * FROM user_collections WHERE stable_id = :stableId LIMIT 1")
    suspend fun getUserCollectionByStableId(stableId: String): UserCollection?

    @Query("SELECT * FROM user_collections WHERE name = :name LIMIT 1")
    suspend fun getUserCollectionByName(name: String): UserCollection?

    @Query("SELECT * FROM user_collection_items WHERE collection_id = :collectionId")
    suspend fun getUserCollectionItems(collectionId: Long): List<UserCollectionItem>

    @Query("SELECT * FROM user_collection_items")
    suspend fun getAllUserCollectionItems(): List<UserCollectionItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createUserCollection(userCollection: UserCollection): Long

    @Update
    suspend fun updateUserCollection(userCollection: UserCollection)

    @Query(
        """
            UPDATE user_collections SET updated_at = :updatedAt  WHERE id in (:ids)
        """
    )
    suspend fun updateUserCollectionsTimestamp(ids: List<Long>, updatedAt: Date)

    @Query("DELETE FROM user_collections WHERE id = :id")
    suspend fun deleteUserCollection(id: Long)

    @Query(
        """
        SELECT uc.* FROM user_collections uc
        JOIN user_collection_items uci ON uc.id = uci.collection_id
        WHERE uci.hadith_id = :hadithId
        """
    )
    fun getUserCollectionsForHadith(hadithId: Int): Flow<List<UserCollection>>

    @Query("SELECT COUNT(*) FROM user_collection_items WHERE hadith_id = :hadithId")
    fun observeUserCollectionCountForHadith(hadithId: Int): Flow<Int>

    @Query(
        """
        SELECT * FROM user_collection_items
        WHERE collection_id = :collectionId
        ORDER BY updated_at DESC
        """
    )
    fun observeUserCollectionItems(collectionId: Long): Flow<List<UserCollectionItem>>

    @Query("SELECT * FROM user_collection_items WHERE id = :id")
    suspend fun getUserCollectionItemById(id: Long): UserCollectionItem

    @Query(
        """
        SELECT * FROM user_collection_items
        WHERE collection_id = :userCollectionId AND hadith_id = :hadithId
        """
    )
    suspend fun getUserCollectionItem(
        userCollectionId: Long,
        hadithId: Int,
    ): UserCollectionItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createUserCollectionItem(userCollectionItem: UserCollectionItem): Long

    @Update
    suspend fun updateUserCollectionItem(userCollectionItem: UserCollectionItem)

    @Query("DELETE FROM user_collection_items WHERE id = :id")
    suspend fun deleteUserCollectionItem(id: Long)

    @Query(
        """
        DELETE FROM user_collection_items
        WHERE collection_id IN (:userCollectionIds) AND hadith_id = :hadithId
        """
    )
    suspend fun removeItemFromUserCollections(
        userCollectionIds: List<Long>,
        hadithId: Int,
    )

    @Query("DELETE FROM user_collection_items WHERE collection_id = :collectionId")
    suspend fun clearUserCollectionItems(collectionId: Long)

    @Query("SELECT * FROM user_bookmarks ORDER BY updated_at DESC LIMIT 10")
    fun observeRecentUserBookmarks(): Flow<List<UserBookmark>>

    @Query("SELECT * FROM user_bookmarks ORDER BY updated_at DESC")
    fun observeUserBookmarks(): Flow<List<UserBookmark>>

    @Query("SELECT * FROM user_bookmarks")
    suspend fun getAllUserBookmarks(): List<UserBookmark>

    @Query("SELECT * FROM user_bookmarks WHERE hadith_id = :hadithId")
    fun observeUserBookmark(hadithId: Int): Flow<UserBookmark?>

    @Query("SELECT * FROM user_bookmarks WHERE hadith_id = :hadithId LIMIT 1")
    suspend fun getUserBookmarkByHadithId(hadithId: Int): UserBookmark?

    @Query("SELECT * FROM user_bookmarks WHERE stable_id = :stableId LIMIT 1")
    suspend fun getUserBookmarkByStableId(stableId: String): UserBookmark?

    @Query("SELECT * FROM user_bookmarks WHERE id = :id")
    suspend fun getUserBookmarkById(id: Long): UserBookmark

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createUserBookmark(bookmark: UserBookmark): Long

    @Update
    suspend fun updateUserBookmark(bookmark: UserBookmark)

    @Query("DELETE FROM user_bookmarks WHERE id = :id")
    suspend fun deleteUserBookmark(id: Long)

    @Query("DELETE FROM user_bookmarks")
    suspend fun clearUserBookmarks()

    @Query("SELECT * FROM read_history ORDER BY created_at DESC LIMIT 10")
    fun observeRecentReadHistory(): Flow<List<ReadHistory>>

    @Query("SELECT * FROM read_history ORDER BY created_at DESC")
    fun observeReadHistory(): Flow<List<ReadHistory>>

    @Upsert
    suspend fun upsertReadHistory(readHistory: ReadHistory)

    @Query("DELETE FROM read_history")
    suspend fun clearReadHistory()

    @Query("DELETE FROM read_history WHERE hadith_id IN (:hadithIds)")
    suspend fun deleteReadHistoryForHadithIds(hadithIds: List<Int>)

    @Query(
        """
        DELETE FROM read_history
        WHERE rowid NOT IN (
            SELECT rowid FROM read_history
            ORDER BY created_at DESC
            LIMIT :keepCount
        )
        """
    )
    suspend fun deleteOldReadHistory(keepCount: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserCollections(collections: List<UserCollection>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserCollectionItems(items: List<UserCollectionItem>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserBookmarks(bookmarks: List<UserBookmark>)

    @Upsert
    suspend fun upsertReadHistory(entries: List<ReadHistory>)

    @Query("SELECT * FROM search_history ORDER BY created_at DESC LIMIT :limit")
    fun observeSearchHistory(limit: Int): Flow<List<SearchHistory>>

    @Query("SELECT * FROM search_history WHERE query_key = :queryKey LIMIT 1")
    suspend fun getSearchHistoryByKey(queryKey: String): SearchHistory?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSearchHistory(entry: SearchHistory): Long

    @Query("UPDATE search_history SET query = :query, query_key = :queryKey, created_at = :createdAt WHERE id = :id")
    suspend fun updateSearchHistory(id: Long, query: String, queryKey: String, createdAt: Date): Int

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun deleteSearchHistory(id: Long)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query(
        """
        DELETE FROM search_history
        WHERE id NOT IN (
            SELECT id FROM search_history
            ORDER BY created_at DESC
            LIMIT :keepCount
        )
        """
    )
    suspend fun deleteOldSearchHistory(keepCount: Int)
}
