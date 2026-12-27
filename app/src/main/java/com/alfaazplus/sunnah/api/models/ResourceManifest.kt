package com.alfaazplus.sunnah.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Wire formats and schema versions this app build can import.
 *
 * Add new format/schema entries here only when a matching importer is wired in
 * `TranslationDownloadWorker`; unknown values are gated before downloading.
 */
object ResourceFormats {
    const val PB_STREAM_V2 = "pb_stream_v2"
    const val STREAM_SCHEMA_VERSION = 2
    const val SUPPORTED_BLOCKS_VERSION = 1

    val SUPPORTED_TRANSLATION_FORMATS: Set<String> = setOf(PB_STREAM_V2)
    val SUPPORTED_SCHEMA_VERSIONS: Set<Int> = setOf(STREAM_SCHEMA_VERSION)
}

object ResourcePackTypes {
    const val TRANSLATION = "translation"
}

@Serializable
data class FontVariantMeta(
    @SerialName("file")
    val file: String,
    @SerialName("weight")
    val weight: Int = 400,
    @SerialName("style")
    val style: String = "normal",
)

@Serializable
data class FontMetricsMeta(
    @SerialName("line_height")
    val lineHeight: Float? = null,
    @SerialName("optical_scale")
    val opticalScale: Float? = null,
    @SerialName("include_font_padding")
    val includeFontPadding: Boolean? = null,
    @SerialName("letter_spacing")
    val letterSpacing: Float? = null,
)

@Serializable
data class FontAsset(
    @SerialName("label")
    val label: String = "",
    @SerialName("version")
    val version: Int = 1,
    @SerialName("url")
    val url: String,
    @SerialName("fallback_url")
    val fallbackUrl: String? = null,
    @SerialName("size_bytes")
    val sizeBytes: Long? = null,
    @SerialName("sha256")
    val sha256: String? = null,
    @SerialName("variants")
    val variants: List<FontVariantMeta> = emptyList(),
    @SerialName("metrics")
    val metrics: FontMetricsMeta? = null,
)

@Serializable
data class ManifestAssets(
    @SerialName("fonts")
    val fonts: Map<String, FontAsset> = emptyMap(),
)

/**
 * Server-driven control plane fetched from `inventory/v2/manifest.json`.
 *
 * Keeping this separate from `inventory/versions/resources_versions.json` leaves
 * v1.0.0 untouched and avoids sending extra metadata to legacy clients.
 */
@Serializable
data class ResourceManifest(
    @SerialName("packs")
    val packs: List<ResourcePack> = emptyList(),
    @SerialName("assets")
    val assets: ManifestAssets = ManifestAssets(),
)

/**
 * Metadata for one downloadable resource pack.
 *
 * - Use immutable versioned absolute [url] paths (e.g. `ghraw://AlfaazPlus/SunnahAppInventory/master/translations/v2/ur.v2.pb.xz`
 *   or `https://...`) so CDN caches never collide and rollbacks only require republishing the manifest.
 * - Bump [version] and the relevant [sections] entries to trigger updates on v1.1+ clients.
 * - Set [sizeBytes] and [sha256] when available for accurate progress, storage checks, and integrity verification.
 */
@Serializable
data class ResourcePack(
    @SerialName("id")
    val id: String,
    @SerialName("type")
    val type: String = ResourcePackTypes.TRANSLATION,
    @SerialName("label")
    val label: String,
    @SerialName("native_label")
    val nativeLabel: String? = null,
    @SerialName("preview_text")
    val previewText: String? = null,
    @SerialName("rtl")
    val rtl: Boolean = false,
    @SerialName("is_coming_soon")
    val isComingSoon: Boolean = false,
    @SerialName("format")
    val format: String = ResourceFormats.PB_STREAM_V2,
    @SerialName("schema")
    val schema: Int = ResourceFormats.STREAM_SCHEMA_VERSION,
    @SerialName("min_app_version")
    val minAppVersion: Int = 1,
    @SerialName("max_app_version")
    val maxAppVersion: Int? = null,
    @SerialName("deprecated")
    val deprecated: Boolean = false,
    @SerialName("version")
    val version: Int = 0,
    @SerialName("url")
    val url: String,
    @SerialName("fallback_url")
    val fallbackUrl: String? = null,
    @SerialName("size_bytes")
    val sizeBytes: Long? = null,
    @SerialName("sha256")
    val sha256: String? = null,
    @SerialName("sections")
    val sections: Map<String, Int> = emptyMap(),
    @SerialName("fonts")
    val fonts: Map<String, String?> = emptyMap(),
) {
    val displayLabel: String
        get() = nativeLabel?.takeIf { it.isNotBlank() } ?: label

    /** True when the pack can be downloaded and imported safely by this app build. */
    fun isCompatibleWith(appVersionCode: Int): Boolean {
        if (deprecated) return false
        if (appVersionCode < minAppVersion) return false
        if (maxAppVersion != null && appVersionCode > maxAppVersion) return false
        if (format !in ResourceFormats.SUPPORTED_TRANSLATION_FORMATS) return false
        if (schema !in ResourceFormats.SUPPORTED_SCHEMA_VERSIONS) return false
        return true
    }

    /** True when this build is too old to read the pack's schema, format, or minimum app version. */
    fun requiresAppUpdate(appVersionCode: Int): Boolean {
        return appVersionCode < minAppVersion ||
            (maxAppVersion != null && appVersionCode > maxAppVersion) ||
            format !in ResourceFormats.SUPPORTED_TRANSLATION_FORMATS ||
            schema !in ResourceFormats.SUPPORTED_SCHEMA_VERSIONS
    }
}

/**
 * Local snapshot of an installed pack, persisted only after its DB import transaction commits.
 */
@Serializable
data class InstalledPackState(
    @SerialName("version")
    val version: Int = 0,
    @SerialName("schema")
    val schema: Int = ResourceFormats.STREAM_SCHEMA_VERSION,
    @SerialName("format")
    val format: String = ResourceFormats.PB_STREAM_V2,
    @SerialName("sha256")
    val sha256: String? = null,
    @SerialName("sections")
    val sections: Map<String, Int> = emptyMap(),
    @SerialName("installed_at")
    val installedAt: Long = 0L,
)
