package com.alfaazplus.sunnah.ui.utils.reader

import android.content.Context
import com.alfaazplus.sunnah.BuildConfig
import com.alfaazplus.sunnah.api.models.InstalledPackState
import com.alfaazplus.sunnah.api.models.ResourcePack
import com.alfaazplus.sunnah.ui.utils.app.AppUtils
import com.alfaazplus.sunnah.ui.utils.createPath
import java.io.File

object TranslationManager {
    private const val DIR_NAME = "translations"

    private val ROOT_DIR_PATH: String = createPath(
        AppUtils.BASE_APP_DOWNLOADED_SAVED_DATA_DIR, DIR_NAME
    )

    private fun getRootDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, ROOT_DIR_PATH)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getTempDownloadFile(context: Context, id: String): File {
        return File(getRootDir(context), "translation_${id}.tmp")
    }

    fun saveResourceVersion(
        context: Context,
        id: String,
        version: Int,
    ) {
        TranslationVersionStore(context).setItemVersion(id, version)
    }

    fun saveInstalledPackState(
        context: Context,
        id: String,
        state: InstalledPackState,
    ) {
        TranslationVersionStore(context).setPackState(id, state)
    }

    fun clearPackState(context: Context, id: String) {
        TranslationVersionStore(context).clearPackState(id)
    }

    /**
     * Checks both overall pack [ResourcePack.version] and individual [ResourcePack.sections]
     * so adding a new section (e.g. topics) prompts a single update even if `core` is unchanged.
     */
    fun isUpdateAvailable(
        context: Context,
        pack: ResourcePack,
    ): Boolean {
        if (pack.deprecated) return false

        val local = TranslationVersionStore(context).getPackState(pack.id) ?: return false

        return pack.version > local.version || pack.sections.any { [section, remoteVersion] ->
            remoteVersion > (local.sections[section] ?: 0)
        }
    }

    fun requiresAppUpdate(pack: ResourcePack): Boolean {
        return pack.requiresAppUpdate(BuildConfig.VERSION_CODE)
    }
}
