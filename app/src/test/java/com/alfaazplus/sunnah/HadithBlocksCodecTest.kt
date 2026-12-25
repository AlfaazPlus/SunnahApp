package com.alfaazplus.sunnah

import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.db.entities.v2.HadithBlockType
import com.alfaazplus.sunnah.db.entities.v2.HadithBlocksCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HadithBlocksCodecTest {

    @Test
    fun roundTripEmptyAndSmallRawBlocks() {
        HadithBlocksCodec.Encoder().use { encoder ->
            val emptyBlob = encoder.encodeBlocks(emptyList())
            assertTrue(HadithBlocksCodec.decode(emptyBlob).isEmpty())
            assertEquals("", HadithBlocksCodec.decodePlainSearchText(emptyBlob))

            val small = listOf(
                HadithBlock(_type = HadithBlockType.NARRATOR.type, text = "Abu Hurairah"),
                HadithBlock(_type = HadithBlockType.MATN.type, text = "Actions are by intentions."),
            )
            val blob = encoder.encodeBlocks(small)
            val decoded = HadithBlocksCodec.decode(blob)

            assertEquals(small, decoded)
            assertEquals(
                "Abu Hurairah Actions are by intentions.",
                HadithBlocksCodec.decodePlainSearchText(blob),
            )
        }
    }

    @Test
    fun roundTripCompressedArabicAndSearchableFiltering() {
        val matn = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى. ".repeat(6)
        val blocks = listOf(
            HadithBlock(_type = HadithBlockType.NARRATOR.type, text = "عمر بن الخطاب"),
            HadithBlock(_type = HadithBlockType.MATN.type, text = "<b>$matn</b>"),
            HadithBlock(_type = HadithBlockType.COMMENTARY.type, text = "excluded commentary"),
            HadithBlock(_type = HadithBlockType.NOTE.type, text = "excluded note"),
        )

        HadithBlocksCodec.Encoder().use { encoder ->
            val blob = encoder.encodeBlocks(blocks)
            assertEquals(0x02.toByte(), blob[0])

            val decoded = HadithBlocksCodec.decode(blob)
            assertEquals(blocks, decoded)

            val plain = HadithBlocksCodec.decodePlainSearchText(blob)
            assertTrue(plain.contains("عمر بن الخطاب"))
            assertTrue(plain.contains("إِنَّمَا الأَعْمَالُ"))
            assertTrue(!plain.contains("<b>"))
            assertTrue(!plain.contains("excluded commentary"))
            assertTrue(!plain.contains("excluded note"))
        }
    }

    @Test
    fun handlesMalformedAndTruncatedInputsSafely() {
        assertTrue(HadithBlocksCodec.decode(byteArrayOf()).isEmpty())
        assertEquals("", HadithBlocksCodec.decodePlainSearchText(byteArrayOf()))

        // Unknown format byte
        assertTrue(HadithBlocksCodec.decode(byteArrayOf(0x7F, 0x01)).isEmpty())

        // Truncated varint (continuation bit set)
        assertTrue(HadithBlocksCodec.decode(byteArrayOf(0x01, 0x80.toByte())).isEmpty())
        assertEquals("", HadithBlocksCodec.decodePlainSearchText(byteArrayOf(0x01, 0x80.toByte())))

        // Block length exceeds payload
        assertTrue(HadithBlocksCodec.decode(byteArrayOf(0x01, 0x01, 0x02, 0x50, 'a'.code.toByte())).isEmpty())
    }
}
