package com.alfaazplus.sunnah.ui.models

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import com.alfaazplus.sunnah.db.interfaces.HadithMethods
import com.alfaazplus.sunnah.db.relations.ChapterWithTranslation
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.helpers.HadithGradeText

@Immutable
data class HadithChapterUi(
    val chapter: ChapterWithTranslation,
    val titles: List<AnnotatedString>,
    val intros: List<AnnotatedString>,
)

@Immutable
sealed class ReaderLayoutItem {
    abstract val key: String

    @Immutable
    data class HadithUI(
        val hwc: HadithWithContents,
        val chapterUi: HadithChapterUi?,
        // based on user preferences
        val parsedArabicText: AnnotatedString?,
        val parsedTranslationText: AnnotatedString?,
        val hasCommentary: Boolean = false,
        val explanationCount: Int = 0,
        val primaryExplanationId: Int? = null,
        val hasNarratorsChain: Boolean,
        val hasRelatedHadiths: Boolean,
        val visibleNumbering: AnnotatedString,
        val gradeText: HadithGradeText?,
        val showDivider: Boolean = true,
        override val key: String,
    ) : ReaderLayoutItem(), HadithMethods by hwc
}
