package com.alfaazplus.sunnah.db.entities.v2

/**
 * Deterministic integer encodings shared with `sunnahapp_deliverable/id_codec.ts`.
 *
 * Language tags use reversible base-28 packing (`a-z`, `-`) for lengths `1..6`,
 * supporting 2-letter (`ar`, `en`), 3-letter (`ckb`, `haw`), and regional (`pt-br`, `zh-cn`) tags
 * with no lookup table.
 */
object IdCodes {
    private const val LANG_BASE = 28
    private const val LANG_MAX_LEN = 6

    const val LANG_AR: Int = 46
    const val LANG_EN: Int = 154

    /** Encodes a 1..6 char ASCII language tag (`a-z`, `-`) into a positive int32, or `0` if invalid. */
    fun langCode(lang: String): Int {
        val len = lang.length
        if (len !in 1..LANG_MAX_LEN) return 0

        var code = 0

        for (i in 0 until len) {
            val digit = when (val ch = lang[i].lowercaseChar()) {
                in 'a'..'z' -> ch - 'a' + 1
                '-', '_' -> 27
                else -> return 0
            }

            code = code * LANG_BASE + digit
        }

        return code
    }

    /** Decodes a base-28 language code produced by [langCode] back to its lowercase tag. */
    fun langString(code: Int): String {
        if (code <= 0) return ""

        val chars = CharArray(LANG_MAX_LEN)
        var pos = LANG_MAX_LEN
        var remaining = code

        while (remaining > 0) {
            if (pos == 0) return ""

            val digit = remaining % LANG_BASE
            remaining /= LANG_BASE

            val ch = when (digit) {
                in 1..26 -> ('a' + (digit - 1))
                27 -> '-'
                else -> return ""
            }

            pos--
            chars[pos] = ch
        }

        return String(chars, pos, LANG_MAX_LEN - pos)
    }
}
