package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.v2.IdCodes
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.screens.BookMetaInfoCard
import com.alfaazplus.sunnah.ui.screens.NumberingCard
import com.alfaazplus.sunnah.ui.search.BooksSearchResult
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils.metadataLangCodes
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import com.alfaazplus.sunnah.ui.utils.text.textStyle
import com.alfaazplus.sunnah.ui.utils.text.toAnnotatedString
import com.alfaazplus.sunnah.ui.viewModels.SearchViewModel

@Composable
private fun BookSearchItem(
    item: BooksSearchResult,
    onNavigate: () -> Unit,
) {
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val langStr = IdCodes.langString(item.langCode)
            NumberingCard(
                numbering = ReaderItemsBuilder.buildNumbering(
                    item.collectionName,
                    item.book.number,
                    langStr,
                ),
            )

            metadataLangCodes(langStr).forEach { langCode ->
                val title = when (langCode) {
                    "ar" -> item.titleAr
                    else -> item.title
                }
                title?.let {
                    Text(
                        text = it.toAnnotatedString(),
                        style = textStyle(
                            langCode = langCode,
                            fontSize = typography.titleSmall.fontSize,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }

            BookMetaInfoCard(stringResource(R.string.totalHadiths, item.hadithCount))
        }
    }
}

@Composable
fun BookSearchResults(vm: SearchViewModel, listState: LazyListState) {
    val navigator = LocalNavigator.current
    val booksSearchResults = vm.booksSearchResults.collectAsLazyPagingItems()
    val quickSearchResults by vm.quickBookResults.collectAsState()
    val isLoading = booksSearchResults.loadState.refresh is LoadState.Loading


    if (isLoading) {
        Loader(fill = true)
        return
    }


    if (booksSearchResults.itemCount == 0 && quickSearchResults.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp), contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.no_results_found),
                style = typography.headlineSmall,
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 100.dp),
    ) {
        items(
            count = quickSearchResults.size,
            key = { index ->
                val item = quickSearchResults[index]
                "${item.bookId}-${item.collectionId}-quick"
            },
        ) { index ->
            val item = quickSearchResults[index]
            QuickHadithSearchResult(
                title = buildAnnotatedString {
                    append("${item.bookNumber}. ${item.bookTitle?.stripHtml().orEmpty()}")
                },
                description = {
                    Text(
                        text = item.collectionName,
                        style = typography.labelMedium,
                        fontWeight = FontWeight.Normal,
                    )
                },
            ) {
                vm.commitSearchQuery()
                navigator.navigate(AppRoute.Reader(item.bookId))
            }
        }

        item {
            SearchResultCount(
                text = pluralStringResource(
                    R.plurals.results_found,
                    booksSearchResults.itemCount,
                    booksSearchResults.itemCount,
                ),
            )
        }

        items(
            booksSearchResults.itemCount,
            key = { index ->
                val item = booksSearchResults[index]
                "${item?.book?.id}-${item?.book?.collectionId}-$index"
            },
        ) { index ->
            val item = booksSearchResults[index]
            if (item != null) {
                BookSearchItem(item) {
                    vm.commitSearchQuery()
                    navigator.navigate(AppRoute.Reader(item.book.id))
                }
            }
        }
    }
}
