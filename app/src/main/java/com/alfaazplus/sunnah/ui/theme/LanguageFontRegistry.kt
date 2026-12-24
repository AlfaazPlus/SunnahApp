package com.alfaazplus.sunnah.ui.theme

import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.api.models.FontMetricsMeta
import com.alfaazplus.sunnah.api.models.ResourceManifest
import com.alfaazplus.sunnah.api.models.ResourcePackTypes
import java.util.Locale

enum class FontRole(val key: String) {
    TITLE("title"),
    BODY("body"),
    TITLE_SERIF("title_serif"),
    BODY_SERIF("body_serif"),
}

private class LangFontIds(
    val titleFontId: String? = null,
    val titleSerifFontId: String? = null,
    val bodyFontId: String? = null,
    val bodySerifFontId: String? = null,
)

private class BundledFontSpec(
    val fontId: String,
    val factory: () -> FontFamily,
)

private class BundledLangFonts(
    val title: BundledFontSpec? = null,
    val titleSerif: BundledFontSpec? = null,
    val body: BundledFontSpec? = null,
    val bodySerif: BundledFontSpec? = null,
)

private class CacheHit(
    val fontId: String,
    val family: FontFamily,
)

/**
 * High-efficiency app-wide registry for language-specific [FontFamily] instances.
 *
 * Design goals for low-end devices:
 * - Zero disk I/O or JSON parsing during scroll, bind, or compose.
 * - Single-slot lock-free hot cache in front of a bounded LRU cache keyed by `fontId`.
 * - Remote manifest fonts take precedence over bundled fallbacks once installed.
 * - Single Compose [fontRevision] state bumped only when installed fonts change (no per-row observers).
 */
object LanguageFontRegistry {

    private const val MAX_CACHED_FAMILIES = 6

    private val enEbGaramond = BundledFontSpec(
        fontId = "bundled:en_eb_garamond",
        factory = {
            FontFamily(
                Font(
                    R.font.eb_garamond_medium,
                    weight = FontWeight.Medium
                ),
                Font(
                    R.font.eb_garamond_semibold,
                    weight = FontWeight.SemiBold
                ),
                Font(
                    R.font.eb_garamond_bold,
                    weight = FontWeight.Bold
                ),
            )
        },
    )

    private val enDmSans = BundledFontSpec(
        fontId = "bundled:en_dm_sans",
        factory = {
            FontFamily(
                Font(
                    R.font.dm_sans_medium,
                    weight = FontWeight.Medium
                ),
                Font(
                    R.font.dm_sans_semibold,
                    weight = FontWeight.SemiBold
                ),
                Font(
                    R.font.dm_sans_bold,
                    weight = FontWeight.Bold
                ),
            )
        },
    )

    private val arUthmani = BundledFontSpec(
        fontId = "bundled:ar_uthmani",
        factory = {
            FontFamily(
                Font(
                    R.font.kfgqpc_uthman_taha_naskh,
                    weight = FontWeight.Normal
                ),
                Font(
                    R.font.kfgqpc_uthman_taha_naskh_bold,
                    weight = FontWeight.Bold
                ),
            )
        },
    )

    private val bundledFallbacks: Map<String, BundledLangFonts> = mapOf(
        "en" to BundledLangFonts(
            title = enEbGaramond,
            titleSerif = enEbGaramond,
            body = enDmSans,
            bodySerif = enEbGaramond
        ),
        "ar" to BundledLangFonts(
            title = arUthmani,
            titleSerif = arUthmani,
            body = arUthmani,
            bodySerif = arUthmani,
        ),
    )

    @Volatile
    private var langToFontIds: Map<String, LangFontIds> = emptyMap()

    @Volatile
    private var resolvedRemoteFonts: Map<String, List<ResolvedFontFile>> = emptyMap()

    @Volatile
    private var fontMetricsById: Map<String, FontMetricsMeta> = emptyMap()

    @Volatile
    private var lastHit: CacheHit? = null

    private val familyCache = LruCache<String, FontFamily>(MAX_CACHED_FAMILIES)

    fun configureCache(maxEntries: Int) {
        if (maxEntries > 0) {
            familyCache.resize(maxEntries)
        }
    }

    /**
     * Compose snapshot counter bumped only when installed fonts or the manifest font index change.
     * Read this once near the top of a screen/container instead of per list item.
     */
    var fontRevision by mutableIntStateOf(0)
        private set

    fun updateIndex(
        manifest: ResourceManifest?,
        resolvedFonts: Map<String, List<ResolvedFontFile>>,
    ) {
        if (manifest == null) {
            langToFontIds = emptyMap()
            resolvedRemoteFonts = emptyMap()
            fontMetricsById = emptyMap()
            lastHit = null
            fontRevision++
            return
        }

        val nextLangMap = HashMap<String, LangFontIds>(manifest.packs.size)

        for (pack in manifest.packs) {
            if (pack.type != ResourcePackTypes.TRANSLATION || pack.fonts.isEmpty()) continue

            val titleId = pack.fonts[FontRole.TITLE.key]
            val titleSerifId = pack.fonts[FontRole.TITLE_SERIF.key]
            val bodyId = pack.fonts[FontRole.BODY.key]
            val bodySerifId = pack.fonts[FontRole.BODY_SERIF.key]

            if (titleId != null || titleSerifId != null || bodyId != null || bodySerifId != null) {
                nextLangMap[normalizeLangCode(pack.id)] = LangFontIds(
                    titleFontId = titleId,
                    titleSerifFontId = titleSerifId,
                    bodyFontId = bodyId,
                    bodySerifFontId = bodySerifId,
                )
            }
        }

        val nextMetrics = HashMap<String, FontMetricsMeta>(manifest.assets.fonts.size)
        for ((fontId, asset) in manifest.assets.fonts) {
            val metrics = asset.metrics ?: continue
            nextMetrics[fontId] = metrics
        }

        langToFontIds = nextLangMap
        resolvedRemoteFonts = resolvedFonts
        fontMetricsById = nextMetrics
        lastHit = null
        fontRevision++
    }

    fun evictFont(fontId: String) {
        if (lastHit?.fontId == fontId) {
            lastHit = null
        }
        familyCache.remove(fontId)
    }

    fun titleFont(
        langCode: String,
        isSerif: Boolean = false,
    ): FontFamily? = get(
        langCode,
        if (isSerif) FontRole.TITLE_SERIF else FontRole.TITLE
    )

    fun bodyFont(
        langCode: String,
        isSerif: Boolean = false,
    ): FontFamily? = get(
        langCode,
        if (isSerif) FontRole.BODY_SERIF else FontRole.BODY
    )

    /**
     * Returns optional manifest [FontMetricsMeta] for the active installed remote font
     * matching [langCode] and [role], or `null` when none is configured/installed.
     */
    fun getMetrics(langCode: String, role: FontRole): FontMetricsMeta? {
        if (fontMetricsById.isEmpty()) return null

        val normalized = normalizeLangCode(langCode)
        val remoteIds = langToFontIds[normalized] ?: return null
        val fontId = resolveInstalledRemoteFontId(remoteIds, role) ?: return null

        return fontMetricsById[fontId]
    }

    private fun resolveInstalledRemoteFontId(
        remoteIds: LangFontIds,
        role: FontRole,
    ): String? {
        val primaryRemoteId = when (role) {
            FontRole.TITLE_SERIF -> remoteIds.titleSerifFontId
            FontRole.BODY_SERIF -> remoteIds.bodySerifFontId
            FontRole.TITLE -> remoteIds.titleFontId
            FontRole.BODY -> remoteIds.bodyFontId
        }

        if (primaryRemoteId != null && resolvedRemoteFonts.containsKey(primaryRemoteId)) {
            return primaryRemoteId
        }

        val fallbackRemoteId = when (role) {
            FontRole.TITLE_SERIF -> remoteIds.titleFontId
            FontRole.BODY_SERIF -> remoteIds.bodyFontId
            FontRole.TITLE, FontRole.BODY -> null
        }

        return if (fallbackRemoteId != null && fallbackRemoteId != primaryRemoteId && resolvedRemoteFonts.containsKey(fallbackRemoteId)) {
            fallbackRemoteId
        } else {
            null
        }
    }

    /**
     * Fast in-memory lookup for [langCode] and [role].
     * Performs zero disk I/O and avoids locking on consecutive calls for the same font.
     *
     * Graceful fallback order (never throws):
     * - Serif role: remote `*_serif` -> remote base role -> bundled fallback -> `null`.
     * - Base role: remote base role -> bundled fallback -> `null`.
     */
    fun get(langCode: String, role: FontRole): FontFamily? {
        val normalized = normalizeLangCode(langCode)

        val remoteIds = langToFontIds[normalized]
        if (remoteIds != null) {
            val resolvedId = resolveInstalledRemoteFontId(remoteIds, role)
            if (resolvedId != null) {
                resolvedRemoteFonts[resolvedId]?.let { variants ->
                    getOrLoadRemote(
                        resolvedId,
                        variants,
                    )?.let { return it }
                }
            }
        }

        val fallbackLang = bundledFallbacks[normalized] ?: return null

        val fallback = when (role) {
            FontRole.TITLE -> fallbackLang.title
            FontRole.TITLE_SERIF -> fallbackLang.titleSerif
            FontRole.BODY -> fallbackLang.body
            FontRole.BODY_SERIF -> fallbackLang.bodySerif
        } ?: return null

        val hit = lastHit
        if (hit != null && hit.fontId == fallback.fontId) return hit.family

        val family = familyCache.get(fallback.fontId) ?: runCatching { fallback.factory() }
            .getOrNull()
            ?.also {
                familyCache.put(
                    fallback.fontId,
                    it
                )
            } ?: return null

        lastHit = CacheHit(
            fallback.fontId,
            family
        )

        return family
    }

    private fun getOrLoadRemote(
        fontId: String,
        variants: List<ResolvedFontFile>,
    ): FontFamily? {
        val hit = lastHit
        if (hit != null && hit.fontId == fontId) return hit.family

        familyCache
            .get(fontId)
            ?.let { cached ->
                lastHit = CacheHit(
                    fontId,
                    cached
                )
                return cached
            }

        return FontPackManager
            .buildFontFamily(variants)
            ?.also { created ->
                familyCache.put(
                    fontId,
                    created
                )
                lastHit = CacheHit(
                    fontId,
                    created
                )
            }
    }

    private fun normalizeLangCode(langCode: String): String {
        val len = langCode.length
        if (len == 2 && langCode[0].isLowerCase() && langCode[1].isLowerCase()) {
            return langCode
        }

        val sepIndex = langCode.indexOfFirst { it == '-' || it == '_' }
        val base = if (sepIndex > 0) langCode.substring(
            0,
            sepIndex
        ) else langCode
        return base.lowercase(Locale.ROOT)
    }
}
