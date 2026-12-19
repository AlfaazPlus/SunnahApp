package com.alfaazplus.sunnah.ui.utils.reader

import android.content.Context
import androidx.core.content.edit
import com.alfaazplus.sunnah.api.JsonHelper
import com.alfaazplus.sunnah.api.models.InstalledPackState

/**
 * Tracks installed translation versions in SharedPreferences.
 *
 * Keeps both the legacy integer key (`KEY_ITEM_VERSION_PREFIX`, written by v1.0.0) and the
 * richer JSON pack snapshot (`KEY_PACK_STATE_PREFIX`). When a user upgrades from v1.0.0,
 * [legacyPackStateOrNull] synthesizes a baseline state with empty `sections` so any newer
 * v2 manifest section triggers a single update automatically.
 */
class TranslationVersionStore(
    context: Context
) {
    companion object {
        private const val KEY_ITEM_VERSION_PREFIX = "translations.item.version."
        private const val KEY_PACK_STATE_PREFIX = "translations.pack.state."
    }

    private val appContext = context.applicationContext

    private fun sp() = appContext.getSharedPreferences("sp_translation_versions", Context.MODE_PRIVATE)

    fun getItemVersion(id: String): Int = sp().getInt(KEY_ITEM_VERSION_PREFIX + id, 0)

    fun setItemVersion(id: String, version: Int) {
        sp().edit { putInt(KEY_ITEM_VERSION_PREFIX + id, version) }
    }

    fun getPackState(id: String): InstalledPackState? {
        val raw = sp().getString(KEY_PACK_STATE_PREFIX + id, null)

        if (!raw.isNullOrBlank()) {
            return try {
                JsonHelper.json.decodeFromString<InstalledPackState>(raw)
            } catch (_: Exception) {
                legacyPackStateOrNull(id)
            }
        }

        return legacyPackStateOrNull(id)
    }

    fun setPackState(id: String, state: InstalledPackState) {
        val encoded = JsonHelper.json.encodeToString(state)
        sp().edit {
            putInt(KEY_ITEM_VERSION_PREFIX + id, state.version)
            putString(KEY_PACK_STATE_PREFIX + id, encoded)
        }
    }

    fun clearPackState(id: String) {
        sp().edit {
            remove(KEY_ITEM_VERSION_PREFIX + id)
            remove(KEY_PACK_STATE_PREFIX + id)
        }
    }

    private fun legacyPackStateOrNull(id: String): InstalledPackState? {
        val legacyVersion = getItemVersion(id)
        return if (legacyVersion > 0) InstalledPackState(version = legacyVersion) else null
    }
}
