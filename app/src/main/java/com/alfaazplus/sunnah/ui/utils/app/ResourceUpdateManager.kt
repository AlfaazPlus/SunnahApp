package com.alfaazplus.sunnah.ui.utils.app

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.api.JsonHelper
import com.alfaazplus.sunnah.api.RetrofitInstance
import com.alfaazplus.sunnah.api.models.ResourceManifest
import com.alfaazplus.sunnah.api.models.ResourcePack
import com.alfaazplus.sunnah.api.models.ResourcePackTypes
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.theme.FontPackManager
import com.alfaazplus.sunnah.ui.utils.getOtherDirectory
import com.alfaazplus.sunnah.ui.utils.readFileText
import com.alfaazplus.sunnah.ui.utils.reader.TranslationManager
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import com.alfaazplus.sunnah.ui.utils.writeFileTextAtomic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

enum class ResourceUpdateState {
    IDLE,
    CHECKING,
    UPDATING,
    COMPLETED,
    FAILED
}

@Immutable
data class ResourceUpdatesSummary(
    val outdatedTranslationIds: Set<String> = emptySet(),
    val translationsRequiringAppUpdate: Set<String> = emptySet(),
) {
    val outdatedTranslationCount: Int get() = outdatedTranslationIds.size
    val hasAnyUpdate: Boolean get() = outdatedTranslationIds.isNotEmpty()
}

object ResourceUpdateManager {
    private const val PREFS_NAME = "sp_resource_updates"
    private const val KEY_LAST_CHECKED_AT = "resource_manifest.last_checked_at"
    private const val AUTO_REFRESH_COOLDOWN_MS = 15 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private val reconcileMutex = Mutex()

    private val _updateState = MutableStateFlow(ResourceUpdateState.IDLE)
    val updateState: StateFlow<ResourceUpdateState> = _updateState.asStateFlow()

    private val _updatesSummary = MutableStateFlow(ResourceUpdatesSummary())
    val updatesSummary: StateFlow<ResourceUpdatesSummary> = _updatesSummary.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var fontPackManager: FontPackManager? = null

    @Volatile
    private var hadithRepository: HadithRepository? = null

    @Volatile
    private var cachedManifest: ResourceManifest? = null

    fun init(
        context: Context,
        fontPackManager: FontPackManager,
        hadithRepository: HadithRepository,
    ) {
        this.appContext = context.applicationContext
        this.fontPackManager = fontPackManager
        this.hadithRepository = hadithRepository

        scope.launch {
            val localManifest = getLocalManifest()
            fontPackManager.initializeRegistry(localManifest)
        }

        // Runs for every process start, including onboarding and deep links.
        ensureUpdatesChecked()
    }

    fun ensureUpdatesChecked(force: Boolean = false) {
        scope.launch {
            checkAndPerformUpdates(force)
        }
    }

    fun getLocalManifest(): ResourceManifest? {
        cachedManifest?.let { return it }

        val file = getResourceManifestFile() ?: return null
        if (!file.exists() || file.length() == 0L) return null

        return try {
            JsonHelper.json
                .decodeFromString<ResourceManifest>(file.readFileText())
                .also { cachedManifest = it }
        } catch (e: Exception) {
            Logger.saveError(
                e,
                "ResourceUpdateManager.getLocalManifest"
            )
            null
        }
    }

    fun getTranslationPacks(): List<ResourcePack> {
        return getLocalManifest()
            ?.packs
            ?.filter { it.type == ResourcePackTypes.TRANSLATION && !it.deprecated }
            .orEmpty()
    }

    fun getTranslationPack(id: String): ResourcePack? {
        return getTranslationPacks().firstOrNull { it.id == id }
    }

    suspend fun checkAndPerformUpdates(force: Boolean = false): ResourceManifest? = withContext(Dispatchers.IO) {
        if (!refreshMutex.tryLock()) {
            return@withContext getLocalManifest()
        }

        try {
            val localManifest = getLocalManifest()
            val now = System.currentTimeMillis()
            val lastChecked = sp()?.getLong(KEY_LAST_CHECKED_AT, 0L) ?: 0L
            val elapsed = now - lastChecked

            if (!force && localManifest != null && lastChecked > 0L && elapsed in 0L until AUTO_REFRESH_COOLDOWN_MS) {
                reconcileOutdatedState(localManifest)
                return@withContext localManifest
            }

            _updateState.value = ResourceUpdateState.CHECKING

            val remoteManifest = RetrofitInstance.github.getResourceManifest()
            val manifestChanged = force || localManifest == null || isManifestContentChanged(
                localManifest,
                remoteManifest
            )

            sp()?.edit {
                putLong(KEY_LAST_CHECKED_AT, now)
            }

            if (manifestChanged) {
                _updateState.value = ResourceUpdateState.UPDATING
                saveLocalManifest(remoteManifest)
                fontPackManager?.let { manager ->
                    manager.refreshRegistry(remoteManifest)
                    manager.syncInstalledPackFonts(remoteManifest)
                }
                reconcileOutdatedState(remoteManifest)
                _updateState.value = ResourceUpdateState.COMPLETED
            } else {
                fontPackManager?.syncInstalledPackFonts(remoteManifest)
                reconcileOutdatedState(remoteManifest)
                _updateState.value = ResourceUpdateState.IDLE
            }

            remoteManifest
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logger.saveError(
                e,
                "ResourceUpdateManager.checkAndPerformUpdates"
            )
            _updateState.value = ResourceUpdateState.FAILED
            getLocalManifest()
        } finally {
            refreshMutex.unlock()
        }
    }

    suspend fun reconcileOutdatedState(
        manifestOverride: ResourceManifest? = null,
    ) = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext
        val repo = hadithRepository ?: return@withContext

        reconcileMutex.withLock {
            runCatching {
                val manifest = manifestOverride ?: getLocalManifest() ?: run {
                    _updatesSummary.value = ResourceUpdatesSummary()
                    return@runCatching
                }

                val packById = HashMap<String, ResourcePack>(manifest.packs.size)
                val candidateIds = ArrayList<String>(manifest.packs.size)

                for (pack in manifest.packs) {
                    if (
                        pack.type == ResourcePackTypes.TRANSLATION &&
                        !pack.deprecated &&
                        !TranslationUtils.isBuiltInTranslation(pack.id)
                    ) {
                        packById[pack.id] = pack
                        candidateIds.add(pack.id)
                    }
                }

                if (candidateIds.isEmpty()) {
                    _updatesSummary.value = ResourceUpdatesSummary()
                    return@runCatching
                }

                val downloadedIds = repo.getDownloadedTranslations(candidateIds)

                val outdated = LinkedHashSet<String>()
                val requiringAppUpdate = LinkedHashSet<String>()

                for (id in downloadedIds) {
                    val pack = packById[id] ?: continue

                    if (TranslationManager.requiresAppUpdate(pack)) {
                        requiringAppUpdate.add(id)
                    } else if (TranslationManager.isUpdateAvailable(ctx, pack)) {
                        outdated.add(id)
                    }
                }

                _updatesSummary.value = ResourceUpdatesSummary(
                    outdatedTranslationIds = outdated,
                    translationsRequiringAppUpdate = requiringAppUpdate,
                )
            }.onFailure {
                if (it is CancellationException) throw it
                Logger.saveError(it, "ResourceUpdateManager.reconcileOutdatedState")
            }
        }
    }

    private fun isManifestContentChanged(
        local: ResourceManifest,
        remote: ResourceManifest,
    ): Boolean {
        if (remote.assets != local.assets) return true
        if (remote.packs.size != local.packs.size) return true

        // Compare the full pack definition so any remote change persists locally without relying on manifest_version.
        val localById = local.packs.associateBy { it.id }
        return remote.packs.any { remotePack ->
            val localPack = localById[remotePack.id] ?: return@any true
            remotePack != localPack
        }
    }

    private fun saveLocalManifest(manifest: ResourceManifest) {
        try {
            val file = getResourceManifestFile() ?: return
            file.writeFileTextAtomic(JsonHelper.json.encodeToString(manifest))
            cachedManifest = manifest
        } catch (e: Exception) {
            Logger.saveError(
                e,
                "ResourceUpdateManager.saveLocalManifest"
            )
        }
    }

    private fun sp() = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getResourceManifestFile(): File? {
        return getOtherDirectory()?.let {
            File(it, "resource_manifest_v2.json")
        }
    }
}
