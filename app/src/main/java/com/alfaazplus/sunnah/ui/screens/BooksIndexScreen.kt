package com.alfaazplus.sunnah.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.SearchTextField
import com.alfaazplus.sunnah.ui.components.hadith.CollectionIcon
import com.alfaazplus.sunnah.ui.components.reader.dialogs.AboutCollectionSheet
import com.alfaazplus.sunnah.ui.components.reader.dialogs.BookItemCard
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.theme.type
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils.metadataLangCodes
import com.alfaazplus.sunnah.ui.utils.text.textStyle
import com.alfaazplus.sunnah.ui.viewModels.BookListViewModel

private const val BOOK_SEARCH_GRID_KEY = "book_search"

private val AppBarHeight = 72.dp

@Composable
fun BooksIndexScreen(collectionId: Int) {
    val navigator = LocalNavigator.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val gridState = rememberLazyGridState()
    val topChromeThresholdPx = with(LocalDensity.current) {
        AppBarHeight.roundToPx()
    }

    val showTopSearch by remember(topChromeThresholdPx) {
        derivedStateOf {
            val searchItem = gridState.layoutInfo.visibleItemsInfo.find { it.key == BOOK_SEARCH_GRID_KEY }

            if (searchItem != null) {
                searchItem.offset.y < topChromeThresholdPx
            } else {
                gridState.firstVisibleItemIndex > 1
            }
        }
    }

    Box(
        modifier = Modifier.background(colorScheme.background),
    ) {
        ScreenContent(
            collectionId = collectionId,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            gridState = gridState,
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .shadow(if (showTopSearch) 4.dp else 0.dp)
                .background(
                    if (showTopSearch) colorScheme.surfaceContainer else Color.Transparent,
                )
                .statusBarsPadding()
                .height(AppBarHeight)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconButton(
                onClick = { navigator.popBack() },
                modifier = Modifier
                    .background(colorScheme.surfaceVariant, CircleShape)
                    .size(38.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_left),
                    contentDescription = stringResource(R.string.goBack),
                    tint = colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = showTopSearch,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.weight(1f),
            ) {
                SearchTextField(
                    placeholder = stringResource(R.string.search_book),
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                )
            }
        }
    }
}

@Composable
private fun ScreenContent(
    collectionId: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    gridState: LazyGridState,
    vm: BookListViewModel = hiltViewModel(),
) {
    val navigator = LocalNavigator.current

    LaunchedEffect(collectionId) {
        vm.setCollectionId(collectionId)
    }

    val books = vm.books
    val cwt = vm.cwt
    val translationLangCode = ReaderPreferences.observeHadithTranslation()

    val totalBooks = books.size
    val totalHadiths = books.sumOf { it.hadithCount ?: 0 }

    val filteredBooks = remember(searchQuery, books) {
        if (searchQuery.isBlank()) books
        else {
            books.filter { bwt ->
                val searchString = buildString {
                    bwt.book.number?.let { append(it) }
                    bwt.translations.forEach { translation ->
                        translation.title?.let { append(it) }
                        translation.intro?.let { append(it) }
                        translation.notes?.let { append(it) }
                        translation.preamble?.let { append(it) }
                    }
                }

                searchString.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    BoxWithConstraints {
        val columnCount = maxOf(1, (maxWidth / 300.dp).toInt())

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columnCount),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 128.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colorScheme.surfaceContainer)
                        .statusBarsPadding()
                        .bottomBorder()
                        .padding(25.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        cwt?.collection?.key?.let { key ->
                            CollectionIcon(
                                collectionId = key,
                                height = 70.dp,
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        metadataLangCodes(translationLangCode).forEach { langCode ->
                            cwt
                                ?.getTitle(langCode)
                                ?.let {
                                    Text(
                                        text = it,
                                        style = textStyle(
                                            langCode = langCode,
                                            fontSize = typography.titleMedium.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                        }

                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = "${stringResource(R.string.totalBooks, totalBooks)} • ${
                                stringResource(
                                    R.string.totalHadiths, totalHadiths
                                )
                            }",
                            style = type.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )

                        if (cwt != null) {
                            AboutCollectionSheet(cwt)
                        }
                    }
                }
            }

            item(key = BOOK_SEARCH_GRID_KEY, span = { GridItemSpan(maxLineSpan) }) {
                SearchTextField(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp),
                    placeholder = stringResource(R.string.search_book),
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                )
            }

            items(
                count = filteredBooks.size,
                key = { index ->
                    val bwi = filteredBooks[index]
                    bwi.book.id
                },
            ) { index ->
                val bwt = filteredBooks[index]
                val leftPad = if (index % columnCount == 0) 16 else 0
                val rightPad = if (index % columnCount == columnCount - 1) 16 else 0

                BookItemCard(
                    translationLangCode = translationLangCode,
                    modifier = Modifier
                        .padding(top = if (index == 0) 6.dp else 0.dp)
                        .padding(start = leftPad.dp, end = rightPad.dp),
                    bwt = bwt,
                ) {
                    navigator.navigate(AppRoute.Reader(bwt.book.id))
                }
            }
        }
    }
}

@Composable
fun BookMetaInfoCard(
    text: String,
) {
    Box(
        modifier = Modifier
            .clip(shapes.small)
            .background(colorScheme.background)
            .padding(PaddingValues(horizontal = 8.dp, vertical = 4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = typography.bodyMedium,
        )
    }
}
