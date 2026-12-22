package com.alfaazplus.sunnah.helpers

import android.content.Context
import android.content.res.AssetManager
import androidx.room3.withWriteTransaction
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.db.databases.ExplanationsDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabaseLegacy
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.zip.GZIPInputStream

private fun openPossiblyGzipped(raw: InputStream): InputStream {
    val buffered = BufferedInputStream(raw)
    buffered.mark(2)
    val b0 = buffered.read()
    val b1 = buffered.read()
    buffered.reset()
    val isGzip = b0 == 0x1f && b1 == 0x8b
    return if (isGzip) GZIPInputStream(buffered) else buffered
}

private fun AssetManager.openPrebuiltStream(base: String): Pair<String, InputStream>? {
    for (name in listOf("corpus.pb.gz", "corpus.pb")) {
        val path = "$base/$name"
        try {
            return path to open(path)
        } catch (_: FileNotFoundException) {
        }
    }

    return null
}

private fun AssetManager.openCorpusAssetStream(collectionId: String): Pair<String, InputStream>? {
    return openPrebuiltStream("prebuilt-hadiths/$collectionId")
}

object DatabaseHelper {
    suspend fun populateHadithDataFromAssets(
        context: Context,
        database: HadithDatabase,
        onProgress: ((Int) -> Unit)? = null,
    ) {
        val startTime = System.currentTimeMillis()
        Logger.d("Hadith v2 streaming corpus import started")

        var importedAny = false
        val assets = context.applicationContext.assets
        val collections = HadithHelper.INCLUDED_COLLECTIONS.toList()
        val totalCollections = collections.size.coerceAtLeast(1)

        onProgress?.invoke(0)

        // Collections stream sequentially in constant memory inside a single write transaction
        // so the overall import stays fast (one fsync) without risking OOM on low-RAM devices.
        withContext(Dispatchers.IO) {
            database.withWriteTransaction {
                collections.forEachIndexed { index, collectionId ->
                    val opened = assets.openCorpusAssetStream(collectionId)
                    if (opened == null) {
                        Logger.d("DatabaseHelper: no corpus asset under prebuilt-hadiths/$collectionId")
                        onProgress?.invoke(((index + 1) * 100 / totalCollections).coerceIn(0, 100))
                        return@forEachIndexed
                    }

                    val [assetPath, rawStream] = opened
                    try {
                        openPossiblyGzipped(rawStream).use { stream ->
                            database.importCorpusStream(stream, collectionId)
                        }
                        importedAny = true
                    } catch (e: Exception) {
                        Logger.saveError(e, "DatabaseHelper:$assetPath")
                    }

                    onProgress?.invoke(((index + 1) * 100 / totalCollections).coerceIn(0, 100))
                }
            }
        }

        if (importedAny) {
            AppPreferences.setAssetHadithsImportedVersion(HadithHelper.PREBUILT_HADITHS_VERSION)
            Logger.d("Hadith v2 streaming corpus import finished in ${System.currentTimeMillis() - startTime} ms")
        } else {
            Logger.d("Hadith v2 streaming corpus import skipped (no corpus assets loaded)")
        }

        onProgress?.invoke(100)
    }

    suspend fun populateExplanationsDataFromAssets(
        context: Context,
        explanationsDatabase: ExplanationsDatabase,
    ) {
        val base = "prebuilt-explanations"
        val startTime = System.currentTimeMillis()
        val assets = context.applicationContext.assets

        withContext(Dispatchers.IO) {
            val opened = assets.openPrebuiltStream(base)
            if (opened == null) {
                Logger.d("DatabaseHelper: no explanations asset under $base")
                return@withContext
            }

            val (assetPath, rawStream) = opened
            try {
                openPossiblyGzipped(rawStream).use { stream ->
                    explanationsDatabase.withWriteTransaction {
                        explanationsDatabase.importExplanationsCorpusStream(stream)
                    }
                }
                AppPreferences.setAssetExplanationsImportedVersion(HadithHelper.PREBUILT_EXPLANATIONS_VERSION)
                Logger.d("Explanations v2 corpus import finished in ${System.currentTimeMillis() - startTime} ms")
            } catch (e: Exception) {
                Logger.saveError(e, "DatabaseHelper:$assetPath")
            }
        }
    }

    suspend fun cleanupLegacyHadithData(legacy: HadithDatabaseLegacy) {
        for (id in getLegacyIncludedCollectionIds()) {
            legacy.hadithDao.deleteCollection(id)
        }
        Logger.d("DatabaseHelper: legacy hadith collections deleted")
    }
}

fun getLegacyIncludedCollectionIds(): List<Int> {
    /**
     * There were 6 legacy collections with integer Ids.
     * Mapped in order:
     * bukhari, muslim, nasai, abudawud, tirmidhi, ibnmajah
     */
    return (1..6).toList()
}
