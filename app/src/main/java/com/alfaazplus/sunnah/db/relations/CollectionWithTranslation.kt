package com.alfaazplus.sunnah.db.relations

import androidx.room3.Embedded
import androidx.room3.Ignore
import androidx.room3.Relation
import com.alfaazplus.sunnah.db.entities.v2.CollectionEntity
import com.alfaazplus.sunnah.db.entities.v2.CollectionTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.IdCodes

data class CollectionWithTranslation(
    @Embedded
    val collection: CollectionEntity,
    @Relation(
        parentColumns = ["id"],
        entityColumns = ["collection_id"],
    )
    val translations: List<CollectionTranslationEntity>,
) {
    @Ignore
    var isDownloaded = true

    fun getTranslation(langCode: String): CollectionTranslationEntity? {
        val code = IdCodes.langCode(langCode)
        return translations.firstOrNull { it.lang == code }
    }


    fun getTitle(langCode: String): String? {
        return getTranslation(langCode)?.title?.takeIf { it.isNotEmpty() }
    }

    fun getTitlePair(langCode: String): String {
        val translatedTitle = getTitle(langCode) ?: return ""
        val arTitle = getTitle("ar")

        return if (arTitle != null) "$translatedTitle ($arTitle)" else translatedTitle
    }

    fun getIntro(langCode: String): String? {
        return getTranslation(langCode)?.intro?.takeIf { it.isNotEmpty() }
    }

    fun getDescription(langCode: String): String? {
        return getTranslation(langCode)?.description?.takeIf { it.isNotEmpty() }
    }
}
