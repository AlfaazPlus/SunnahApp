package com.alfaazplus.sunnah.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.repository.topics.TopicDetail
import com.alfaazplus.sunnah.repository.topics.TopicSummary
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.dialogs.SimpleTooltip
import com.alfaazplus.sunnah.ui.components.reader.ActionsProvider
import com.alfaazplus.sunnah.ui.components.reader.HadithNumberReferenceCard
import com.alfaazplus.sunnah.ui.components.reader.HadithText
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithModel
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithSource
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithStore
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.reader.ReaderChangeManager
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import com.alfaazplus.sunnah.ui.utils.topics.TopicImageLoader
import com.alfaazplus.sunnah.ui.viewModels.TopicsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HADITH_PAGE_SIZE = 20
private val GroupCardShape = RoundedCornerShape(16.dp)
private val SiblingChipShape = RoundedCornerShape(20.dp)

@Composable
fun TopicDetailScreen(
    topicId: Int,
    viewModel: TopicsViewModel = hiltViewModel(),
) {
    ActionsProvider {
        TopicDetailContent(
            topicId = topicId,
            viewModel = viewModel,
        )
    }
}

@Composable
private fun TopicDetailContent(
    topicId: Int,
    viewModel: TopicsViewModel,
) {
    val navController = LocalNavHostController.current
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val colors = colorScheme
    val hadithActions = LocalHadithActions.current
    val readerConfig by ReaderChangeManager
        .changeFlow()
        .collectAsStateWithLifecycle(initialValue = null)

    val textBuilderParams = remember(readerConfig, hadithActions, colors, context) {
        readerConfig?.let { config ->
            TextBuilderParams(
                translationId = config.selectedTranslationLangCode,
                uiConfig = ComposeUiConfig(context, colors),
                hadithActions = hadithActions,
                hadithTextOption = config.hadithTextOption,
                isSanadEnabled = config.isSanadEnabled,
                arabicSizePercent = config.txtSizePercentArabic,
                translationSizePercent = config.txtSizePercentTranslation,
                isSerifFontStyle = config.isSerifFontStyle,
            )
        }
    }

    val detailState by produceState<Pair<Boolean, TopicDetail?>>(
        initialValue = false to null,
        topicId,
        textBuilderParams,
        viewModel,
    ) {
        val params = textBuilderParams ?: return@produceState
        val loaded = withContext(Dispatchers.IO) {
            viewModel.topicsRepository.getTopicDetail(topicId, params.translationId)
        }
        value = true to loaded
    }
    val isDetailLoaded = detailState.first
    val detail = detailState.second

    var hadiths by remember(topicId, textBuilderParams) {
        mutableStateOf<List<ReaderLayoutItem.HadithUI>>(emptyList())
    }
    var loadedUrnCount by remember(topicId, textBuilderParams) { mutableStateOf(0) }
    var isLoadingPage by remember(topicId, textBuilderParams) { mutableStateOf(false) }

    suspend fun loadNextHadithPage(currentDetail: TopicDetail, params: TextBuilderParams) {
        val allUrns = currentDetail.directHadithUrns
        if (isLoadingPage || loadedUrnCount >= allUrns.size) return

        isLoadingPage = true
        try {
            val end = (loadedUrnCount + HADITH_PAGE_SIZE).coerceAtMost(allUrns.size)
            val slice = allUrns.subList(loadedUrnCount, end)
            val pageItems = withContext(Dispatchers.IO) {
                val ids = viewModel.topicsRepository.resolveHadithIdsForUrns(slice)
                if (ids.isEmpty()) {
                    emptyList()
                } else {
                    val items = ReaderItemsBuilder.buildQuickReferenceItems(
                        repo = viewModel.hadithRepository,
                        hadithIds = ids,
                        params = params,
                    )
                    val itemsById = items.associateBy { it.hadithId }
                    ids.mapNotNull(itemsById::get)
                }
            }
            hadiths = hadiths + pageItems
            loadedUrnCount = end
        } finally {
            isLoadingPage = false
        }
    }

    LaunchedEffect(detail, textBuilderParams) {
        val currentDetail = detail ?: return@LaunchedEffect
        val params = textBuilderParams ?: return@LaunchedEffect
        if (currentDetail.directHadithUrns.isNotEmpty() && loadedUrnCount == 0) {
            loadNextHadithPage(currentDetail, params)
        }
    }

    val listState = rememberLazyListState()
    val showAppBarTitle by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }

    val isLeafReader = detail?.subtopics?.isEmpty() == true
    val useTransparentTopBar = !isLeafReader && detail?.topic?.image != null && !showAppBarTitle
    val appBarTitle = when {
        !isDetailLoaded -> stringResource(R.string.topics)
        showAppBarTitle -> detail?.topic?.name.orEmpty()
        else -> ""
    }

    val replaceWithTopic: (Int) -> Unit = { targetId ->
        if (targetId != topicId) {
            navController.popBackStack()
            navController.navigate(Routes.TOPIC_DETAIL.arg(targetId))
        }
    }

    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
        ),
        topBar = {
            AppBar(
                title = appBarTitle,
                containerColor = if (useTransparentTopBar) {
                    Color.Transparent
                } else {
                    colorScheme.surfaceContainer
                },
                contentColor = if (useTransparentTopBar) {
                    Color.White
                } else {
                    colorScheme.onSurface
                },
                shadowElevation = 0.dp,
            )
        },
    ) { paddingValues ->
        val currentDetail = detail
        when {
            !isDetailLoaded -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                ) {
                    Loader(fill = true)
                }
            }

            currentDetail == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.topic_not_found),
                        style = typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            currentDetail.subtopics.isNotEmpty() -> {
                BranchTopicLayout(
                    detail = currentDetail,
                    topPadding = paddingValues.calculateTopPadding(),
                    listState = listState,
                    onSubtopicClick = { subtopicId ->
                        val subtopic = currentDetail.subtopics.firstOrNull { it.id == subtopicId }
                        if (subtopic != null && subtopic.visibleChildCount == 0) {
                            coroutineScope.launch {
                                val urns = withContext(Dispatchers.IO) {
                                    viewModel.topicsRepository
                                        .getTopicDetail(subtopic.id, textBuilderParams?.translationId.orEmpty())
                                        ?.directHadithUrns
                                        .orEmpty()
                                }
                                val refKey = ReferenceHadithStore.put(
                                    ReferenceHadithModel(
                                        title = subtopic.name,
                                        desc = currentDetail.topic.name,
                                        source = ReferenceHadithSource.HadithUrns(urns),
                                    ),
                                )
                                navController.navigate(Routes.REFERENCE.arg(refKey))
                            }
                        } else {
                            navController.navigate(Routes.TOPIC_DETAIL.arg(subtopicId))
                        }
                    },
                )
            }

            else -> {
                val hasMore = loadedUrnCount < currentDetail.directHadithUrns.size
                val shouldLoadMore by remember {
                    derivedStateOf {
                        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        val total = listState.layoutInfo.totalItemsCount
                        total > 0 && lastVisible >= total - 5
                    }
                }

                LaunchedEffect(shouldLoadMore, hasMore, isLoadingPage, currentDetail, textBuilderParams) {
                    val params = textBuilderParams ?: return@LaunchedEffect
                    if (shouldLoadMore && hasMore && !isLoadingPage) {
                        loadNextHadithPage(currentDetail, params)
                    }
                }

                LeafTopicReaderLayout(
                    detail = currentDetail,
                    hadiths = hadiths,
                    isLoadingInitial = currentDetail.directHadithUrns.isNotEmpty() && loadedUrnCount == 0,
                    isLoadingMore = isLoadingPage && loadedUrnCount > 0,
                    hasMore = hasMore,
                    contentPadding = paddingValues,
                    listState = listState,
                    onParentClick = { navController.popBackStack() },
                    onSiblingClick = replaceWithTopic,
                    onReadHadith = { hadith ->
                        navController.safeNavigate(
                            Routes.READER.args(hadith.bookId, hadith.hadithId),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun BranchTopicLayout(
    detail: TopicDetail,
    topPadding: androidx.compose.ui.unit.Dp,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onSubtopicClick: (Int) -> Unit,
) {
    val backgroundColor = colorScheme.background
    val blendBrush = remember(backgroundColor) {
        Brush.verticalGradient(
            0.0f to Color.Black.copy(alpha = 0.46f),
            0.38f to Color.Black.copy(alpha = 0.14f),
            0.72f to backgroundColor.copy(alpha = 0.80f),
            1.0f to backgroundColor,
        )
    }

    val context = LocalContext.current
    val initialBitmap = remember(detail.topic.image) {
        detail.topic.image?.let(TopicImageLoader::getCached)
    }
    val imageBitmap by produceState<ImageBitmap?>(initialValue = initialBitmap, detail.topic.image) {
        val fileName = detail.topic.image ?: return@produceState
        if (value == null) {
            value = TopicImageLoader.load(context, fileName)
        }
    }

    val subtopicLabel = pluralStringResource(
        R.plurals.topic_subtopic_count,
        detail.subtopics.size,
        detail.subtopics.size,
    )
    val hadithLabel = pluralStringResource(
        R.plurals.hadith_count,
        detail.topic.totalHadithCount,
        detail.topic.totalHadithCount,
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item(
            key = "branch_header",
            contentType = "header",
        ) {
            if (detail.topic.image != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(224.dp + topPadding),
                ) {
                    val bitmap = imageBitmap
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = detail.topic.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Image(
                            painter = painterResource(R.drawable.topic_fallback),
                            contentDescription = detail.topic.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(blendBrush),
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = detail.topic.name,
                            style = typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onBackground,
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TopicStatPill(text = subtopicLabel)
                            TopicStatPill(text = hadithLabel)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = topPadding + 10.dp,
                            bottom = 14.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = detail.topic.name,
                        style = typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onBackground,
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TopicStatPill(text = subtopicLabel)
                        TopicStatPill(text = hadithLabel)
                    }
                }
            }
        }

        itemsIndexed(
            items = detail.subtopics,
            key = { _, item -> "sub_${item.id}" },
            contentType = { _, _ -> "subtopic" },
        ) { index, subtopic ->
            val isFirst = index == 0
            val isLast = index == detail.subtopics.lastIndex
            val rowShape = when {
                isFirst && isLast -> GroupCardShape
                isFirst -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                isLast -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                else -> RoundedCornerShape(0.dp)
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                color = colorScheme.surfaceContainerLow,
                shape = rowShape,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SubtopicRow(
                        index = index + 1,
                        topic = subtopic,
                        onClick = { onSubtopicClick(subtopic.id) },
                    )

                    if (!isLast) {
                        HorizontalDivider(
                            color = colorScheme.outlineVariant.alpha(0.32f),
                            modifier = Modifier.padding(start = 62.dp, end = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicStatPill(text: String) {
    Surface(
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun LeafTopicReaderLayout(
    detail: TopicDetail,
    hadiths: List<ReaderLayoutItem.HadithUI>,
    isLoadingInitial: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    contentPadding: PaddingValues,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onParentClick: () -> Unit,
    onSiblingClick: (Int) -> Unit,
    onReadHadith: (ReaderLayoutItem.HadithUI) -> Unit,
) {
    val parent = detail.breadcrumbs.lastOrNull()
    val currentSiblingIndex = remember(detail.siblings, detail.topic.id) {
        detail.siblings.indexOfFirst { it.id == detail.topic.id }
    }
    val nextSibling = remember(detail.siblings, currentSiblingIndex) {
        if (currentSiblingIndex >= 0 && currentSiblingIndex < detail.siblings.lastIndex) {
            detail.siblings[currentSiblingIndex + 1]
        } else {
            null
        }
    }

    val hadithCountLabel = pluralStringResource(
        R.plurals.hadith_count,
        detail.topic.totalHadithCount,
        detail.topic.totalHadithCount,
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item(key = "leaf_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (parent != null) {
                    Row(
                        modifier = Modifier
                            .clip(shapes.small)
                            .clickable(onClick = onParentClick)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_left),
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = parent.name,
                            style = typography.labelSmall,
                            color = colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(
                    text = detail.topic.name,
                    style = typography.titleLarge,
                    color = colorScheme.onSurface,
                )

                Text(
                    text = hadithCountLabel,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }

        if (detail.siblings.size > 1) {
            item(key = "sibling_chips") {
                val chipRowState = rememberLazyListState()
                LaunchedEffect(currentSiblingIndex) {
                    if (currentSiblingIndex >= 0) {
                        chipRowState.scrollToItem((currentSiblingIndex - 1).coerceAtLeast(0))
                    }
                }

                LazyRow(
                    state = chipRowState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = detail.siblings,
                        key = { _, sibling -> "chip_${sibling.id}" },
                    ) { _, sibling ->
                        val isSelected = sibling.id == detail.topic.id
                        Surface(
                            color = if (isSelected) {
                                colorScheme.primaryContainer
                            } else {
                                colorScheme.surfaceContainerLow
                            },
                            contentColor = if (isSelected) {
                                colorScheme.onPrimaryContainer
                            } else {
                                colorScheme.onSurfaceVariant
                            },
                            shape = SiblingChipShape,
                            border = if (isSelected) {
                                null
                            } else {
                                BorderStroke(1.dp, colorScheme.outlineVariant.alpha(0.35f))
                            },
                            onClick = { onSiblingClick(sibling.id) },
                        ) {
                            Text(
                                text = sibling.name,
                                style = typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }

        item(key = "leaf_divider") {
            HorizontalDivider(
                color = colorScheme.outlineVariant.alpha(0.4f),
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        when {
            isLoadingInitial -> {
                item(key = "initial_loader") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Loader()
                    }
                }
            }

            hadiths.isEmpty() -> {
                item(key = "empty_topic") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.no_topic_hadiths),
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            else -> {
                items(
                    items = hadiths,
                    key = { it.key },
                ) { hadith ->
                    TopicHadithCard(
                        hadithUi = hadith,
                        onClick = { onReadHadith(hadith) },
                    )
                }

                if (isLoadingMore) {
                    item(key = "page_loader") {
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
                } else if (!hasMore && nextSibling != null) {
                    item(key = "next_topic_footer") {
                        NextTopicCard(
                            topic = nextSibling,
                            onClick = { onSiblingClick(nextSibling.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtopicRow(
    index: Int,
    topic: TopicSummary,
    onClick: () -> Unit,
) {
    val indexLabel = remember(index) {
        index.toString().padStart(2, '0')
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(
                    color = colorScheme.primary.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = indexLabel,
                style = typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
            )
        }

        Text(
            text = topic.name,
            style = typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Surface(
            color = colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                text = topic.totalHadithCount.toString(),
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }

        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant.alpha(0.55f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun NextTopicCard(
    topic: TopicSummary,
    onClick: () -> Unit,
) {
    val countLabel = pluralStringResource(
        R.plurals.hadith_count,
        topic.totalHadithCount,
        topic.totalHadithCount,
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        color = colorScheme.surfaceContainerLow,
        shape = GroupCardShape,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.alpha(0.35f)),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.next_topic),
                    style = typography.labelSmall,
                    color = colorScheme.primary,
                )

                Text(
                    text = topic.name,
                    style = typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = countLabel,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun TopicHadithCard(
    hadithUi: ReaderLayoutItem.HadithUI,
    onClick: () -> Unit,
) {
    val actions = LocalHadithActions.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bottomBorder(color = colorScheme.outlineVariant.alpha(0.45f))
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HadithNumberReferenceCard(
                hadithUi = hadithUi,
                modifier = Modifier.weight(1f, fill = false),
            )

            Spacer(modifier = Modifier.weight(1f))

            SimpleTooltip(text = stringResource(R.string.desc_narrators_chain)) {
                IconButton(
                    enabled = hadithUi.hasNarratorsChain,
                    modifier = Modifier.size(32.dp),
                    onClick = { actions.showNarratorsChain(hadithUi.hadithId) },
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
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    text = stringResource(R.string.read_hadith),
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                hadithUi.parsedTranslationText?.takeIf { it.isNotEmpty() }?.let { translation ->
                    HadithText(text = translation, shouldTrim = true)
                }

                hadithUi.parsedArabicText?.takeIf { it.isNotEmpty() }?.let { arabic ->
                    HadithText(text = arabic, shouldTrim = true, maxLines = 15)
                }
            }
        }
    }
}
