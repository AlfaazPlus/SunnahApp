package com.alfaazplus.sunnah.db.databases

import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.alfaazplus.sunnah.db.dao.SearchIndexDao
import com.alfaazplus.sunnah.db.entities.search.ExplanationSearchContentEntity
import com.alfaazplus.sunnah.db.entities.search.SearchContentEntity
import com.alfaazplus.sunnah.db.entities.search.SearchIndexMetaEntity

const val SEARCH_INDEX_DB_VERSION = 4

/**
 * Creates contentless FTS5 virtual tables with `contentless_delete=1` so no duplicate
 * plain text is stored alongside the inverted index while still supporting per-language deletes.
 */
val SEARCH_INDEX_FTS_CALLBACK = object : RoomDatabase.Callback() {
    override suspend fun onCreate(connection: SQLiteConnection) {
        ensureSearchFtsTables(connection)
    }

    override suspend fun onDestructiveMigration(connection: SQLiteConnection) {
        ensureSearchFtsTables(connection)
    }

    override suspend fun onOpen(connection: SQLiteConnection) {
        ensureSearchFtsTables(connection)
    }
}

private fun ensureSearchFtsTables(connection: SQLiteConnection) {
    connection.execSQL(
        """
        CREATE VIRTUAL TABLE IF NOT EXISTS search_fts USING fts5(
            text,
            content='',
            contentless_delete=1,
            tokenize='unicode61 remove_diacritics 2',
            detail=full
        )
        """.trimIndent(),
    )

    connection.execSQL(
        """
        CREATE VIRTUAL TABLE IF NOT EXISTS explanation_search_fts USING fts5(
            title,
            body,
            content='',
            contentless_delete=1,
            tokenize='unicode61 remove_diacritics 2',
            detail=full
        )
        """.trimIndent(),
    )
}

@Database(
    entities = [
        SearchContentEntity::class,
        ExplanationSearchContentEntity::class,
        SearchIndexMetaEntity::class,
    ],
    version = SEARCH_INDEX_DB_VERSION,
    exportSchema = false,
)
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
abstract class SearchIndexDatabase : RoomDatabase() {
    abstract val searchIndexDao: SearchIndexDao
}
