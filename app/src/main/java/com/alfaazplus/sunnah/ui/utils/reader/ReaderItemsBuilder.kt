package com.alfaazplus.sunnah.ui.utils.reader

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.alfaazplus.sunnah.db.entities.v2.HadithBlockType
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.db.entities.v2.IdCodes
import com.alfaazplus.sunnah.db.relations.ChapterWithTranslation
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.helpers.HadithHelper
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.models.HadithChapterUi
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.theme.tightTextStyle
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.preferences.HadithTextOption
import com.alfaazplus.sunnah.ui.utils.text.ArabicTextStyleParams
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import com.alfaazplus.sunnah.ui.utils.text.TranslationTextStyleParams
import com.alfaazplus.sunnah.ui.utils.text.buildHadithAnnotatedString
import com.alfaazplus.sunnah.ui.utils.text.getArabicTextStyle
import com.alfaazplus.sunnah.ui.utils.text.getTranslationTextStyle
import com.alfaazplus.sunnah.ui.utils.text.parseHadithText
import com.alfaazplus.sunnah.ui.utils.text.textDirectionForLang
import com.alfaazplus.sunnah.ui.utils.text.toHadithRichTextColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

data class ReaderPreparedData(
    val bookId: Int,
    val items: List<ReaderLayoutItem>,
    val totalHadithCount: Int = items.count { it is ReaderLayoutItem.HadithUI },
    val unfilteredBookHadithCount: Int = totalHadithCount,
    val isComplete: Boolean = items.count { it is ReaderLayoutItem.HadithUI } >= totalHadithCount,
)

data class ReaderPreparedPage(
    val items: List<ReaderLayoutItem>,
    val totalHadithCount: Int,
    val unfilteredBookHadithCount: Int,
    val nextOffset: Int,
)


private data class BuilderSessionStyle(
    val arParagraphStyle: ParagraphStyle,
    val arBodyParagraphStyle: ParagraphStyle,
    val arSpanStyle: SpanStyle,
    val trParagraphStyle: ParagraphStyle,
    val trBodyParagraphStyle: ParagraphStyle,
    val trSpanStyle: SpanStyle,
)

object ReaderItemsBuilder {
    private val translationLineBreakTypes = setOf(
        HadithBlockType.COMMENTARY,
        HadithBlockType.NOTE,
        HadithBlockType.TRANSLATION,
        HadithBlockType.UNKNOWN,
    )

    private fun createStyles(params: TextBuilderParams): BuilderSessionStyle {
        val arabicTextStyle = getArabicTextStyle(
            ArabicTextStyleParams(
                sizePercent = params.arabicSizePercent,
            )
        )
        val arabicBodyStyle = getArabicTextStyle(
            ArabicTextStyleParams(
                sizePercent = params.arabicSizePercent,
                isJustify = params.isJustifyText,
            )
        )

        val translationTextStyle = getTranslationTextStyle(
            TranslationTextStyleParams(
                translationId = params.translationId,
                sizePercent = params.translationSizePercent,
                isSerif = params.isSerifFontStyle,
            )
        )
        val translationBodyStyle = getTranslationTextStyle(
            TranslationTextStyleParams(
                translationId = params.translationId,
                sizePercent = params.translationSizePercent,
                isSerif = params.isSerifFontStyle,
                isJustify = params.isJustifyText,
            )
        )

        return BuilderSessionStyle(
            arParagraphStyle = arabicTextStyle.toParagraphStyle(),
            arBodyParagraphStyle = arabicBodyStyle.toParagraphStyle(),
            arSpanStyle = arabicTextStyle.toSpanStyle(),
            trParagraphStyle = translationTextStyle.toParagraphStyle(),
            trBodyParagraphStyle = translationBodyStyle.toParagraphStyle(),
            trSpanStyle = translationTextStyle.toSpanStyle(),
        )
    }

    suspend fun buildPage(
        repo: HadithRepository,
        bookId: Int,
        params: TextBuilderParams,
        offset: Int,
        limit: Int,
        emittedChapterIds: Set<Int>,
        gradeFilter: Set<HadithGradeCategory> = emptySet(),
    ): ReaderPreparedPage? = withContext(Dispatchers.IO) {
        val styles = createStyles(params)

        val hadithsDeferred = async {
            repo.getHadithsForBookPage(
                bookId = bookId,
                limit = limit,
                offset = offset,
                langCode = params.translationId,
                gradeFilter = gradeFilter,
            )
        }

        val totalDeferred = async {
            repo.getHadithCountForBook(bookId, gradeFilter)
        }

        val unfilteredTotalDeferred = async {
            if (gradeFilter.isEmpty()) null else repo.dao.getHadithCountForBook(bookId)
        }

        val chaptersDeferred = async {
            repo
                .getChaptersForBook(
                    bookId, params.translationId
                )
                .associateBy { it.chapter.id }
        }

        val collectionDeferred = async {
            repo.getCollectionByBookId(bookId, params.translationId)
        }

        val hadiths = hadithsDeferred.await()
        val totalHadithCount = totalDeferred.await()
        val unfilteredBookHadithCount = unfilteredTotalDeferred.await() ?: totalHadithCount
        val chapters = chaptersDeferred.await()
        val cwt = collectionDeferred.await() ?: return@withContext null

        if (hadiths.isEmpty()) {
            return@withContext ReaderPreparedPage(
                items = emptyList(),
                totalHadithCount = totalHadithCount,
                unfilteredBookHadithCount = unfilteredBookHadithCount,
                nextOffset = offset,
            )
        }

        val hadithIds = hadiths.map { it.hadithId }
        val narratorIdsDeferred = async {
            repo.dao
                .getHadithIdsWithNarrators(hadithIds)
                .toSet()
        }
        val relatedIdsDeferred = async {
            repo.dao
                .getHadithIdsWithRelated(hadithIds)
                .toSet()
        }
        val hadithIdsWithNarrators = narratorIdsDeferred.await()
        val hadithIdsWithRelated = relatedIdsDeferred.await()

        val items = ArrayList<ReaderLayoutItem>()
        val pageChapterIds = HashSet(emittedChapterIds)
        val collectionName = cwt.getTitle(params.translationId)

        hadiths.forEach { hwc ->
            val chapterId = hwc.hadith.chapterId

            val chapter = if (chapterId != null && pageChapterIds.add(chapterId)) {
                chapters[chapterId]
            } else null

            items.add(
                buildHadithUi(
                    repo = repo,
                    hwc = hwc,
                    params = params,
                    styles = styles,
                    chapterUi = buildChapter(
                        chapter,
                        params,
                        styles,
                    ),
                    numbering = buildNumbering(
                        collectionName = collectionName,
                        hwc.hadith.number,
                        params.translationId,
                    ),
                    showDivider = true,
                    hasNarratorsChain = hwc.hadithId in hadithIdsWithNarrators,
                    hasRelatedHadiths = hwc.hadithId in hadithIdsWithRelated,
                )
            )
        }

        return@withContext ReaderPreparedPage(
            items = items,
            totalHadithCount = totalHadithCount,
            unfilteredBookHadithCount = unfilteredBookHadithCount,
            nextOffset = offset + hadiths.size,
        )
    }

    suspend fun buildQuickReferenceItems(
        repo: HadithRepository,
        hadithIds: List<Int>,
        params: TextBuilderParams,
    ): List<ReaderLayoutItem.HadithUI> = withContext(Dispatchers.IO) {
        val ids = hadithIds.distinct()
        if (ids.isEmpty()) return@withContext emptyList()

        val styles = createStyles(params)

        val hadiths = repo.getHadithsByIds(
            ids, params.translationId
        )

        if (hadiths.isEmpty()) return@withContext emptyList()

        val hadithMap = hadiths.associateBy { it.hadithId }
        val narratorIdsDeferred = async {
            repo.getHadithIdsWithNarrators(ids)
        }
        val relatedIdsDeferred = async {
            repo.getHadithIdsWithRelated(ids)
        }

        val collectionsIds = hadiths
            .map { it.collectionId }
            .distinct()

        val collectionNameMap = repo
            .getCollectionsByIds(
                collectionsIds, params.translationId
            )
            .associateBy {
                it.collection.id
            }

        val hadithIdsWithNarrators = narratorIdsDeferred.await()
        val hadithIdsWithRelated = relatedIdsDeferred.await()

        val items = ArrayList<ReaderLayoutItem.HadithUI>(hadiths.size)

        for (id in ids) {
            val hwc = hadithMap[id] ?: continue
            val collectionName = collectionNameMap[hwc.collectionId]?.getTitle(params.translationId) ?: ""

            items.add(
                buildHadithUi(
                    repo = repo,
                    hwc = hwc,
                    params = params,
                    styles = styles,
                    chapterUi = null,
                    numbering = buildNumbering(
                        collectionName = collectionName,
                        hwc.hadith.number,
                        params.translationId,
                    ),
                    showDivider = true,
                    hasNarratorsChain = hadithIdsWithNarrators.binarySearch(id) >= 0,
                    hasRelatedHadiths = hadithIdsWithRelated.binarySearch(id) >= 0,
                )
            )
        }

        if (items.isNotEmpty()) {
            val lastIndex = items.lastIndex
            items[lastIndex] = items[lastIndex].copy(showDivider = false)
        }

        return@withContext items
    }

    private suspend fun buildHadithUi(
        repo: HadithRepository,
        hwc: HadithWithContents,
        params: TextBuilderParams,
        styles: BuilderSessionStyle,
        chapterUi: HadithChapterUi?,
        numbering: AnnotatedString,
        showDivider: Boolean,
        hasNarratorsChain: Boolean? = null,
        hasRelatedHadiths: Boolean? = null,
    ): ReaderLayoutItem.HadithUI {
        val resolvedHasNarratorsChain = hasNarratorsChain ?: (repo.dao.countNarratorsForHadith(hwc.hadithId) > 0)
        val resolvedHasRelatedHadiths = hasRelatedHadiths ?: (repo.dao.countRelatedHadiths(hwc.hadithId) > 0)

        val targetLangId = IdCodes.langCode(params.translationId)
        val gradeText = hwc.grades
            .firstOrNull { it.lang == targetLangId }
            ?.let {
                HadithHelper.getHadithGradeText(
                    params.uiConfig.context, it
                )
            } ?: hwc.grades
            .firstOrNull()
            ?.let {
                HadithHelper.getHadithGradeText(
                    params.uiConfig.context, it
                )
            }

        return ReaderLayoutItem.HadithUI(
            hwc = hwc,
            chapterUi = chapterUi,
            parsedArabicText = parseArabic(
                hwc,
                params,
                styles,
            ),
            parsedTranslationText = parseTranslation(
                hwc,
                params,
                styles,
            ),
            hasNarratorsChain = resolvedHasNarratorsChain,
            hasRelatedHadiths = resolvedHasRelatedHadiths,
            visibleNumbering = numbering,
            gradeText = gradeText,
            showDivider = showDivider,
            key = "hadith-${hwc.hadith.id}",
        )
    }

    fun buildNumbering(
        collectionName: String?,
        number: String?,
        langCode: String,
    ): AnnotatedString {
        return buildAnnotatedString {
            withStyle(
                tightTextStyle
                    .merge(
                        textDirection = textDirectionForLang(langCode)
                    )
                    .toParagraphStyle()
            ) {
                append(
                    StringUtils.formatCollectionNumbering(
                        collectionName,
                        number,
                        langCode,
                    )
                )
            }
        }
    }

    private fun buildChapter(
        chapter: ChapterWithTranslation?,
        params: TextBuilderParams,
        styles: BuilderSessionStyle,
    ): HadithChapterUi? {
        if (chapter == null) return null

        val colors = params.uiConfig.colors
        val textParts = buildList {
            if (params.hadithTextOption != HadithTextOption.ONLY_ARABIC) {
                add(
                    Triple(
                        params.translationId, styles.trParagraphStyle, styles.trSpanStyle
                    )
                )
            }

            if (params.hadithTextOption != HadithTextOption.ONLY_TRANSLATION) {
                add(
                    Triple(
                        "ar", styles.arParagraphStyle, styles.arSpanStyle
                    )
                )
            }
        }

        val titles = textParts.mapNotNull { [langCode, paragraphStyle, spanStyle] ->
            chapter
                .getTitle(langCode)
                ?.let { rawTitle ->
                    val text = if (langCode == "ar" && params.hideTashkeel) {
                        StringUtils.stripArabicTashkeel(rawTitle)
                    } else {
                        rawTitle
                    }

                    buildHadithAnnotatedString(
                        text,
                        colors = colors.toHadithRichTextColors(),
                        actions = params.hadithActions,
                    )
                }
                ?.let { raw ->
                    buildAnnotatedString {
                        paragraph(paragraphStyle) {
                            span(spanStyle) {
                                append(raw)
                            }
                        }
                    }
                }
        }

        val intros = textParts.mapNotNull { [langCode, paragraphStyle, spanStyle] ->
            chapter
                .getIntro(langCode)
                ?.let { rawIntro ->
                    val trimmed = rawIntro.trim()
                    val text = if (langCode == "ar" && params.hideTashkeel) {
                        StringUtils.stripArabicTashkeel(trimmed)
                    } else {
                        trimmed
                    }

                    buildHadithAnnotatedString(
                        text,
                        colors = colors.toHadithRichTextColors(),
                        actions = params.hadithActions,
                    )
                }
                ?.let { raw ->
                    buildAnnotatedString {
                        paragraph(paragraphStyle) {
                            span(spanStyle) {
                                append(raw)
                            }
                        }
                    }
                }
        }

        if (titles.isEmpty() && intros.isEmpty()) {
            return null
        }

        return HadithChapterUi(
            chapter = chapter,
            titles = titles,
            intros = intros,
        )
    }

    private fun parseArabic(
        hwc: HadithWithContents,
        params: TextBuilderParams,
        styles: BuilderSessionStyle,
    ): AnnotatedString? {
        if (params.hadithTextOption == HadithTextOption.ONLY_TRANSLATION) return null

        val content = hwc.contents.firstOrNull { it.lang == IdCodes.LANG_AR } ?: return null

        val blocks = content.blocks

        if (blocks.isEmpty()) return null

        val colors = params.uiConfig.colors
        return buildAnnotatedString {
            paragraph(styles.arBodyParagraphStyle) {
                span(styles.arSpanStyle) {
                    blocks.forEachIndexed { index, block ->
                        if (block.text.isNullOrEmpty()) {
                            return@forEachIndexed
                        }

                        if (!params.isSanadEnabled && block.type == HadithBlockType.SANAD) {
                            return@forEachIndexed
                        }

                        val lineBreak =
                            block.type == HadithBlockType.COMMENTARY || block.type == HadithBlockType.NOTE || block.type == HadithBlockType.UNKNOWN


                        if (lineBreak) {
                            appendLine()
                        }

                        val trimmed = block.text.trim()
                        val rawArabic = if (params.hideTashkeel) {
                            StringUtils.stripArabicTashkeel(trimmed)
                        } else {
                            trimmed
                        }

                        val text = buildHadithAnnotatedString(
                            parts = parseHadithText(rawArabic),
                            colors = colors.toHadithRichTextColors(),
                            actions = params.hadithActions,
                        )

                        if (block.type == HadithBlockType.SANAD) {
                            span(SpanStyle(color = colors.onBackground.alpha(0.75f))) {
                                append(text)
                            }
                        } else if (block.type == HadithBlockType.MATN) {
                            if (index > 0) append(" ")

                            span(SpanStyle(fontWeight = FontWeight.Bold)) {
                                append(text)
                            }

                            if (index < blocks.lastIndex) append(" ")
                        } else {
                            append(text)
                        }

                        if (lineBreak) {
                            appendLine()
                        }
                    }
                }
            }
        }
    }

    private fun parseTranslation(
        hwc: HadithWithContents,
        params: TextBuilderParams,
        styles: BuilderSessionStyle,
    ): AnnotatedString? {
        if (params.hadithTextOption == HadithTextOption.ONLY_ARABIC) return null

        val targetLangId = IdCodes.langCode(params.translationId)
        val content =
            hwc.contents.firstOrNull { it.lang == targetLangId } ?: return TranslationUtils.getNoTranslationMessage(
                params.uiConfig.context, params.translationId
            )

        val blocks = content.blocks

        if (blocks.isEmpty()) return null

        val colors = params.uiConfig.colors

        val mutedSpanStyle = styles.trSpanStyle.merge(
            SpanStyle(color = colors.onBackground.alpha(0.75f))
        )
        return buildAnnotatedString {
            var index = 0

            while (index < blocks.size) {
                val block = blocks[index]
                index++

                if (block.text.isNullOrEmpty()) continue
                if (!params.isSanadEnabled && block.type == HadithBlockType.SANAD) continue

                val text = buildHadithAnnotatedString(
                    parts = parseHadithText(block.text.trim()),
                    colors = colors.toHadithRichTextColors(),
                    actions = params.hadithActions,
                )

                when (block.type) {
                    HadithBlockType.NARRATOR -> {
                        paragraph(styles.trBodyParagraphStyle) {
                            span(mutedSpanStyle) { append(text) }
                            appendLine()
                        }
                    }

                    in translationLineBreakTypes -> {
                        paragraph(styles.trBodyParagraphStyle) {
                            appendLine()
                            span(styles.trSpanStyle) { append(text) }
                            appendLine()
                        }
                    }

                    else -> {
                        paragraph(styles.trBodyParagraphStyle) {
                            var hasContent = false
                            var blockIndex = index - 1

                            while (blockIndex < blocks.size) {
                                val bodyBlock = blocks[blockIndex]
                                if (bodyBlock.text.isNullOrEmpty()) {
                                    blockIndex++
                                    continue
                                }

                                if (!params.isSanadEnabled && bodyBlock.type == HadithBlockType.SANAD) {
                                    blockIndex++
                                    continue
                                }

                                if (bodyBlock.type == HadithBlockType.NARRATOR || bodyBlock.type in translationLineBreakTypes) {
                                    break
                                }

                                val bodyText = buildHadithAnnotatedString(
                                    parts = parseHadithText(bodyBlock.text.trim()),
                                    colors = colors.toHadithRichTextColors(),
                                    actions = params.hadithActions,
                                )

                                if (hasContent) append(" ")

                                when (bodyBlock.type) {
                                    HadithBlockType.SANAD -> span(mutedSpanStyle) { append(bodyText) }
                                    else -> span(styles.trSpanStyle) { append(bodyText) }
                                }

                                hasContent = true
                                blockIndex++
                            }

                            index = blockIndex
                        }
                    }
                }
            }
        }
    }
}

fun AnnotatedString.Builder.paragraph(style: ParagraphStyle, enabled: Boolean = true, block: () -> Unit) {
    if (enabled) {
        withStyle(style) {
            block()
        }
    } else {
        block()
    }
}

fun AnnotatedString.Builder.span(style: SpanStyle, enabled: Boolean = true, block: () -> Unit) {
    if (enabled) {
        withStyle(style) {
            block()
        }
    } else {
        block()
    }
}
