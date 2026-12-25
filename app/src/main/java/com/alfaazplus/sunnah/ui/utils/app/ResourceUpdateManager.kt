package com.alfaazplus.sunnah.ui.utils.app

import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.api.JsonHelper
import com.alfaazplus.sunnah.api.RetrofitInstance
import com.alfaazplus.sunnah.api.models.ResourceManifest
import com.alfaazplus.sunnah.api.models.ResourcePack
import com.alfaazplus.sunnah.api.models.ResourcePackTypes
import com.alfaazplus.sunnah.ui.theme.FontPackManager
import com.alfaazplus.sunnah.ui.utils.createFile
import com.alfaazplus.sunnah.ui.utils.getOtherDirectory
import com.alfaazplus.sunnah.ui.utils.readFileText
import com.alfaazplus.sunnah.ui.utils.writeFileText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ResourceUpdateState {
    IDLE,
    CHECKING,
    UPDATING,
    COMPLETED,
    FAILED
}

object ResourceUpdateManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _updateState = MutableStateFlow(ResourceUpdateState.IDLE)
    val updateState: StateFlow<ResourceUpdateState> = _updateState.asStateFlow()

    @Volatile
    private var fontPackManager: FontPackManager? = null

    fun init(fontPackManager: FontPackManager) {
        this.fontPackManager = fontPackManager

        scope.launch {
            fontPackManager.initializeRegistry(getLocalManifest())
        }
    }

    fun ensureUpdatesChecked(force: Boolean = false) {
        scope.launch {
            checkAndPerformUpdates(force)
        }
    }

    fun getLocalManifest(): ResourceManifest? {
        val file = getResourceManifestFile()
        if (!file.exists() || file.length() == 0L) return null

        return try {
            JsonHelper.json.decodeFromString<ResourceManifest>(file.readFileText())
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
        if (_updateState.value == ResourceUpdateState.CHECKING || _updateState.value == ResourceUpdateState.UPDATING) {
            return@withContext getLocalManifest()
        }

        _updateState.value = ResourceUpdateState.CHECKING

        try {
            val remoteManifest = RetrofitInstance.github.getResourceManifest()
            val localManifest = getLocalManifest()

            val manifestChanged = force || localManifest == null || isManifestUpdateAvailable(
                localManifest,
                remoteManifest
            )

            if (manifestChanged) {
                _updateState.value = ResourceUpdateState.UPDATING
                saveLocalManifest(remoteManifest)
                fontPackManager?.let { manager ->
                    manager.refreshRegistry(remoteManifest)
                    manager.syncInstalledPackFonts(remoteManifest)
                }
                _updateState.value = ResourceUpdateState.COMPLETED
            } else {
                fontPackManager?.syncInstalledPackFonts(remoteManifest)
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
        }
    }

    private fun isManifestUpdateAvailable(
        local: ResourceManifest,
        remote: ResourceManifest,
    ): Boolean {
        if (remote.manifestVersion != local.manifestVersion) return true
        if (remote.assets != local.assets) return true
        if (remote.packs.size != local.packs.size) return true

        // Compare the full pack definition so changes to url, minAppVersion, sha256, or sections persist locally.
        val localById = local.packs.associateBy { it.id }
        return remote.packs.any { remotePack ->
            val localPack = localById[remotePack.id] ?: return@any true
            remotePack != localPack
        }
    }

    private fun saveLocalManifest(manifest: ResourceManifest) {
        try {
            val file = getResourceManifestFile()
            if (file.createFile()) {
                file.writeFileText(JsonHelper.json.encodeToString(manifest))
            }
        } catch (e: Exception) {
            Logger.saveError(
                e,
                "ResourceUpdateManager.saveLocalManifest"
            )
        }
    }

    private fun getResourceManifestFile(): File {
        return File(
            getOtherDirectory(),
            "resource_manifest_v2.json"
        )
    }
}
