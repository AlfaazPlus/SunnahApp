package com.alfaazplus.sunnah.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionWithCount
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.common.SearchTextField
import com.alfaazplus.sunnah.ui.components.library.CreateUpdateCollectionSheet
import com.alfaazplus.sunnah.ui.components.library.collectionIcon
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.viewModels.UserDataViewModel
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun CollectionsScreen(viewModel: UserDataViewModel = hiltViewModel()) {
    var query by rememberSaveable { mutableStateOf("") }
    var debouncedQuery by rememberSaveable { mutableStateOf("") }
    var showCreateCollectionSheet by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        delay(300.milliseconds)
        debouncedQuery = query
    }

    val collections = remember(debouncedQuery) {
        viewModel.pageUserCollections(debouncedQuery)
    }.collectAsLazyPagingItems()
    val navController = LocalNavHostController.current

    Scaffold(
        topBar = { AppBar(title = stringResource(R.string.collections)) },
        bottomBar = {
            FilledTonalButton(
                onClick = { showCreateCollectionSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                Text(stringResource(R.string.create_collection))
            }
        },
    ) { padding ->
        val isRefreshing = collections.loadState.refresh is LoadState.Loading

        when {
            isRefreshing && collections.itemCount == 0 -> Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) { Loader() }

            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(280.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                stickyHeader {
                    SearchTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colorScheme.background),
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                    )
                }

                if (collections.itemCount == 0) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (query != debouncedQuery) {
                                Loader()
                            } else {
                                Text(
                                    stringResource(if (query.isBlank()) R.string.no_collections else R.string.no_results_found),
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                items(
                    count = collections.itemCount,
                    key = { index -> collections.peek(index)?.collection?.id?.let { "collection-$it" } ?: "collection-$index" },
                ) { index ->
                    val item = collections[index] ?: return@items
                    CollectionListCard(item) {
                        navController.navigate(Routes.SINGLE_COLLECTION.args(item.collection.id, item.collection.name))
                    }
                }

                if (collections.loadState.append is LoadState.Loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(16.dp), contentAlignment = Alignment.Center
                        ) { Loader() }
                    }
                }
            }
        }
    }

    CreateUpdateCollectionSheet(
        isOpen = showCreateCollectionSheet,
        onClose = { showCreateCollectionSheet = false },
    )
}

@Composable
private fun CollectionListCard(item: UserCollectionWithCount, onClick: () -> Unit) {
    val collection = item.collection
    val color = collection.color?.let { Color(it.toColorInt()) } ?: colorScheme.primary

    Surface(
        onClick = onClick,
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(shapes.large)
                    .background(color),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(collectionIcon(collection.iconKey)),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }

            Column(Modifier.weight(1f)) {
                Text(
                    text = collection.name,
                    style = typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = pluralStringResource(
                        R.plurals.item_count,
                        item.itemsCount,
                        item.itemsCount,
                    ),
                    style = typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )

                Text(
                    modifier = Modifier.padding(top = 12.dp),
                    text = updatedLabel(collection.updatedAt),
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontStyle = FontStyle.Italic,
                )
            }
        }
    }
}

@Composable
private fun updatedLabel(updatedAt: java.util.Date): String {
    var nowMillis by remember(updatedAt) { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(updatedAt) {
        while (true) {
            val elapsed = (System.currentTimeMillis() - updatedAt.time).coerceAtLeast(0)
            val waitMillis = when {
                elapsed < 60_000L -> 60_000L - elapsed
                elapsed < 3_600_000L -> 60_000L
                else -> 3_600_000L
            }
            delay(waitMillis.coerceAtLeast(1_000L).milliseconds)
            nowMillis = System.currentTimeMillis()
        }
    }

    val elapsed = (nowMillis - updatedAt.time).coerceAtLeast(0)
    val minutes = (elapsed / 60_000L).toInt()
    val hours = (elapsed / 3_600_000L).toInt()
    val days = (elapsed / 86_400_000L)
        .toInt()
        .coerceAtLeast(1)

    return when {
        minutes < 1 -> stringResource(R.string.updated_just_now)
        minutes < 60 -> pluralStringResource(R.plurals.updated_minutes, minutes, minutes)
        hours < 24 -> pluralStringResource(R.plurals.updated_hours, hours, hours)
        else -> pluralStringResource(R.plurals.updated_days, days, days)
    }
}

