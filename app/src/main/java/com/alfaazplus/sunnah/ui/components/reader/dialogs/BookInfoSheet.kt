package com.alfaazplus.sunnah.ui.components.reader.dialogs

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.relations.BookWithTranslation
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.components.reader.ActionsProvider
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.StringUtils.formatNumbering
import com.alfaazplus.sunnah.ui.utils.preferences.HadithTextOption
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils.metadataLangCodes
import com.alfaazplus.sunnah.ui.utils.text.buildStyledHadithAnnotatedString
import com.alfaazplus.sunnah.ui.utils.text.textStyle
import com.alfaazplus.sunnah.ui.utils.text.toAnnotatedString

private data class BookContentBlock(
    val langCode: String,
    val text: AnnotatedString,
)

private data class BookInfoSection(
    @StringRes
    val titleRes: Int,
    val blocks: List<BookContentBlock>,
)

@Composable
fun BookInfoSheet(bwt: BookWithTranslation?, onClose: () -> Unit) {
    BottomSheet(
        isOpen = bwt != null,
        onDismiss = onClose,
        title = stringResource(R.string.book_info),
    ) {
        if (bwt != null) {
            ActionsProvider {
                Content(bwt)
            }
        }
    }
}

@Composable
private fun Content(bwt: BookWithTranslation) {
    val hadithTextOption = ReaderPreferences.observeHadithTextOption()
    val translationLangCode = ReaderPreferences.observeHadithTranslation()
    val arabicSizePercent = ReaderPreferences.observeTextSizePercentArabic()
    val translationSizePercent = ReaderPreferences.observeTextSizePercentTranslation()
    val isSerifFontStyle = ReaderPreferences.observeIsSerifFontStyle()
    val showTashkeel = ReaderPreferences.observeShowTashkeel()
    val colors = colorScheme
    val actions = LocalHadithActions.current

    val sections = remember(
        bwt,
        translationLangCode,
        hadithTextOption,
        colors,
        actions,
        arabicSizePercent,
        translationSizePercent,
        isSerifFontStyle,
        showTashkeel,
    ) {
        val langCodes = buildList {
            if (hadithTextOption != HadithTextOption.ONLY_ARABIC) {
                add(translationLangCode)
            }

            if (hadithTextOption != HadithTextOption.ONLY_TRANSLATION) {
                add("ar")
            }
        }

        fun buildBlocks(getter: (String) -> String?): List<BookContentBlock> {
            return langCodes.mapNotNull { lang ->
                getter(lang)?.takeIf { it.isNotBlank() }?.let { raw ->
                    BookContentBlock(
                        langCode = lang,
                        text = buildStyledHadithAnnotatedString(
                            text = raw,
                            langCode = lang,
                            colors = colors,
                            sizePercent = if (lang == "ar") arabicSizePercent else translationSizePercent,
                            isSerifFontStyle = isSerifFontStyle,
                            actions = actions,
                            stripTashkeel = lang == "ar" && !showTashkeel,
                        ),
                    )
                }
            }
        }

        listOfNotNull(
            buildBlocks(bwt::getPreamble)
                .takeIf { it.isNotEmpty() }
                ?.let { BookInfoSection(R.string.book_section_preamble, it) },
            buildBlocks(bwt::getNotes)
                .takeIf { it.isNotEmpty() }
                ?.let { BookInfoSection(R.string.book_section_notes, it) },
            buildBlocks(bwt::getIntro)
                .takeIf { it.isNotEmpty() }
                ?.let { BookInfoSection(R.string.book_section_intro, it) },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BookInfoHeader(bwt, translationLangCode)

        if (sections.isEmpty()) {
            Text(
                text = stringResource(R.string.book_no_details),
                style = typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
            )
        } else {
            SelectionContainer {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    sections.forEach { section ->
                        BookInfoSectionCard(section)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookInfoHeader(bwt: BookWithTranslation, translationLangCode: String) {
    val showTashkeel = ReaderPreferences.observeShowTashkeel()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            bwt.book.number
                ?.takeIf { it.isNotEmpty() }
                ?.let { number ->
                    Box(
                        modifier = Modifier.size(44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.vector_bg2),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(colorScheme.primary),
                            modifier = Modifier.fillMaxSize(),
                        )

                        Text(
                            text = formatNumbering(number, translationLangCode),
                            style = typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onPrimary,
                        )
                    }
                }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                metadataLangCodes(translationLangCode).forEach { langCode ->
                    bwt.getTitle(langCode)
                        ?.takeIf { it.isNotBlank() }
                        ?.let { title ->
                            val isArabic = langCode == "ar"
                            val displayTitle = if (isArabic && !showTashkeel) {
                                com.alfaazplus.sunnah.ui.utils.StringUtils.stripArabicTashkeel(title)
                            } else {
                                title
                            }
                            val baseTitleStyle = textStyle(
                                langCode = langCode,
                                fontSize = if (isArabic) typography.headlineSmall.fontSize else typography.titleMedium.fontSize,
                                fontWeight = if (isArabic) FontWeight.Normal else FontWeight.Medium,
                            )
                            val titleFont = LanguageFontRegistry.titleFont(langCode)
                            Text(
                                text = displayTitle.toAnnotatedString(),
                                style = if (titleFont != null) baseTitleStyle.copy(fontFamily = titleFont) else baseTitleStyle,
                                color = if (isArabic) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                }
            }

            bwt.hadithCount
                ?.takeIf { it > 0 }
                ?.let { count ->
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                    ) {
                        MetadataChip(
                            label = stringResource(R.string.hadiths),
                            value = formatNumbering(count.toString(), translationLangCode),
                        )
                    }
                }
        }
    }
}

@Composable
private fun MetadataChip(
    label: String,
    value: String,
) {
    Surface(
        shape = shapes.small,
        color = colorScheme.secondaryContainer,
    ) {
        Text(
            text = "$label: $value",
            style = typography.labelMedium,
            color = colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun BookInfoSectionCard(section: BookInfoSection) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(section.titleRes),
                style = typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
            )

            HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.35f))

            section.blocks.forEachIndexed { index, block ->
                if (index > 0) {
                    HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.2f))
                }

                Text(
                    text = block.text,
                    color = colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
