package com.alfaazplus.sunnah.di

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.alfaazplus.sunnah.db.databases.ExplanationsDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabaseLegacy
import com.alfaazplus.sunnah.db.databases.ScholarsDatabase
import com.alfaazplus.sunnah.db.databases.SEARCH_INDEX_FTS_CALLBACK
import com.alfaazplus.sunnah.db.databases.SearchIndexDatabase
import com.alfaazplus.sunnah.db.databases.UserDatabase
import com.alfaazplus.sunnah.db.databases.UserDatabaseLegacy
import com.alfaazplus.sunnah.db.migrations.USER_DB_MIGRATION_2_TO_3
import com.alfaazplus.sunnah.db.migrations.USER_DB_MIGRATION_3_TO_4
import com.alfaazplus.sunnah.db.migrations.USER_DB_MIGRATION_4_TO_5
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.helpers.copyStream
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.repository.hadith.SearchRepository
import com.alfaazplus.sunnah.repository.userdata.UserRepository
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithStore
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.utils.topics.TopicImageLoader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideAppDatabaseLegacy(app: Application): HadithDatabaseLegacy {
        return Room
            .databaseBuilder(app, HadithDatabaseLegacy::class.java, "sunnah_app_db")
            .fallbackToDestructiveMigration(false)
            .build()
    }

    @Provides
    @Singleton
    fun provideUserDatabaseLegacy(app: Application): UserDatabaseLegacy {
        return Room
            .databaseBuilder(app, UserDatabaseLegacy::class.java, "user_db")
            .build()
    }

    @Provides
    @Singleton
    fun provideScholarsDatabase(app: Application): ScholarsDatabase {
        return Room
            .databaseBuilder(app, ScholarsDatabase::class.java, "scholars_db")
            .createFromAsset("scholars_info.db")
            .setDriver(RecoveringAssetSQLiteDriver(app, "scholars_db", "scholars_info.db"))
            .fallbackToDestructiveMigration(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideExplanationsDatabase(app: Application): ExplanationsDatabase {
        return Room
            .databaseBuilder(app, ExplanationsDatabase::class.java, "explanations_db")
            .fallbackToDestructiveMigration(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideUserDatabase(app: Application): UserDatabase {
        return Room
            .databaseBuilder(app, UserDatabase::class.java, "user_db_2")
            .addMigrations(
                USER_DB_MIGRATION_2_TO_3,
                USER_DB_MIGRATION_3_TO_4,
                USER_DB_MIGRATION_4_TO_5,
            )
            .build()
    }

    @Provides
    @Singleton
    fun provideHadithDatabase(app: Application): HadithDatabase {
        return Room
            .databaseBuilder(app, HadithDatabase::class.java, "sunnahapp_db")
            .fallbackToDestructiveMigration(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideSearchDatabase(app: Application): SearchIndexDatabase {
        return Room
            .databaseBuilder(app, SearchIndexDatabase::class.java, "search_index")
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .addCallback(SEARCH_INDEX_FTS_CALLBACK)
            .fallbackToDestructiveMigration(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideHadithRepository2(
        hadithDb: HadithDatabase,
        scholarsDb: ScholarsDatabase,
        deviceProfile: DeviceProfile,
    ): HadithRepository {
        return HadithRepository(hadithDb, scholarsDb.scholarsDao, deviceProfile.paging)
    }

    @Provides
    @Singleton
    fun provideUserRepository(hadithDb: HadithDatabase, userDb: UserDatabase): UserRepository {
        return UserRepository(hadithDb.hadithDao, userDb.dao, userDb)
    }

    @Provides
    @Singleton
    fun provideDeviceProfile(app: Application): DeviceProfile {
        return DeviceProfile
            .of(app)
            .also { profile ->
                TopicImageLoader.configureCache(profile.caches.topicImages)
                ReferenceHadithStore.configureCache(profile.caches.referenceModels)
                LanguageFontRegistry.configureCache(profile.caches.fontFamilies)
            }
    }

    @Provides
    @Singleton
    fun provideSearchRepository(
        deviceProfile: DeviceProfile,
        searchDb: SearchIndexDatabase,
        hadithRepo: HadithRepository,
        explanationsRepo: ExplanationsRepository,
    ): SearchRepository {
        return SearchRepository(
            database = searchDb,
            hadithRepo = hadithRepo,
            explanationsRepo = explanationsRepo,
            searchIndexConfig = deviceProfile.searchIndex,
            pagingProfile = deviceProfile.paging,
        )
    }

    @Provides
    @Singleton
    fun provideExplanationsRepository(explanationsDb: ExplanationsDatabase): ExplanationsRepository {
        return ExplanationsRepository(explanationsDb.explanationsDao)
    }
}

private class RecoveringAssetSQLiteDriver(
    private val app: Application,
    private val dbName: String,
    private val assetPath: String,
    private val delegate: SQLiteDriver = BundledSQLiteDriver(),
) : SQLiteDriver {
    override fun open(fileName: String): SQLiteConnection {
        return try {
            delegate.open(fileName)
        } catch (_: SQLiteException) {
            app.deleteDatabase(dbName)
            app.assets
                .open(assetPath)
                .use { input ->
                    val bufferSize = DeviceProfile.of(app).ioBufferBytes
                    app
                        .getDatabasePath(dbName)
                        .apply { parentFile?.mkdirs() }
                        .outputStream()
                        .use { output -> copyStream(input, output, bufferSize) }
                }
            delegate.open(fileName)
        }
    }
}
