package com.alfaazplus.sunnah.ui.screens.onboarding

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.RadioItem
import com.alfaazplus.sunnah.ui.components.common.SwitchItem
import com.alfaazplus.sunnah.ui.components.settings.ListItemCategoryLabel
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupCard
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupDivider
import com.alfaazplus.sunnah.ui.components.settings.SettingsThemeItem
import com.alfaazplus.sunnah.ui.models.theme.ThemeItem
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.theme.colors.ThemeBlueColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeDefaultColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeMonoColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemePurpleColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeRedColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeVioletColors
import com.alfaazplus.sunnah.ui.theme.colors.ThemeYellowColors
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.extension.verticalFadingEdge
import kotlinx.coroutines.launch

private val themeItems = listOf(
    ThemeItem(ThemeUtils.THEME_COLOR_DEFAULT, R.string.theme_default, ThemeDefaultColors()),
    ThemeItem(ThemeUtils.THEME_COLOR_BLUE, R.string.theme_blue, ThemeBlueColors()),
    ThemeItem(ThemeUtils.THEME_COLOR_RED, R.string.theme_red, ThemeRedColors()),
    ThemeItem(ThemeUtils.THEME_COLOR_PURPLE, R.string.theme_purple, ThemePurpleColors()),
    ThemeItem(ThemeUtils.THEME_COLOR_VIOLET, R.string.theme_violet, ThemeVioletColors()),
    ThemeItem(ThemeUtils.THEME_COLOR_YELLOW, R.string.theme_yellow, ThemeYellowColors()),
    ThemeItem(ThemeUtils.THEME_COLOR_MONO, R.string.theme_mono, ThemeMonoColors()),
)

private val themeItemRows = themeItems.chunked(3)

private val modeItems = listOf(
    Triple(ThemeUtils.THEME_MODE_DEFAULT, R.string.system_default, R.string.theme_default_description),
    Triple(ThemeUtils.THEME_MODE_DARK, R.string.dark, R.string.theme_dark_description),
    Triple(ThemeUtils.THEME_MODE_LIGHT, R.string.light, null),
)

@Composable
fun OnboardingThemePage() {
    val themeMode = ThemeUtils.observeThemeMode()
    val isDarkTheme = ThemeUtils.observeDarkTheme()
    val themeColor = ThemeUtils.observeThemeColor()
    val isDynamicColor = ThemeUtils.observeIsDynamicColor()
    val isAmoled = ThemeUtils.observeIsAmoled()
    val scope = rememberCoroutineScope()

    val scrollState = rememberScrollState()
    val dynamicColorSupported = ThemeUtils.isDynamicColorSupported()

    Box(Modifier.verticalFadingEdge(scrollState)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsGroupCard {
                Column(modifier = Modifier.selectableGroup()) {
                    modeItems.forEachIndexed { index, [mode, title, description] ->
                        val isSelected = themeMode == mode

                        RadioItem(
                            title = title,
                            subtitle = description,
                            selected = isSelected,
                            onClick = {
                                scope.launch {
                                    ThemeUtils.setThemeMode(mode)
                                    AppCompatDelegate.setDefaultNightMode(
                                        ThemeUtils.resolveThemeModeForDelegate(mode),
                                    )
                                }
                            },
                            shape = null,
                        )

                        if (index < modeItems.lastIndex) {
                            SettingsGroupDivider(startPadding = 16.dp)
                        }
                    }
                }
            }

            SettingsGroupCard {
                if (dynamicColorSupported) {
                    SwitchItem(
                        title = R.string.dynamic_color,
                        subtitle = R.string.dynamic_color_description,
                        checked = isDynamicColor,
                    ) {
                        scope.launch {
                            ThemeUtils.setDynamicColor(it)
                        }
                    }

                    SettingsGroupDivider(startPadding = 16.dp)
                }

                SwitchItem(
                    title = R.string.theme_amoled,
                    subtitle = R.string.theme_amoled_description,
                    checked = isAmoled,
                    enabled = isDarkTheme,
                ) {
                    scope.launch {
                        ThemeUtils.setAmoled(it)
                    }
                }
            }

            if (!dynamicColorSupported || !isDynamicColor) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ListItemCategoryLabel(title = stringResource(R.string.theme_colors))

                    themeItemRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { item ->
                                Box(modifier = Modifier.weight(1f)) {
                                    SettingsThemeItem(
                                        themeItem = item,
                                        isDarkTheme = isDarkTheme,
                                        currentThemeColor = themeColor,
                                    ) {
                                        scope.launch {
                                            ThemeUtils.setThemeColor(it)
                                        }
                                    }
                                }
                            }

                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}
