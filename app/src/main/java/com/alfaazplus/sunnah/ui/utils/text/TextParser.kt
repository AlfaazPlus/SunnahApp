package com.alfaazplus.sunnah.ui.utils.text

import android.graphics.Typeface
import android.text.Editable
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.SuperscriptSpan
import android.text.style.UnderlineSpan
import androidx.core.text.HtmlCompat
import androidx.core.text.getSpans
import androidx.core.text.parseAsHtml
import org.xml.sax.Attributes
import java.util.Arrays

private const val STYLE_BOLD = 1 shl 0
private const val STYLE_ITALIC = 1 shl 1
private const val STYLE_UNDERLINE = 1 shl 2
private const val STYLE_SUPERSCRIPT = 1 shl 3
private const val STYLE_HONORIFIC = 1 shl 4
private const val STYLE_QURAN_VERSE = 1 shl 5
private const val STYLE_NOTE = 1 shl 6
private const val STYLE_SPEAKER = 1 shl 7

private const val MASK_REF = 1 shl 0
private const val MASK_QREF = 1 shl 1
private const val MASK_STYLE = 1 shl 2
private const val MASK_UNDERLINE = 1 shl 3
private const val MASK_SUPERSCRIPT = 1 shl 4
private const val MASK_SEMANTIC = 1 shl 5
private const val MASK_CUSTOM = MASK_REF or MASK_QREF or MASK_SEMANTIC
private const val MASK_BR = 1 shl 6

sealed interface HadithRichTextPart {
    data class Plain(
        val text: String,
        val styles: Int = 0,
    ) : HadithRichTextPart {
        private fun has(flag: Int): Boolean = (styles and flag) != 0

        val bold: Boolean get() = has(STYLE_BOLD)
        val italic: Boolean get() = has(STYLE_ITALIC)
        val underline: Boolean get() = has(STYLE_UNDERLINE)
        val superscript: Boolean get() = has(STYLE_SUPERSCRIPT)
        val honorific: Boolean get() = has(STYLE_HONORIFIC)
        val quranVerse: Boolean get() = has(STYLE_QURAN_VERSE)
        val note: Boolean get() = has(STYLE_NOTE)
        val speaker: Boolean get() = has(STYLE_SPEAKER)
    }

    data class HadithRef(
        val text: String,
        val id: String,
    ) : HadithRichTextPart

    data class QuranRef(
        val text: String,
        val chapter: Int,
        val verses: String,
    ) : HadithRichTextPart
}

private const val TAG_REF = "ref"
private const val TAG_REF_ATTR_ID = "id"
private const val TAG_QREF = "qref"
private const val TAG_QREF_ATTR_CHAPTER = "chapter"
private const val TAG_QREF_ATTR_VERSES = "verses"
private const val TAG_HON = "hon"
private const val TAG_QV = "qv"
private const val TAG_NOTE = "note"
private const val TAG_SPK = "spk"

private val LINE_BREAK_PATTERN = Regex("(?i)<br\\s*/?>")
private val TAG_PATTERN = Regex("<[^>]*>")

fun parseHadithText(html: String): List<HadithRichTextPart> {
    if (html.isBlank()) return emptyList()

    val hasNull = html.indexOf('\u0000') != -1
    val hasAngle = html.indexOf('<') != -1
    val hasEntity = html.indexOf('&') != -1

    // Fast path: plain text with no markup or entities.
    if (!hasNull && !hasAngle && !hasEntity) {
        return listOf(HadithRichTextPart.Plain(text = html))
    }

    var normalized = if (hasNull) html.replace("\u0000", "") else html
    val presentMask = if (hasAngle) scanPresentTags(normalized) else 0

    if ((presentMask and MASK_BR) != 0) {
        normalized = normalized.replace(LINE_BREAK_PATTERN, "<br/>")
    }
    if (hasEntity && normalized.contains("&nbsp;")) {
        normalized = normalized.replace("&nbsp;", " ")
    }

    val tagHandler = if ((presentMask and MASK_CUSTOM) != 0) {
        HtmlParser(HadithBlockTagHandler())
    } else {
        null
    }

    return try {
        val spanned = normalized.parseAsHtml(
            HtmlCompat.FROM_HTML_MODE_LEGACY,
            null,
            tagHandler,
        )

        spanned.toHadithRichTextParts(presentMask)
    } catch (_: Exception) {
        val fallback = normalized
            .replace(LINE_BREAK_PATTERN, "\n")
            .replace(TAG_PATTERN, "")
            .ifBlank { html.replace(TAG_PATTERN, "") }

        if (fallback.isBlank()) emptyList()
        else listOf(HadithRichTextPart.Plain(text = fallback))
    }
}

/**
 * Single linear scan over `<` tokens (zero regex / zero allocations) so downstream
 * parsing only enables handlers and queries spans for tags that actually exist.
 */
private fun scanPresentTags(text: String): Int {
    var mask = 0
    val len = text.length
    var i = 0

    while (i < len) {
        val lt = text.indexOf('<', i)
        if (lt == -1) break

        var start = lt + 1
        if (start < len && text[start] == '/') start++

        var end = start
        while (end < len) {
            val c = text[end]
            if (c == '>' || c == '/' || c <= ' ') break
            end++
        }

        val nameLen = end - start
        if (nameLen > 0) {
            mask = mask or tagMaskFor(text, start, nameLen)
        }
        i = end + 1
    }

    return mask
}

private fun tagMaskFor(s: String, start: Int, len: Int): Int = when (len) {
    1 -> when (s[start].lowercaseChar()) {
        'b', 'i' -> MASK_STYLE
        'u' -> MASK_UNDERLINE
        else -> 0
    }

    2 -> when {
        s.regionMatches(start, "br", 0, 2, ignoreCase = true) -> MASK_BR
        s.regionMatches(start, "em", 0, 2, ignoreCase = true) -> MASK_STYLE
        s.regionMatches(start, "qv", 0, 2, ignoreCase = true) -> MASK_SEMANTIC
        else -> 0
    }

    3 -> when {
        s.regionMatches(start, "ref", 0, 3, ignoreCase = true) -> MASK_REF
        s.regionMatches(start, "hon", 0, 3, ignoreCase = true) -> MASK_SEMANTIC
        s.regionMatches(start, "spk", 0, 3, ignoreCase = true) -> MASK_SEMANTIC
        s.regionMatches(start, "sup", 0, 3, ignoreCase = true) -> MASK_SUPERSCRIPT
        else -> 0
    }

    4 -> when {
        s.regionMatches(start, "qref", 0, 4, ignoreCase = true) -> MASK_QREF
        s.regionMatches(start, "note", 0, 4, ignoreCase = true) -> MASK_SEMANTIC
        else -> 0
    }

    6 -> if (s.regionMatches(start, "strong", 0, 6, ignoreCase = true)) MASK_STYLE else 0
    else -> 0
}

private class RefSpan(val id: String)
private class QuranRefSpan(val chapter: String, val verses: String)
private class SemanticSpan(val flag: Int)

private class HadithBlockTagHandler : HtmlTagHandler {
    private var refStart = -1
    private var refId: String? = null

    private var qrefStart = -1
    private var qrefChapter: String? = null
    private var qrefVerses: String? = null

    private var semanticStarts: IntArray? = null
    private var semanticFlags: IntArray? = null
    private var semanticDepth = 0

    override fun handleTag(
        opening: Boolean,
        tag: String?,
        output: Editable?,
        attributes: Attributes?,
    ): Boolean {
        if (output == null || tag == null) return false

        return when {
            tag.equals(TAG_REF, ignoreCase = true) -> handleHadithRef(opening, output, attributes)
            tag.equals(TAG_QREF, ignoreCase = true) -> handleQuranRef(opening, output, attributes)
            tag.equals(TAG_HON, ignoreCase = true) -> handleSemantic(opening, output, STYLE_HONORIFIC)
            tag.equals(TAG_QV, ignoreCase = true) -> handleSemantic(opening, output, STYLE_QURAN_VERSE)
            tag.equals(TAG_NOTE, ignoreCase = true) -> handleSemantic(opening, output, STYLE_NOTE)
            tag.equals(TAG_SPK, ignoreCase = true) -> handleSemantic(opening, output, STYLE_SPEAKER)
            else -> false
        }
    }

    private fun handleHadithRef(opening: Boolean, output: Editable, attributes: Attributes?): Boolean {
        if (opening && attributes != null) {
            refStart = output.length
            refId = attributes.getValue(TAG_REF_ATTR_ID).orEmpty()
        } else if (!opening && refStart >= 0 && refId != null) {
            setSpanIfNonEmpty(output, RefSpan(refId!!), refStart)
            refStart = -1
            refId = null
        }
        return true
    }

    private fun handleQuranRef(opening: Boolean, output: Editable, attributes: Attributes?): Boolean {
        if (opening && attributes != null) {
            qrefStart = output.length
            qrefChapter = attributes.getValue(TAG_QREF_ATTR_CHAPTER)
            qrefVerses = attributes.getValue(TAG_QREF_ATTR_VERSES) ?: ""
        } else if (!opening && qrefStart >= 0 && qrefChapter != null && qrefVerses != null) {
            setSpanIfNonEmpty(output, QuranRefSpan(qrefChapter!!, qrefVerses!!), qrefStart)
            qrefStart = -1
            qrefChapter = null
            qrefVerses = null
        }
        return true
    }

    private fun handleSemantic(opening: Boolean, output: Editable, flag: Int): Boolean {
        if (opening) {
            var starts = semanticStarts
            var flags = semanticFlags
            if (starts == null || flags == null) {
                starts = IntArray(4)
                flags = IntArray(4)
                semanticStarts = starts
                semanticFlags = flags
            } else if (semanticDepth == starts.size) {
                starts = starts.copyOf(semanticDepth * 2)
                flags = flags.copyOf(semanticDepth * 2)
                semanticStarts = starts
                semanticFlags = flags
            }
            starts[semanticDepth] = output.length
            flags[semanticDepth] = flag
            semanticDepth++
        } else {
            val starts = semanticStarts ?: return true
            val flags = semanticFlags ?: return true
            for (i in semanticDepth - 1 downTo 0) {
                if (flags[i] == flag) {
                    setSpanIfNonEmpty(output, SemanticSpan(flag), starts[i])
                    semanticDepth = i
                    break
                }
            }
        }
        return true
    }

    private fun setSpanIfNonEmpty(output: Editable, span: Any, start: Int) {
        if (output.length > start) {
            output.setSpan(span, start, output.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}

private fun Spanned.toHadithRichTextParts(presentMask: Int): List<HadithRichTextPart> {
    val content = toString()
    if (content.isEmpty()) return emptyList()

    // Query only span types whose tags actually appeared in the input.
    val styleSpans = if ((presentMask and MASK_STYLE) != 0) getSpans<StyleSpan>() else null
    val underlineSpans = if ((presentMask and MASK_UNDERLINE) != 0) getSpans<UnderlineSpan>() else null
    val superscriptSpans = if ((presentMask and MASK_SUPERSCRIPT) != 0) getSpans<SuperscriptSpan>() else null
    val semanticSpans = if ((presentMask and MASK_SEMANTIC) != 0) getSpans<SemanticSpan>() else null
    val refSpans = if ((presentMask and MASK_REF) != 0) getSpans<RefSpan>() else null
    val qrefSpans = if ((presentMask and MASK_QREF) != 0) getSpans<QuranRefSpan>() else null

    val totalSpans = (styleSpans?.size ?: 0) +
        (underlineSpans?.size ?: 0) +
        (superscriptSpans?.size ?: 0) +
        (semanticSpans?.size ?: 0) +
        (refSpans?.size ?: 0) +
        (qrefSpans?.size ?: 0)

    if (totalSpans == 0) {
        return listOf(HadithRichTextPart.Plain(text = content))
    }

    // Primitive IntArray avoids TreeSet<Int> boxing overhead.
    val raw = IntArray(2 + totalSpans * 2)
    var count = 0
    raw[count++] = 0
    raw[count++] = content.length

    count = collectBoundaries(styleSpans, raw, count)
    count = collectBoundaries(underlineSpans, raw, count)
    count = collectBoundaries(superscriptSpans, raw, count)
    count = collectBoundaries(semanticSpans, raw, count)
    count = collectBoundaries(refSpans, raw, count)
    count = collectBoundaries(qrefSpans, raw, count)

    Arrays.sort(raw, 0, count)

    var uniqueCount = 0
    for (i in 0 until count) {
        val v = raw[i]
        if (uniqueCount == 0 || raw[uniqueCount - 1] != v) {
            raw[uniqueCount++] = v
        }
    }

    val parts = ArrayList<HadithRichTextPart>(uniqueCount)

    for (index in 0 until uniqueCount - 1) {
        val start = raw[index]
        val end = raw[index + 1]
        if (start >= end) continue

        val slice = content.substring(start, end)
        if (slice.isEmpty()) continue

        val ref = firstCovering(refSpans, start, end)
        if (ref != null) {
            appendPart(parts, HadithRichTextPart.HadithRef(text = slice, id = ref.id))
            continue
        }

        val qref = firstCovering(qrefSpans, start, end)
        if (qref != null) {
            appendPart(
                parts,
                HadithRichTextPart.QuranRef(
                    text = slice,
                    chapter = qref.chapter.toIntOrNull() ?: 0,
                    verses = qref.verses,
                ),
            )

            continue
        }

        var flags = 0
        if (styleSpans != null) {
            for (span in styleSpans) {
                if (covers(span, start, end)) {
                    flags = flags or styleFlagFor(span.style)
                }
            }
        }

        if (firstCovering(underlineSpans, start, end) != null) flags = flags or STYLE_UNDERLINE

        if (firstCovering(superscriptSpans, start, end) != null) flags = flags or STYLE_SUPERSCRIPT

        if (semanticSpans != null) {
            for (span in semanticSpans) {
                if (covers(span, start, end)) {
                    flags = flags or span.flag
                }
            }
        }

        appendPart(parts, HadithRichTextPart.Plain(text = slice, styles = flags))
    }

    return parts
}

private fun Spanned.covers(span: Any, start: Int, end: Int): Boolean =
    getSpanStart(span) <= start && getSpanEnd(span) >= end

private fun <T : Any> Spanned.collectBoundaries(spans: Array<T>?, out: IntArray, startIdx: Int): Int {
    if (spans == null) return startIdx
    var idx = startIdx
    for (span in spans) {
        out[idx++] = getSpanStart(span)
        out[idx++] = getSpanEnd(span)
    }
    return idx
}

private fun <T : Any> Spanned.firstCovering(spans: Array<T>?, start: Int, end: Int): T? {
    if (spans == null) return null
    for (span in spans) {
        if (covers(span, start, end)) return span
    }
    return null
}

private fun styleFlagFor(style: Int): Int = when (style) {
    Typeface.BOLD -> STYLE_BOLD
    Typeface.ITALIC -> STYLE_ITALIC
    Typeface.BOLD_ITALIC -> STYLE_BOLD or STYLE_ITALIC
    else -> 0
}

private fun appendPart(parts: MutableList<HadithRichTextPart>, next: HadithRichTextPart) {
    when (val previous = parts.lastOrNull()) {
        is HadithRichTextPart.Plain if next is HadithRichTextPart.Plain && previous.styles == next.styles -> {
            parts[parts.lastIndex] = HadithRichTextPart.Plain(
                text = previous.text + next.text,
                styles = previous.styles,
            )
        }

        is HadithRichTextPart.HadithRef if next is HadithRichTextPart.HadithRef && previous.id == next.id -> {
            parts[parts.lastIndex] = HadithRichTextPart.HadithRef(
                text = previous.text + next.text,
                id = previous.id,
            )
        }

        is HadithRichTextPart.QuranRef if next is HadithRichTextPart.QuranRef && previous.chapter == next.chapter && previous.verses == next.verses -> {
            parts[parts.lastIndex] = HadithRichTextPart.QuranRef(
                text = previous.text + next.text,
                chapter = previous.chapter,
                verses = previous.verses,
            )
        }

        else -> parts += next
    }
}
