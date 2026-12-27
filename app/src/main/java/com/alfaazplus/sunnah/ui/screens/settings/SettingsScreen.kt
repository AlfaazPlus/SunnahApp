package com.alfaazplus.sunnah.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.ListItem
import com.alfaazplus.sunnah.ui.components.common.SwitchItem
import com.alfaazplus.sunnah.ui.components.settings.DailyReminderSheet
import com.alfaazplus.sunnah.ui.components.settings.HadithTextOptionsSheet
import com.alfaazplus.sunnah.ui.components.settings.LayoutOptionSheet
import com.alfaazplus.sunnah.ui.components.settings.ListItemCategoryLabel
import com.alfaazplus.sunnah.ui.components.settings.SettingsItem
import com.alfaazplus.sunnah.ui.components.settings.TextSizeSheet
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.app.AppUtils
import com.alfaazplus.sunnah.ui.utils.message.MessageUtils
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences.KEY_IS_SANAD_ENABLED
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import com.alfaazplus.sunnah.ui.utils.shared_preference.SPAppConfigs
import com.alfaazplus.sunnah.ui.widgets.HotdWidgetUpdater
import kotlinx.coroutines.launch


@Composable
fun SettingsScreen(
    showReaderSettingsOnly: Boolean = false,
) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val themeMode = ThemeUtils.observeThemeMode()

    var showDailyReminderSheet by remember { mutableStateOf(false) }
    var showLayoutOptionSheet by remember { mutableStateOf(false) }
    var showTextSizesSheet by remember { mutableStateOf(false) }
    var showHadithTextOptionsSheet by remember { mutableStateOf(false) }

    val availableLocales = availableAppLocales()

    val selectedLanguage = remember(context, availableLocales) {
        val selectedLocale = SPAppConfigs
            .getLocale(context)
            .let { languageCode ->
                availableLocales.firstOrNull { it.first == languageCode }
            }

        selectedLocale?.second ?: ""
    }

    Scaffold(topBar = { AppBar(title = stringResource(R.string.settings)) }) { paddingValues ->
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxHeight()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 150.dp),
        ) {
            if (!showReaderSettingsOnly) {
                ListItemCategoryLabel(title = stringResource(R.string.app_settings))

                SettingsItem(
                    title = R.string.app_langauge,
                    subtitleStr = selectedLanguage,
                    icon = R.drawable.ic_language,
                ) { navigator.navigate(AppRoute.SettingsLanguage) }

                SettingsItem(
                    title = R.string.app_theme,
                    subtitle = ThemeUtils.resolveThemeModeLabel(themeMode),
                    icon = R.drawable.ic_theme,
                ) { navigator.navigate(AppRoute.SettingsTheme) }

                SettingsItem(
                    title = R.string.daily_reminder,
                    subtitle = AppUtils.observeDailyReminderEnabled(),
                    icon = R.drawable.bell,
                ) { showDailyReminderSheet = true }
            }

            ListItemCategoryLabel(title = stringResource(R.string.reader_settings))

            val translationLabel = TranslationUtils.resolveHadithTranslationLabel()
            val translationSubtitle = if (ReaderPreferences.observeFollowAppLanguage()) {
                stringResource(
                    R.string.same_as_app_language_format,
                    stringResource(R.string.same_as_app_language),
                    translationLabel,
                )
            } else {
                translationLabel
            }

            SettingsItem(
                title = R.string.selectTranslation,
                subtitleStr = translationSubtitle,
                icon = R.drawable.ic_translations,
            ) { navigator.navigate(AppRoute.SettingsTranslations) }

            SettingsItem(
                title = R.string.reader_layout,
                icon = R.drawable.ic_square_menu,
                subtitle = ReaderPreferences.resolveHadithLayoutLabel(),
            ) { showLayoutOptionSheet = true }

            SettingsItem(
                title = R.string.text_size_and_style,
                icon = R.drawable.ic_text_size,
            ) { showTextSizesSheet = true }

            SettingsItem(
                title = R.string.hadith_text_option,
                subtitle = ReaderPreferences.resolveHadithTextOptionLabel(),
                icon = R.drawable.ic_hadith_text_option,
            ) { showHadithTextOptionsSheet = true }

            SwitchItem(
                title = R.string.show_sanad,
                subtitle = R.string.show_sanad_description,
                checked = ReaderPreferences.observeIsSanadEnabled(),
            ) {
                coroutineScope.launch {
                    DataStoreManager.write(KEY_IS_SANAD_ENABLED, it)
                }
            }

            SwitchItem(
                title = R.string.keep_screen_on_title,
                subtitle = R.string.keep_screen_on_description,
                checked = ReaderPreferences.observeKeepScreenOn(),
            ) {
                coroutineScope.launch {
                    ReaderPreferences.setKeepScreenOn(it)
                }
            }

            if (!showReaderSettingsOnly) {
                val context = LocalContext.current

                ListItemCategoryLabel(title = stringResource(R.string.other_settings))

                SettingsItem(
                    title = R.string.advanced_settings,
                    icon = R.drawable.ic_settings,
                ) {
                    navigator.navigate(AppRoute.SettingsAdvanced)
                }

                ListItem(
                    title = R.string.add_widget_to_home,
                    subtitle = R.string.add_widget_to_home_desc,
                    leading = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_add),
                            contentDescription = null,
                        )
                    },
                ) {
                    if (!HotdWidgetUpdater.requestPin(context)) {
                        MessageUtils.showToast(
                            context,
                            R.string.widget_pin_unsupported,
                            Toast.LENGTH_LONG,
                        )
                    }
                }
            }

            DailyReminderSheet(
                isOpen = showDailyReminderSheet,
                onClose = {
                    showDailyReminderSheet = false
                },
            )

            LayoutOptionSheet(isOpen = showLayoutOptionSheet) {
                showLayoutOptionSheet = false
            }

            TextSizeSheet(isOpen = showTextSizesSheet) {
                showTextSizesSheet = false
            }

            HadithTextOptionsSheet(isOpen = showHadithTextOptionsSheet) {
                showHadithTextOptionsSheet = false
            }
        }
    }
}
