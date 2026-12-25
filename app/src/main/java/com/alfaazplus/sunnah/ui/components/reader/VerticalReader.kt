package com.alfaazplus.sunnah.ui.components.reader

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.utils.reader.ReaderPreparedData
import com.alfaazplus.sunnah.ui.viewModels.ReaderViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun VerticalReader(
    readerVm: ReaderViewModel,
    preparedData: ReaderPreparedData,
    topContentPadding: Dp,
) {
    val coroutineScope = rememberCoroutineScope()
    val readerItems = preparedData.items
    val scrollRequest by readerVm.scrollRequest.collectAsStateWithLifecycle()

    val initialIndex = remember {
        resolveInitialReaderIndex(readerVm, readerItems)
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialIndex,
    )

    ReaderPrependAnchorEffect(
        preparedData = preparedData,
        scrollRequest = scrollRequest,
        onShift = { shift ->
            listState.scrollToItem(
                listState.firstVisibleItemIndex + shift,
                listState.firstVisibleItemScrollOffset,
            )
        },
    )

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { firstVisible ->
                readerVm.updateLastKnownHadith(firstVisible)
                readerVm.loadPreviousItemsIfNeeded(firstVisible)
            }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { readerVm.loadMoreItemsIfNeeded(it) }
    }

    ReaderScrollRequestEffect(
        readerVm = readerVm,
        preparedData = preparedData,
        scrollRequest = scrollRequest,
        onScrollToIndex = { idx ->
            if (listState.firstVisibleItemIndex != idx || listState.firstVisibleItemScrollOffset != 0) {
                listState.scrollToItem(idx)
            }
        },
    )

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = topContentPadding, bottom = 120.dp),
        state = listState,
    ) {
        items(
            items = readerItems,
            key = { it.key },
            contentType = { "hadith" },
        ) { item ->
            when (item) {
                is ReaderLayoutItem.HadithUI -> {
                    HadithItemView(
                        hadithUi = item,
                        isVertical = true,
                    )
                }
            }
        }

        if (preparedData.isComplete) {
            item(key = "reader-footer", contentType = "footer") {
                VerticalReaderFooter(
                    readerVm,
                    onTopClick = {
                        val firstHadithId = readerVm.hadithNavigationItems.value.firstOrNull()?.hadithId
                        if (preparedData.hasPreviousPage && firstHadithId != null) {
                            readerVm.requestHadithNavigation(firstHadithId)
                        } else {
                            coroutineScope.launch {
                                listState.scrollToItem(0)
                            }
                        }
                    },
                )
            }
        }
    }
}
