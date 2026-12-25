package com.alfaazplus.sunnah.ui.screens.onboarding

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.settings.ListItemCategoryLabel
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupCard
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupDivider
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioButton
import com.alfaazplus.sunnah.ui.components.settings.SettingsSectionHeader
import com.alfaazplus.sunnah.ui.utils.extension.verticalFadingEdge
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils

@Composable
fun OnboardingTranslationsPage(
    selectedId: String,
    onSelected: (String) -> Unit,
) {
    val listState = rememberLazyListState()

    val [availableRows, comingSoonRows] = remember {
        val all = TranslationUtils.getAvailableTranslations()
        all.filterNot { it.isComingSoon } to all.filter { it.isComingSoon }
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
                top = 12.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (availableRows.isNotEmpty()) {
                item(key = "available_group", contentType = "group_card") {
                    SettingsGroupCard {
                        availableRows.forEachIndexed { index, translation ->
                            TranslationRow(
                                id = translation.id,
                                title = translation.label,
                                isSelected = translation.id == selectedId,
                                onSelect = { onSelected(translation.id) },
                            )

                            if (index < availableRows.lastIndex) {
                                SettingsGroupDivider(startPadding = 52.dp)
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
            .alpha(0.6f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Normal,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
