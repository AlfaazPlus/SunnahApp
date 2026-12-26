package com.alfaazplus.sunnah.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupCard
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupDivider
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioButton
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioCard
import com.alfaazplus.sunnah.ui.screens.settings.LanguageModel
import com.alfaazplus.sunnah.ui.screens.settings.availableAppLocales
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.app.LocalAppLocale
import com.alfaazplus.sunnah.ui.utils.app.NumeralSystem
import com.alfaazplus.sunnah.ui.utils.app.appLocaleForLanguageChange
import com.alfaazplus.sunnah.ui.utils.app.normalizedLanguageTag
import com.alfaazplus.sunnah.ui.utils.app.setAppLocale
import com.alfaazplus.sunnah.ui.utils.extension.verticalFadingEdge
import com.alfaazplus.sunnah.ui.utils.shared_preference.SPAppConfigs
import java.util.Locale

@Composable
fun OnboardingLanguagePage() {
    val context = LocalContext.current
    val platformLocale = LocalAppLocale.current.platformLocale
    val availableLocales = availableAppLocales()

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

    val [systemDefaultItem, otherLanguages] = remember(languages) {
        val systemDefault = languages.firstOrNull {
            it.rawLanguageTag == SPAppConfigs.LOCALE_DEFAULT
        }
        val others = languages.filterNot {
            it.rawLanguageTag == SPAppConfigs.LOCALE_DEFAULT
        }

        systemDefault to others
    }

    var committed by remember {
        mutableStateOf(SPAppConfigs.getLocale(context))
    }

    fun save(selectedTag: String) {
        val applied = appLocaleForLanguageChange(context, selectedTag, NumeralSystem.LATN)
        setAppLocale(context, applied)
        committed = applied.rawLanguageTag
    }

    val listState = rememberLazyListState()

    Box(Modifier.verticalFadingEdge(listState)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (systemDefaultItem != null) {
                val isSelected = systemDefaultItem.rawLanguageTag == committed

                item(key = "system_default", contentType = "auto_card") {
                    SettingsRadioCard(
                        title = systemDefaultItem.localizedName,
                        subtitle = null,
                        selected = isSelected,
                        onClick = { save(systemDefaultItem.rawLanguageTag) },
                    )
                }
            }

            if (otherLanguages.isNotEmpty()) {
                item(key = "languages_group", contentType = "group_card") {
                    SettingsGroupCard {
                        Column(modifier = Modifier.selectableGroup()) {
                            otherLanguages.forEachIndexed { index, model ->
                                OnboardingLanguageItem(
                                    language = model,
                                    isSelected = model.rawLanguageTag == committed,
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
    }
}

@Composable
private fun OnboardingLanguageItem(
    language: LanguageModel,
    isSelected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(
                if (isSelected) colorScheme.primary.alpha(0.08f) else Color.Transparent,
            )
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SettingsRadioButton(
            selected = isSelected,
            onClick = null,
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
