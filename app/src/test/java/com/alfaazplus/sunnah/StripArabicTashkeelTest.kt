package com.alfaazplus.sunnah

import com.alfaazplus.sunnah.ui.utils.StringUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class StripArabicTashkeelTest {

    @Test
    fun stripsShortVowelsAndPreservesShaddaAndLetters() {
        val input = "مَنْ صَامَ رَمَضَانَ إِيمَانًا وَاحْتِسَابًا غُفِرَ لَهُ مَا تَقَدَّمَ مِنْ ذَنْبِهِ"
        val expected = "من صام رمضان إيمانا واحتسابا غفر له ما تقدّم من ذنبه"

        assertEquals(expected, StringUtils.stripArabicTashkeel(input))
    }

    @Test
    fun returnsSameInstanceWhenNoTashkeelPresent() {
        val plainArabic = "الحمد لله رب العالمين"
        val plainEnglish = "Whoever fasts Ramadan"

        assertSame(plainArabic, StringUtils.stripArabicTashkeel(plainArabic))
        assertSame(plainEnglish, StringUtils.stripArabicTashkeel(plainEnglish))
    }

    @Test
    fun preservesMeaningCriticalMarksAndHtmlTags() {
        // Preserves dagger alef (U+0670), shadda (U+0651), and HTML tags/attributes.
        val input = "<qv>ذَٰلِكَ الْكِتَٰبُ</qv> <ref id=\"bukhari_1\">حَدَّثَنَا</ref>"
        val expected = "<qv>ذٰلك الكتٰب</qv> <ref id=\"bukhari_1\">حدّثنا</ref>"

        assertEquals(expected, StringUtils.stripArabicTashkeel(input))
    }

    @Test
    fun preservesDecomposedHamzaMaddahAndQuranicMarks() {
        // Decomposed maddah (U+0653), hamza above (U+0654), hamza below (U+0655),
        // small high noon (U+06E8), and waqf sign (U+06D6).
        val input = "ا\u0653مَنَ ا\u0654ن\u0651َ ا\u0655ن\u0652 نُ\u06E8جِي\u06D6"
        val expected = "ا\u0653من ا\u0654ن\u0651 ا\u0655ن ن\u06E8جي\u06D6"

        assertEquals(expected, StringUtils.stripArabicTashkeel(input))
    }
}
