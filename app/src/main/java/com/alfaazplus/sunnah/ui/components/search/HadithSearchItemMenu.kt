package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserBookmark
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheetMenu
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheetMenuItem
import com.alfaazplus.sunnah.ui.components.library.AddToCollectionSheet
import com.alfaazplus.sunnah.ui.components.library.BookmarkViewerData
import com.alfaazplus.sunnah.ui.components.library.BookmarkViewerSheet
import com.alfaazplus.sunnah.ui.search.HadithSearchResult
import com.alfaazplus.sunnah.ui.utils.extension.copyToClipboard
import com.alfaazplus.sunnah.ui.utils.message.MessageUtils
import com.alfaazplus.sunnah.ui.viewModels.UserDataViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
fun HadithSearchItemMenu(
    item: HadithSearchResult,
    isOpen: Boolean,
    onClose: () -> Unit,
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    val isBookmarked by viewModel
        .isBookmarked(item.hadithId)
        .collectAsState()

    val collectionCount = if (isOpen) {
        viewModel
            .getCollectionCount(item.hadithId)
            .collectAsState()
            .value
    } else {
        0
    }

    val isInCollection = collectionCount > 0

    var addToCollectionRequest by remember { mutableStateOf<Int?>(null) }
    var bookmarkViewerData by remember { mutableStateOf<BookmarkViewerData?>(null) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.copied_to_clipboard)

    BookmarkViewerSheet(bookmarkViewerData) {
        bookmarkViewerData = null
    }

    AddToCollectionSheet(addToCollectionRequest) {
        addToCollectionRequest = null
    }

    BottomSheetMenu(
        title = item.numbering.toString(),
        isOpen = isOpen,
        onDismiss = onClose,
        items = {
            listOf(
                BottomSheetMenuItem(
                    text = stringResource(R.string.copy_hadith_number),
                    icon = R.drawable.ic_clipboard,
                ) {
                    context.copyToClipboard(item.numbering.toString())

                    MessageUtils.showClipboardMessage(
                        context,
                        text = copiedMessage,
                    )
                },
                BottomSheetMenuItem(
                    content = {
                        val itemColor = if (isBookmarked) colorScheme.primary else LocalContentColor.current
                        Icon(
                            painter = painterResource(if (isBookmarked) R.drawable.ic_bookmark_check else R.drawable.ic_bookmark_plus),
                            contentDescription = null,
                            tint = itemColor,
                        )
                        Text(
                            text = if (isBookmarked) stringResource(R.string.added_to_bookmarks) else stringResource(R.string.add_to_bookmarks),
                            style = MaterialTheme.typography.bodyLarge,
                            color = itemColor,
                        )
                    },
                ) {
                    val mIsBookmarked = isBookmarked
                    scope.launch {
                        if (!mIsBookmarked) {
                            viewModel.repo.addUserBookmark(
                                UserBookmark(
                                    hadithId = item.hadithId,
                                    remark = "",
                                )
                            )
                        }

                        withContext(Dispatchers.Main) {
                            if (mIsBookmarked) {
                                bookmarkViewerData = BookmarkViewerData(
                                    hadithId = item.hadithId,
                                    openInReader = true,
                                )
                            }

                            onClose()
                        }
                    }
                },
                BottomSheetMenuItem(
                    content = {
                        val itemColor = if (isInCollection) colorScheme.primary else LocalContentColor.current

                        Icon(
                            painter = painterResource(R.drawable.ic_library),
                            contentDescription = null,
                            tint = itemColor,
                        )

                        Text(
                            modifier = Modifier.weight(1f),
                            text = stringResource(
                                if (isInCollection) R.string.added_to_collection else R.string.add_to_collection
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = itemColor,
                        )

                        if (isInCollection) {
                            Text(
                                text = collectionCount.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .background(
                                        color = colorScheme.primaryContainer,
                                        shape = MaterialTheme.shapes.small,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    },
                ) {
                    addToCollectionRequest = item.hadithId
                    onClose()
                },
            )
        },
    )
}
