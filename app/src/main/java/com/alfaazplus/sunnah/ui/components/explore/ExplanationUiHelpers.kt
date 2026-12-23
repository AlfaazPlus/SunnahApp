package com.alfaazplus.sunnah.ui.components.explore

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.ui.components.reader.dialogs.accentColor
import com.alfaazplus.sunnah.ui.components.reader.dialogs.labelRes
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import java.util.Locale

fun gradeCategoryForId(gradeId: String): HadithGradeCategory? {
    if (gradeId.isBlank()) return null
    val gradeType = HadithGradeType.fromValue(gradeId)
    return HadithGradeCategory.entries.firstOrNull { gradeType.type in it.gradeIds }
}

fun layoutDirectionForLang(langCode: String): LayoutDirection {
    return if (StringUtils.isRtlLanguage(langCode)) LayoutDirection.Rtl else LayoutDirection.Ltr
}

fun resolveLanguageDisplayName(langCode: String): String {
    val locale = Locale.forLanguageTag(langCode)
    return locale
        .getDisplayLanguage(Locale.ENGLISH)
        .takeIf {
            it.isNotBlank() && !it.equals(
                langCode,
                ignoreCase = true
            )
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
                horizontal = 8.dp,
                vertical = 3.dp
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
                horizontal = 6.dp,
                vertical = 3.dp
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
    containerColor: Color = colorScheme.surfaceContainerLow,
) {
    val showFallbackBadge = item.lang != preferredLang
    val direction = layoutDirectionForLang(item.lang)
    val a11yDescription = buildString {
        append(item.title)
        if (item.gradeLabel.isNotBlank()) {
            append(", ")
            append(item.gradeLabel)
        }
        if (showFallbackBadge) {
            append(", ")
            append(resolveLanguageDisplayName(item.lang))
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            },
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = colorScheme.onSurface,
        ),
        border = BorderStroke(
            1.dp,
            colorScheme.outlineVariant.alpha(0.4f)
        ),
        onClick = onClick,
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (item.gradeId.isNotBlank() || item.gradeLabel.isNotBlank()) {
                        ExplanationGradePill(
                            gradeId = item.gradeId,
                            gradeLabel = item.gradeLabel,
                        )
                    }

                    if (showFallbackBadge) {
                        LanguageBadgeChip(langCode = item.lang)
                    }
                }

                Text(
                    text = item.title,
                    style = typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!snippet.isNullOrEmpty()) {
                    Text(
                        text = snippet,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

fun parseExplanationBlocks(blocksJson: String): List<HadithBlock> {
    if (blocksJson.isBlank()) return emptyList()
    return try {
        JsonHelper.json.decodeFromString<List<HadithBlock>>(blocksJson)
    } catch (_: Exception) {
        emptyList()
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
            explanationId,
            displayedLang
        )
    )
}

fun sharePlainText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(
            Intent.EXTRA_TEXT,
            text
        )
    }
    context.startActivity(
        Intent.createChooser(
            intent,
            context.getString(R.string.share_via)
        )
    )
}
