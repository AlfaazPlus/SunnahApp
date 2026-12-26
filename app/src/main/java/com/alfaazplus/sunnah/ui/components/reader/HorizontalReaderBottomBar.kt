package com.alfaazplus.sunnah.ui.components.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.viewModels.ReaderViewModel


private sealed interface ReaderNavTarget {
    data class Hadith(val hadithId: Int, val label: String) : ReaderNavTarget
    data class Book(val bookId: Int) : ReaderNavTarget
}

@Composable
fun HorizontalReaderBottomBar(readerVm: ReaderViewModel) {
    val currentBookId by readerVm.activeBookId.collectAsStateWithLifecycle()
    val currentHadithId by readerVm.activeHadithId.collectAsStateWithLifecycle()
    val items by readerVm.hadithNavigationItems.collectAsStateWithLifecycle()
    val books by readerVm.books.collectAsStateWithLifecycle()

    val currentIndex = remember(currentHadithId, items) {
        items.indexOfFirst { it.hadithId == currentHadithId }
    }

    val previousTarget = remember(currentIndex, items, currentBookId, books) {
        when {
            currentIndex < 0 -> null
            currentIndex > 0 -> {
                val item = items[currentIndex - 1]
                ReaderNavTarget.Hadith(item.hadithId, item.visibleNumbering)
            }

            else -> getPreviousBook(books, currentBookId)?.let { ReaderNavTarget.Book(it.book.id) }
        }
    }
    val nextTarget = remember(currentIndex, items, currentBookId, books) {
        when {
            currentIndex < 0 -> null
            currentIndex < items.lastIndex -> {
                val item = items[currentIndex + 1]
                ReaderNavTarget.Hadith(item.hadithId, item.visibleNumbering)
            }

            else -> getNextBook(books, currentBookId)?.let { ReaderNavTarget.Book(it.book.id) }
        }
    }

    Surface(
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            HorizontalDivider(
                color = colorScheme.outline.alpha(0.2f)
            )

            BottomAppBar(
                containerColor = colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                contentPadding = PaddingValues(0.dp),
            ) {
                NavigationButton(
                    target = previousTarget,
                    modifier = Modifier.weight(1f),
                    isPrevious = true,
                ) {
                    when (previousTarget) {
                        is ReaderNavTarget.Hadith -> readerVm.requestHadithNavigation(previousTarget.hadithId)
                        is ReaderNavTarget.Book -> readerVm.openPreviousBook(previousTarget.bookId)
                        null -> Unit
                    }
                }

                NavigationButton(
                    target = nextTarget,
                    modifier = Modifier.weight(1f),
                    isPrevious = false,
                ) {
                    when (nextTarget) {
                        is ReaderNavTarget.Hadith -> readerVm.requestHadithNavigation(nextTarget.hadithId)
                        is ReaderNavTarget.Book -> readerVm.initReader(nextTarget.bookId)
                        null -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationButton(
    target: ReaderNavTarget?,
    modifier: Modifier = Modifier,
    isPrevious: Boolean,
    onClick: () -> Unit,
) {
    val bgColor = colorScheme.background
    val txtColor = colorScheme.onBackground

    Card(
        modifier = modifier
            .heightIn(min = 50.dp)
            .padding(horizontal = 10.dp)
            .alpha(if (target != null) 1f else 0.5f),
        colors = CardDefaults.cardColors(
            containerColor = bgColor,
            contentColor = txtColor,
        ),
        shape = MaterialTheme.shapes.small,
        enabled = target != null,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isPrevious) {
                ReaderNavigationButtonIcon(
                    icon = R.drawable.ic_arrow_left,
                    label = null,
                )
            }

            if (target is ReaderNavTarget.Book) {
                Text(
                    text = if (isPrevious) stringResource(R.string.previousBook)
                    else stringResource(R.string.nextBook),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false),
                )
            } else {
                Text(
                    text = if (isPrevious) stringResource(R.string.previousHadith) else stringResource(
                        R.string.nextHadith
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }

            if (!isPrevious) {
                ReaderNavigationButtonIcon(
                    icon = R.drawable.ic_arrow_right,
                    label = null,
                )
            }
        }
    }
}
