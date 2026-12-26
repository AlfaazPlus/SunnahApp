package com.alfaazplus.sunnah.ui.utils

import java.util.Locale

object StringUtils {
    const val DASH: String = "–"
    const val VERTICAL_BAR: String = "│"
    const val HYPHEN: String = "—"
    const val RTL_MARK: String = "\u200F"
    private const val LTR_ISOLATE_START = "\u2066"
    private const val LTR_ISOLATE_END = "\u2069"
    const val ELLIPSIS: String = "…"

    /**
     * Formats a collection name and hadith number for display, applying bidi isolates
     * so mixed RTL labels and LTR references (e.g. "1551a") render in reading order.
     */
    fun formatCollectionNumbering(
        collectionName: String?,
        number: String?,
        langCode: String?,
    ): String {
        val resolvedName = collectionName ?: "?"
        val resolvedNumber = number ?: "?"

        val displayNumber = if (langCode == "bn") resolvedNumber.toBengaliDigits()
        else resolvedNumber

        return if (isRtlLanguage(langCode)) {
            "$resolvedName : $LTR_ISOLATE_START$displayNumber$LTR_ISOLATE_END"
        } else {
            "$resolvedName: $displayNumber"
        }
    }

    fun formatNumbering(
        number: String?,
        langCode: String?,
    ): String {
        if (number.isNullOrEmpty()) return ""

        return if (langCode == "bn") number.toBengaliDigits()
        else number
    }

    /**
     * Converts any Unicode decimal digit (Bengali, Arabic-Indic, Persian/Urdu, Devanagari,
     * fullwidth, etc.) to ASCII '0'..'9'.
     *
     * Returns the original [String] without allocating when no conversion is needed.
     */
    fun normalizeDigitsToAscii(text: String): String {
        val len = text.length
        var firstChangeIndex = -1

        for (i in 0 until len) {
            val c = text[i]
            if (c !in '0'..'9' && Character.isDigit(c)) {
                firstChangeIndex = i
                break
            }
        }

        if (firstChangeIndex == -1) return text

        val buffer = text.toCharArray()

        for (i in firstChangeIndex until len) {
            val c = buffer[i]
            if (c !in '0'..'9' && Character.isDigit(c)) {
                val value = Character.digit(c, 10)
                if (value in 0..9) {
                    buffer[i] = ('0'.code + value).toChar()
                }
            }
        }

        return String(buffer)
    }

    private fun String.toBengaliDigits(): String = map { ch ->
        when (ch) {
            '0' -> '০'
            '1' -> '১'
            '2' -> '২'
            '3' -> '৩'
            '4' -> '৪'
            '5' -> '৫'
            '6' -> '৬'
            '7' -> '৭'
            '8' -> '৮'
            '9' -> '৯'
            else -> ch
        }
    }.joinToString("")


    fun isRTL(c: Char): Boolean {
        val d = Character.getDirectionality(c)
        return d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE
    }

    /**
     * Removes only short-vowel/tanwin/sukun tashkeel marks (U+064B..U+0650, U+0652)
     * in a single linear pass with zero allocations when none are present.
     *
     * Intentionally preserves marks that can alter letters, pronunciation, or meaning:
     * - Shadda (U+0651), e.g. عَلَّمَ vs عَلِمَ
     * - Maddah above (U+0653) and hamza above/below (U+0654, U+0655) for decomposed forms
     * - Superscript/dagger alef (U+0670), e.g. ذَٰلِكَ, كِتَٰب
     * - Quranic stop/waqf signs and small letters (U+06D6..U+06ED)
     */
    fun stripArabicTashkeel(text: String): String {
        val len = text.length
        var firstMarkIndex = -1

        for (i in 0 until len) {
            if (isStrippableTashkeel(text[i])) {
                firstMarkIndex = i
                break
            }
        }

        if (firstMarkIndex == -1) return text

        val buffer = CharArray(len - 1)
        text.toCharArray(buffer, 0, 0, firstMarkIndex)
        var writeIndex = firstMarkIndex

        for (i in firstMarkIndex + 1 until len) {
            val c = text[i]

            if (!isStrippableTashkeel(c)) {
                buffer[writeIndex++] = c
            }
        }

        return String(buffer, 0, writeIndex)
    }

    private fun isStrippableTashkeel(c: Char): Boolean =
        c in '\u064B'..'\u0652' && c != '\u0651'

    /**
     * Normalizes Arabic text for search indexing and querying:
     * strips harakat/tashkeel, dagger alef, and tatweel, and folds hamza/alif/ya/ta-marbuta
     * variants so queries match regardless of keyboard diacritics or spelling style.
     *
     * Returns the original [String] without allocating when no character needs normalization.
     */
    fun normalizeArabicForSearch(text: String): String {
        val len = text.length
        var firstChangeIndex = -1

        for (i in 0 until len) {
            if (needsArabicSearchNormalization(text[i])) {
                firstChangeIndex = i
                break
            }
        }

        if (firstChangeIndex == -1) return text

        val buffer = CharArray(len)

        text.toCharArray(buffer, 0, 0, firstChangeIndex)

        var writeIndex = firstChangeIndex

        for (i in firstChangeIndex until len) {
            val mapped = mapArabicSearchChar(text[i])
            if (mapped != '\u0000') {
                buffer[writeIndex++] = mapped
            }
        }

        return String(buffer, 0, writeIndex)
    }

    private fun needsArabicSearchNormalization(c: Char): Boolean {
        return c in '\u0622'..'\u0671' && mapArabicSearchChar(c) != c
    }

    internal fun mapArabicSearchChar(c: Char): Char = when (c) {
        '\u0640', // Tatweel
        in '\u064B'..'\u065F', // Tashkeel, shadda, maddah, hamza above/below
        '\u0670', // Superscript/dagger alef
        -> '\u0000'
        '\u0622', '\u0623', '\u0625', '\u0671' -> '\u0627' // Alef variants -> ا
        '\u0649', '\u0626' -> '\u064A' // Alef maqsura / ya-hamza -> ي
        '\u0624' -> '\u0648' // Waw-hamza -> و
        '\u0629' -> '\u0647' // Ta marbuta -> ه
        else -> c
    }

    private val rtlLangCodes = setOf("ar", "fa", "ur", "ps", "sd", "ug", "dv", "he", "yi", "ku", "syr", "ckb")

    fun isRtlLanguage(langCode: String?): Boolean {
        if (langCode.isNullOrEmpty()) {
            return false
        }

        val normalized = langCode.trim()

        if (normalized.equals("az-Arab", ignoreCase = true)) {
            return true
        }

        val baseCode = normalized
            .substringBefore('-')
            .substringBefore('_')
            .lowercase(Locale.ROOT)

        return baseCode in rtlLangCodes
    }
}
