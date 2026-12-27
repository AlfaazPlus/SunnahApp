package com.alfaazplus.sunnah.backup

import com.alfaazplus.sunnah.helpers.BackupProfile
import okio.Buffer
import okio.GzipSink
import okio.GzipSource
import okio.Source

object BackupFiles {
    fun isGzip(bytes: ByteArray): Boolean {
        return bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
    }

    fun readLimited(
        input: Source,
        maxBytes: Int,
        bufferBytes: Int,
    ): ByteArray {
        if (maxBytes < 0) throw BackupReadException(BackupReadFailure.TOO_LARGE)

        val output = Buffer()
        val limit = maxBytes.toLong()
        val chunk = bufferBytes.coerceAtLeast(1).toLong()
        var total = 0L

        while (true) {
            val read = input.read(output, minOf(chunk, limit - total + 1L))
            if (read == -1L) break
            if (read == 0L) continue

            total += read
            if (total > limit) throw BackupReadException(BackupReadFailure.TOO_LARGE)
        }

        return output.readByteArray()
    }

    fun decode(
        bytes: ByteArray,
        limits: BackupProfile,
        bufferBytes: Int,
    ): String {
        if (bytes.isEmpty()) throw BackupReadException(BackupReadFailure.UNREADABLE)

        val plain = if (isGzip(bytes)) {
            if (bytes.size > limits.maxCompressedBytes) {
                throw BackupReadException(BackupReadFailure.TOO_LARGE)
            }

            gunzip(bytes, limits.maxPlainBytes, bufferBytes)
        } else {
            if (bytes.size > limits.maxPlainBytes) {
                throw BackupReadException(BackupReadFailure.TOO_LARGE)
            }

            bytes
        }

        return utf8(plain)
    }

    fun gzip(text: String, bufferBytes: Int): ByteArray {
        val output = Buffer()
        val source = Buffer().writeUtf8(text)
        val chunk = bufferBytes.coerceAtLeast(1).toLong()

        GzipSink(output).use { sink ->
            while (!source.exhausted()) {
                sink.write(source, minOf(source.size, chunk))
            }
        }

        return output.readByteArray()
    }

    private fun gunzip(bytes: ByteArray, maxPlainBytes: Int, bufferBytes: Int): ByteArray {
        return try {
            GzipSource(Buffer().write(bytes)).use { source ->
                readLimited(source, maxPlainBytes, bufferBytes)
            }
        } catch (e: BackupReadException) {
            throw e
        } catch (_: Exception) {
            throw BackupReadException(BackupReadFailure.UNREADABLE)
        }
    }

    private fun utf8(bytes: ByteArray): String = try {
        bytes.decodeToString(throwOnInvalidSequence = true)
    } catch (_: Exception) {
        throw BackupReadException(BackupReadFailure.UNREADABLE)
    }
}
