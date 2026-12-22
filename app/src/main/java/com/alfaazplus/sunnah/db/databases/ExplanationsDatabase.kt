package com.alfaazplus.sunnah.db.databases

import androidx.room3.Database
import androidx.room3.RoomDatabase
import com.alfaazplus.sunnah.db.dao.ExplanationsDao
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryLinkEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryTranslationEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationHadithLinkEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationTranslationEntity

@Database(
    entities = [
        ExplanationCategoryEntity::class,
        ExplanationCategoryTranslationEntity::class,
        ExplanationEntity::class,
        ExplanationTranslationEntity::class,
        ExplanationCategoryLinkEntity::class,
        ExplanationHadithLinkEntity::class,
    ],
    version = 1,
)
abstract class ExplanationsDatabase : RoomDatabase() {
    abstract val explanationsDao: ExplanationsDao
}
