package com.alfaazplus.sunnah.ui.components.reader

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.db.relations.BookWithTranslation
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.utils.reader.ReaderPreparedData
import com.alfaazplus.sunnah.ui.viewModels.HadithScrollRequest
import com.alfaazplus.sunnah.ui.viewModels.ReaderViewModel

internal fun getPreviousBook(
    books: List<BookWithTranslation>,
    currentBookId: Int?,
): BookWithTranslation? {
    val currentIndex = books.indexOfFirst { it.book.id == currentBookId }
    if (currentIndex <= 0) return null

    return books[currentIndex - 1]
}

internal fun getNextBook(
    books: List<BookWithTranslation>,
    currentBookId: Int?,
): BookWithTranslation? {
    val currentIndex = books.indexOfFirst { it.book.id == currentBookId }
    if (currentIndex == -1 || currentIndex >= books.lastIndex) return null

    return books[currentIndex + 1]
}

fun resolveReaderItemIndex(
    items: List<ReaderLayoutItem>,
    hadithId: Int?,
): Int? {
    if (hadithId == null) {
        return 0
    }

    return items
        .indexOfFirst { it is ReaderLayoutItem.HadithUI && it.hadithId == hadithId }
        .takeIf { it >= 0 }
}

internal fun resolveInitialReaderIndex(
    readerVm: ReaderViewModel,
    items: List<ReaderLayoutItem>,
): Int {
    val targetHadithId = readerVm.scrollRequest.value?.hadithId ?: readerVm.activeHadithId.value
    return resolveReaderItemIndex(items, targetHadithId) ?: 0
}

@Composable
internal fun ReaderPrependAnchorEffect(
    preparedData: ReaderPreparedData,
    scrollRequest: HadithScrollRequest?,
    onShift: suspend (Int) -> Unit,
) {
    val readerItems = preparedData.items
    var lastFirstOffset by remember { mutableIntStateOf(preparedData.firstOffset) }
    var lastFirstKey by remember { mutableStateOf(readerItems.firstOrNull()?.key) }

    LaunchedEffect(preparedData.firstOffset, readerItems) {
        val currentFirstOffset = preparedData.firstOffset

        if (currentFirstOffset < lastFirstOffset && scrollRequest == null) {
            val anchorKey = lastFirstKey
            val shift = if (anchorKey != null) {
                readerItems.indexOfFirst { it.key == anchorKey }
            } else {
                -1
            }

            if (shift > 0) {
                onShift(shift)
            }
        }

        lastFirstOffset = currentFirstOffset
        lastFirstKey = readerItems.firstOrNull()?.key
    }
}

@Composable
internal fun ReaderScrollRequestEffect(
    readerVm: ReaderViewModel,
    preparedData: ReaderPreparedData,
    scrollRequest: HadithScrollRequest?,
    onScrollToIndex: suspend (Int) -> Unit,
) {
    val readerItems = preparedData.items

    LaunchedEffect(scrollRequest, readerItems) {
        val request = scrollRequest ?: return@LaunchedEffect

        val idx = readerItems.indexOfFirst { item ->
            item is ReaderLayoutItem.HadithUI && item.hadithId == request.hadithId
        }

        if (idx >= 0) {
            onScrollToIndex(idx)
            readerVm.consumeHadithNavigation(request.requestId)
        } else if (!preparedData.isComplete || preparedData.hasPreviousPage) {
            readerVm.loadPageContainingHadithIfNeeded(request.hadithId)
        }
    }
}

@Composable
internal fun ReaderNavigationButtonIcon(
    @DrawableRes
    icon: Int,
    label: String?,
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = label,
        modifier = Modifier.size(14.dp),
        tint = colorScheme.onSurface,
    )
}
