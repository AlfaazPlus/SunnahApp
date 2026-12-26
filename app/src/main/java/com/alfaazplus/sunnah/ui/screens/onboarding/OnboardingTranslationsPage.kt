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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.settings.ListItemCategoryLabel
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupCard
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupDivider
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioButton
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioCard
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.verticalFadingEdge
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils

@Composable
fun OnboardingTranslationsPage(
    followAppLanguage: Boolean,
    autoTranslationLabel: String,
    autoNeedsDownload: Boolean,
    selectedId: String,
    onFollowAppLanguageSelected: () -> Unit,
    onSelected: (String) -> Unit,
) {
    val listState = rememberLazyListState()

    val [availableRows, comingSoonRows] = remember {
        val all = TranslationUtils.getAvailableTranslations()
        all.filterNot { it.isComingSoon } to all.filter { it.isComingSoon }
    }

    val willDownloadText = stringResource(R.string.onboardTranslationWillDownload)
    val autoSubtitle = when {
        autoNeedsDownload && autoTranslationLabel.isNotBlank() -> "$autoTranslationLabel · $willDownloadText"
        autoNeedsDownload -> willDownloadText
        else -> autoTranslationLabel.ifBlank { null }
    }

    Box(
        Modifier.verticalFadingEdge(listState),
    ) {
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
            item(key = "follow_app_language", contentType = "auto_card") {
                SettingsRadioCard(
                    title = stringResource(R.string.same_as_app_language),
                    subtitle = autoSubtitle,
                    selected = followAppLanguage,
                    onClick = onFollowAppLanguageSelected,
                )
            }

            if (availableRows.isNotEmpty()) {
                item(key = "available_group", contentType = "group_card") {
                    SettingsGroupCard {
                        Column(modifier = Modifier.selectableGroup()) {
                            availableRows.forEachIndexed { index, translation ->
                                TranslationRow(
                                    id = translation.id,
                                    title = translation.label,
                                    isSelected = !followAppLanguage && translation.id == selectedId,
                                    onSelect = { onSelected(translation.id) },
                                )

                                if (index < availableRows.lastIndex) {
                                    SettingsGroupDivider(startPadding = 52.dp)
                                }
                            }
                        }
                    }
                }
            }

            if (comingSoonRows.isNotEmpty()) {
                item(key = "header_coming_soon", contentType = "section_header") {
                    ListItemCategoryLabel(
                        title = stringResource(R.string.comingSoon),
                    )
                }

                item(key = "coming_soon_group", contentType = "group_card") {
                    SettingsGroupCard {
                        comingSoonRows.forEachIndexed { index, translation ->
                            ComingSoonTranslationRow(title = translation.label)

                            if (index < comingSoonRows.lastIndex) {
                                SettingsGroupDivider(startPadding = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslationRow(
    id: String,
    title: String,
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
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!TranslationUtils.isBuiltInTranslation(id)) {
                Text(
                    text = stringResource(R.string.onboardTranslationWillDownload),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ComingSoonTranslationRow(
    title: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Normal,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
