package com.alfaazplus.sunnah.db.entities.v2

import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Binary + optional zlib codec for `hadith_contents.blocks` BLOB column.
 *
 * Wire layout:
 * - byte 0: format flag (`0x01` = raw blocks_bin, `0x02` = zlib-deflated blocks_bin)
 * - blocks_bin payload:
 *   - varint32(blockCount)
 *   - repeated: uint8(typeCode) + varint32(textByteLen) + utf8Bytes
 */
object HadithBlocksCodec {
    private const val FORMAT_RAW: Byte = 0x01
    private const val FORMAT_ZLIB: Byte = 0x02

    private const val TYPE_NARRATOR = 0
    private const val TYPE_SANAD = 1
    private const val TYPE_MATN = 2
    private const val TYPE_COMMENTARY = 3
    private const val TYPE_NOTE = 4
    private const val TYPE_TRANSLATION = 5
    private const val TYPE_UNKNOWN = 6

    private const val MIN_COMPRESS_BYTES = 96
    private const val SCRATCH_BUFFER_BYTES = 8 * 1024

    private val TYPE_VALUES = arrayOf(
        HadithBlockType.NARRATOR,
        HadithBlockType.SANAD,
        HadithBlockType.MATN,
        HadithBlockType.COMMENTARY,
        HadithBlockType.NOTE,
        HadithBlockType.TRANSLATION,
        HadithBlockType.UNKNOWN,
    )

    private val threadInflater = object : ThreadLocal<InflaterState>() {
        override fun initialValue(): InflaterState = InflaterState()
    }

    private class ExposedByteArrayOutputStream(initialCapacity: Int) : ByteArrayOutputStream(initialCapacity) {
        val buffer: ByteArray get() = buf
    }

    private class InflaterState {
        val inflater = Inflater()
        val scratch = ByteArray(SCRATCH_BUFFER_BYTES)
        val out = ExposedByteArrayOutputStream(2048)
    }

    /**
     * Reusable encoder for bulk import streams to avoid allocating native [Deflater]
     * state or scratch arrays per hadith row.
     */
    class Encoder(compressionLevel: Int = Deflater.DEFAULT_COMPRESSION) : Closeable {
        private val deflater = Deflater(compressionLevel)
        private val scratch = ByteArray(SCRATCH_BUFFER_BYTES)
        private val rawOut = ExposedByteArrayOutputStream(1024)
        private val compressedOut = ByteArrayOutputStream(1024)

        /**
         * Wraps precompiled raw `blocks_bin` bytes with optional zlib compression.
         */
        fun encodeBinary(raw: ByteArray, length: Int = raw.size): ByteArray {
            if (length <= 0) {
                return byteArrayOf(FORMAT_RAW, 0)
            }

            if (length < MIN_COMPRESS_BYTES) {
                return prependFlag(FORMAT_RAW, raw, length)
            }

            compressedOut.reset()
            compressedOut.write(FORMAT_ZLIB.toInt())

            deflater.reset()
            deflater.setInput(raw, 0, length)
            deflater.finish()

            while (!deflater.finished()) {
                val count = deflater.deflate(scratch)
                if (count > 0) {
                    compressedOut.write(scratch, 0, count)
                } else if (deflater.needsInput()) {
                    break
                }
            }

            return if (compressedOut.size() < length + 1) {
                compressedOut.toByteArray()
            } else {
                prependFlag(FORMAT_RAW, raw, length)
            }
        }

        fun encodeBlocks(blocks: List<HadithBlock>): ByteArray {
            rawOut.reset()
            writeVarint32(rawOut, blocks.size)

            for (i in blocks.indices) {
                val block = blocks[i]
                rawOut.write(block.type.toCode())

                val textBytes = block.text?.toByteArray(Charsets.UTF_8) ?: EMPTY_BYTES
                writeVarint32(rawOut, textBytes.size)
                rawOut.write(textBytes)
            }

            return encodeBinary(rawOut.buffer, rawOut.size())
        }

        override fun close() {
            deflater.end()
        }
    }

    fun decode(blob: ByteArray): List<HadithBlock> {
        if (blob.isEmpty()) return emptyList()

        val payload = unwrapPayload(blob) ?: return emptyList()
        val data = payload.bytes
        val end = payload.length
        var pos = payload.offset

        val countPacked = readVarintPacked(data, pos, end)
        if (countPacked < 0L) return emptyList()

        val count = countPacked.toInt()
        pos = (countPacked ushr 32).toInt()

        if (count <= 0) return emptyList()

        val result = ArrayList<HadithBlock>(count)

        for (i in 0 until count) {
            if (pos >= end) break

            val typeCode = data[pos].toInt() and 0xFF
            pos++

            val lenPacked = readVarintPacked(data, pos, end)
            if (lenPacked < 0L) break

            val textLen = lenPacked.toInt()
            pos = (lenPacked ushr 32).toInt()

            if (textLen < 0 || pos + textLen > end) break

            val text = if (textLen == 0) null else String(data, pos, textLen, Charsets.UTF_8)
            pos += textLen

            val blockType = if (typeCode in TYPE_VALUES.indices) TYPE_VALUES[typeCode] else HadithBlockType.UNKNOWN
            result.add(HadithBlock(_type = blockType.type, text = text))
        }

        return result
    }

    /**
     * Extracts plain searchable text directly from the binary blob without allocating
     * intermediate [HadithBlock] objects or JSON trees.
     */
    fun decodePlainSearchText(blob: ByteArray): String {
        if (blob.isEmpty()) return ""

        val payload = unwrapPayload(blob) ?: return ""
        val data = payload.bytes
        val end = payload.length
        var pos = payload.offset

        val countPacked = readVarintPacked(data, pos, end)
        if (countPacked < 0L) return ""

        val count = countPacked.toInt()
        pos = (countPacked ushr 32).toInt()

        if (count <= 0) return ""

        val sb = StringBuilder(end - pos)

        for (i in 0 until count) {
            if (pos >= end) break

            val typeCode = data[pos].toInt() and 0xFF
            pos++

            val lenPacked = readVarintPacked(data, pos, end)
            if (lenPacked < 0L) break

            val textLen = lenPacked.toInt()
            pos = (lenPacked ushr 32).toInt()

            if (textLen < 0 || pos + textLen > end) break

            if (textLen > 0 && isSearchableType(typeCode)) {
                val cleaned = String(data, pos, textLen, Charsets.UTF_8)
                    .trim()
                    .stripHtml()

                if (cleaned.isNotEmpty()) {
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(cleaned)
                }
            }

            pos += textLen
        }

        return sb.toString()
    }

    private fun isSearchableType(typeCode: Int): Boolean {
        return typeCode == TYPE_MATN ||
            typeCode == TYPE_TRANSLATION ||
            typeCode == TYPE_NARRATOR ||
            typeCode == TYPE_SANAD
    }

    private fun HadithBlockType.toCode(): Int = when (this) {
        HadithBlockType.NARRATOR -> TYPE_NARRATOR
        HadithBlockType.SANAD -> TYPE_SANAD
        HadithBlockType.MATN -> TYPE_MATN
        HadithBlockType.COMMENTARY -> TYPE_COMMENTARY
        HadithBlockType.NOTE -> TYPE_NOTE
        HadithBlockType.TRANSLATION -> TYPE_TRANSLATION
        HadithBlockType.UNKNOWN -> TYPE_UNKNOWN
    }

    private class PayloadSlice(
        val bytes: ByteArray,
        val offset: Int,
        val length: Int,
    )

    private fun unwrapPayload(blob: ByteArray): PayloadSlice? {
        return when (blob[0]) {
            FORMAT_RAW -> PayloadSlice(blob, 1, blob.size)
            FORMAT_ZLIB -> inflate(blob)
            else -> null
        }
    }

    private fun inflate(blob: ByteArray): PayloadSlice? {
        val state = threadInflater.get() ?: return null
        val inflater = state.inflater
        val scratch = state.scratch
        val out = state.out

        return try {
            inflater.reset()
            inflater.setInput(blob, 1, blob.size - 1)
            out.reset()

            while (!inflater.finished()) {
                val count = inflater.inflate(scratch)
                if (count > 0) {
                    out.write(scratch, 0, count)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }

            // Safe because inflate() results are consumed synchronously on the same thread.
            PayloadSlice(out.buffer, 0, out.size())
        } catch (_: Exception) {
            null
        }
    }

    private fun prependFlag(flag: Byte, payload: ByteArray, length: Int = payload.size): ByteArray {
        val out = ByteArray(length + 1)
        out[0] = flag
        System.arraycopy(payload, 0, out, 1, length)

        return out
    }

    private fun writeVarint32(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while ((v and -0x80) != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v)
    }

    /**
     * Reads a varint32 in a single pass, packing `(nextOffset << 32) | (value & 0xFFFFFFFFL)`
     * to avoid boxing or scanning the same bytes twice. Returns `-1L` if malformed.
     */
    private fun readVarintPacked(data: ByteArray, start: Int, end: Int): Long {
        var result = 0
        var shift = 0
        var pos = start

        while (pos < end && shift <= 28) {
            val b = data[pos].toInt() and 0xFF
            pos++
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) {
                return (pos.toLong() shl 32) or (result.toLong() and 0xFFFFFFFFL)
            }
            shift += 7
        }

        return -1L
    }

    private val EMPTY_BYTES = ByteArray(0)
}
