package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R

enum class SearchResultTab(val type: Int) {
    Hadiths(0),
    Books(1),
    Scholars(2),
    Explanations(3);

    companion object {
        fun fromType(type: Int): SearchResultTab {
            return entries.firstOrNull { it.type == type } ?: Hadiths
        }
    }
}

val SearchResultTabSaver: Saver<SearchResultTab, Any> = listSaver(
    save = { listOf(it.type) },
    restore = { SearchResultTab.fromType(it[0]) },
)

@Composable
fun SearchResultTabs(
    initialTab: SearchResultTab = SearchResultTab.Hadiths,
    renderTabContent: @Composable (tab: SearchResultTab) -> Unit,
) {
    val currentTab = rememberSaveable(stateSaver = SearchResultTabSaver) { mutableStateOf(initialTab) }

    val tabs = mapOf(
        SearchResultTab.Hadiths to R.string.hadiths,
        SearchResultTab.Books to R.string.books,
        SearchResultTab.Scholars to R.string.scholars,
        SearchResultTab.Explanations to R.string.explanations,
    )

    SecondaryScrollableTabRow(
        selectedTabIndex = tabs.keys.indexOf(currentTab.value),
        containerColor = colorScheme.surfaceContainer,
        edgePadding = 0.dp,
    ) {
        tabs.forEach { [tab, title] ->
            Tab(
                text = { Text(stringResource(title)) },
                selected = currentTab.value == tab,
                onClick = {
                    currentTab.value = tab
                },
                selectedContentColor = colorScheme.primary,
                unselectedContentColor = colorScheme.onSurface,
            )
        }
    }

    renderTabContent(currentTab.value)
}
