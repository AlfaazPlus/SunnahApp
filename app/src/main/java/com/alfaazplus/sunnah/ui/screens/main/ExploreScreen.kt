package com.alfaazplus.sunnah.ui.screens.main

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import com.alfaazplus.sunnah.repository.topics.TopicSummary
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.IndexMenuButton
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.common.SearchTextField
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithModel
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithSource
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithStore
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.topics.TopicImageLoader
import com.alfaazplus.sunnah.ui.viewModels.TopicsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ExploreScreen(
    viewModel: TopicsViewModel = hiltViewModel(),
) {
    val navController = LocalNavHostController.current
    val coroutineScope = rememberCoroutineScope()
    val state by viewModel.exploreState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val isSearching = query.isNotBlank()

    val rootRows = remember(state.rootTopics) {
        state.rootTopics.chunked(2)
    }

    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
        ),
        topBar = {
            AppBar(
                title = stringResource(R.string.explore),
                showNavigationIcon = false,
                shadowElevation = 0.dp,
                actions = {
                    IndexMenuButton()
                },
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            SearchTextField(
                value = query,
                onValueChange = viewModel::updateQuery,
                placeholder = stringResource(R.string.search_topics),
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier
                    .background(colorScheme.surfaceContainer)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = 12.dp,
                    ),
            )

            when {
                state.isLoading -> {
                    Loader(fill = true)
                }

                isSearching -> {
                    if (state.searchResults.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.no_topics_found),
                                style = typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                top = 16.dp,
                                bottom = 120.dp
                            ),
                        ) {
                            items(
                                items = state.searchResults,
                                key = { it.id },
                            ) { topic ->
                                TopicSearchResultRow(
                                    topic = topic,
                                    onClick = {
                                        if (topic.visibleChildCount == 0) {
                                            coroutineScope.launch {
                                                val detail = withContext(Dispatchers.IO) {
                                                    viewModel.topicsRepository.getTopicDetail(
                                                        topic.id,
                                                        ""
                                                    )
                                                }
                                                val urns = detail?.directHadithUrns.orEmpty()
                                                val parentName = detail?.breadcrumbs?.lastOrNull()?.name
                                                val refKey = ReferenceHadithStore.put(
                                                    ReferenceHadithModel(
                                                        title = topic.name,
                                                        desc = parentName,
                                                        source = ReferenceHadithSource.HadithUrns(urns),
                                                    ),
                                                )
                                                navController.navigate(Routes.REFERENCE.arg(refKey))
                                            }
                                        } else {
                                            navController.safeNavigate(Routes.TOPIC_DETAIL.arg(topic.id))
                                        }
                                    },
                                )
                                HorizontalDivider(
                                    color = colorScheme.outlineVariant.alpha(0.4f),
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = 120.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = rootRows,
                            key = { row -> row.joinToString("-") { it.id.toString() } },
                        ) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                row.forEach { topic ->
                                    RootTopicCard(
                                        topic = topic,
                                        onClick = {
                                            navController.safeNavigate(Routes.TOPIC_DETAIL.arg(topic.id))
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (row.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val TopicCardShape = RoundedCornerShape(16.dp)
private val TopicCardScrim = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.38f to Color.Black.copy(alpha = 0.14f),
    0.72f to Color.Black.copy(alpha = 0.56f),
    1.0f to Color.Black.copy(alpha = 0.84f),
)

@Composable
private fun ExploreSectionHeader(
    title: String,
    count: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = 6.dp,
                bottom = 2.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = typography.titleSmall,
            color = colorScheme.onSurface,
        )

        if (count > 0) {
            Text(
                text = pluralStringResource(
                    R.plurals.topic_subtopic_count,
                    count,
                    count
                ),
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RootTopicCard(
    topic: TopicSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val initialBitmap = remember(topic.image) {
        topic.image?.let(TopicImageLoader::getCached)
    }
    val imageBitmap by produceState<ImageBitmap?>(
        initialValue = initialBitmap,
        topic.image
    ) {
        val fileName = topic.image ?: return@produceState
        if (value == null) {
            value = TopicImageLoader.load(
                context,
                fileName
            )
        }
    }

    val hadithLabel = pluralStringResource(
        R.plurals.hadith_count,
        topic.totalHadithCount,
        topic.totalHadithCount,
    )
    val metaText = if (topic.visibleChildCount > 0) {
        val subtopicLabel = pluralStringResource(
            R.plurals.topic_subtopic_count,
            topic.visibleChildCount,
            topic.visibleChildCount,
        )
        "$subtopicLabel · $hadithLabel"
    } else {
        hadithLabel
    }

    Surface(
        modifier = modifier.aspectRatio(0.95f),
        color = colorScheme.surfaceContainerLow,
        shape = TopicCardShape,
        border = BorderStroke(
            0.5.dp,
            Color.White.copy(alpha = 0.08f)
        ),
        onClick = onClick,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val bitmap = imageBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = topic.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Image(
                    painter = painterResource(R.drawable.topic_fallback),
                    contentDescription = topic.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TopicCardScrim),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        horizontal = 14.dp,
                        vertical = 14.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = topic.name,
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = metaText,
                    style = typography.labelSmall,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TopicSearchResultRow(
    topic: TopicSummary,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                horizontal = 16.dp,
                vertical = 14.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = topic.name,
            style = typography.bodyLarge,
            color = colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Text(
            text = topic.totalHadithCount.toString(),
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
        )

        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant.alpha(0.6f),
            modifier = Modifier.size(18.dp),
        )
    }
}
