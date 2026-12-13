package com.alfaazplus.sunnah.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.alfaazplus.sunnah.ui.components.reader.HadithGrade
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
import kotlinx.coroutines.withContext

data class RelatedHadithsData(
    val target: ReaderLayoutItem.HadithUI?,
    val related: List<ReaderLayoutItem.HadithUI>,
)

private val HeaderMaxHeight = 220.dp
private val HeaderMinHeight = 64.dp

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
            )
        }
    }

    var selectedTab by rememberSaveable(hadithId) { mutableIntStateOf(0) }
    val data by produceState<RelatedHadithsData?>(
        null,
        hadithId,
        textBuilderParams,
        appVm,
    ) {
        val params = textBuilderParams ?: return@produceState
        value = withContext(Dispatchers.IO) {
            val relatedIds = appVm.repo.dao.getRelatedHadithIds(hadithId)
            val ids = buildList(relatedIds.size + 1) {
                add(hadithId)
                relatedIds.filterTo(this) { it != hadithId }
            }
            val items = ReaderItemsBuilder.buildQuickReferenceItems(
                appVm.repo,
                ids,
                params
            )
            val itemsById = items.associateBy { it.hadithId }
            RelatedHadithsData(
                target = itemsById[hadithId],
                related = ids
                    .drop(1)
                    .mapNotNull(itemsById::get),
            )
        }
    }

    val narrators by produceState<List<Scholar>?>(
        null,
        hadithId,
        selectedTab,
        appVm,
    ) {
        if (selectedTab == 1) {
            value = withContext(Dispatchers.IO) {
                appVm.repo.getNarratorsOfHadith(hadithId)
            }
        }
    }

    val headerCollapseOffsetPx = remember(hadithId) { mutableFloatStateOf(0f) }
    val collapseRangePx = with(LocalDensity.current) {
        (HeaderMaxHeight - HeaderMinHeight).toPx()
    }
    val headerScrollConnection = remember(collapseRangePx, headerCollapseOffsetPx) {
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
                        )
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

                    SecondaryTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = colorScheme.surfaceContainer,
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                headerCollapseOffsetPx.floatValue = 0f
                            },
                            selectedContentColor = colorScheme.primary,
                            unselectedContentColor = colorScheme.onSurface,
                            text = {
                                Text(
                                    text = stringResource(R.string.related_hadiths),
                                    style = typography.labelLarge,
                                )
                            },
                        )

                        Tab(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                headerCollapseOffsetPx.floatValue = 0f
                            },
                            selectedContentColor = colorScheme.primary,
                            unselectedContentColor = colorScheme.onSurface,
                            text = {
                                Text(
                                    text = stringResource(R.string.narrators_chain),
                                    style = typography.labelLarge,
                                )
                            },
                        )
                    }

                    when (selectedTab) {
                        0 -> Box(
                            modifier = Modifier
                                .weight(1f)
                                .nestedScroll(headerScrollConnection),
                        ) {
                            RelatedHadithList(
                                hadiths = data!!.related,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        else -> Box(
                            modifier = Modifier
                                .weight(1f)
                                .nestedScroll(headerScrollConnection),
                        ) {
                            NarratorsTab(
                                narrators,
                                Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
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

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val maxHeight = (HeaderMaxHeight - collapseOffsetPx.floatValue.toDp())
                    .roundToPx()
                    .coerceIn(constraints.minHeight, constraints.maxHeight)
                val placeable = measurable.measure(constraints.copy(maxHeight = maxHeight))
                layout(placeable.width, placeable.height) {
                    placeable.place(0, 0)
                }
            }
            .clipToBounds()
            .background(colorScheme.surfaceContainer)
    ) {
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalFadingEdge(scrollState)
                    .verticalScroll(scrollState)
                    .padding(16.dp),
            ) {
                HadithText(
                    text = text,
                    shouldTrim = false,
                )
            }
        }
    }
}

@Composable
private fun RelatedHadithList(
    hadiths: List<ReaderLayoutItem.HadithUI>,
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
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                if (hadithUi.showDivider) Modifier.bottomBorder(color = colorScheme.outline.alpha(0.5f))
                else Modifier
            )
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                        contentDescription = stringResource(R.string.desc_narrators_chain),
                    )
                }
            }

            Spacer(
                modifier = Modifier.weight(1f)
            )

            Card(
                shape = shapes.small,
                colors = CardDefaults.cardColors(
                    containerColor = colorScheme.surfaceBright,
                ),
                onClick = { actions.onNumberReferenceRequest(hadithUi.hadithId) },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(
                        horizontal = 10.dp,
                        vertical = 5.dp
                    ),
                ) {
                    Text(
                        hadithUi.visibleNumbering,
                        style = typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Icon(
                        modifier = Modifier.size(14.dp),
                        painter = painterResource(R.drawable.ic_chevron_down),
                        contentDescription = null,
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
                )
            }
        }

        SelectionContainer {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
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

        HadithGrade(hadithUi)
    }
}

@Composable
private fun NarratorsTab(narrators: List<Scholar>?, modifier: Modifier = Modifier) {
    when {
        narrators == null -> LoadingState(modifier)
        narrators.isEmpty() -> EmptyState(
            stringResource(R.string.no_narrators_found),
            modifier
        )

        else -> NarratorsChainList(
            narrators,
            modifier
        )
    }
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

