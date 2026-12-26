package com.alfaazplus.sunnah.ui.components.reader.dialogs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.dialogs.ModalBottomSheetHost
import com.alfaazplus.sunnah.ui.components.dialogs.SimpleTooltip
import com.alfaazplus.sunnah.ui.components.reader.HadithItemView
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.components.reader.LocalReader
import com.alfaazplus.sunnah.ui.components.reader.ReaderProvider
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.reader.ReaderChangeManager
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import com.alfaazplus.sunnah.ui.viewModels.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class QuickReferenceData(
    val title: String? = null,
    val hadithIds: List<Int>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickReference(
    data: QuickReferenceData?,
    onClose: () -> Unit,
) {
    val isOpen = data != null && data.hadithIds.isNotEmpty()
    var activeData by remember { mutableStateOf(data) }
    if (isOpen) {
        activeData = data
    }

    ModalBottomSheetHost(
        isOpen = isOpen,
        onDismiss = onClose,
    ) { sheetState, onDismissRequest ->
        val currentData = activeData ?: return@ModalBottomSheetHost

        ReaderProvider {
            val reader = LocalReader.current

            ModalBottomSheet(
                onDismissRequest = onDismissRequest,
                sheetState = sheetState,
                scrimColor = colorScheme.scrim.alpha(0.5f),
                containerColor = reader.containerColor,
                contentColor = reader.contentColor,
                dragHandle = null,
                contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
            ) {
                QuickReferenceContent(
                    data = currentData,
                    onClose = onClose,
                )
            }
        }
    }
}

@Composable
private fun QuickReferenceContent(
    data: QuickReferenceData,
    onClose: () -> Unit,
    appVm: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current

    val navigator = LocalNavigator.current
    val hadithActions = LocalHadithActions.current

    val colors by rememberUpdatedState(colorScheme)

    val paging = remember(context) { DeviceProfile.of(context).paging }
    val uniqueIds = remember(data.hadithIds) { data.hadithIds.distinct() }
    val listState = rememberLazyListState()
    val items = remember { mutableStateListOf<ReaderLayoutItem.HadithUI>() }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }

    LaunchedEffect(uniqueIds, hadithActions, colors, paging) {
        ReaderChangeManager
            .changeFlow()
            .collectLatest { config ->
                val params = TextBuilderParams(
                    uiConfig = ComposeUiConfig(
                        context = context,
                        colors = colors,
                    ),
                    hadithActions = hadithActions,
                    translationId = config.selectedTranslationLangCode,
                    arabicSizePercent = config.txtSizePercentArabic,
                    translationSizePercent = config.txtSizePercentTranslation,
                    hadithTextOption = config.hadithTextOption,
                    isSanadEnabled = config.isSanadEnabled,
                    isSerifFontStyle = config.isSerifFontStyle,
                    isJustifyText = config.isJustifyText,
                    hideTashkeel = config.hideTashkeel,
                )

                items.clear()
                isLoading = true
                isLoadingMore = false

                var offset = 0

                while (offset < uniqueIds.size) {
                    val isInitial = items.isEmpty()
                    if (!isInitial) {
                        isLoadingMore = true
                    }

                    val end = (offset + paging.listPageSize).coerceAtMost(uniqueIds.size)
                    val idSlice = uniqueIds.subList(offset, end)
                    val isLastChunk = end >= uniqueIds.size

                    val builtItems = withContext(Dispatchers.IO) {
                        ReaderItemsBuilder.buildQuickReferenceItems(
                            repo = appVm.repo,
                            hadithIds = idSlice,
                            params = params,
                        )
                    }

                    if (builtItems.isNotEmpty()) {
                        val lastIndex = builtItems.lastIndex
                        for (index in builtItems.indices) {
                            val built = builtItems[index]
                            items.add(
                                built.copy(
                                    showDivider = if (isLastChunk) index != lastIndex else true,
                                )
                            )
                        }
                    } else if (isLastChunk && items.isNotEmpty()) {
                        val lastIndex = items.lastIndex
                        items[lastIndex] = items[lastIndex].copy(showDivider = false)
                    }

                    offset = end

                    if (isInitial) {
                        if (items.isNotEmpty() || offset >= uniqueIds.size) {
                            isLoading = false
                        }
                    } else {
                        isLoadingMore = false
                    }

                    if (offset >= uniqueIds.size) break

                    if (items.isNotEmpty()) {
                        snapshotFlow {
                            val layoutInfo = listState.layoutInfo
                            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                            val total = layoutInfo.totalItemsCount
                            total > 0 && lastVisible >= total - paging.listPrefetchDistance
                        }.first { it }
                    }
                }

                isLoading = false
                isLoadingMore = false
            }
    }

    val resolvedTitle = when {
        !data.title.isNullOrEmpty() -> AnnotatedString(data.title)
        uniqueIds.size == 1 && items.isNotEmpty() -> items.first().visibleNumbering
        uniqueIds.size > 1 -> AnnotatedString(
            pluralStringResource(R.plurals.hadith_count, uniqueIds.size, uniqueIds.size)
        )

        else -> AnnotatedString("")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.85f),
    ) {
        QuickReferenceHeader(
            title = resolvedTitle,
            showOpen = items.isNotEmpty() && !isLoading,
            onOpen = {
                val first = items.firstOrNull() ?: return@QuickReferenceHeader

                navigator.navigate(
                    AppRoute.Reader(first.bookId, first.hadithId),
                    singleTop = true,
                )

                onClose()
            },
            onClose = onClose,
        )

        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Loader()
                }
            }

            items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.quick_reference_not_found),
                        style = typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 64.dp),
                ) {
                    items(
                        items = items,
                        key = { item -> item.key },
                    ) { hadithUi ->
                        HadithItemView(
                            hadithUi = hadithUi,
                            isVertical = true,
                        )
                    }

                    if (isLoadingMore) {
                        item(key = "quick-ref-loader") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Loader()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickReferenceHeader(
    title: AnnotatedString,
    showOpen: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
) {
    val iconTint = colorScheme.onSurface.alpha(0.7f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bottomBorder()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SimpleTooltip(
            text = stringResource(R.string.close),
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    painter = painterResource(R.drawable.ic_x),
                    contentDescription = stringResource(R.string.close),
                    tint = colorScheme.onSurface,
                )
            }
        }

        Text(
            text = title,
            style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.primary,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
        )

        if (showOpen) {
            SimpleTooltip(
                text = stringResource(R.string.open_in_reader),
            ) {
                IconButton(onClick = onOpen) {
                    Icon(
                        painter = painterResource(R.drawable.ic_open_external),
                        contentDescription = stringResource(R.string.open_in_reader),
                        tint = iconTint,
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}
