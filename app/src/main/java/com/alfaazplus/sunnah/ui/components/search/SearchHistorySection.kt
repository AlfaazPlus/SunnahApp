package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.userdata.v2.SearchHistory
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialog
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogAction
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogActionStyle
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.viewModels.SearchViewModel

@Composable
fun SearchHistorySuggestionStrip(
    suggestions: List<SearchHistory>,
    onSelect: (String) -> Unit,
) {
    if (suggestions.isEmpty()) return

    Surface(
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        ) {
            items(
                items = suggestions,
                key = { it.id },
            ) { entry ->
                SearchHistoryQueryChip(
                    text = entry.query,
                    onClick = { onSelect(entry.query) },
                )
            }
        }
    }
}

@Composable
private fun SearchHistoryQueryChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)

    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = colorScheme.outlineVariant.alpha(0.45f),
        ),
    ) {
        Text(
            text = text,
            style = typography.labelMedium,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun SearchEmptyContent(
    vm: SearchViewModel,
    onSelectTip: (query: String, tab: SearchResultTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val history by vm.searchHistory.collectAsState()
    var showClearAllDialog by remember { mutableStateOf(false) }

    ClearSearchHistoryDialog(
        isOpen = showClearAllDialog,
        onDismiss = { showClearAllDialog = false },
        onConfirm = {
            vm.clearSearchHistory()
        },
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item(key = "search_tips") {
            SearchTipsCard(
                onSelectTip = onSelectTip,
            )
        }

        if (history.isNotEmpty()) {
            item(key = "recent_searches_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.recent_searches),
                        style = typography.titleSmall,
                        color = colorScheme.onBackground.alpha(0.75f),
                    )

                    TextButton(
                        onClick = { showClearAllDialog = true },
                    ) {
                        Text(
                            text = stringResource(R.string.clear),
                            style = typography.labelMedium,
                        )
                    }
                }
            }

            items(
                items = history,
                key = { it.id },
            ) { entry ->
                SearchHistoryRow(
                    entry = entry,
                    onClick = {
                        vm.selectSearchQuery(entry.query)
                    },
                    onRemove = { vm.removeSearchHistory(entry.id) },
                )
            }
        }
    }
}

@Composable
private fun ClearSearchHistoryDialog(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        isOpen = isOpen,
        onClose = onDismiss,
        title = stringResource(R.string.clear_search_history),
        actions = listOf(
            AlertDialogAction(
                text = stringResource(R.string.cancel),
            ),
            AlertDialogAction(
                text = stringResource(R.string.remove_all),
                style = AlertDialogActionStyle.Danger,
                onClick = onConfirm,
            ),
        ),
    ) {
        Text(
            text = stringResource(R.string.clear_search_history_msg),
            style = typography.bodyMedium,
            color = colorScheme.onSurface,
        )
    }
}

@Composable
private fun SearchHistoryRow(
    entry: SearchHistory,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_history),
            contentDescription = null,
            modifier = Modifier
                .padding(end = 12.dp)
                .size(20.dp),
            tint = colorScheme.primary,
        )

        Text(
            text = entry.query,
            style = typography.bodyMedium,
            color = colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        IconButton(onClick = onRemove) {
            Icon(
                painter = painterResource(R.drawable.ic_x),
                contentDescription = stringResource(R.string.remove),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun SearchTipsCard(
    onSelectTip: (query: String, tab: SearchResultTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayLangCode = ReaderPreferences.observeHadithTranslation()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ),
    ) {
        Column {
            Text(
                text = stringResource(R.string.search_tips_title),
                style = typography.titleSmall,
                color = colorScheme.onBackground.alpha(0.75f),
                modifier = Modifier.padding(16.dp),
            )

            HorizontalDivider(
                color = colorScheme.outlineVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 12.dp),
            )

            Column(
                modifier = Modifier.padding(vertical = 12.dp),
            ) {
                TipRow(
                    example = StringUtils.formatNumbering(
                        stringResource(R.string.search_tip_hadith_number_query),
                        displayLangCode,
                    ),
                    description = stringResource(R.string.search_tip_hadith_number),
                    targetTab = SearchResultTab.Hadiths,
                    onClick = onSelectTip,
                )
                TipRow(
                    example = StringUtils.formatNumbering(
                        stringResource(R.string.search_tip_book_number_query),
                        displayLangCode,
                    ),
                    description = stringResource(R.string.search_tip_book_number),
                    targetTab = SearchResultTab.Books,
                    onClick = onSelectTip,
                )
                TipRow(
                    example = StringUtils.formatNumbering(
                        stringResource(R.string.search_tip_book_hadith_query),
                        displayLangCode,
                    ),
                    description = stringResource(R.string.search_tip_book_hadith),
                    targetTab = SearchResultTab.Hadiths,
                    onClick = onSelectTip,
                )
                TipRow(
                    example = stringResource(R.string.search_tip_translation_query),
                    description = stringResource(R.string.search_tip_translation),
                    targetTab = SearchResultTab.Hadiths,
                    onClick = onSelectTip,
                )
                TipRow(
                    example = stringResource(R.string.search_tip_arabic_query),
                    description = stringResource(R.string.search_tip_arabic),
                    targetTab = SearchResultTab.Hadiths,
                    onClick = onSelectTip,
                )
                TipRow(
                    example = stringResource(R.string.search_tip_scholar_query),
                    description = stringResource(R.string.search_tip_scholar),
                    targetTab = SearchResultTab.Scholars,
                    onClick = onSelectTip,
                )
            }
        }
    }
}

@Composable
private fun TipRow(
    example: String,
    description: String,
    targetTab: SearchResultTab,
    onClick: (query: String, tab: SearchResultTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(example, targetTab) }
            .padding(vertical = 7.dp, horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.widthIn(min = 84.dp),
        ) {
            Text(
                text = example,
                color = colorScheme.primary,
                style = typography.labelMedium,
                modifier = Modifier
                    .background(colorScheme.background, shapes.small)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        Text(
            text = description,
            style = typography.bodyMedium,
            color = colorScheme.onBackground.alpha(0.75f),
            modifier = Modifier.weight(1f),
        )
    }
}
