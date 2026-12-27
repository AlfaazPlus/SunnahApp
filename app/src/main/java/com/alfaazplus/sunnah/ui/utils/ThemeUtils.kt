package com.alfaazplus.sunnah.ui.utils

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.theme.colors.BaseColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeBlueColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeDefaultColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeMonoColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemePurpleColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeRedColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeVioletColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeYellowColors
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import com.alfaazplus.sunnah.ui.utils.shared_preference.PrefKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

object ThemeUtils {
    const val THEME_MODE_DEFAULT = "default"
    const val THEME_MODE_LIGHT = "light"
    const val THEME_MODE_DARK = "dark"

    private val KEY_THEME_MODE = PrefKey(stringPreferencesKey("theme_mode"), THEME_MODE_DEFAULT)
    private val KEY_THEME_COLOR = PrefKey(stringPreferencesKey("theme_color"), THEME_COLOR_DEFAULT)
    private val KEY_THEME_DYNAMIC_COLOR = PrefKey(booleanPreferencesKey("theme_dynamic_color"), DEFAULT_DYNAMIC_COLOR)
    private val KEY_THEME_AMOLED = PrefKey(booleanPreferencesKey("theme_amoled"), DEFAULT_AMOLED)

    const val THEME_COLOR_DEFAULT = "default"
    const val THEME_COLOR_BLUE = "blue"
    const val THEME_COLOR_RED = "red"
    const val THEME_COLOR_PURPLE = "purple"
    const val THEME_COLOR_MONO = "mono"
    const val THEME_COLOR_VIOLET = "violet"
    const val THEME_COLOR_YELLOW = "yellow"

    const val DEFAULT_DYNAMIC_COLOR = false
    const val DEFAULT_AMOLED = false

    fun isDynamicColorSupported(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }

    fun resolveThemeModeLabel(themeMode: String): Int {
        return when (themeMode) {
            THEME_MODE_LIGHT -> R.string.light
            THEME_MODE_DARK -> R.string.dark
            else -> R.string.system_default
        }
    }

    @Composable
    fun observeDarkTheme(): Boolean {
        val themeMode = observeThemeMode()

        return when (themeMode) {
            THEME_MODE_LIGHT -> false
            THEME_MODE_DARK -> true
            else -> isSystemInDarkTheme()
        }
    }

    @Composable
    fun observeThemeMode(): String {
        return DataStoreManager.observe(KEY_THEME_MODE)
    }

    fun getThemeMode(): String {
        return DataStoreManager.read(KEY_THEME_MODE)
    }

    suspend fun setThemeMode(themeMode: String) {
        DataStoreManager.write(KEY_THEME_MODE, themeMode)
    }

    @Composable
    fun observeThemeColor(): String {
        return DataStoreManager.observe(KEY_THEME_COLOR)
    }

    fun getThemeColor(): String {
        return DataStoreManager.read(KEY_THEME_COLOR)
    }

    suspend fun setThemeColor(themeColor: String) {
        DataStoreManager.write(KEY_THEME_COLOR, themeColor)
    }

    @Composable
    fun observeIsDynamicColor(): Boolean {
        return DataStoreManager.observe(KEY_THEME_DYNAMIC_COLOR)
    }

    fun getDynamicColor(): Boolean {
        return DataStoreManager.read(KEY_THEME_DYNAMIC_COLOR)
    }

    suspend fun setDynamicColor(isDynamicColor: Boolean) {
        DataStoreManager.write(KEY_THEME_DYNAMIC_COLOR, isDynamicColor)
    }

    @Composable
    fun observeIsAmoled(): Boolean {
        return DataStoreManager.observe(KEY_THEME_AMOLED)
    }

    fun getAmoled(): Boolean {
        return DataStoreManager.read(KEY_THEME_AMOLED)
    }

    suspend fun setAmoled(isAmoled: Boolean) {
        DataStoreManager.write(KEY_THEME_AMOLED, isAmoled)
    }

    fun themeFlow(): Flow<String> {
        return combine(
            DataStoreManager.flow(KEY_THEME_MODE),
            DataStoreManager.flow(KEY_THEME_COLOR),
            DataStoreManager.flow(KEY_THEME_DYNAMIC_COLOR),
            DataStoreManager.flow(KEY_THEME_AMOLED),
        ) { mode, color, isDynamic, isAmoled ->
            "$mode-$color-$isDynamic-$isAmoled"
        }.distinctUntilChanged()
    }

    @Composable
    fun observeColorScheme(context: Context, isDarkTheme: Boolean = observeDarkTheme()): ColorScheme {
        val themeColor = observeThemeColor()
        val isDynamicColor = observeIsDynamicColor()
        val isAmoled = observeIsAmoled()
        return buildColorScheme(context, isDarkTheme, themeColor, isDynamicColor, isAmoled)
    }

    fun colorSchemeFromPreferences(context: Context, isDark: Boolean? = null): ColorScheme {
        return buildColorScheme(
            context,
            isDark ?: isDarkTheme(context),
            DataStoreManager.read(KEY_THEME_COLOR),
            DataStoreManager.read(KEY_THEME_DYNAMIC_COLOR),
            DataStoreManager.read(KEY_THEME_AMOLED),
        )
    }

    fun widgetAppearancePreferencesFlow(): Flow<Triple<String, String, Boolean>> {
        return combine(
            DataStoreManager.flow(KEY_THEME_MODE),
            DataStoreManager.flow(KEY_THEME_COLOR),
            DataStoreManager.flow(KEY_THEME_DYNAMIC_COLOR),
        ) { mode, color, dynamicColor ->
            Triple(mode, color, dynamicColor)
        }.distinctUntilChanged()
    }

    private fun buildColorScheme(
        context: Context,
        isDarkTheme: Boolean,
        themeColor: String,
        isDynamicColor: Boolean,
        isAmoled: Boolean,
    ): ColorScheme {
        val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isDynamicColor) {
            if (isDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            val preferredColor: BaseColors = when (themeColor) {
                THEME_COLOR_BLUE -> ThemeBlueColors()
                THEME_COLOR_RED -> ThemeRedColors()
                THEME_COLOR_PURPLE -> ThemePurpleColors()
                THEME_COLOR_MONO -> ThemeMonoColors()
                THEME_COLOR_VIOLET -> ThemeVioletColors()
                THEME_COLOR_YELLOW -> ThemeYellowColors()
                else -> ThemeDefaultColors()
            }

            if (isDarkTheme) preferredColor.darkColors() else preferredColor.lightColors()
        }

        return if (isDarkTheme && isAmoled) {
            scheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF141414),
                surfaceDim = Color.Black,
                surfaceBright = Color(0xFF1A1A1A),
                surfaceTint = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color.Black,
                surfaceContainer = Color(0xFF0A0A0A),
                surfaceContainerHigh = Color(0xFF121212),
                surfaceContainerHighest = Color(0xFF1A1A1A),
            )
        } else {
            scheme
        }
    }

    /**
     * Dark/light resolution aligned with [observeDarkTheme] (theme mode + system night).
     */
    fun isDarkTheme(context: Context): Boolean {
        return when (getThemeMode()) {
            THEME_MODE_LIGHT -> false
            THEME_MODE_DARK -> true
            else -> {
                val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                uiMode == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }


    fun resolveThemeModeForDelegate(themeMode: String? = null): Int {
        return when (themeMode ?: getThemeMode()) {
            THEME_MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            THEME_MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
    }
}
