package com.alfaazplus.sunnah.ui.models

import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.db.entities.v2.HadithBlockType

data class HadithOfTheDay(
    val explanationId: Int,
    val lang: String,
    val gradeId: String,
    val blocks: List<HadithBlock>,
    val referenceLabel: String? = null,
) {
    /**
     * Concatenates the main hadith text blocks (narrator, matn, translation),
     * skipping commentary/notes/sanad.
     */
    fun mainHadithText(): String = buildString {
        for (block in blocks) {
            if (block.type == HadithBlockType.NARRATOR ||
                block.type == HadithBlockType.MATN ||
                block.type == HadithBlockType.TRANSLATION
            ) {
                val text = block.text?.takeIf { it.isNotBlank() } ?: continue
                if (isNotEmpty()) append('\n')
                append(text)
            }
        }
    }
}
