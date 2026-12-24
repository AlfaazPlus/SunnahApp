package com.alfaazplus.sunnah.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.BackButton
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.reader.ActionsProvider
import com.alfaazplus.sunnah.ui.components.reader.HadithActionBarMode
import com.alfaazplus.sunnah.ui.components.reader.HadithItemView
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithModel
import com.alfaazplus.sunnah.ui.models.reference.ReferenceThumbnail
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.reader.ReaderChangeManager
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import com.alfaazplus.sunnah.ui.utils.topics.TopicImageLoader
import com.alfaazplus.sunnah.ui.viewModels.ReferenceCollectionChip
import com.alfaazplus.sunnah.ui.viewModels.ReferenceRenderKey
import com.alfaazplus.sunnah.ui.viewModels.ReferenceViewModel
import kotlinx.coroutines.launch

private val FilterChipShape = RoundedCornerShape(20.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferenceScreen(
    refKey: String,
    viewModel: ReferenceViewModel = hiltViewModel(),
) {
    val model = remember(refKey) { viewModel.bind(refKey) }

    if (model == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {},
                    navigationIcon = { BackButton() },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colorScheme.surfaceContainer,
                    ),
                )
            },
            containerColor = colorScheme.surfaceContainer,
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.reference_not_found),
                    style = typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    ActionsProvider {
        ReferenceScreenContent(
            refModel = model,
            viewModel = viewModel,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReferenceScreenContent(
    refModel: ReferenceHadithModel,
    viewModel: ReferenceViewModel,
) {
    val context = LocalContext.current
    val colors = colorScheme
    val hadithActions = LocalHadithActions.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val loadedItems = viewModel.loadedItems
    val coroutineScope = rememberCoroutineScope()

    val readerConfig by ReaderChangeManager
        .changeFlow()
        .collectAsStateWithLifecycle(initialValue = null)

    val renderKey = remember(readerConfig, refModel.translationId) {
        readerConfig?.let { config ->
            ReferenceRenderKey(
                translationId = refModel.translationId?.takeIf { it.isNotBlank() }
                    ?: config.selectedTranslationLangCode,
                hadithTextOption = config.hadithTextOption,
                isSanadEnabled = config.isSanadEnabled,
                arabicSizePercent = config.txtSizePercentArabic,
                translationSizePercent = config.txtSizePercentTranslation,
                isSerifFontStyle = config.isSerifFontStyle,
                isJustifyText = config.isJustifyText,
                showTashkeel = config.showTashkeel,
            )
        }
    }

    LaunchedEffect(renderKey, readerConfig) {
        val key = renderKey ?: return@LaunchedEffect
        val config = readerConfig ?: return@LaunchedEffect
        val params = TextBuilderParams(
            translationId = key.translationId,
            uiConfig = ComposeUiConfig(context, colors),
            hadithActions = hadithActions,
            hadithTextOption = config.hadithTextOption,
            isSanadEnabled = config.isSanadEnabled,
            arabicSizePercent = config.txtSizePercentArabic,
            translationSizePercent = config.txtSizePercentTranslation,
            isSerifFontStyle = config.isSerifFontStyle,
            isJustifyText = config.isJustifyText,
            showTashkeel = config.showTashkeel,
        )
        viewModel.ensureLoaded(key, params)
    }

    val listState = rememberLazyListState()
    val chipsListState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val showCollapsedTitle by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 150
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 6
        }
    }

    LaunchedEffect(shouldLoadMore, uiState.hasMoreChunks, uiState.isLoadingMore, uiState.isLoadingFirstChunk) {
        if (shouldLoadMore && uiState.hasMoreChunks && !uiState.isLoadingMore && !uiState.isLoadingFirstChunk) {
            viewModel.loadNextChunk()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    if (showCollapsedTitle) {
                        Text(
                            text = refModel.title,
                            style = typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.surfaceContainer,
                    scrolledContainerColor = colorScheme.surfaceContainer,
                ),
            )
        },
        containerColor = colorScheme.surface,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (uiState.collectionChips.size > 1) {
                ReferenceCollectionChipsBar(
                    chips = uiState.collectionChips,
                    selectedCollectionId = uiState.selectedCollectionId,
                    onChipSelect = { collectionId ->
                        if (collectionId != uiState.selectedCollectionId) {
                            viewModel.selectCollection(collectionId)
                            coroutineScope.launch {
                                listState.scrollToItem(0)
                            }
                        }
                    },
                    listState = chipsListState,
                )
            }

            if (!uiState.isIndexReady || uiState.isLoadingFirstChunk) {
                Loader(fill = true)
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 120.dp),
                ) {
                    item(
                        key = "desc",
                        contentType = "description",
                    ) {
                        ReferenceDescriptionHeader(
                            title = refModel.title,
                            desc = refModel.desc,
                            thumbnail = refModel.thumbnail,
                            totalCount = uiState.filteredCount,
                        )
                    }

                    items(
                        items = loadedItems,
                        key = { "h-${it.key}" },
                        contentType = { "hadith" },
                    ) { hadithUi ->
                        HadithItemView(
                            hadithUi = hadithUi,
                            isVertical = true,
                            actionBarMode = HadithActionBarMode.Full,
                        )
                    }

                    if (uiState.filteredCount == 0) {
                        item(
                            key = "empty_reference",
                            contentType = "empty",
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.reference_not_found),
                                    style = typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else if (uiState.isLoadingMore) {
                        item(
                            key = "loading_footer",
                            contentType = "loader",
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceCollectionChipsBar(
    chips: List<ReferenceCollectionChip>,
    selectedCollectionId: String?,
    onChipSelect: (String?) -> Unit,
    listState: LazyListState,
) {
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .background(colorScheme.surfaceContainer),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all") {
            ReferenceFilterChip(
                selected = selectedCollectionId == null,
                label = stringResource(R.string.all_collections),
                onClick = { onChipSelect(null) },
            )
        }

        items(
            items = chips,
            key = { it.collectionId },
        ) { chip ->
            ReferenceFilterChip(
                selected = selectedCollectionId == chip.collectionId,
                label = chip.title,
                onClick = { onChipSelect(chip.collectionId) },
            )
        }
    }
}

@Composable
private fun ReferenceFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) colorScheme.primaryContainer else colorScheme.surface,
        contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        shape = FilterChipShape,
        border = if (selected) {
            null
        } else {
            BorderStroke(1.dp, colorScheme.outlineVariant.alpha(0.6f))
        },
        onClick = onClick,
    ) {
        Text(
            text = label,
            style = typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun ReferenceDescriptionHeader(
    title: String,
    desc: String?,
    thumbnail: ReferenceThumbnail?,
    totalCount: Int,
) {
    val context = LocalContext.current
    val surfaceContainer = colorScheme.surfaceContainer
    val gradient = remember(surfaceContainer) {
        Brush.verticalGradient(
            colors = listOf(surfaceContainer, Color.Transparent),
        )
    }

    val remoteUrl = (thumbnail as? ReferenceThumbnail.RemoteUrl)?.url
    val initialBitmap = remember(remoteUrl) {
        remoteUrl?.let(TopicImageLoader::getCached)
    }
    val remoteBitmap by produceState<ImageBitmap?>(initialValue = initialBitmap, remoteUrl) {
        if (remoteUrl != null && value == null) {
            value = TopicImageLoader.load(context, remoteUrl)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(gradient)
            .bottomBorder(color = colorScheme.outlineVariant.alpha(0.4f))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (thumbnail) {
            is ReferenceThumbnail.RemoteUrl -> {
                val bitmap = remoteBitmap
                Surface(shape = shapes.medium) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp),
                        )
                    } else {
                        Image(
                            painter = painterResource(R.drawable.topic_fallback),
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp),
                        )
                    }
                }
            }

            is ReferenceThumbnail.ResourceId -> {
                Surface(shape = shapes.medium) {
                    Image(
                        painter = painterResource(thumbnail.id),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                    )
                }
            }

            null -> Unit
        }

        Text(
            text = title,
            style = typography.titleMedium,
            color = colorScheme.primary,
        )

        if (!desc.isNullOrBlank()) {
            Text(
                text = desc,
                style = typography.bodyMedium,
                color = colorScheme.onSurface.copy(alpha = 0.85f),
            )
        }

        if (totalCount > 0) {
            Text(
                text = pluralStringResource(
                    R.plurals.hadith_count,
                    totalCount,
                    totalCount,
                ),
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}
