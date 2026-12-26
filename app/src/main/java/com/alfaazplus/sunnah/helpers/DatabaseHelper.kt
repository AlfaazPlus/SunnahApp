package com.alfaazplus.sunnah.helpers

import android.content.Context
import android.content.res.AssetManager
import androidx.room3.withWriteTransaction
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.db.databases.ExplanationsDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabaseLegacy
import com.alfaazplus.sunnah.db.entities.v2.IdCodes
import com.alfaazplus.sunnah.ui.utils.app.appPlatformLocale
import com.alfaazplus.sunnah.ui.utils.app.normalizedLanguageCode
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.InputStream

private fun AssetManager.openPrebuiltStream(base: String): Pair<String, InputStream>? {
    for (name in listOf("corpus.pb.xz", "corpus.pb.gz", "corpus.pb")) {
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
        onProgress: ((progress: Int, collectionName: String?) -> Unit)? = null,
    ) {
        val deviceProfile = DeviceProfile.of(context)
        val startTime = System.currentTimeMillis()
        Logger.d("Hadith v2 streaming corpus import started (tier=${deviceProfile.tier})")

        var importedAny = false
        var lastCollectionName: String? = null
        val assets = context.applicationContext.assets
        val collections = HadithHelper.INCLUDED_COLLECTIONS.toList()
        val totalCollections = collections.size.coerceAtLeast(1)

        onProgress?.invoke(0, null)

        // Collections stream sequentially in constant memory inside a single write transaction
        // so the overall import stays fast (one fsync) without risking OOM on low-RAM devices.
        withContext(Dispatchers.IO) {
            database.withWriteTransaction {
                collections.forEachIndexed { index, collectionId ->
                    val opened = assets.openCorpusAssetStream(collectionId)
                    if (opened == null) {
                        Logger.d("DatabaseHelper: no corpus asset under prebuilt-hadiths/$collectionId")
                        onProgress?.invoke(
                            ((index + 1) * 100 / totalCollections).coerceIn(0, 100),
                            lastCollectionName,
                        )
                        return@forEachIndexed
                    }

                    val [assetPath, rawStream] = opened
                    try {
                        openPossiblyCompressed(rawStream, deviceProfile.decompressBufferBytes).use { stream ->
                            database.importCorpusStream(
                                stream = stream,
                                collectionKey = collectionId,
                                batchConfig = deviceProfile.importBatches,
                                pipelineCapacity = deviceProfile.importPipelineCapacity,
                            )
                        }
                        importedAny = true
                        lastCollectionName = resolveCollectionTitle(database, collectionId)
                            ?: lastCollectionName
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Logger.saveError(e, "DatabaseHelper:$assetPath")
                    }

                    onProgress?.invoke(
                        ((index + 1) * 100 / totalCollections).coerceIn(0, 100),
                        lastCollectionName,
                    )
                }
            }
        }

        if (importedAny) {
            database.checkpointAndOptimize("sunnahapp_db:assets")
            AppPreferences.setAssetHadithsImportedVersion(HadithHelper.PREBUILT_HADITHS_VERSION)
            Logger.d("Hadith v2 streaming corpus import finished in ${System.currentTimeMillis() - startTime} ms")
        } else {
            Logger.d("Hadith v2 streaming corpus import skipped (no corpus assets loaded)")
        }

        onProgress?.invoke(100, lastCollectionName)
    }

    private suspend fun resolveCollectionTitle(
        database: HadithDatabase,
        collectionKey: String,
    ): String? {
        val collection = database.hadithDao.getCollectionByKey(collectionKey) ?: return null
        val langCode = appPlatformLocale().language.normalizedLanguageCode()
        val langCodes = TranslationUtils.metadataLangCodes(langCode)
        val translations = database.hadithDao.getCollectionTranslations(
            collectionIds = listOf(collection.id),
            langCodes = langCodes.map(IdCodes::langCode),
        )

        return langCodes.firstNotNullOfOrNull { code ->
            val encoded = IdCodes.langCode(code)
            translations.firstOrNull { it.lang == encoded }?.title?.takeIf { it.isNotBlank() }
        }
    }

    suspend fun populateExplanationsDataFromAssets(
        context: Context,
        explanationsDatabase: ExplanationsDatabase,
    ) {
        val base = "prebuilt-explanations"
        val deviceProfile = DeviceProfile.of(context)
        val startTime = System.currentTimeMillis()
        val assets = context.applicationContext.assets

        withContext(Dispatchers.IO) {
            val opened = assets.openPrebuiltStream(base)
            if (opened == null) {
                Logger.d("DatabaseHelper: no explanations asset under $base")
                return@withContext
            }

            val [assetPath, rawStream] = opened
            try {
                openPossiblyCompressed(rawStream, deviceProfile.decompressBufferBytes).use { stream ->
                    explanationsDatabase.withWriteTransaction {
                        explanationsDatabase.importExplanationsCorpusStream(
                            stream = stream,
                            batchConfig = deviceProfile.importBatches,
                            pipelineCapacity = deviceProfile.importPipelineCapacity,
                        )
                    }
                }
                explanationsDatabase.checkpointAndOptimize("explanations_db:assets")
                AppPreferences.setAssetExplanationsImportedVersion(HadithHelper.PREBUILT_EXPLANATIONS_VERSION)
                Logger.d("Explanations v2 corpus import finished in ${System.currentTimeMillis() - startTime} ms (tier=${deviceProfile.tier})")
            } catch (e: CancellationException) {
                throw e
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
