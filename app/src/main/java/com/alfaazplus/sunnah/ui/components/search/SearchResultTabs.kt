package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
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
    selectedTab: SearchResultTab = SearchResultTab.Hadiths,
    onTabSelected: (SearchResultTab) -> Unit,
    renderTabContent: @Composable (tab: SearchResultTab) -> Unit,
) {
    val tabs = mapOf(
        SearchResultTab.Hadiths to R.string.hadiths,
        SearchResultTab.Explanations to R.string.explanations,
        SearchResultTab.Books to R.string.books,
        SearchResultTab.Scholars to R.string.scholars,
    )

    SecondaryScrollableTabRow(
        selectedTabIndex = tabs.keys.indexOf(selectedTab),
        containerColor = colorScheme.surfaceContainer,
        edgePadding = 0.dp,
    ) {
        tabs.forEach { [tab, title] ->
            Tab(
                text = { Text(stringResource(title)) },
                selected = selectedTab == tab,
                onClick = {
                    onTabSelected(tab)
                },
                selectedContentColor = colorScheme.primary,
                unselectedContentColor = colorScheme.onSurface,
            )
        }
    }

    renderTabContent(selectedTab)
}
