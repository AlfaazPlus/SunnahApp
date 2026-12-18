package com.alfaazplus.sunnah.db.databases

import androidx.room3.Database
import androidx.room3.RoomDatabase
import com.alfaazplus.sunnah.db.dao.TopicsDao
import com.alfaazplus.sunnah.db.entities.topics.TopicEntity
import com.alfaazplus.sunnah.db.entities.topics.TopicHadithEntity
import com.alfaazplus.sunnah.db.entities.topics.TopicTranslationEntity

@Database(
    entities = [
        TopicEntity::class,
        TopicTranslationEntity::class,
        TopicHadithEntity::class,
    ],
    version = 1,
)
abstract class TopicsDatabase : RoomDatabase() {
    abstract val topicsDao: TopicsDao
}
