package com.alfaazplus.sunnah.ui.components.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.SearchTextField
import com.alfaazplus.sunnah.ui.components.reader.dialogs.BookItemCard
import com.alfaazplus.sunnah.ui.utils.extension.verticalFadingEdge
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.viewModels.ReaderViewModel


private enum class NavTab {
    Books,
    Hadiths
}

@Composable
fun ReaderNavigator(
    readerVm: ReaderViewModel,
    isInModal: Boolean,
    onClose: () -> Unit,
) {
    val tabs = NavTab.entries

    var selectedTabIndex by readerVm.selectedNavigationTabIndex

    if (selectedTabIndex >= tabs.size) {
        selectedTabIndex = 0
    }

    val selectedTab = tabs[selectedTabIndex]

    fun navigateBook(bookId: Int) {
        readerVm.initReader(bookId)
        onClose()
    }

    fun navigateHadith(bookId: Int, hadithId: Int) {
        if (readerVm.activeBookId.value == bookId) {
            readerVm.requestHadithNavigation(hadithId)
        } else {
            readerVm.initReader(bookId, hadithId)
        }

        onClose()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(if (isInModal) 0.9f else 1f)
            .then(if (!isInModal) Modifier.background(colorScheme.surfaceContainer) else Modifier)
    ) {
        SecondaryTabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = colorScheme.surface,
        ) {
            tabs.forEachIndexed { index, tab ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Text(
                            when (tab) {
                                NavTab.Books -> stringResource(R.string.books)
                                NavTab.Hadiths -> stringResource(R.string.hadiths)
                            }, style = typography.labelLarge
                        )
                    },
                )
            }
        }

        when (selectedTab) {
            NavTab.Books -> BookList(
                readerVm = readerVm,
                onBookSelected = ::navigateBook,
            )

            NavTab.Hadiths -> HadithList(
                readerVm = readerVm,
                onHadithSelected = ::navigateHadith,
            )
        }
    }
}

@Composable
private fun BookList(
    readerVm: ReaderViewModel,
    onBookSelected: (Int) -> Unit,
) {
    val translationLangCode = ReaderPreferences.observeHadithTranslation()
    val books by readerVm.books.collectAsStateWithLifecycle()
    val currentBookId by readerVm.activeBookId.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }

    val filteredBooks = remember(searchQuery, books) {
        if (searchQuery.isBlank()) books
        else {
            books.filter { bwt ->
                bwt.book.number?.contains(searchQuery, ignoreCase = true) == true ||
                    bwt.translations.any { translation ->
                        translation.title?.contains(searchQuery, ignoreCase = true) == true ||
                            translation.intro?.contains(searchQuery, ignoreCase = true) == true ||
                            translation.notes?.contains(searchQuery, ignoreCase = true) == true ||
                            translation.preamble?.contains(searchQuery, ignoreCase = true) == true
                    }
            }
        }
    }

    val activeIndex = remember(filteredBooks, currentBookId) {
        filteredBooks
            .indexOfFirst { it.book.id == currentBookId }
            .fastCoerceAtLeast(0)
    }

    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = activeIndex,
        initialFirstVisibleItemScrollOffset = -100,
    )

    LaunchedEffect(currentBookId, books) {
        if (searchQuery.isBlank()) {
            val idx = books
                .indexOfFirst { it.book.id == currentBookId }
                .fastCoerceAtLeast(0)
            gridState.scrollToItem(idx, -100)
        }
    }


    Column {
        SearchTextField(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = stringResource(R.string.search_book),
        )

        BoxWithConstraints(
            Modifier.verticalFadingEdge(gridState)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (maxWidth < 800.dp) 1 else 2),
                modifier = Modifier.fillMaxWidth(),
                state = gridState,
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 16.dp, bottom = 64.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filteredBooks.size, key = { index -> filteredBooks[index].book.id }) {
                    BookItemCard(
                        translationLangCode = translationLangCode,
                        bwt = filteredBooks[it],
                        isCurrent = filteredBooks[it].book.id == currentBookId,
                    ) {
                        onBookSelected(filteredBooks[it].book.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun HadithList(
    readerVm: ReaderViewModel,
    onHadithSelected: (bookId: Int, hadithId: Int) -> Unit,
) {
    val navigationItems by readerVm.hadithNavigationItems.collectAsStateWithLifecycle()

    val currentHadithId by readerVm.activeHadithId.collectAsStateWithLifecycle()

    if (navigationItems.isEmpty()) {
        return Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.selectABook))
        }
    }

    var searchQuery by remember { mutableStateOf("") }

    val filteredItems = remember(searchQuery, navigationItems) {
        if (searchQuery.isBlank()) navigationItems
        else {
            navigationItems.filter { item ->
                item.visibleNumbering.contains(searchQuery, ignoreCase = true) ||
                    item.number?.contains(searchQuery, ignoreCase = true) == true
            }
        }
    }

    val activeIndex = remember(filteredItems, currentHadithId) {
        filteredItems
            .indexOfFirst { it.hadithId == currentHadithId }
            .fastCoerceAtLeast(0)
    }

    val hadithGridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = activeIndex,
        initialFirstVisibleItemScrollOffset = -100,
    )

    LaunchedEffect(currentHadithId, navigationItems) {
        if (searchQuery.isBlank()) {
            val idx = navigationItems
                .indexOfFirst { it.hadithId == currentHadithId }
                .fastCoerceAtLeast(0)
            hadithGridState.scrollToItem(idx, -100)
        }
    }


    Column {
        SearchTextField(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = stringResource(R.string.search_hadith),
        )

        BoxWithConstraints(
            Modifier.verticalFadingEdge(hadithGridState)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (maxWidth < 800.dp) 2 else 3),
                state = hadithGridState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 64.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    count = filteredItems.size,
                    key = { index -> filteredItems[index].hadithId },
                ) { index ->
                    val item = filteredItems[index]
                    val isCurrent = item.hadithId == currentHadithId

                    Surface(
                        onClick = { onHadithSelected(item.bookId, item.hadithId) },
                        shape = RoundedCornerShape(8.dp),
                        color = colorScheme.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isCurrent) colorScheme.primary else colorScheme.outlineVariant.copy(
                                alpha = 0.4f
                            ),
                        ),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                        ) {
                            Text(
                                text = item.visibleNumbering,
                                style = typography.labelMedium,
                                color = colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
