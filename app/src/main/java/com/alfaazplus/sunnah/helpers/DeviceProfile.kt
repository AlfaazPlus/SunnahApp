package com.alfaazplus.sunnah.helpers

import android.app.ActivityManager
import android.content.Context

enum class DeviceTier {
    LOW,
    MEDIUM,
    HIGH,
}

data class BundleBatchConfig(
    val wide: Int,
    val hadith: Int,
    val content: Int,
)

data class SearchIndexConfig(
    val hadithBatchSize: Int,
    val explanationBatchSize: Int,
    val parallelism: Int,
)

data class PagingProfile(
    val listPageSize: Int,
    val listPrefetchDistance: Int,
    val searchPageSize: Int,
    val searchPrefetchDistance: Int,
)

data class CacheProfile(
    val topicImages: Int,
    val referenceModels: Int,
    val fontFamilies: Int,
    val flowCacheEntries: Int,
)

data class BackupProfile(
    val maxCompressedBytes: Int,
    val maxPlainBytes: Int,
)

data class DeviceProfile(
    val tier: DeviceTier,
    val totalRamMb: Int,
    val memoryClassMb: Int,
    val cpuCores: Int,
    val isLowRamDevice: Boolean,
    val ioBufferBytes: Int,
    val decompressBufferBytes: Int,
    val importPipelineCapacity: Int,
    val maxConcurrentDownloads: Int,
    val readerBeyondViewportPages: Int,
    val importBatches: BundleBatchConfig,
    val searchIndex: SearchIndexConfig,
    val paging: PagingProfile,
    val caches: CacheProfile,
    val backup: BackupProfile,
) {
    companion object {
        private const val BYTES_PER_MB = 1024L * 1024L
        private const val LOW_RAM_THRESHOLD_MB = 3072
        private const val HIGH_RAM_THRESHOLD_MB = 6144
        private const val LOW_MEMORY_CLASS_MB = 192
        private const val HIGH_MEMORY_CLASS_MB = 256
        private const val HIGH_CPU_CORES = 6

        val DEFAULT_BATCHES = BundleBatchConfig(
            wide = 400,
            hadith = 150,
            content = 50,
        )

        val DEFAULT_SEARCH_INDEX = SearchIndexConfig(
            hadithBatchSize = 300,
            explanationBatchSize = 150,
            parallelism = 1,
        )

        val DEFAULT_PAGING = PagingProfile(
            listPageSize = 20,
            listPrefetchDistance = 3,
            searchPageSize = 12,
            searchPrefetchDistance = 3,
        )

        val DEFAULT_CACHES = CacheProfile(
            topicImages = 12,
            referenceModels = 6,
            fontFamilies = 8,
            flowCacheEntries = 64,
        )

        const val DEFAULT_IO_BUFFER_BYTES = 32 * 1024

        val DEFAULT_BACKUP = BackupProfile(
            maxCompressedBytes = 4 * 1024 * 1024,
            maxPlainBytes = 16 * 1024 * 1024,
        )

        val SCALED_BACKUP = BackupProfile(
            maxCompressedBytes = 8 * 1024 * 1024,
            maxPlainBytes = 32 * 1024 * 1024,
        )

        @Volatile
        private var cached: DeviceProfile? = null

        fun of(context: Context): DeviceProfile {
            cached?.let { return it }

            return synchronized(this) {
                cached ?: resolve(context.applicationContext).also { cached = it }
            }
        }

        private fun resolve(context: Context): DeviceProfile {
            val activityManager = context.getSystemService(ActivityManager::class.java)
            val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

            if (activityManager == null) {
                return forTier(
                    tier = DeviceTier.LOW,
                    totalRamMb = 0,
                    memoryClassMb = 0,
                    cpuCores = cpuCores,
                    isLowRamDevice = true,
                )
            }

            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)

            val totalRamMb = (memoryInfo.totalMem / BYTES_PER_MB).toInt()
            val memoryClassMb = activityManager.memoryClass
            val isLowRamDevice = activityManager.isLowRamDevice

            val tier = when {
                isLowRamDevice || totalRamMb <= LOW_RAM_THRESHOLD_MB || memoryClassMb < LOW_MEMORY_CLASS_MB -> {
                    DeviceTier.LOW
                }

                totalRamMb >= HIGH_RAM_THRESHOLD_MB && memoryClassMb >= HIGH_MEMORY_CLASS_MB && cpuCores >= HIGH_CPU_CORES -> {
                    DeviceTier.HIGH
                }

                else -> {
                    DeviceTier.MEDIUM
                }
            }

            return forTier(
                tier = tier,
                totalRamMb = totalRamMb,
                memoryClassMb = memoryClassMb,
                cpuCores = cpuCores,
                isLowRamDevice = isLowRamDevice,
            )
        }

        private fun forTier(
            tier: DeviceTier,
            totalRamMb: Int,
            memoryClassMb: Int,
            cpuCores: Int,
            isLowRamDevice: Boolean,
        ): DeviceProfile {
            return when (tier) {
                DeviceTier.LOW -> DeviceProfile(
                    tier = tier,
                    totalRamMb = totalRamMb,
                    memoryClassMb = memoryClassMb,
                    cpuCores = cpuCores,
                    isLowRamDevice = isLowRamDevice,
                    ioBufferBytes = 32 * 1024,
                    decompressBufferBytes = 32 * 1024,
                    importPipelineCapacity = 0,
                    maxConcurrentDownloads = 1,
                    readerBeyondViewportPages = 1,
                    importBatches = DEFAULT_BATCHES,
                    searchIndex = DEFAULT_SEARCH_INDEX,
                    paging = DEFAULT_PAGING,
                    caches = DEFAULT_CACHES,
                    backup = DEFAULT_BACKUP,
                )

                DeviceTier.MEDIUM -> DeviceProfile(
                    tier = tier,
                    totalRamMb = totalRamMb,
                    memoryClassMb = memoryClassMb,
                    cpuCores = cpuCores,
                    isLowRamDevice = isLowRamDevice,
                    ioBufferBytes = 64 * 1024,
                    decompressBufferBytes = 64 * 1024,
                    importPipelineCapacity = 2,
                    maxConcurrentDownloads = 2,
                    readerBeyondViewportPages = 1,
                    importBatches = BundleBatchConfig(
                        wide = 600,
                        hadith = 250,
                        content = 100,
                    ),
                    searchIndex = SearchIndexConfig(
                        hadithBatchSize = 500,
                        explanationBatchSize = 300,
                        parallelism = 2,
                    ),
                    paging = PagingProfile(
                        listPageSize = 25,
                        listPrefetchDistance = 5,
                        searchPageSize = 15,
                        searchPrefetchDistance = 4,
                    ),
                    caches = CacheProfile(
                        topicImages = 24,
                        referenceModels = 12,
                        fontFamilies = 16,
                        flowCacheEntries = 128,
                    ),
                    backup = SCALED_BACKUP,
                )

                DeviceTier.HIGH -> DeviceProfile(
                    tier = tier,
                    totalRamMb = totalRamMb,
                    memoryClassMb = memoryClassMb,
                    cpuCores = cpuCores,
                    isLowRamDevice = isLowRamDevice,
                    ioBufferBytes = 128 * 1024,
                    decompressBufferBytes = 128 * 1024,
                    importPipelineCapacity = 4,
                    maxConcurrentDownloads = 3,
                    readerBeyondViewportPages = 2,
                    importBatches = BundleBatchConfig(
                        wide = 1000,
                        hadith = 400,
                        content = 200,
                    ),
                    searchIndex = SearchIndexConfig(
                        hadithBatchSize = 1000,
                        explanationBatchSize = 600,
                        parallelism = (cpuCores / 2).coerceIn(2, 4),
                    ),
                    paging = PagingProfile(
                        listPageSize = 30,
                        listPrefetchDistance = 8,
                        searchPageSize = 20,
                        searchPrefetchDistance = 6,
                    ),
                    caches = CacheProfile(
                        topicImages = 48,
                        referenceModels = 24,
                        fontFamilies = 32,
                        flowCacheEntries = 256,
                    ),
                    backup = SCALED_BACKUP,
                )
            }
        }
    }
}
