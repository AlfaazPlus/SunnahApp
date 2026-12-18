package com.alfaazplus.sunnah.ui.utils.topics

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.alfaazplus.sunnah.api.fetchInventoryStreamingResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

object TopicImageLoader {
    private const val CACHE_DIR_NAME = "topic_images"
    private const val MAX_DECODE_DIMENSION_PX = 640

    private val memoryCache = LruCache<String, ImageBitmap>(16)

    fun getCached(url: String): ImageBitmap? {
        return memoryCache.get(url)
    }

    suspend fun load(context: Context, url: String): ImageBitmap? {
        if (url.isBlank()) return null
        memoryCache.get(url)?.let { return it }

        val cacheKey = cacheKeyFor(url)

        return withContext(Dispatchers.IO) {
            val cacheDir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
            val cacheFile = File(cacheDir, cacheKey)

            decodeFile(cacheFile)?.let { bitmap ->
                memoryCache.put(url, bitmap)
                return@withContext bitmap
            }

            runCatching {
                if (!cacheDir.exists()) {
                    cacheDir.mkdirs()
                }
                val response = fetchInventoryStreamingResponse(url)
                val body = response.body() ?: return@withContext null
                val tmpFile = File(cacheDir, "$cacheKey.tmp")

                body.byteStream().use { input ->
                    tmpFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                if (!tmpFile.renameTo(cacheFile)) {
                    tmpFile.copyTo(cacheFile, overwrite = true)
                    tmpFile.delete()
                }

                decodeFile(cacheFile)?.also { bitmap ->
                    memoryCache.put(url, bitmap)
                }
            }.getOrNull()
        }
    }

    private fun cacheKeyFor(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        val hex = buildString(24) {
            for (i in 0 until 12) {
                append(String.format("%02x", digest[i]))
            }
        }
        val ext = url.substringAfterLast('/', "").substringAfterLast('.', "").takeIf {
            it.isNotEmpty() && it.length <= 5
        } ?: "img"
        return "$hex.$ext"
    }

    private fun decodeFile(file: File): ImageBitmap? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
            }
            BitmapFactory.decodeFile(file.absolutePath, options)?.asImageBitmap()
        }.getOrNull()
    }

    private fun calculateInSampleSize(width: Int, height: Int): Int {
        var sampleSize = 1
        val largest = maxOf(width, height)
        while (largest / sampleSize > MAX_DECODE_DIMENSION_PX) {
            sampleSize *= 2
        }
        return sampleSize
    }
}
