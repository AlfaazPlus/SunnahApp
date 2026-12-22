package com.alfaazplus.sunnah.db.databases

import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import com.alfaazplus.sunnah.db.dao.SearchIndexDao
import com.alfaazplus.sunnah.db.entities.search.ExplanationSearchContentEntity
import com.alfaazplus.sunnah.db.entities.search.ExplanationSearchFtsEntity
import com.alfaazplus.sunnah.db.entities.search.SearchContentEntity
import com.alfaazplus.sunnah.db.entities.search.SearchFtsEntity
import com.alfaazplus.sunnah.db.entities.search.SearchIndexMetaEntity

const val SEARCH_INDEX_DB_VERSION = 2

@Database(
    entities = [
        SearchContentEntity::class,
        SearchFtsEntity::class,
        ExplanationSearchContentEntity::class,
        ExplanationSearchFtsEntity::class,
        SearchIndexMetaEntity::class,
    ],
    version = SEARCH_INDEX_DB_VERSION,
    exportSchema = false,
)
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
abstract class SearchIndexDatabase : RoomDatabase() {
    abstract val searchIndexDao: SearchIndexDao
}
