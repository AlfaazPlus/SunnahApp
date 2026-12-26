package com.alfaazplus.sunnah.ui.components.reader

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.screens.LocalReaderScaffoldController
import com.alfaazplus.sunnah.ui.utils.reader.ReaderPreparedData
import com.alfaazplus.sunnah.ui.viewModels.ReaderViewModel
import kotlinx.coroutines.flow.distinctUntilChanged


@Composable
fun HorizontalReader(
    readerVm: ReaderViewModel,
    preparedData: ReaderPreparedData,
    topContentPadding: Dp,
) {
    val scaffoldController = LocalReaderScaffoldController.current
    val readerItems = preparedData.items
    val scrollRequest by readerVm.scrollRequest.collectAsStateWithLifecycle()

    val pagerState = rememberPagerState(
        initialPage = resolveInitialReaderIndex(readerVm, readerItems),
        pageCount = { readerItems.size },
    )

    DisposableEffect(pagerState) {
        scaffoldController.bottomBar = {
            HorizontalReaderBottomBar(readerVm)
        }

        onDispose {
            scaffoldController.bottomBar = null
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow {
            if (pagerState.isScrollInProgress) return@snapshotFlow null

            val settled = pagerState.settledPage
            pagerState.layoutInfo.visiblePagesInfo
                .firstOrNull { it.index == settled }
                ?.let { ReaderLayoutItem.hadithIdFromKey(it.key) }
        }
            .distinctUntilChanged()
            .collect { hadithId ->
                if (hadithId != null) {
                    readerVm.updateLastKnownHadithId(hadithId)
                }
            }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                readerVm.loadPreviousItemsIfNeeded(page)
                readerVm.loadMoreItemsIfNeeded(page)
            }
    }

    ReaderScrollRequestEffect(
        readerVm = readerVm,
        preparedData = preparedData,
        scrollRequest = scrollRequest,
        onScrollToIndex = { idx ->
            if (pagerState.currentPage != idx) {
                pagerState.scrollToPage(idx)
            }
        },
    )

    val context = LocalContext.current
    val beyondViewportPageCount = remember(context) {
        DeviceProfile.of(context).readerBeyondViewportPages
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = beyondViewportPageCount,
        key = { page -> readerItems[page].key },
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
    ) { page ->
        when (val item = readerItems[page]) {
            is ReaderLayoutItem.HadithUI -> {
                HadithItemView(
                    hadithUi = item,
                    isVertical = false,
                    topContentPadding = topContentPadding,
                )
            }
        }
    }
}
