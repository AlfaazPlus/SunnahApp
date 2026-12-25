package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.reader.ActionsProvider
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.search.HadithSearchResult
import com.alfaazplus.sunnah.ui.screens.NumberingCard
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import com.alfaazplus.sunnah.ui.viewModels.SearchViewModel

@Composable
fun QuickHadithSearchResult(
    title: AnnotatedString,
    description: @Composable ColumnScope.() -> Unit,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = CardDefaults.outlinedCardBorder(),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.bolt),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                description()
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
fun SearchResultCount(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .padding(end = 8.dp)
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outline)
        )

        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
        )

        Box(
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outline)
        )
    }
}


@Composable
private fun HadithSearchItem(
    item: HadithSearchResult,
    onNavigate: () -> Unit,
) {
    var isMenuOpen by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = CardDefaults.outlinedCardBorder(),
        onClick = onNavigate,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberingCard(numbering = item.numbering)
                Box(modifier = Modifier.weight(1f)) {}
                IconButton(
                    modifier = Modifier
                        .padding(0.dp)
                        .size(32.dp),
                    onClick = {
                        isMenuOpen = true
                    },
                ) {
                    Icon(
                        modifier = Modifier.padding(6.dp),
                        painter = painterResource(R.drawable.ic_ellipsis_vertical),
                        contentDescription = stringResource(R.string.hadith_options),
                    )
                }
            }

            Text(text = item.snippetText)
        }
    }

    HadithSearchItemMenu(
        item = item,
        isOpen = isMenuOpen,
        onClose = {
            isMenuOpen = false
        },
    )
}

@Composable
fun HadithSearchResults(vm: SearchViewModel, hadithListState: LazyListState) {
    val navController = LocalNavHostController.current
    val hadithSearchResults = vm.hadithsSearchResults.collectAsLazyPagingItems()
    val quickSearchResults by vm.quickHadithResults.collectAsState()
    val displayLangCode = ReaderPreferences.observeHadithTranslation()
    val isLoading = hadithSearchResults.loadState.refresh is LoadState.Loading


    if (isLoading) {
        Loader(fill = true)
        return
    }


    if (hadithSearchResults.itemCount == 0 && quickSearchResults.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp), contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.no_results_found),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        return
    }


    ActionsProvider {
        val hadithActions = LocalHadithActions.current

        LazyColumn(
            state = hadithListState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
        ) {
            if (quickSearchResults.isNotEmpty()) {
                item(key = "quick-results") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        quickSearchResults.forEach { item ->
                            QuickHadithSearchResult(
                                title = ReaderItemsBuilder.buildNumbering(
                                    item.collectionName,
                                    item.hadithNumber,
                                    displayLangCode,
                                ),
                                description = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_book),
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.bookNumberTitle,
                                                item.bookNumber ?: "",
                                                item.bookTitle?.stripHtml().orEmpty(),
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                            ) {
                                hadithActions.onQuickReferenceRequest(item.hadithId)
                            }
                        }
                    }
                }
            }

            item {
                SearchResultCount(
                    text = pluralStringResource(
                        R.plurals.results_found,
                        hadithSearchResults.itemCount,
                        hadithSearchResults.itemCount,
                    ),
                )
            }

            items(
                hadithSearchResults.itemCount,
                key = { index ->
                    val item = hadithSearchResults[index]
                    "${item?.hadithId}-$index"
                },
            ) { index ->
                val item = hadithSearchResults[index]
                if (item != null) {
                    HadithSearchItem(item) {
                        navController.navigate(
                            Routes.READER.args(item.bookId, item.hadithId),
                        )
                    }
                }
            }
        }
    }
}
