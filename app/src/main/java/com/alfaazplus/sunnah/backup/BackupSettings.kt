package com.alfaazplus.sunnah.backup

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.alfaazplus.sunnah.api.ResourceDownloadProxy
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.app.appLocaleForLanguageChange
import com.alfaazplus.sunnah.ui.utils.app.setAppLocale
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import com.alfaazplus.sunnah.ui.utils.preferences.HadithLayout
import com.alfaazplus.sunnah.ui.utils.preferences.HadithTextOption
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import com.alfaazplus.sunnah.ui.utils.shared_preference.SPAppConfigs
import com.alfaazplus.sunnah.ui.utils.workers.HadithOfTheDayScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal data class AppliedSettings(
    val issues: List<String>,
    val localeChanged: Boolean,
)

private class SettingBinding(
    val path: String,
    val export: suspend (Context) -> JsonElement,
    val apply: suspend (Context, SettingValue) -> Unit,
)

internal object BackupSettings {
    private val dailyReminderKey = booleanPreferencesKey(Keys.DAILY_REMINDER)

    private val bindings = listOf(
        text(SettingsContract.LOCALE, { SPAppConfigs.getLocale(it) }) { context, tag ->
            withContext(Dispatchers.Main) {
                setAppLocale(context, appLocaleForLanguageChange(context, tag, null))
            }
        },
        bool(SettingsContract.DAILY_REMINDER, {
            DataStoreManager.readFirst(dailyReminderKey, false)
        }) { context, enabled ->
            DataStoreManager.write(dailyReminderKey, enabled)
            if (enabled) {
                HadithOfTheDayScheduler.scheduleDailyNotification(context)
            } else {
                HadithOfTheDayScheduler.cancelDailyNotification(context)
            }
        },
        text(SettingsContract.DOWNLOAD_SOURCE, {
            AppPreferences.getResourceDownloadProxy().value
        }) { _, value ->
            val source = ResourceDownloadProxy.entries.find { it.value == value }
            if (source != null) AppPreferences.setResourceDownloadProxy(source)
        },
        text(SettingsContract.THEME, { ThemeUtils.getThemeMode() }) { _, value ->
            ThemeUtils.setThemeMode(value)
            withContext(Dispatchers.Main) {
                AppCompatDelegate.setDefaultNightMode(ThemeUtils.resolveThemeModeForDelegate())
            }
        },
        text(SettingsContract.THEME_COLOR, { ThemeUtils.getThemeColor() }) { _, value ->
            if (value == "amoled") {
                ThemeUtils.setAmoled(true)
                ThemeUtils.setThemeColor(ThemeUtils.THEME_COLOR_DEFAULT)
            } else {
                ThemeUtils.setThemeColor(value)
            }
        },
        bool(SettingsContract.DYNAMIC_COLOR, { ThemeUtils.getDynamicColor() }) { _, value ->
            ThemeUtils.setDynamicColor(value)
        },
        bool(SettingsContract.AMOLED, { ThemeUtils.getAmoled() }) { _, value ->
            ThemeUtils.setAmoled(value)
        },
        text(SettingsContract.LAYOUT, { ReaderPreferences.getHadithLayout().value }) { _, value ->
            val layout = HadithLayout.entries.find { it.value == value }
            if (layout != null) ReaderPreferences.setHadithLayout(layout)
        },
        text(SettingsContract.TEXT_OPTION, { ReaderPreferences.getHadithTextOption().value }) { _, value ->
            val option = HadithTextOption.entries.find { it.value == value }
            if (option != null) ReaderPreferences.setHadithTextOption(option)
        },
        number(SettingsContract.ARABIC_SCALE, { ReaderPreferences.getTextSizePercentArabic() }) { value ->
            ReaderPreferences.setTextSizePercentArabic(value)
        },
        number(SettingsContract.TRANSLATION_SCALE, {
            ReaderPreferences.getTextSizePercentTranslation()
        }) { value ->
            ReaderPreferences.setTextSizePercentTranslation(value)
        },
        bool(SettingsContract.SHOW_SANAD, { ReaderPreferences.getIsSanadEnabled() }) { _, value ->
            ReaderPreferences.setIsSanadEnabled(value)
        },
        bool(SettingsContract.KEEP_SCREEN_ON, { ReaderPreferences.getKeepScreenOn() }) { _, value ->
            ReaderPreferences.setKeepScreenOn(value)
        },
        bool(SettingsContract.SERIF_FONT, { ReaderPreferences.getIsSerifFontStyle() }) { _, value ->
            ReaderPreferences.setIsSerifFontStyle(value)
        },
        bool(SettingsContract.JUSTIFY_TEXT, { ReaderPreferences.getIsJustifyText() }) { _, value ->
            ReaderPreferences.setIsJustifyText(value)
        },
        bool(SettingsContract.HIDE_TASHKEEL, { ReaderPreferences.getHideTashkeel() }) { _, value ->
            ReaderPreferences.setHideTashkeel(value)
        },
        text(SettingsContract.TRANSLATION, { ReaderPreferences.getHadithTranslation() }) { _, value ->
            ReaderPreferences.setHadithTranslation(value)
        },
        bool(SettingsContract.FOLLOW_APP_LANGUAGE, { ReaderPreferences.isFollowAppLanguage() }) { _, value ->
            ReaderPreferences.setFollowAppLanguage(value)
        },
    )

    private val byPath = bindings.associateBy { it.path }

    init {
        check(SettingsContract.specs.map { it.path }.toSet() == byPath.keys) {
            "Backup settings specs and bindings are out of sync"
        }
    }

    suspend fun export(context: Context): JsonObject {
        val values = linkedMapOf<String, JsonElement>()

        for (binding in bindings) {
            values[binding.path] = binding.export(context)
        }

        return SettingsContract.nest(values)
    }

    suspend fun import(context: Context, settings: JsonObject): AppliedSettings {
        val read = SettingsContract.read(settings)
        val previousLocale = SPAppConfigs.getLocale(context)
        val issues = read.issues.toMutableList()

        for (setting in read.accepted) {
            val binding = byPath[setting.path]
            if (binding == null) {
                issues += setting.path
                continue
            }

            binding.apply(context, setting.value)
        }

        return AppliedSettings(
            issues = issues,
            localeChanged = read.accepted.any { it.path == SettingsContract.LOCALE } &&
                SPAppConfigs.getLocale(context) != previousLocale,
        )
    }
}

private fun bool(
    path: String,
    get: suspend () -> Boolean,
    set: suspend (Context, Boolean) -> Unit,
) = SettingBinding(
    path = path,
    export = { JsonPrimitive(get()) },
    apply = { context, value -> set(context, (value as SettingValue.Bool).value) },
)

private fun text(
    path: String,
    get: suspend (Context) -> String,
    set: suspend (Context, String) -> Unit,
) = SettingBinding(
    path = path,
    export = { context -> JsonPrimitive(get(context)) },
    apply = { context, value -> set(context, (value as SettingValue.Text).value) },
)

private fun number(
    path: String,
    get: suspend () -> Int,
    set: suspend (Int) -> Unit,
) = SettingBinding(
    path = path,
    export = { JsonPrimitive(get()) },
    apply = { _, value -> set((value as SettingValue.Num).value.toInt()) },
)
