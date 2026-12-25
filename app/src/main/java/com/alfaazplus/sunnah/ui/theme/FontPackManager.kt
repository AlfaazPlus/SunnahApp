package com.alfaazplus.sunnah.ui.theme

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.api.fetchInventoryStreamingResponse
import com.alfaazplus.sunnah.api.models.FontAsset
import com.alfaazplus.sunnah.api.models.InstalledPackState
import com.alfaazplus.sunnah.api.models.ResourceManifest
import com.alfaazplus.sunnah.api.models.ResourcePack
import com.alfaazplus.sunnah.api.models.ResourcePackTypes
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.helpers.bytesToHex
import com.alfaazplus.sunnah.helpers.copyStream
import com.alfaazplus.sunnah.ui.utils.reader.TranslationVersionStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pre-resolved font file metadata built on `Dispatchers.IO` so runtime [FontFamily] creation
 * never touches the filesystem (`exists`, `listFiles`, or SFNT header reads) on the main thread.
 */
class ResolvedFontFile(
    val file: File,
    val weight: FontWeight,
    val style: FontStyle,
)

/**
 * Downloads, verifies, extracts, and cleans up manifest-driven font archives (`assets.fonts`).
 *
 * Font files live under `filesDir/fonts/<fontId>/` and require zero Google Play Services.
 * Installed versions are tracked in [TranslationVersionStore] under the `font:` key prefix so
 * they never collide with translation pack IDs.
 */
@Singleton
class FontPackManager @Inject constructor(
    @ApplicationContext
    private val appContext: Context,
    private val deviceProfile: DeviceProfile,
) {

    private val syncMutex = Mutex()
    private val versionStore = TranslationVersionStore(appContext)
    val fontsRootDir: File = File(appContext.filesDir, FONTS_DIR_NAME)

    fun fontDir(fontId: String): File = File(fontsRootDir, fontId)

    /**
     * Returns font IDs referenced by [pack] that are declared in [manifest] but not yet
     * installed on disk at the required version.
     */
    fun getMissingFontIds(
        pack: ResourcePack,
        manifest: ResourceManifest,
    ): List<String> {
        if (pack.fonts.isEmpty()) return emptyList()

        val missing = ArrayList<String>()

        for (fontId in pack.fonts.values
            .filterNotNull()
            .distinct()) {

            if (LanguageFontRegistry.isBundledFontId(fontId)) continue

            val asset = manifest.assets.fonts[fontId] ?: continue

            if (!isFontInstalledAtVersion(fontId, asset)) {
                missing.add(fontId)
            }
        }

        return missing
    }

    /**
     * Ensures every font referenced by [pack] is downloaded, SHA-256 verified, and extracted.
     *
     * Font failures are intentionally non-fatal so a translation install still succeeds and
     * missing fonts can be retried later.
     */
    suspend fun ensureFontsForPack(
        pack: ResourcePack,
        manifest: ResourceManifest,
    ): Boolean = withContext(Dispatchers.IO) {
        if (pack.fonts.isEmpty()) return@withContext true

        val fontIds = pack.fonts.values
            .filterNotNull()
            .filterNot { LanguageFontRegistry.isBundledFontId(it) }
            .distinct()

        if (fontIds.isEmpty()) return@withContext true

        var allSucceeded = true
        var anyUpdated = false

        syncMutex.withLock {
            val targets = fontIds.mapNotNull { fontId ->
                val asset = manifest.assets.fonts[fontId] ?: return@mapNotNull null
                if (isFontInstalledAtVersion(fontId, asset)) null else fontId to asset
            }

            val result = downloadFontsInParallel(targets)
            allSucceeded = result.first
            anyUpdated = result.second
        }

        if (anyUpdated) {
            refreshRegistry(manifest)
        }

        allSucceeded
    }

    /**
     * Retries missing or outdated fonts for all currently installed translation packs.
     */
    suspend fun syncInstalledPackFonts(
        manifest: ResourceManifest,
    ) = withContext(Dispatchers.IO) {
        if (manifest.assets.fonts.isEmpty()) return@withContext

        var anyUpdated = false

        syncMutex.withLock {
            val neededFontIds = LinkedHashSet<String>()

            for (pack in manifest.packs) {
                if (pack.type != ResourcePackTypes.TRANSLATION || pack.fonts.isEmpty()) continue
                if (versionStore.getPackState(pack.id) == null) continue

                neededFontIds.addAll(pack.fonts.values.filterNotNull())
            }

            val targets = neededFontIds.mapNotNull { fontId ->
                if (LanguageFontRegistry.isBundledFontId(fontId)) return@mapNotNull null

                val asset = manifest.assets.fonts[fontId] ?: return@mapNotNull null

                if (isFontInstalledAtVersion(fontId, asset)) null else fontId to asset
            }

            anyUpdated = downloadFontsInParallel(targets).second
        }

        if (anyUpdated) {
            refreshRegistry(manifest)
        }
    }

    /**
     * Downloads multiple font archives concurrently with a bounded [Semaphore].
     * Fast-paths 0 or 1 targets without spawning child coroutines.
     *
     * @return Pair of `(allSucceeded, anyUpdated)`.
     */
    private suspend fun downloadFontsInParallel(
        targets: List<Pair<String, FontAsset>>,
    ): Pair<Boolean, Boolean> {
        if (targets.isEmpty()) return true to false

        if (targets.size == 1) {
            val [fontId, asset] = targets[0]
            val ok = downloadAndInstallFont(fontId, asset)
            return ok to ok
        }

        val maxConcurrent = deviceProfile.maxConcurrentDownloads

        if (maxConcurrent <= 1) {
            var allSucceeded = true
            var anyUpdated = false

            for ([fontId, asset] in targets) {
                val ok = downloadAndInstallFont(fontId, asset)
                if (ok) anyUpdated = true else allSucceeded = false
            }

            return allSucceeded to anyUpdated
        }

        val semaphore = Semaphore(maxConcurrent)
        val results = coroutineScope {
            targets
                .map { [fontId, asset] ->
                    async {
                        semaphore.withPermit {
                            downloadAndInstallFont(fontId, asset)
                        }
                    }
                }
                .awaitAll()
        }

        return results.all { it } to results.any { it }
    }

    /**
     * Deletes font folders referenced by [deletedPackId] only when no other installed
     * translation pack still references them.
     */
    suspend fun cleanupUnusedFonts(
        deletedPackId: String,
        manifest: ResourceManifest?,
    ) = withContext(Dispatchers.IO) {
        if (manifest == null) return@withContext

        val deletedPack = manifest.packs.firstOrNull { it.id == deletedPackId } ?: return@withContext
        val candidateFontIds = deletedPack.fonts.values
            .filterNotNull()
            .filterNot { LanguageFontRegistry.isBundledFontId(it) }
            .toSet()

        if (candidateFontIds.isEmpty()) return@withContext

        val stillUsed = HashSet<String>()

        for (pack in manifest.packs) {
            if (pack.id == deletedPackId || pack.type != ResourcePackTypes.TRANSLATION) continue
            if (versionStore.getPackState(pack.id) == null) continue

            stillUsed.addAll(pack.fonts.values.filterNotNull())
        }

        var anyDeleted = false
        syncMutex.withLock {
            for (fontId in candidateFontIds) {
                if (fontId in stillUsed) continue

                val dir = fontDir(fontId)
                if (dir.exists()) {
                    dir.deleteRecursively()
                }
                versionStore.clearPackState(VERSION_KEY_PREFIX + fontId)
                LanguageFontRegistry.evictFont(fontId)
                anyDeleted = true
            }
        }

        if (anyDeleted) {
            refreshRegistry(manifest)
        }
    }

    fun scanInstalledFonts(manifest: ResourceManifest): Map<String, List<ResolvedFontFile>> {
        if (manifest.assets.fonts.isEmpty()) return emptyMap()

        val installed = HashMap<String, List<ResolvedFontFile>>(manifest.assets.fonts.size)
        for ([fontId, asset] in manifest.assets.fonts) {

            if (LanguageFontRegistry.isBundledFontId(fontId)) continue

            val state = versionStore.getPackState(VERSION_KEY_PREFIX + fontId) ?: continue

            if (state.version < asset.version) continue

            val variants = resolveVariantsFromDisk(fontDir(fontId), asset) ?: continue
            installed[fontId] = variants
        }

        return installed
    }

    suspend fun refreshRegistry(manifest: ResourceManifest) {
        val installed = withContext(Dispatchers.IO) { scanInstalledFonts(manifest) }

        LanguageFontRegistry.updateIndex(
            manifest = manifest,
            resolvedFonts = installed,
        )
    }

    fun initializeRegistry(manifest: ResourceManifest?) {
        val installed = if (manifest != null) scanInstalledFonts(manifest) else emptyMap()

        LanguageFontRegistry.updateIndex(
            manifest = manifest,
            resolvedFonts = installed,
        )
    }

    private fun isFontInstalledAtVersion(
        fontId: String,
        asset: FontAsset,
    ): Boolean {
        val state = versionStore.getPackState(VERSION_KEY_PREFIX + fontId) ?: return false
        if (state.version < asset.version) return false

        val dir = fontDir(fontId)
        if (!dir.exists()) return false

        return if (asset.variants.isNotEmpty()) {
            asset.variants.all { variant ->
                isValidFontFile(File(dir, variant.file))
            }
        } else {
            dir
                .listFiles()
                ?.any { isSupportedFontFileName(it.name) && isValidFontFile(it) } == true
        }
    }

    private suspend fun downloadAndInstallFont(
        fontId: String,
        asset: FontAsset,
    ): Boolean {
        if (!fontsRootDir.exists() && !fontsRootDir.mkdirs()) return false

        val tmpZip = File(fontsRootDir, "$fontId.zip.tmp")
        val tmpDir = File(fontsRootDir, "$fontId.tmp")
        val targetDir = fontDir(fontId)

        val ioBufferBytes = deviceProfile.ioBufferBytes

        return try {
            val shaMatched = downloadWithFallback(asset.url, asset.fallbackUrl, tmpZip, asset.sha256, ioBufferBytes)

            if (!shaMatched) {
                Logger.d("FontPackManager: sha256 mismatch for font '$fontId'")
                return false
            }

            if (tmpDir.exists()) tmpDir.deleteRecursively()
            if (!tmpDir.mkdirs()) return false

            extractAndValidateZip(tmpZip, tmpDir, asset, ioBufferBytes)

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!tmpDir.renameTo(targetDir)) {
                tmpDir.copyRecursively(targetDir, overwrite = true)
                tmpDir.deleteRecursively()
            }

            versionStore.setPackState(
                VERSION_KEY_PREFIX + fontId,
                InstalledPackState(
                    version = asset.version,
                    format = FORMAT_FONT_ZIP,
                    sha256 = asset.sha256,
                    installedAt = System.currentTimeMillis(),
                ),
            )

            true
        } catch (e: Exception) {
            Logger.saveError(e, "FontPackManager.downloadAndInstallFont:$fontId")
            false
        } finally {
            if (tmpZip.exists()) tmpZip.delete()
            if (tmpDir.exists()) tmpDir.deleteRecursively()
        }
    }

    private suspend fun downloadWithFallback(
        primaryUrl: String,
        fallbackUrl: String?,
        dest: File,
        expectedSha256: String?,
        bufferSize: Int,
    ): Boolean {
        return try {
            streamToFile(primaryUrl, dest, expectedSha256, bufferSize)
        } catch (e: Exception) {
            if (fallbackUrl.isNullOrBlank()) throw e

            Logger.d("FontPackManager: primary URL failed, trying fallback ($fallbackUrl)")
            streamToFile(fallbackUrl, dest, expectedSha256, bufferSize)
        }
    }

    private suspend fun streamToFile(
        url: String,
        dest: File,
        expectedSha256: String?,
        bufferSize: Int,
    ): Boolean {
        val response = fetchInventoryStreamingResponse(url)
        val body = response.body() ?: error("Empty response body for $url")
        val normalizedExpected = expectedSha256
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val digest = if (normalizedExpected != null) {
            MessageDigest.getInstance("SHA-256")
        } else {
            null
        }

        body
            .byteStream()
            .use { input ->
                BufferedOutputStream(dest.outputStream(), bufferSize).use { output ->
                    copyStream(input, output, bufferSize, digest)
                }
            }

        if (digest == null) return true

        val actualHex = bytesToHex(digest.digest())

        return actualHex.equals(normalizedExpected, ignoreCase = true)
    }

    private fun extractAndValidateZip(
        zipFile: File,
        destDir: File,
        asset: FontAsset,
        bufferSize: Int,
    ) {
        val allowedNames = if (asset.variants.isNotEmpty()) {
            asset.variants.mapTo(HashSet()) { it.file }
        } else {
            null
        }

        val canonicalDest = destDir.canonicalPath
        var extractedCount = 0

        ZipInputStream(
            BufferedInputStream(zipFile.inputStream(), bufferSize)
        ).use { zis ->
            var entry = zis.nextEntry
            val buffer = ByteArray(bufferSize)

            while (entry != null) {
                if (!entry.isDirectory) {
                    val fileName = entry.name.substringAfterLast('/')
                    val shouldExtract = if (allowedNames != null) {
                        fileName in allowedNames
                    } else {
                        isSupportedFontFileName(fileName)
                    }

                    if (shouldExtract) {
                        val outFile = File(destDir, fileName)
                        if (!outFile.canonicalPath.startsWith(canonicalDest + File.separator)) {
                            error("Invalid zip entry path: ${entry.name}")
                        }

                        BufferedOutputStream(outFile.outputStream(), bufferSize).use { output ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                            }

                            output.flush()
                        }

                        extractedCount++
                    }
                }

                zis.closeEntry()

                entry = zis.nextEntry
            }
        }

        if (asset.variants.isNotEmpty()) {
            for (variant in asset.variants) {
                val file = File(destDir, variant.file)

                if (!isValidFontFile(file)) {
                    error("Missing or invalid font file '${variant.file}' in archive")
                }
            }
        } else {
            val validFiles = destDir
                .listFiles()
                ?.filter { isSupportedFontFileName(it.name) && isValidFontFile(it) }
                .orEmpty()

            if (extractedCount == 0 || validFiles.isEmpty()) {
                error("No valid .ttf/.otf font files found in archive")
            }
        }
    }

    companion object {
        private const val FONTS_DIR_NAME = "fonts"
        private const val VERSION_KEY_PREFIX = "font:"
        private const val FORMAT_FONT_ZIP = "font_zip"

        fun buildFontFamily(variants: List<ResolvedFontFile>): FontFamily? {
            if (variants.isEmpty()) return null

            val fonts = ArrayList<Font>(variants.size)

            for (i in variants.indices) {
                val variant = variants[i]
                fonts.add(
                    Font(
                        file = variant.file,
                        weight = variant.weight,
                        style = variant.style,
                    ),
                )
            }

            return runCatching { FontFamily(fonts) }.getOrNull()
        }

        private fun resolveVariantsFromDisk(
            dir: File,
            asset: FontAsset,
        ): List<ResolvedFontFile>? {
            if (!dir.exists()) return null

            return if (asset.variants.isNotEmpty()) {
                val resolved = ArrayList<ResolvedFontFile>(asset.variants.size)

                for ((file, weight, style) in asset.variants) {
                    val file = File(dir, file)
                    if (!isValidFontFile(file)) return null

                    val style = if (style.equals("italic", ignoreCase = true)) {
                        FontStyle.Italic
                    } else {
                        FontStyle.Normal
                    }

                    resolved.add(
                        ResolvedFontFile(
                            file = file,
                            weight = FontWeight(weight.coerceIn(100, 900)),
                            style = style,
                        ),
                    )
                }

                resolved
            } else {
                val files = dir
                    .listFiles()
                    ?.filter { isSupportedFontFileName(it.name) && isValidFontFile(it) }
                    ?.sortedBy { it.name }
                    .orEmpty()
                if (files.isEmpty()) return null

                files.map { file ->
                    ResolvedFontFile(
                        file = file,
                        weight = FontWeight(inferWeightFromFileName(file.name)),
                        style = inferStyleFromFileName(file.name),
                    )
                }
            }
        }

        private fun isSupportedFontFileName(fileName: String): Boolean {
            return fileName.endsWith(".ttf", ignoreCase = true) || fileName.endsWith(".otf", ignoreCase = true)
        }

        private fun inferStyleFromFileName(fileName: String): FontStyle {
            val lower = fileName.lowercase()

            return if (lower.contains("italic") || lower.contains("oblique")) {
                FontStyle.Italic
            } else {
                FontStyle.Normal
            }
        }

        private fun inferWeightFromFileName(fileName: String): Int {
            val lower = fileName.lowercase()

            return when {
                lower.contains("extralight") || lower.contains("ultralight") -> 200
                lower.contains("extrabold") || lower.contains("ultrabold") -> 800
                lower.contains("semibold") || lower.contains("demibold") -> 600
                lower.contains("thin") || lower.contains("hairline") -> 100
                lower.contains("light") -> 300
                lower.contains("medium") -> 500
                lower.contains("black") || lower.contains("heavy") -> 900
                lower.contains("bold") -> 700
                else -> 400
            }
        }

        private fun isValidFontFile(file: File): Boolean {
            if (!file.exists() || file.length() < 4L) return false

            return runCatching {
                file
                    .inputStream()
                    .use { input ->
                        val b0 = input.read()
                        val b1 = input.read()
                        val b2 = input.read()
                        val b3 = input.read()
                        if (b0 < 0 || b1 < 0 || b2 < 0 || b3 < 0) return@use false

                        // TrueType (0x00010000), OpenType CFF ("OTTO"), or Apple TrueType ("true" / "typ1")
                        val isTtf = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
                        val isOtf = b0 == 'O'.code && b1 == 'T'.code && b2 == 'T'.code && b3 == 'O'.code
                        val isTrue = b0 == 't'.code && b1 == 'r'.code && b2 == 'u'.code && b3 == 'e'.code
                        val isTyp1 = b0 == 't'.code && b1 == 'y'.code && b2 == 'p'.code && b3 == '1'.code
                        isTtf || isOtf || isTrue || isTyp1
                    }
            }.getOrDefault(false)
        }
    }
}
