package com.alfaazplus.sunnah.db.relations

import androidx.room3.Embedded
import androidx.room3.Relation
import com.alfaazplus.sunnah.db.entities.v2.ChapterEntity
import com.alfaazplus.sunnah.db.entities.v2.ChapterTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.IdCodes

data class ChapterWithTranslation(
    @Embedded
    val chapter: ChapterEntity,
    @Relation(
        parentColumns = ["id"],
        entityColumns = ["chapter_id"],
    )
    val translations: List<ChapterTranslationEntity>,
) {
    fun getTranslation(langCode: String): ChapterTranslationEntity? {
        val code = IdCodes.langCode(langCode)
        return translations.firstOrNull { it.lang == code }
    }

    fun getTitle(langCode: String): String? {
        return getTranslation(langCode)?.title?.takeIf { it.isNotEmpty() }
    }

    fun getIntro(langCode: String): String? {
        return getTranslation(langCode)?.intro?.takeIf { it.isNotEmpty() }
    }
}
