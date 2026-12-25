package com.alfaazplus.sunnah.ui.utils.text

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.alfaazplus.sunnah.ui.components.reader.HadithActions
import com.alfaazplus.sunnah.ui.models.QuranReference
import com.alfaazplus.sunnah.ui.utils.StringUtils

/**
 * Semantic inline colors used by [buildHadithAnnotatedString].
 * Add new semantic tag colors here and in [ColorScheme.toHadithRichTextColors]
 * so callers never need signature changes.
 */
data class HadithRichTextColors(
    val link: Color,
    val muted: Color = Color.Unspecified,
    val speaker: Color = Color.Unspecified,
    val quranVerse: Color = Color.Unspecified,
)

fun ColorScheme.toHadithRichTextColors(): HadithRichTextColors = HadithRichTextColors(
    link = primary,
    muted = onSurfaceVariant.copy(0.75f),
    speaker = secondary,
    quranVerse = Color.Unspecified,
)

private val EMPTY_ANNOTATED_STRING = AnnotatedString("")
private val HONORIFIC_FONT_SIZE = 0.92.em
private val QURAN_VERSE_BASE_WEIGHT = FontWeight.Bold
private val SPEAKER_BASE_WEIGHT = FontWeight.SemiBold

fun buildHadithAnnotatedString(
    text: String,
    colors: HadithRichTextColors,
    actions: HadithActions,
    stripTashkeel: Boolean = false,
): AnnotatedString = buildHadithAnnotatedString(
    parts = parseHadithText(text),
    colors = colors,
    actions = actions,
    stripTashkeel = stripTashkeel,
)

fun buildHadithAnnotatedString(
    parts: List<HadithRichTextPart>,
    colors: HadithRichTextColors,
    actions: HadithActions,
    stripTashkeel: Boolean = false,
): AnnotatedString {
    if (parts.isEmpty()) return EMPTY_ANNOTATED_STRING

    // Fast path: single unstyled plain chunk skips AnnotatedString.Builder completely.
    if (parts.size == 1) {
        val only = parts[0]
        if (only is HadithRichTextPart.Plain && only.styles == 0) {
            return AnnotatedString(
                if (stripTashkeel) StringUtils.stripArabicTashkeel(only.text) else only.text
            )
        }
    }

    // Lazily allocated only if the text actually contains a clickable ref/qref.
    var linkStyles: TextLinkStyles? = null
    fun ensureLinkStyles(): TextLinkStyles = linkStyles ?: TextLinkStyles(
        style = SpanStyle(
            color = colors.link,
            fontWeight = FontWeight.Medium,
            textDecoration = TextDecoration.Underline,
        ),
    ).also { linkStyles = it }

    return buildAnnotatedString {
        for (part in parts) {
            when (part) {
                is HadithRichTextPart.Plain -> appendPlainPart(part, colors, stripTashkeel)

                is HadithRichTextPart.HadithRef -> appendClickablePart(
                    tag = "ref:${part.id}",
                    text = if (stripTashkeel) StringUtils.stripArabicTashkeel(part.text) else part.text,
                    styles = ensureLinkStyles(),
                    onClick = { part.id.toIntOrNull()?.let(actions.onQuickReferenceRequest) },
                )

                is HadithRichTextPart.QuranRef -> appendClickablePart(
                    tag = "qref:${part.chapter}:${part.verses}",
                    text = if (stripTashkeel) StringUtils.stripArabicTashkeel(part.text) else part.text,
                    styles = ensureLinkStyles(),
                    onClick = {
                        QuranReference.parse(part.chapter, part.verses)
                            ?.let(actions.onQuranReferenceRequest)
                    },
                )
            }
        }
    }
}

private fun AnnotatedString.Builder.appendPlainPart(
    part: HadithRichTextPart.Plain,
    colors: HadithRichTextColors,
    stripTashkeel: Boolean,
) {
    val text = if (stripTashkeel) StringUtils.stripArabicTashkeel(part.text) else part.text

    if (part.styles == 0) {
        append(text)
        return
    }

    val color = when {
        part.quranVerse -> colors.quranVerse
        part.speaker -> colors.speaker
        part.honorific || part.note -> colors.muted
        else -> Color.Unspecified
    }

    val fontWeight = when {
        part.bold -> FontWeight.Bold
        part.speaker -> SPEAKER_BASE_WEIGHT
        part.quranVerse -> QURAN_VERSE_BASE_WEIGHT
        else -> null
    }

    val fontStyle = if (part.italic) FontStyle.Italic else null

    withStyle(
        SpanStyle(
            color = color,
            fontSize = if (part.honorific) HONORIFIC_FONT_SIZE else TextUnit.Unspecified,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            textDecoration = if (part.underline) TextDecoration.Underline else TextDecoration.None,
            baselineShift = if (part.superscript) BaselineShift.Superscript else null,
        ),
    ) {
        append(text)
    }
}

private fun AnnotatedString.Builder.appendClickablePart(
    tag: String,
    text: String,
    styles: TextLinkStyles,
    onClick: () -> Unit,
) {
    withLink(
        LinkAnnotation.Clickable(
            tag = tag,
            styles = styles,
            linkInteractionListener = { onClick() },
        ),
    ) {
        append(text)
    }
}
