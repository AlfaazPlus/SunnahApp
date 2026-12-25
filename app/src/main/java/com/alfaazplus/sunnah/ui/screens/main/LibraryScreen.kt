package com.alfaazplus.sunnah.ui.screens.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionWithCount
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.IndexMenuButton
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.library.BookmarkViewerData
import com.alfaazplus.sunnah.ui.components.library.BookmarkViewerSheet
import com.alfaazplus.sunnah.ui.components.library.CreateUpdateCollectionSheet
import com.alfaazplus.sunnah.ui.components.library.LibraryPreviewList
import com.alfaazplus.sunnah.ui.components.library.SectionEmptyMessage
import com.alfaazplus.sunnah.ui.components.library.SectionHeaderViewAll
import com.alfaazplus.sunnah.ui.components.library.collectionIcon
import com.alfaazplus.sunnah.ui.models.userdata.ReadHistoryNormalized
import com.alfaazplus.sunnah.ui.models.userdata.UserBookmarkNormalized
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.viewModels.UserDataViewModel

@Composable
fun LibraryScreen(
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    val uCollections by viewModel.recentUserCollections.collectAsState()
    val userCollections = uCollections
    var showCreateCollectionSheet by remember { mutableStateOf(false) }
    val navController = LocalNavHostController.current

    CreateUpdateCollectionSheet(
        showCreateCollectionSheet,
        onClose = { showCreateCollectionSheet = false },
    )

    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
        ),
        topBar = {
            AppBar(
                title = stringResource(R.string.library),
                showNavigationIcon = false,
                actions = {
                    IndexMenuButton()
                },
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    top = 20.dp,
                    bottom = 192.dp
                ),
            verticalArrangement = Arrangement.spacedBy(30.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(
                    iconRes = R.drawable.ic_history,
                    title = stringResource(R.string.reading_history),
                    headerRightContent = {
                        SectionHeaderViewAll { navController.navigate(Routes.READING_HISTORY) }
                    },
                )
                SectionReadHistory()
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(
                    iconRes = R.drawable.ic_bookmark,
                    title = stringResource(R.string.bookmarks),
                    headerRightContent = {
                        SectionHeaderViewAll { navController.navigate(Routes.BOOKMARKS) }
                    },
                )
                SectionBookmarks()
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(
                    iconRes = R.drawable.ic_library,
                    title = stringResource(R.string.collections),
                    headerRightContent = {
                        if (!userCollections.isNullOrEmpty()) {
                            SectionHeaderViewAll { navController.navigate(Routes.COLLECTIONS) }
                        }
                    },
                )

                if (userCollections == null) {
                    Box(
                        Modifier.padding(36.dp),
                        contentAlignment = Alignment.Center
                    ) { Loader() }
                } else if (userCollections.isEmpty()) {
                    CollectionsEmptyState(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        onCreateCollection = { showCreateCollectionSheet = true },
                    )
                } else {
                    LibraryPreviewList(items = userCollections) { collection ->
                        CollectionPreviewItem(collection) {
                            navController.navigate(
                                Routes.SINGLE_COLLECTION.args(
                                    collection.collection.id,
                                    collection.collection.name
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionReadHistory(
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    val navController = LocalNavHostController.current

    val _readHistory by viewModel.recentReadHistory.collectAsState()
    val readHistory = _readHistory

    if (readHistory == null) {
        Box(
            modifier = Modifier.padding(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Loader()
        }
    } else if (readHistory.isEmpty()) {
        SectionEmptyMessage(
            message = stringResource(R.string.no_reading_history),
        )
    } else {
        LibraryPreviewList(items = readHistory) { item ->
            ReadHistoryItemCard(
                history = item,
                onNavigate = { bookId, hadithId ->
                    navController.navigate(
                        Routes.READER.args(
                            bookId,
                            hadithId
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun ReadHistoryItemCard(
    history: ReadHistoryNormalized,
    onNavigate: (bookId: String, hadithId: String) -> Unit,
) {
    val hadithId = history.item.hadithId

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val bookId = history.ui.hwc?.bookId ?: return@clickable
                onNavigate(
                    bookId.toString(),
                    hadithId.toString(),
                )
            }
            .padding(
                horizontal = 14.dp,
                vertical = 12.dp
            ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                history.ui.numbering,
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurfaceVariant
            )
            Text(
                history.ui.bookTitle,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        PreviewChevron()
    }
}

@Composable
private fun SectionBookmarks(
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    val _userBookmarks by viewModel.recentUserBookmarks.collectAsState()
    var bookmarkViewerData by remember { mutableStateOf<BookmarkViewerData?>(null) }

    BookmarkViewerSheet(bookmarkViewerData) {
        bookmarkViewerData = null
    }

    val userBookmarks = _userBookmarks

    if (userBookmarks == null) {
        Box(
            modifier = Modifier.padding(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Loader()
        }
    } else if (userBookmarks.isEmpty()) {
        SectionEmptyMessage(
            message = stringResource(R.string.no_bookmarks),
        )
    } else {
        LibraryPreviewList(items = userBookmarks) { bookmark ->
            UserBookmarkCard(bookmark) {
                bookmarkViewerData = BookmarkViewerData(
                    hadithId = bookmark.item.hadithId,
                    openInReader = true,
                )
            }
        }
    }
}

@Composable
private fun UserBookmarkCard(
    bookmark: UserBookmarkNormalized,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                horizontal = 14.dp,
                vertical = 12.dp
            ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                bookmark.ui.numbering,
                style = MaterialTheme.typography.titleSmall,
            )
            if (bookmark.item.remark.isNotEmpty()) {
                Text(
                    text = buildAnnotatedString {
                        appendInlineContent(
                            "user_note",
                            "[icon]"
                        )
                        append(" ")
                        append(bookmark.item.remark)
                    },
                    inlineContent = mapOf(
                        "user_note" to InlineTextContent(
                            Placeholder(
                                16.sp,
                                16.sp,
                                PlaceholderVerticalAlign.Center
                            ),
                        ) {
                            Icon(
                                painterResource(R.drawable.pencil_line),
                                null,
                                tint = Color.Gray,
                                modifier = Modifier.fillMaxSize()
                            )
                        }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    bookmark.ui.bookTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }

        PreviewChevron()
    }
}


@Composable
private fun CollectionPreviewItem(collection: UserCollectionWithCount, onClick: () -> Unit) {
    val userCollection = collection.collection
    val collectionColor = userCollection.color?.let { Color(it.toColorInt()) } ?: colorScheme.primary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                horizontal = 14.dp,
                vertical = 12.dp
            ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(12.dp),
            color = collectionColor,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(collectionIcon(userCollection.iconKey)),
                    null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                userCollection.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${collection.itemsCount} items",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }

        PreviewChevron()
    }
}

@Composable
private fun PreviewChevron() {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = colorScheme.onSurfaceVariant.alpha(0.65f),
    )
}

@Composable
fun CollectionsEmptyState(
    modifier: Modifier = Modifier,
    onCreateCollection: () -> Unit,
) {
    Column(
        modifier = modifier
            .border(
                1.dp,
                colorScheme.outlineVariant.alpha(0.6f),
                shapes.medium
            )
            .padding(20.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.no_collections),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        OutlinedButton(
            onClick = onCreateCollection,
            border = BorderStroke(
                width = 1.dp,
                color = colorScheme.primary,
            ),
        ) {
            Text(
                text = stringResource(R.string.create_collection),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun SectionTitle(
    modifier: Modifier = Modifier,
    iconRes: Int,
    title: String,
    headerRightContent: (@Composable () -> Unit)?,
) {
    Row(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = title,
            tint = colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )

        headerRightContent?.let {
            it()
        }
    }
}
