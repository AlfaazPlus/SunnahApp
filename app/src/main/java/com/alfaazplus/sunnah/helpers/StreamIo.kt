package com.alfaazplus.sunnah.helpers

import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

private val HEX_DIGITS = "0123456789abcdef".toCharArray()

/**
 * Wraps [raw] in a [BufferedInputStream] sized to [bufferSize] and transparently
 * layers a [GZIPInputStream] (also sized to [bufferSize]) when gzip magic bytes are present.
 */
fun openPossiblyGzipped(
    raw: InputStream,
    bufferSize: Int = DeviceProfile.DEFAULT_IO_BUFFER_BYTES,
): InputStream {
    val buffered = BufferedInputStream(raw, bufferSize)
    buffered.mark(2)

    val b0 = buffered.read()
    val b1 = buffered.read()
    buffered.reset()

    val isGzip = b0 == 0x1f && b1 == 0x8b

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
