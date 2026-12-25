package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.explore.ExplanationSummaryCard
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.viewModels.SearchViewModel

@Composable
fun ExplanationSearchResults(
    vm: SearchViewModel,
    listState: LazyListState,
) {
    val navController = LocalNavHostController.current
    val results = vm.explanationsSearchResults.collectAsLazyPagingItems()
    val preferredLang = ReaderPreferences.observeHadithTranslation()
    val fontRevision = LanguageFontRegistry.fontRevision
    val isSerif = ReaderPreferences.observeIsSerifFontStyle()
    val isLoading = results.loadState.refresh is LoadState.Loading
    val refreshError = (results.loadState.refresh as? LoadState.Error)?.error

    if (isLoading) {
        Loader(fill = true)
        return
    }

    if (refreshError != null && results.itemCount == 0) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = refreshError.localizedMessage ?: stringResource(R.string.no_explanations_found),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
        }
        return
    }

    if (results.itemCount == 0) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.no_explanations_found),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
    ) {
        item(key = "count") {
            SearchResultCount(
                text = pluralStringResource(
                    R.plurals.results_found,
                    results.itemCount,
                    results.itemCount,
                ),
            )
        }

        items(
            count = results.itemCount,
            key = { index ->
                val item = results[index]
                "${item?.summary?.id ?: "placeholder"}-$index"
            },
        ) { index ->
            val item = results[index]
            if (item != null) {
                ExplanationSummaryCard(
                    item = item.summary,
                    preferredLang = preferredLang,
                    snippet = item.snippet,
                    highlightedTitle = item.highlightedTitle,
                    containerColor = MaterialTheme.colorScheme.surface,
                    fontRevision = fontRevision,
                    isSerif = isSerif,
                    onClick = {
                        navController.safeNavigate(
                            Routes.EXPLANATION_DETAIL.arg(item.summary.id),
                        )
                    },
                )
            }
        }
    }
}
