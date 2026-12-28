package com.alfaazplus.sunnah.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialog
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogAction
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogActionStyle
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupCard
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupDivider
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioButton
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioCard
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.utils.app.LocalAppLocale
import com.alfaazplus.sunnah.ui.utils.app.NumeralSystem
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.app.appLocaleForLanguageChange
import com.alfaazplus.sunnah.ui.utils.app.normalizedLanguageCode
import com.alfaazplus.sunnah.ui.utils.app.normalizedLanguageTag
import com.alfaazplus.sunnah.ui.utils.app.setAppLocale
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import com.alfaazplus.sunnah.ui.utils.shared_preference.SPAppConfigs
import com.alfaazplus.sunnah.ui.viewModels.TranslationDownloadViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

data class LanguageModel(
    val rawLanguageTag: String,
    val language: String,
    val localizedName: String,
    val nativeName: String,
)

@Composable
fun availableAppLocales(): Set<Pair<String, String>> {
    val context = LocalContext.current
    val currentLocale = remember(context) { SPAppConfigs.getLocale(context) }
    val updateState by ResourceUpdateManager.updateState.collectAsStateWithLifecycle()
    val supportedTranslationIds = remember(updateState) {
        TranslationUtils.getAvailableTranslations()
            .asSequence()
            .filter { !it.isComingSoon }
            .map { it.id.normalizedLanguageCode() }
            .toSet()
    }

    val allLocales = listOf(
        SPAppConfigs.LOCALE_DEFAULT to stringResource(R.string.system_default),
        "en" to "English",
        "ar" to "العربية",
        "bn" to "বাংলা",
        "fr" to "Français",
        "id" to "Bahasa Indonesia",
        "tr" to "Türkçe",
        "ur" to "اردو",
    )

    return allLocales
        .filter { [tag, _] ->
            when (tag) {
                SPAppConfigs.LOCALE_DEFAULT,
                TranslationUtils.ENGLISH_LANG,
                TranslationUtils.ARABIC_LANG,
                currentLocale,
                -> true

                else -> tag.normalizedLanguageCode() in supportedTranslationIds
            }
        }
        .toSet()
}

@Composable
fun SettingsLanguageScreen(
    translationVm: TranslationDownloadViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val platformLocale = LocalAppLocale.current.platformLocale
    val availableLocales = availableAppLocales()
    val translationUiState by translationVm.uiState.collectAsStateWithLifecycle()
    var pendingDownloadId by rememberSaveable { mutableStateOf<String?>(null) }

    val languages = remember(platformLocale, availableLocales) {
        availableLocales.map { [rawLanguageTag, nativeName] ->
            val locale = if (rawLanguageTag == SPAppConfigs.LOCALE_DEFAULT) {
                null
            } else {
                Locale.forLanguageTag(rawLanguageTag.normalizedLanguageTag())
            }

            val localizedName = locale
                ?.getDisplayName(platformLocale)
                ?.replaceFirstChar { it.uppercase() } ?: nativeName

            LanguageModel(
                rawLanguageTag,
                locale?.language ?: "",
                localizedName,
                nativeName,
            )
        }
    }

    var committed by remember {
        mutableStateOf(
            SPAppConfigs.getLocale(context)
        )
    }

    var searchQuery by remember { mutableStateOf("") }

    val filteredLanguages by remember(searchQuery, languages) {
        derivedStateOf {
            if (searchQuery.isBlank()) {
                languages
            } else {
                val query = searchQuery
                    .trim()
                    .lowercase()

                languages.filter {
                    it.localizedName
                        .lowercase()
                        .contains(query) || it.nativeName
                        .lowercase()
                        .contains(query) || it.rawLanguageTag
                        .lowercase()
                        .contains(query)
                }
            }
        }
    }

    val [systemDefaultItem, otherLanguages] = remember(filteredLanguages) {
        val systemDefault = filteredLanguages.firstOrNull {
            it.rawLanguageTag == SPAppConfigs.LOCALE_DEFAULT
        }
        val others = filteredLanguages.filterNot {
            it.rawLanguageTag == SPAppConfigs.LOCALE_DEFAULT
        }

        systemDefault to others
    }

    fun save(selectedTag: String) {
        val applied = appLocaleForLanguageChange(context, selectedTag, NumeralSystem.LATN)

        setAppLocale(context, applied)

        committed = applied.rawLanguageTag

        val langCode = applied.platformLocale.language.normalizedLanguageCode()
        val matchingRow = translationUiState.rows.firstOrNull {
            it.id.normalizedLanguageCode() == langCode
        }
        val needsDownload = matchingRow != null &&
            !matchingRow.isComingSoon &&
            !matchingRow.requiresAppUpdate &&
            !TranslationUtils.isBuiltInTranslation(matchingRow.id) &&
            (!matchingRow.isDownloaded || matchingRow.hasMissingFonts)

        if (needsDownload) {
            pendingDownloadId = matchingRow.id
        }
    }

    fun skipPendingLanguageDownload() {
        pendingDownloadId = null
        translationVm.useEnglishFallback()
    }

    val selectedTag = committed

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background),
        topBar = {
            AppBar(
                stringResource(R.string.app_langauge),
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 80.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (systemDefaultItem != null) {
                item(key = "system_default", contentType = "auto_card") {
                    SettingsRadioCard(
                        title = systemDefaultItem.localizedName,
                        subtitle = null,
                        selected = systemDefaultItem.rawLanguageTag == selectedTag,
                        onClick = { save(systemDefaultItem.rawLanguageTag) },
                    )
                }
            }

            if (otherLanguages.isNotEmpty()) {
                item(key = "languages_group", contentType = "group_card") {
                    SettingsGroupCard(
                        modifier = if (systemDefaultItem != null) {
                            Modifier.padding(top = 12.dp)
                        } else {
                            Modifier
                        },
                    ) {
                        otherLanguages.forEachIndexed { index, model ->
                            LanguageItem(
                                language = model,
                                isSelected = model.rawLanguageTag == selectedTag,
                                onSelect = { save(model.rawLanguageTag) },
                            )

                            if (index < otherLanguages.lastIndex) {
                                SettingsGroupDivider(startPadding = 52.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingRow = pendingDownloadId?.let { id ->
        translationUiState.rows.firstOrNull { it.id == id }
    }

    if (pendingRow != null) {
        AlertDialog(
            isOpen = true,
            onClose = { skipPendingLanguageDownload() },
            title = stringResource(R.string.download_language_resources_title, pendingRow.title),
            actions = listOf(
                AlertDialogAction(
                    text = stringResource(R.string.later),
                ),
                AlertDialogAction(
                    text = stringResource(R.string.download),
                    style = AlertDialogActionStyle.Primary,
                    dismissOnClick = false,
                    onClick = {
                        pendingDownloadId = null
                        translationVm.downloadAndSelectFollowAppLanguage()
                        navigator.navigate(AppRoute.SettingsTranslations)
                    },
                ),
            ),
        ) {
            Text(
                text = stringResource(R.string.download_language_resources_msg, pendingRow.title),
                style = typography.bodyMedium,
                color = colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun LanguageItem(
    language: LanguageModel,
    isSelected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SettingsRadioButton(
            selected = isSelected,
            onClick = onSelect,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = language.localizedName,
                style = typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (language.nativeName != language.localizedName) {
                Text(
                    text = language.nativeName,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
