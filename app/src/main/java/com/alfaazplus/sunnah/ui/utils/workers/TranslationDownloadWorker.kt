package com.alfaazplus.sunnah.ui.utils.workers

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.sqlite.SQLiteFullException
import android.os.Build
import android.os.storage.StorageManager
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.room3.withWriteTransaction
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.alfaazplus.sunnah.BuildConfig
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.api.fetchInventoryStreamingResponse
import com.alfaazplus.sunnah.api.models.InstalledPackState
import com.alfaazplus.sunnah.api.models.ResourceFormats
import com.alfaazplus.sunnah.api.models.ResourcePack
import com.alfaazplus.sunnah.db.databases.ExplanationsDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabase
import com.alfaazplus.sunnah.helpers.BundleErrorCode
import com.alfaazplus.sunnah.helpers.BundleImportException
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.helpers.bytesToHex
import com.alfaazplus.sunnah.helpers.checkpointAndOptimize
import com.alfaazplus.sunnah.helpers.importBundleStream
import com.alfaazplus.sunnah.helpers.openPossiblyCompressed
import com.alfaazplus.sunnah.ui.activities.MainActivity
import com.alfaazplus.sunnah.ui.search.SearchIndexScheduler
import com.alfaazplus.sunnah.ui.theme.FontPackManager
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.utils.notification.NotificationUtils
import com.alfaazplus.sunnah.ui.utils.notification.NotificationUtils.createForegroundInfoFallback
import com.alfaazplus.sunnah.ui.utils.reader.TranslationManager
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

@HiltWorker
class TranslationDownloadWorker @AssistedInject constructor(
    @Assisted
    private val ctx: Context,
    @Assisted
    params: WorkerParameters,
    private val database: HadithDatabase,
    private val explanationsDatabase: ExplanationsDatabase,
    private val fontPackManager: FontPackManager,
    private val deviceProfile: DeviceProfile,
) : CoroutineWorker(
    ctx,
    params
) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val translationId = inputData.getString("id") ?: return createForegroundInfoFallback(ctx)

        return createForegroundInfo(
            translationId,
            0
        )
    }

    override suspend fun doWork(): Result {
        val translationId = inputData.getString("id") ?: return Result.failure()

        setForeground(
            createForegroundInfo(
                translationId,
                0
            )
        )

        return try {
            downloadAndStore(translationId)
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: BundleImportException) {
            Logger.saveError(
                e,
                "TranslationDownloadWorker"
            )
            Result.failure(
                workDataOf(
                    "error" to e.message,
                    "error_code" to e.code.key,
                )
            )
        } catch (e: SQLiteFullException) {
            Logger.saveError(
                e,
                "TranslationDownloadWorker"
            )
            Result.failure(
                workDataOf(
                    "error" to (e.message ?: "Not enough storage space"),
                    "error_code" to BundleErrorCode.INSUFFICIENT_STORAGE.key,
                )
            )
        } catch (e: IOException) {
            Logger.saveError(
                e,
                "TranslationDownloadWorker"
            )
            Result.failure(
                workDataOf(
                    "error" to (e.message ?: "Network error"),
                    "error_code" to BundleErrorCode.NETWORK_ERROR.key,
                )
            )
        } catch (e: Exception) {
            Logger.saveError(
                e,
                "TranslationDownloadWorker"
            )
            Result.failure(
                workDataOf(
                    "error" to (e.message ?: "Download failed"),
                    "error_code" to BundleErrorCode.UNKNOWN.key,
                )
            )
        }
    }

    private suspend fun downloadAndStore(
        translationId: String,
    ) = withContext(Dispatchers.IO) {
        val pack = ResourceUpdateManager.getTranslationPack(translationId)
            ?: run {
                ResourceUpdateManager.checkAndPerformUpdates()
                ResourceUpdateManager.getTranslationPack(translationId)
            }
            ?: throw BundleImportException(
                BundleErrorCode.NETWORK_ERROR,
                "Translation metadata unavailable for '$translationId'",
            )

        // Gate compatibility and disk space before spending user bandwidth.
        validatePackCompatibility(pack)

        val tmpFile = TranslationManager.getTempDownloadFile(
            ctx,
            translationId
        )
        ensureSufficientStorage(
            tmpFile.parentFile,
            pack.sizeBytes
        )

        val primaryUrl = pack.url
        val fallbackUrl = pack.fallbackUrl?.takeIf { it.isNotBlank() }
        val format = pack.format

        try {
            downloadWithFallback(
                primaryUrl = primaryUrl,
                fallbackUrl = fallbackUrl,
                dest = tmpFile,
                expectedSizeBytes = pack.sizeBytes,
                expectedSha256 = pack.sha256,
                bufferSize = deviceProfile.ioBufferBytes,
            ) { progress ->
                if (!isStopped) {
                    setProgressAsync(workDataOf("progress" to (progress ?: 0)))
                    setForeground(
                        createForegroundInfo(
                            translationId,
                            progress
                        )
                    )
                }
            }

            val installedState = when (format) {
                ResourceFormats.PB_STREAM_V2 -> importStreamV2(
                    tmpFile,
                    translationId,
                    pack,
                    deviceProfile,
                )

                else -> throw BundleImportException(
                    BundleErrorCode.UNSUPPORTED_FORMAT,
                    "Unsupported translation bundle format: $format",
                )
            }

            // Persist local state only after the Room write transaction commits.
            TranslationManager.saveInstalledPackState(
                context = ctx,
                id = translationId,
                state = installedState,
            )

            ResourceUpdateManager.reconcileOutdatedState()

            // Download any optional font assets referenced by this pack.
            val currentManifest = ResourceUpdateManager.getLocalManifest()
            if (currentManifest != null && pack.fonts.isNotEmpty()) {
                if (!isStopped && fontPackManager.getMissingFontIds(pack, currentManifest).isNotEmpty()) {
                    setForeground(createForegroundInfo(translationId, null))
                }

                fontPackManager.ensureFontsForPack(
                    pack = pack,
                    manifest = currentManifest,
                )
            }

            SearchIndexScheduler.enqueueLang(
                applicationContext,
                translationId
            )
        } finally {
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
        }
    }

    private fun validatePackCompatibility(pack: ResourcePack) {
        if (pack.deprecated) {
            throw BundleImportException(
                BundleErrorCode.APP_UPDATE_REQUIRED,
                "This translation pack is deprecated",
            )
        }

        if (pack.isComingSoon) {
            throw BundleImportException(
                BundleErrorCode.UNSUPPORTED_FORMAT,
                "This translation pack is not available yet",
            )
        }

        if (pack.minAppVersion > BuildConfig.VERSION_CODE) {
            throw BundleImportException(
                BundleErrorCode.APP_UPDATE_REQUIRED,
                "App update required (min version ${pack.minAppVersion})",
            )
        }

        val maxAppVersion = pack.maxAppVersion
        if (maxAppVersion != null && BuildConfig.VERSION_CODE > maxAppVersion) {
            throw BundleImportException(
                BundleErrorCode.APP_UPDATE_REQUIRED,
                "App update required (max version $maxAppVersion)",
            )
        }

        if (pack.format !in ResourceFormats.SUPPORTED_TRANSLATION_FORMATS) {
            throw BundleImportException(
                BundleErrorCode.UNSUPPORTED_FORMAT,
                "Unsupported format: ${pack.format}",
            )
        }

        if (pack.schema !in ResourceFormats.SUPPORTED_SCHEMA_VERSIONS) {
            throw BundleImportException(
                BundleErrorCode.UNSUPPORTED_SCHEMA,
                "Unsupported schema version: ${pack.schema}",
            )
        }
    }

    private fun ensureSufficientStorage(dir: File?, expectedSizeBytes: Long?) {
        val target = dir ?: return
        // Reserve 2x the compressed download size to leave headroom for DB writes and temp storage.
        val requiredBytes = if (expectedSizeBytes != null && expectedSizeBytes > 0L) {
            expectedSizeBytes * 2L
        } else {
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val storageManager = ctx.getSystemService(StorageManager::class.java)
            if (storageManager != null) {
                try {
                    val uuid = storageManager.getUuidForPath(target)
                    if (storageManager.getAllocatableBytes(uuid) < requiredBytes) {
                        throw BundleImportException(
                            BundleErrorCode.INSUFFICIENT_STORAGE,
                            "Not enough storage space to download translation",
                        )
                    }

                    if (target.usableSpace < requiredBytes) {
                        storageManager.allocateBytes(
                            uuid,
                            requiredBytes
                        )
                    }

                    return
                } catch (e: BundleImportException) {
                    throw e
                } catch (_: IOException) {
                    // Fall back to usableSpace check when path has no queryable storage UUID.
                }
            }
        }

        if (target.usableSpace in 1 until requiredBytes) {
            throw BundleImportException(
                BundleErrorCode.INSUFFICIENT_STORAGE,
                "Not enough storage space to download translation",
            )
        }
    }

    private suspend fun downloadWithFallback(
        primaryUrl: String,
        fallbackUrl: String?,
        dest: File,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
        bufferSize: Int,
        setProgress: suspend (Int?) -> Unit,
    ) {
        try {
            downloadGithubRawContentToFile(
                url = primaryUrl,
                dest = dest,
                expectedSizeBytes = expectedSizeBytes,
                expectedSha256 = expectedSha256,
                bufferSize = bufferSize,
                setProgress = setProgress,
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fallbackUrl == null || fallbackUrl == primaryUrl) throw e
            Logger.d("TranslationDownloadWorker: primary URL failed, trying fallback ($fallbackUrl)")
            if (dest.exists()) dest.delete()
            downloadGithubRawContentToFile(
                url = fallbackUrl,
                dest = dest,
                expectedSizeBytes = expectedSizeBytes,
                expectedSha256 = expectedSha256,
                bufferSize = bufferSize,
                setProgress = setProgress,
            )
        }
    }

    private suspend fun importStreamV2(
        source: File,
        translationId: String,
        pack: ResourcePack?,
        deviceProfile: DeviceProfile,
    ): InstalledPackState = withContext(Dispatchers.IO) {
        if (!source.exists()) {
            throw BundleImportException(
                BundleErrorCode.CORRUPT_BUNDLE,
                "Source file does not exist"
            )
        }

        val metadata = openPossiblyCompressed(
            raw = source.inputStream(),
            bufferSize = deviceProfile.decompressBufferBytes,
        ).use { stream ->
            database.withWriteTransaction {
                explanationsDatabase.withWriteTransaction {
                    database.importBundleStream(
                        stream = stream,
                        expectedLang = translationId,
                        explanationsDatabase = explanationsDatabase,
                        batchConfig = deviceProfile.importBatches,
                        pipelineCapacity = deviceProfile.importPipelineCapacity,
                    )
                }
            }
        }

        database.checkpointAndOptimize("sunnahapp_db:$translationId")
        explanationsDatabase.checkpointAndOptimize("explanations_db:$translationId")

        val resolvedSections = metadata.sections.ifEmpty {
            pack?.sections.orEmpty()
        }

        InstalledPackState(
            version = maxOf(
                metadata.contentVersion,
                pack?.version ?: 0
            ),
            schema = metadata.schemaVersion,
            format = ResourceFormats.PB_STREAM_V2,
            sha256 = pack?.sha256,
            sections = resolvedSections,
            installedAt = System.currentTimeMillis(),
        )
    }

    private fun createForegroundInfo(
        translationId: String,
        progress: Int?,
    ): ForegroundInfo {
        val channelId = NotificationUtils.CHANNEL_ID_DOWNLOADS
        val label = TranslationUtils.resolveTranslationLabel(translationId)
        val builder = NotificationCompat
            .Builder(
                ctx,
                channelId
            )
            .apply {
                setAutoCancel(false)
                setOngoing(true)
                setShowWhen(false)
                setSilent(true)
                setOnlyAlertOnce(true)
                setSmallIcon(R.drawable.logo_icon)
                setContentTitle(ctx.getString(R.string.downloading))
                setContentText(label)
                setCategory(NotificationCompat.CATEGORY_PROGRESS)
                setProgress(
                    100,
                    progress ?: 0,
                    progress == null
                )
            }

        val flag = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val activityIntent = Intent(
            ctx,
            MainActivity::class.java
        ).apply {
            putExtra(
                Keys.NAV_DESTINATION,
                AppRoute.DEEP_LINK_SETTINGS_TRANSLATIONS
            )
        }

        builder.setContentIntent(
            PendingIntent.getActivity(
                ctx,
                translationId.hashCode(),
                activityIntent,
                flag,
            )
        )

        builder.addAction(
            R.drawable.ic_x,
            ctx.getString(R.string.cancel),
            WorkManager
                .getInstance(applicationContext)
                .createCancelPendingIntent(id)
        )

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                translationId.hashCode(),
                builder.build(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(
                translationId.hashCode(),
                builder.build(),
            )
        }
    }
}


suspend fun downloadGithubRawContentToFile(
    url: String,
    dest: File,
    expectedSizeBytes: Long? = null,
    expectedSha256: String? = null,
    bufferSize: Int = DeviceProfile.DEFAULT_IO_BUFFER_BYTES,
    setProgress: suspend (Int?) -> Unit,
) = withContext(Dispatchers.IO) {
    val response = fetchInventoryStreamingResponse(url)

    if (!response.isSuccessful) {
        throw IOException("Download failed: HTTP ${response.code()}")
    }

    val body = response.body() ?: throw IOException("Response body is null")
    val headerLength = body.contentLength()
    val totalBytes = when {
        headerLength > 0L -> headerLength
        expectedSizeBytes != null && expectedSizeBytes > 0L -> expectedSizeBytes
        else -> -1L
    }
    val normalizedExpectedSha = expectedSha256
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.isNotEmpty() }
    val digest = if (normalizedExpectedSha != null) {
        MessageDigest.getInstance("SHA-256")
    } else {
        null
    }
    var downloaded = 0L

    body
        .byteStream()
        .use { input ->
            BufferedOutputStream(
                dest.outputStream(),
                bufferSize,
            ).use { output ->
                val buffer = ByteArray(bufferSize)
                var lastUpdateTime = 0L

                while (true) {
                    ensureActive()

                    val bytes = input.read(buffer)
                    if (bytes <= 0) break

                    output.write(
                        buffer,
                        0,
                        bytes
                    )
                    digest?.update(
                        buffer,
                        0,
                        bytes
                    )
                    downloaded += bytes

                    val now = System.currentTimeMillis()
                    val isFinished = totalBytes in 1..downloaded

                    if (now - lastUpdateTime >= 2000L || isFinished) {
                        lastUpdateTime = now

                        val progress = if (totalBytes > 0L) {
                            ((downloaded * 100) / totalBytes)
                                .toInt()
                                .coerceIn(
                                    0,
                                    100
                                )
                        } else {
                            null
                        }

                        setProgress(progress)
                    }
                }

                output.flush()
            }
        }

    if (digest != null && normalizedExpectedSha != null) {
        val actual = bytesToHex(digest.digest())

        if (actual != normalizedExpectedSha) {
            if (dest.exists()) dest.delete()
            throw BundleImportException(
                BundleErrorCode.CHECKSUM_MISMATCH,
                "Downloaded translation failed integrity check",
            )
        }
    }
}
