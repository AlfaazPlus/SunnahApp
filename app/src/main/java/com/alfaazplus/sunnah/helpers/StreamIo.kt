package com.alfaazplus.sunnah.helpers

import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

private val HEX_DIGITS = "0123456789abcdef".toCharArray()
private val XZ_MAGIC = byteArrayOf(0xFD.toByte(), 0x37, 0x7A, 0x58, 0x5A, 0x00)

/**
 * Wraps [raw] in a [BufferedInputStream] sized to [bufferSize] and transparently
 * layers an [XZInputStream] or [GZIPInputStream] when the matching magic bytes are present.
 */
fun openPossiblyCompressed(
    raw: InputStream,
    bufferSize: Int = DeviceProfile.DEFAULT_IO_BUFFER_BYTES,
): InputStream {
    val buffered = BufferedInputStream(raw, bufferSize)
    buffered.mark(XZ_MAGIC.size)

    val header = ByteArray(XZ_MAGIC.size)
    var readTotal = 0

    while (readTotal < header.size) {
        val count = buffered.read(header, readTotal, header.size - readTotal)
        if (count <= 0) break
        readTotal += count
    }

    buffered.reset()

    if (readTotal >= XZ_MAGIC.size && XZ_MAGIC.indices.all { header[it] == XZ_MAGIC[it] }) {
        return XZInputStream(buffered)
    }

    val isGzip = readTotal >= 2 &&
        (header[0].toInt() and 0xFF) == 0x1F &&
        (header[1].toInt() and 0xFF) == 0x8B

    return if (isGzip) {
        GZIPInputStream(buffered, bufferSize)
    } else {
        buffered
    }
}

/**
 * Streams [input] into [output] using a single reusable buffer of [bufferSize] bytes,
 * optionally updating [digest] inline to avoid re-reading the written file from disk.
 */
fun copyStream(
    input: InputStream,
    output: OutputStream,
    bufferSize: Int = DeviceProfile.DEFAULT_IO_BUFFER_BYTES,
    digest: MessageDigest? = null,
) {
    val buffer = ByteArray(bufferSize)

    while (true) {
        val read = input.read(buffer)
        if (read <= 0) break

        output.write(buffer, 0, read)
        digest?.update(buffer, 0, read)
    }

    output.flush()
}

/**
 * Allocation-minimal lowercase hex conversion without `String.format`.
 */
fun bytesToHex(bytes: ByteArray, byteLimit: Int = bytes.size): String {
    val count = minOf(byteLimit, bytes.size)
    val chars = CharArray(count * 2)

    for (i in 0 until count) {
        val v = bytes[i].toInt() and 0xFF
        chars[i * 2] = HEX_DIGITS[v ushr 4]
        chars[i * 2 + 1] = HEX_DIGITS[v and 0x0F]
    }

    return String(chars)
}
