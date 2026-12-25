package com.alfaazplus.sunnah.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.scholars.Scholar
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.dialogs.SimpleTooltip
import com.alfaazplus.sunnah.ui.components.reader.ActionsProvider
import com.alfaazplus.sunnah.ui.components.reader.HadithGradeIconButton
import com.alfaazplus.sunnah.ui.components.reader.HadithNumberReferenceCard
import com.alfaazplus.sunnah.ui.components.reader.HadithText
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.components.reader.dialogs.NarratorsChainList
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.extension.verticalFadingEdge
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.reader.ReaderChangeManager
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import com.alfaazplus.sunnah.ui.viewModels.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RelatedHadithsData(
    val target: ReaderLayoutItem.HadithUI?,
    val related: List<ReaderLayoutItem.HadithUI>,
    val narrators: List<Scholar>,
)

private val HeaderMaxHeight = 156.dp

@Composable
fun RelatedHadithsScreen(
    hadithId: String,
    appVm: AppViewModel = hiltViewModel(),
) {
    ActionsProvider {
        RelatedHadithsContent(
            hadithId,
            appVm
        )
    }
}

@Composable
private fun RelatedHadithsContent(
    hadithId: String,
    appVm: AppViewModel,
) {
    val context = LocalContext.current
    val colors = colorScheme
    val hadithActions = LocalHadithActions.current
    val readerConfig by ReaderChangeManager
        .changeFlow()
        .collectAsStateWithLifecycle(initialValue = null)

    val textBuilderParams = remember(
        readerConfig,
        colors,
        context
    ) {
        readerConfig?.let { config ->
            TextBuilderParams(
                translationId = config.selectedTranslationLangCode,
                uiConfig = ComposeUiConfig(
                    context,
                    colors
                ),
                hadithActions = hadithActions,
                hadithTextOption = config.hadithTextOption,
                isSanadEnabled = config.isSanadEnabled,
                arabicSizePercent = config.txtSizePercentArabic,
                translationSizePercent = config.txtSizePercentTranslation,
                isSerifFontStyle = config.isSerifFontStyle,
                isJustifyText = config.isJustifyText,
                hideTashkeel = config.hideTashkeel,
            )
        }
    }

    val pagerState = rememberPagerState(pageCount = { 2 })
    val selectedTab = pagerState.currentPage
    val coroutineScope = rememberCoroutineScope()
    val relatedListState = rememberLazyListState()
    val narratorsListState = rememberLazyListState()

    val data by produceState<RelatedHadithsData?>(
        null,
        hadithId,
        textBuilderParams,
        appVm,
    ) {
        val params = textBuilderParams ?: return@produceState
        value = withContext(Dispatchers.IO) {
            val parsedHadithId = hadithId.toIntOrNull() ?: return@withContext null
            val relatedIds = appVm.repo.dao.getRelatedHadithIds(parsedHadithId)
            val ids = buildList(relatedIds.size + 1) {
                add(parsedHadithId)
                relatedIds.filterTo(this) { it != parsedHadithId }
            }
            val items = ReaderItemsBuilder.buildQuickReferenceItems(
                appVm.repo,
                ids,
                params
            )
            val itemsById = items.associateBy { it.hadithId }
            val narrators = appVm.repo.getNarratorsOfHadith(parsedHadithId)
            RelatedHadithsData(
                target = itemsById[parsedHadithId],
                related = ids
                    .drop(1)
                    .mapNotNull(itemsById::get),
                narrators = narrators,
            )
        }
    }

    val headerCollapseOffsetPx = remember(hadithId) { mutableFloatStateOf(0f) }
    val collapseRangePx = with(LocalDensity.current) {
        HeaderMaxHeight.toPx()
    }
    val headerScrollConnection = remember(
        collapseRangePx,
        headerCollapseOffsetPx
    ) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f) return Offset.Zero

                val previousOffset = headerCollapseOffsetPx.floatValue
                headerCollapseOffsetPx.floatValue = (previousOffset - available.y).coerceIn(
                    0f,
                    collapseRangePx
                )
                return Offset(
                    0f,
                    previousOffset - headerCollapseOffsetPx.floatValue
                )
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y <= 0f) return Offset.Zero

                val previousOffset = headerCollapseOffsetPx.floatValue
                headerCollapseOffsetPx.floatValue = (previousOffset - available.y).coerceAtLeast(0f)
                return Offset(
                    0f,
                    previousOffset - headerCollapseOffsetPx.floatValue
                )
            }
        }
    }

    Scaffold(
        containerColor = colorScheme.background,
        topBar = {
            AppBar(
                titleContent = {
                    data?.target?.visibleNumbering?.let {
                        Text(
                            it,
                            style = typography.titleMedium,
                            modifier = Modifier.clickable {
                                headerCollapseOffsetPx.floatValue = 0f
                            },
                        )
                    }
                },
                actions = {
                    data?.target?.let {
                        HadithGradeIconButton(it)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                data == null || textBuilderParams == null -> LoadingState(Modifier.weight(1f))
                data?.target == null -> EmptyState(
                    text = stringResource(R.string.hadith_not_found),
                    modifier = Modifier.weight(1f),
                )

                else -> {
                    Header(
                        data!!.target!!,
                        headerCollapseOffsetPx
                    )

                    val tabDragState = rememberDraggableState { delta ->
                        headerCollapseOffsetPx.floatValue = (headerCollapseOffsetPx.floatValue - delta).coerceIn(
                            0f,
                            collapseRangePx
                        )
                    }
                    val relatedCount = data!!.related.size
                    val narratorsCount = data!!.narrators.size

                    SecondaryTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = colorScheme.surfaceContainer,
                        divider = {
                            HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.6f))
                        },
                        modifier = Modifier.draggable(
                            orientation = Orientation.Vertical,
                            state = tabDragState,
                        ),
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = {
                                if (selectedTab == 0) {
                                    headerCollapseOffsetPx.floatValue = 0f
                                    coroutineScope.launch {
                                        relatedListState.animateScrollToItem(0)
                                    }
                                } else {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(0)
                                    }
                                }
                            },
                            selectedContentColor = colorScheme.primary,
                            unselectedContentColor = colorScheme.onSurfaceVariant,
                            text = {
                                TabLabelWithCount(
                                    label = stringResource(R.string.related_hadiths),
                                    count = relatedCount,
                                    selected = selectedTab == 0,
                                )
                            },
                        )

                        Tab(
                            selected = selectedTab == 1,
                            onClick = {
                                if (selectedTab == 1) {
                                    headerCollapseOffsetPx.floatValue = 0f
                                    coroutineScope.launch {
                                        narratorsListState.animateScrollToItem(0)
                                    }
                                } else {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(1)
                                    }
                                }
                            },
                            selectedContentColor = colorScheme.primary,
                            unselectedContentColor = colorScheme.onSurfaceVariant,
                            text = {
                                TabLabelWithCount(
                                    label = stringResource(R.string.narrators_chain),
                                    count = narratorsCount,
                                    selected = selectedTab == 1,
                                )
                            },
                        )
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .nestedScroll(headerScrollConnection),
                    ) { page ->
                        when (page) {
                            0 -> RelatedHadithList(
                                hadiths = data!!.related,
                                listState = relatedListState,
                                modifier = Modifier.fillMaxSize(),
                            )

                            else -> NarratorsTab(
                                narrators = data!!.narrators,
                                listState = narratorsListState,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabLabelWithCount(
    label: String,
    count: Int,
    selected: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = typography.labelLarge,
        )

        Text(
            text = count.toString(),
            style = typography.labelSmall,
            color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(shapes.small)
                .background(
                    if (selected) colorScheme.primary.alpha(0.12f)
                    else colorScheme.surfaceContainerHighest,
                )
                .padding(
                    horizontal = 6.dp,
                    vertical = 1.dp
                ),
        )
    }
}

@Composable
private fun Header(
    hadithUi: ReaderLayoutItem.HadithUI,
    collapseOffsetPx: MutableFloatState,
) {
    val text = hadithUi.parsedTranslationText.takeIf { !it.isNullOrEmpty() }
        ?: hadithUi.parsedArabicText.takeIf { !it.isNullOrEmpty() } ?: return

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val maxHeight = (HeaderMaxHeight - collapseOffsetPx.floatValue.toDp())
                    .roundToPx()
                    .coerceIn(
                        constraints.minHeight,
                        constraints.maxHeight
                    )
                val placeable = measurable.measure(constraints.copy(maxHeight = maxHeight))
                layout(
                    placeable.width,
                    placeable.height
                ) {
                    placeable.place(
                        0,
                        0
                    )
                }
            }
            .clipToBounds()
            .background(colorScheme.surfaceContainer),
    ) {
        Box(
            modifier = Modifier
                .weight(
                    1f,
                    fill = false
                )
                .fillMaxWidth(),
        ) {
            SelectionContainer {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalFadingEdge(scrollState)
                        .verticalScroll(scrollState)
                        .padding(
                            horizontal = 16.dp,
                            vertical = 12.dp,
                        ),
                ) {
                    HadithText(
                        text = text,
                        shouldTrim = false,
                    )
                }
            }
        }

        HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.5f))
    }
}

@Composable
private fun RelatedHadithList(
    hadiths: List<ReaderLayoutItem.HadithUI>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    if (hadiths.isEmpty()) {
        EmptyState(
            stringResource(R.string.no_related_hadiths),
            modifier
        )
        return
    }

    val navController = LocalNavHostController.current

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        items(
            hadiths,
            key = { it.key },
        ) { hadith ->
            RelatedHadithCard(
                hadithUi = hadith,
                onClick = {
                    navController.safeNavigate(
                        Routes.READER.args(
                            hadith.bookId,
                            hadith.hadithId
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun RelatedHadithCard(
    hadithUi: ReaderLayoutItem.HadithUI,
    onClick: () -> Unit,
) {
    val actions = LocalHadithActions.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (hadithUi.showDivider) Modifier.bottomBorder(color = colorScheme.outlineVariant.alpha(0.6f))
                else Modifier
            )
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HadithNumberReferenceCard(
                hadithUi = hadithUi,
                modifier = Modifier.weight(1f, fill = false),
            )

            Spacer(
                modifier = Modifier.weight(1f)
            )

            SimpleTooltip(
                text = stringResource(R.string.desc_narrators_chain)
            ) {
                IconButton(
                    enabled = hadithUi.hasNarratorsChain,
                    modifier = Modifier
                        .padding(0.dp)
                        .size(32.dp),
                    onClick = {
                        actions.showNarratorsChain(hadithUi.hadithId)
                    },
                ) {
                    Icon(
                        modifier = Modifier.padding(6.dp),
                        painter = painterResource(R.drawable.ic_users),
                        tint = colorScheme.onSurfaceVariant,
                        contentDescription = stringResource(R.string.desc_narrators_chain),
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer,
                ),
                shape = shapes.extraExtraLarge,
                onClick = onClick,
            ) {
                Text(
                    modifier = Modifier.padding(
                        horizontal = 10.dp,
                        vertical = 6.dp,
                    ),
                    text = stringResource(R.string.read_hadith),
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        SelectionContainer {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!hadithUi.parsedTranslationText.isNullOrEmpty()) {
                    HadithText(
                        text = hadithUi.parsedTranslationText,
                        shouldTrim = true,
                    )
                }

                if (!hadithUi.parsedArabicText.isNullOrEmpty()) {
                    HadithText(
                        text = hadithUi.parsedArabicText,
                        shouldTrim = true,
                        maxLines = 15,
                    )
                }
            }
        }
    }
}

@Composable
private fun NarratorsTab(
    narrators: List<Scholar>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    if (narrators.isEmpty()) {
        EmptyState(
            stringResource(R.string.no_narrators_found),
            modifier
        )
        return
    }

    NarratorsChainList(
        narrators = narrators,
        modifier = modifier,
        listState = listState,
    )
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Loader()
    }
}

@Composable
private fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp),
        )
    }
}

