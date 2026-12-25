package com.alfaazplus.sunnah.ui.components.explore

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.api.JsonHelper
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeType
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.ui.components.reader.dialogs.accentColor
import com.alfaazplus.sunnah.ui.components.reader.dialogs.labelRes
import com.alfaazplus.sunnah.ui.theme.FontRole
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.app.LocalAppLocale
import com.alfaazplus.sunnah.ui.utils.app.appPlatformLocale
import com.alfaazplus.sunnah.ui.utils.text.forLanguage
import com.alfaazplus.sunnah.ui.utils.text.buildHadithAnnotatedString
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import com.alfaazplus.sunnah.ui.utils.text.toHadithRichTextColors
import com.alfaazplus.sunnah.ui.utils.text.textStyleForLang
import java.util.Locale

fun gradeCategoryForId(gradeId: String): HadithGradeCategory? {
    if (gradeId.isBlank()) return null
    val gradeType = HadithGradeType.fromValue(gradeId)

    return HadithGradeCategory.entries.firstOrNull { gradeType.type in it.gradeIds }
}

fun layoutDirectionForLang(langCode: String): LayoutDirection {
    return if (StringUtils.isRtlLanguage(langCode)) LayoutDirection.Rtl else LayoutDirection.Ltr
}

fun resolveLanguageDisplayName(
    langCode: String,
    displayLocale: Locale = appPlatformLocale(),
): String {
    val locale = Locale.forLanguageTag(langCode)

    return locale
        .getDisplayLanguage(displayLocale)
        .takeIf {
            it.isNotBlank() && !it.equals(
                langCode, ignoreCase = true
            )
        }
        ?.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(displayLocale) else it.toString()
        } ?: langCode.uppercase(Locale.US)
}

@Composable
fun ExplanationGradePill(
    gradeId: String,
    gradeLabel: String,
    modifier: Modifier = Modifier,
) {
    val category = gradeCategoryForId(gradeId)
    val label = gradeLabel.ifBlank {
        category
            ?.let { stringResource(it.labelRes()) }
            .orEmpty()
    }

    if (label.isBlank()) return

    val fallbackColor = colorScheme.onSurfaceVariant
    val accent = category?.accentColor(fallbackColor) ?: fallbackColor
    val bgColor = accent.alpha(0.12f)

    Row(
        modifier = modifier
            .clip(shapes.small)
            .background(bgColor)
            .padding(
                horizontal = 8.dp, vertical = 3.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.badge_check),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            style = typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LanguageBadgeChip(
    langCode: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = langCode.uppercase(Locale.US),
        style = typography.labelSmall,
        color = colorScheme.onSurface,
        modifier = modifier
            .clip(shapes.extraSmall)
            .background(colorScheme.surfaceContainer)
            .padding(
                horizontal = 6.dp, vertical = 3.dp
            ),
    )
}

@Composable
fun ExplanationSummaryCard(
    item: ExplanationSummaryRow,
    preferredLang: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    snippet: AnnotatedString? = null,
    highlightedTitle: AnnotatedString? = null,
    containerColor: Color = colorScheme.surface,
    fontRevision: Int = 0,
    isSerif: Boolean = false,
) {
    val showFallbackBadge = item.lang != preferredLang
    val direction = layoutDirectionForLang(item.lang)
    val displayLocale = LocalAppLocale.current.platformLocale
    val baseTitleStyle = typography.titleSmall
    val titleStyle = remember(item.lang, fontRevision, isSerif, baseTitleStyle) {
        baseTitleStyle.forLanguage(
            langCode = item.lang,
            role = FontRole.TITLE,
            isSerif = isSerif,
        )
    }

    val baseBodyStyle = typography.bodyMedium
    val bodyStyle = remember(item.lang, fontRevision, isSerif, baseBodyStyle) {
        baseBodyStyle.forLanguage(
            langCode = item.lang,
            role = FontRole.BODY,
            isSerif = isSerif,
        )
    }

    val scheme = colorScheme
    val richTextColors = remember(scheme) { scheme.toHadithRichTextColors() }
    val displayTitle = remember(item.title, richTextColors) {
        buildHadithAnnotatedString(
            text = item.title,
            colors = richTextColors,
        )
    }

    val a11yDescription = remember(displayTitle, showFallbackBadge, item.lang, displayLocale) {
        buildString {
            append(displayTitle.text)

            if (showFallbackBadge) {
                append(", ")
                append(resolveLanguageDisplayName(item.lang, displayLocale))
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            },
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = colorScheme.onSurface,
        ),
        border = CardDefaults.outlinedCardBorder(),
        onClick = onClick,
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (highlightedTitle != null) {
                        Text(
                            text = highlightedTitle,
                            style = titleStyle,
                            color = colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Text(
                            text = displayTitle,
                            style = titleStyle,
                            color = colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (showFallbackBadge) {
                        LanguageBadgeChip(langCode = item.lang)
                    }
                }

                if (!snippet.isNullOrEmpty()) {
                    Text(
                        text = snippet,
                        style = bodyStyle,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun ExploreSectionLabel(
    text: String,
    count: Int?,
    lang: String,
    fontRevision: Int,
    modifier: Modifier = Modifier,
) {
    val baseStyle = typography.titleLarge
    val titleStyle = remember(lang, fontRevision, baseStyle) {
        baseStyle.forLanguage(
            langCode = lang,
            role = FontRole.TITLE,
        )
    }
    val countStyle = typography.labelMedium.copy(fontFeatureSettings = "tnum")

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(lang)) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = text,
                style = titleStyle,
                color = colorScheme.onSurface,
            )

            if (count != null && count > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .background(
                            color = colorScheme.surfaceContainerHigh,
                            shape = CircleShape,
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = count.toString(),
                        style = countStyle,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun ExploreCategoryRow(
    category: ExplanationCategoryModel,
    preferredLang: String,
    fontRevision: Int,
    isLargeFontScale: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
) {
    val showFallbackBadge = category.lang != preferredLang
    val direction = layoutDirectionForLang(category.lang)
    val countText = pluralStringResource(R.plurals.hadith_count, category.count, category.count)
    val subCountText = if (category.subcategoryCount > 0) {
        pluralStringResource(R.plurals.subcategory_count, category.subcategoryCount, category.subcategoryCount)
    } else {
        null
    }
    val metaText = if (subCountText != null) "$countText · $subCountText" else countText
    val a11yMeta = if (subCountText != null) "$countText, $subCountText" else countText
    val scheme = colorScheme
    val richTextColors = remember(scheme) { scheme.toHadithRichTextColors() }
    val displayTitle = remember(category.title, richTextColors) {
        buildHadithAnnotatedString(
            text = category.title,
            colors = richTextColors,
        )
    }
    val displayLocale = LocalAppLocale.current.platformLocale
    val a11yDescription = remember(displayTitle, a11yMeta, showFallbackBadge, category.lang, displayLocale) {
        buildString {
            append(displayTitle.text)
            append(", ")
            append(a11yMeta)
            if (showFallbackBadge) {
                append(", ")
                append(resolveLanguageDisplayName(category.lang, displayLocale))
            }
        }
    }

    val baseTitleStyle = typography.titleSmall
    val titleStyle = remember(category.lang, fontRevision, baseTitleStyle) {
        baseTitleStyle.forLanguage(
            langCode = category.lang,
            role = FontRole.BODY,
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = a11yDescription
                }
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = colorScheme.primary.alpha(0.10f),
                        shape = shapes.small,
                    ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.col_folder_open),
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = displayTitle,
                        style = titleStyle,
                        color = colorScheme.onSurface,
                        maxLines = if (isLargeFontScale) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )

                    if (showFallbackBadge) {
                        LanguageBadgeChip(langCode = category.lang)
                    }
                }

                Text(
                    text = metaText,
                    style = typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colorScheme.onSurfaceVariant.alpha(0.75f),
                    maxLines = if (isLargeFontScale) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant.alpha(0.65f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun CompactHadithRow(
    item: ExplanationSummaryRow,
    sizePercent: Int,
    isSerif: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
) {
    val fontRevision = LanguageFontRegistry.fontRevision
    val titleStyle = remember(
        item.lang,
        sizePercent,
        isSerif,
        fontRevision,
    ) {
        val base = textStyleForLang(
            langCode = item.lang,
            sizePercent = sizePercent,
            isSerifFontStyle = isSerif,
        )

        val customFont = LanguageFontRegistry.titleFont(item.lang)
        if (customFont != null) base.copy(fontFamily = customFont) else base
    }

    val scheme = colorScheme
    val richTextColors = remember(scheme) { scheme.toHadithRichTextColors() }
    val displayTitle = remember(item.title, richTextColors) {
        buildHadithAnnotatedString(
            text = item.title,
            colors = richTextColors,
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(item.lang)) {
            Text(
                modifier = Modifier.weight(1f),
                text = displayTitle,
                style = titleStyle,
                color = colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant.alpha(0.65f),
            modifier = Modifier.size(16.dp),
        )
    }
}

fun parseExplanationHints(hintsJson: String): List<String> {
    if (hintsJson.isBlank()) return emptyList()
    return try {
        JsonHelper.json
            .decodeFromString<List<String>>(hintsJson)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    } catch (_: Exception) {
        emptyList()
    }
}

fun formatExplanationShareText(
    title: String,
    attribution: String,
    blocks: List<HadithBlock>,
    explanation: String,
    hints: List<String>,
    explanationId: Int,
    displayedLang: String,
): String = buildString {
    if (title.isNotBlank()) {
        appendLine(
            title
                .stripHtml()
                .trim()
        )
        appendLine()
    }

    if (blocks.isNotEmpty()) {
        blocks.forEach { block ->
            val text = block.text
                ?.stripHtml()
                ?.trim()
                .orEmpty()
            if (text.isNotEmpty()) {
                appendLine(text)
            }
        }
        if (attribution.isNotBlank()) {
            appendLine(
                "— ${
                    attribution
                        .stripHtml()
                        .trim()
                }"
            )
        }
        appendLine()
    }

    val expPlain = explanation
        .stripHtml()
        .trim()
    if (expPlain.isNotEmpty()) {
        appendLine("Explanation:")
        appendLine(expPlain)
        appendLine()
    }

    if (hints.isNotEmpty()) {
        appendLine("Key Takeaways:")
        hints.forEachIndexed { index, hint ->
            appendLine(
                "${index + 1}. ${
                    hint
                        .stripHtml()
                        .trim()
                }"
            )
        }
        appendLine()
    }

    append("Source: ")
    append(
        ExplanationsRepository.sourceUrl(
            explanationId, displayedLang
        )
    )
}

fun sharePlainText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(
            Intent.EXTRA_TEXT, text
        )
    }
    context.startActivity(
        Intent.createChooser(
            intent, context.getString(R.string.share_via)
        )
    )
}
