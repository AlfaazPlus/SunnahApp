package com.alfaazplus.sunnah.ui.models.reference

import android.util.LruCache
import java.util.concurrent.atomic.AtomicInteger

sealed interface ReferenceThumbnail {
    data class RemoteUrl(val url: String) : ReferenceThumbnail
    data class ResourceId(val id: Int) : ReferenceThumbnail
}

sealed interface ReferenceHadithSource {
    data class HadithIds(val ids: List<String>) : ReferenceHadithSource
    data class HadithUrns(val urns: List<Long>) : ReferenceHadithSource
}

data class ReferenceHadithGroup(
    val key: String,
    val title: String,
    val source: ReferenceHadithSource,
)

data class ReferenceHadithModel(
    val title: String,
    val desc: String? = null,
    val thumbnail: ReferenceThumbnail? = null,
    val translationId: String? = null,
    val source: ReferenceHadithSource? = null,
    val groups: List<ReferenceHadithGroup> = emptyList(),
)

/**
 * Lightweight bounded in-memory handoff store so callers can pass arbitrarily
 * large hadith reference lists to ReferenceScreen without hitting Binder/SavedState limits.
 */
object ReferenceHadithStore {
    private const val MAX_ENTRIES = 8
    private val nextKey = AtomicInteger(1)
    private val cache = LruCache<String, ReferenceHadithModel>(MAX_ENTRIES)

    fun configureCache(maxEntries: Int) {
        if (maxEntries > 0) {
            cache.resize(maxEntries)
        }
    }

    fun put(model: ReferenceHadithModel): String {
        val key = "ref_${nextKey.getAndIncrement()}"
        cache.put(key, model)
        return key
    }

    fun get(key: String): ReferenceHadithModel? {
        if (key.isBlank()) return null
        return cache.get(key)
    }
}
