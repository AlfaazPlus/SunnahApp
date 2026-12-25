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
    val metrics: FontMetricsMeta? = null,
    val factory: () -> FontFamily,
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

    const val BUNDLED_PREFIX = "bundled:"
    private const val INITIAL_MAX_CACHED_FAMILIES = 6

    private val enSerif = BundledFontSpec(
        fontId = "bundled:en_literata",
        metrics = FontMetricsMeta(
            lineHeight = 1.55f,
            opticalScale = 1.0f,
            includeFontPadding = false,
            letterSpacing = 0.0f,
        ),
        factory = {
            FontFamily(
                Font(
                    R.font.literata_medium,
                    weight = FontWeight.Medium
                ),
                Font(
                    R.font.literata_semibold,
                    weight = FontWeight.SemiBold
                ),
                Font(
                    R.font.literata_bold,
                    weight = FontWeight.Bold
                ),
            )
        },
    )

    private val enSans = BundledFontSpec(
        fontId = "bundled:en_dm_sans",
        metrics = FontMetricsMeta(
            lineHeight = 1.45f,
            opticalScale = 1.0f,
            includeFontPadding = false,
            letterSpacing = -0.01f,
        ),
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
        metrics = FontMetricsMeta(
            lineHeight = 1.8f,
            opticalScale = 1.0f,
            includeFontPadding = true,
            letterSpacing = 0.0f,
        ),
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

    private val bundledFontsById: Map<String, BundledFontSpec> = mapOf(
        enSerif.fontId to enSerif,
        enSans.fontId to enSans,
        arUthmani.fontId to arUthmani,
    )

    private val bundledFallbacks: Map<String, LangFontIds> = mapOf(
        "en" to LangFontIds(
            titleFontId = enSerif.fontId,
            titleSerifFontId = enSerif.fontId,
            bodyFontId = enSans.fontId,
            bodySerifFontId = enSerif.fontId,
        ),
        "ar" to LangFontIds(
            titleFontId = arUthmani.fontId,
            titleSerifFontId = arUthmani.fontId,
            bodyFontId = arUthmani.fontId,
            bodySerifFontId = arUthmani.fontId,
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

    private val familyCache = LruCache<String, FontFamily>(INITIAL_MAX_CACHED_FAMILIES)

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
        for ([fontId, asset] in manifest.assets.fonts) {
            val metrics = asset.metrics ?: continue
            nextMetrics[fontId] = metrics
        }

        langToFontIds = nextLangMap
        resolvedRemoteFonts = resolvedFonts
        fontMetricsById = nextMetrics
        lastHit = null
        fontRevision++
    }

    fun isBundledFontId(fontId: String): Boolean = fontId.startsWith(BUNDLED_PREFIX)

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
     * Returns [FontMetricsMeta] for the active font matching [langCode] and [role],
     * using the exact same resolution order as [get] so metrics always match the
     * rendered font family.
     */
    fun getMetrics(langCode: String, role: FontRole): FontMetricsMeta? {
        val fontId = resolveActiveFontId(langCode, role) ?: return null

        return bundledFontsById[fontId]?.metrics ?: fontMetricsById[fontId]
    }

    /**
     * Fast in-memory lookup for [langCode] and [role].
     * Performs zero disk I/O and avoids locking on consecutive calls for the same font.
     */
    fun get(langCode: String, role: FontRole): FontFamily? {
        val fontId = resolveActiveFontId(langCode, role) ?: return null

        return resolveFontFamilyById(fontId)
    }

    /**
     * Resolves the single active font ID for [langCode] and [role], uniformly across
     * both font families and optical metrics:
     * - Serif role: manifest `*_serif` -> manifest base role -> bundled fallback -> `null`.
     * - Base role: manifest base role -> bundled fallback -> `null`.
     */
    private fun resolveActiveFontId(langCode: String, role: FontRole): String? {
        val normalized = normalizeLangCode(langCode)
        val remoteIds = langToFontIds[normalized]

        if (remoteIds != null) {
            val primaryId = remoteIds.fontIdFor(role)

            if (primaryId != null && isFontAvailable(primaryId)) {
                return primaryId
            }

            val baseId = when (role) {
                FontRole.TITLE_SERIF -> remoteIds.titleFontId
                FontRole.BODY_SERIF -> remoteIds.bodyFontId
                FontRole.TITLE, FontRole.BODY -> null
            }

            if (baseId != null && baseId != primaryId && isFontAvailable(baseId)) {
                return baseId
            }
        }

        val fallbackId = bundledFallbacks[normalized]?.fontIdFor(role) ?: return null

        return if (bundledFontsById.containsKey(fallbackId)) fallbackId else null
    }

    private fun isFontAvailable(fontId: String): Boolean =
        bundledFontsById.containsKey(fontId) || resolvedRemoteFonts.containsKey(fontId)

    private fun LangFontIds.fontIdFor(role: FontRole): String? = when (role) {
        FontRole.TITLE_SERIF -> titleSerifFontId
        FontRole.BODY_SERIF -> bodySerifFontId
        FontRole.TITLE -> titleFontId
        FontRole.BODY -> bodyFontId
    }

    private fun resolveFontFamilyById(fontId: String): FontFamily? {
        bundledFontsById[fontId]?.let { spec ->
            return getOrLoadBundled(spec)
        }

        resolvedRemoteFonts[fontId]?.let { variants ->
            return getOrLoadRemote(fontId, variants)
        }

        return null
    }

    private fun getOrLoadBundled(spec: BundledFontSpec): FontFamily? {
        val hit = lastHit
        if (hit != null && hit.fontId == spec.fontId) return hit.family

        val family = familyCache.get(spec.fontId) ?: runCatching { spec.factory() }
            .getOrNull()
            ?.also {
                familyCache.put(
                    spec.fontId,
                    it
                )
            } ?: return null

        lastHit = CacheHit(
            spec.fontId,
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
