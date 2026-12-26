package com.alfaazplus.sunnah.db.databases

import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverters
import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import com.alfaazplus.sunnah.db.converters.UserDbConverters
import com.alfaazplus.sunnah.db.dao.UserDataDao
import com.alfaazplus.sunnah.db.entities.userdata.v2.ReadHistory
import com.alfaazplus.sunnah.db.entities.userdata.v2.SearchHistory
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserBookmark
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollection
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionItem

@Database(
    entities = [
        UserCollection::class,
        UserCollectionItem::class,
        UserBookmark::class,
        ReadHistory::class,
        SearchHistory::class,
    ],
    version = 4,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ColumnTypeConverters(UserDbConverters::class)
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
abstract class UserDatabase : RoomDatabase() {
    abstract val dao: UserDataDao
}
