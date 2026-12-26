package com.alfaazplus.sunnah.ui.components.reader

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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserBookmark
import com.alfaazplus.sunnah.db.relations.BookWithTranslation
import com.alfaazplus.sunnah.db.relations.CollectionWithTranslation
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.helpers.HadithHelper
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheetMenu
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheetMenuItem
import com.alfaazplus.sunnah.ui.components.library.BookmarkTab
import com.alfaazplus.sunnah.ui.components.library.BookmarkViewerData
import com.alfaazplus.sunnah.ui.helpers.NavigationHelper
import com.alfaazplus.sunnah.ui.utils.extension.copyToClipboard
import com.alfaazplus.sunnah.ui.utils.message.MessageUtils
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.viewModels.AppViewModel
import com.alfaazplus.sunnah.ui.viewModels.UserDataViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class HadithMenuData(
    val hwc: HadithWithContents,
    val cwt: CollectionWithTranslation?,
    val bwt: BookWithTranslation?,
)

@Composable
fun HadithMenu(
    hadithId: Int?,
    onClose: () -> Unit,
) {
    if (hadithId != null) {
        Content(
            hadithId,
            onClose
        )
    }
}

@Composable
private fun Content(
    hadithId: Int,
    onClose: () -> Unit,
    appVm: AppViewModel = hiltViewModel(),
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    val isBookmarked by viewModel
        .isBookmarked(hadithId)
        .collectAsState()

    val collectionCount by viewModel
        .getCollectionCount(hadithId)
        .collectAsState()

    val isInCollection = collectionCount > 0

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val actions = LocalHadithActions.current
    val translationLangCode = ReaderPreferences.observeHadithTranslation()

    val d by produceState<HadithMenuData?>(
        null,
        hadithId,
        translationLangCode
    ) {
        val hwc = appVm.repo.getHadithById(
            hadithId,
            translationLangCode
        ) ?: return@produceState
        val cwt = appVm.repo.getCollectionById(
            hwc.collectionId,
            translationLangCode
        )
        val bwt = appVm.repo.getBookById(
            hwc.bookId,
            translationLangCode
        )

        value = HadithMenuData(
            hwc,
            cwt,
            bwt
        )
    }

    val data = d

    BottomSheetMenu(
        isOpen = true,
        isLoading = data == null,
        title = stringResource(R.string.hadith_options),
        onDismiss = onClose,
        items = {
            if (data == null) {
                emptyList()
            } else {
                listOf(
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
                                        hadithId = hadithId,
                                        remark = "",
                                    )
                                )
                            }

                            withContext(Dispatchers.Main) {
                                if (mIsBookmarked) {
                                    actions.onBookmarkViewerRequest(
                                        BookmarkViewerData(
                                            hadithId,
                                            initialTab = BookmarkTab.Note,
                                            openInReader = false,
                                        )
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
                        actions.onAddToCollectionRequest(hadithId)
                        onClose()
                    },
                    BottomSheetMenuItem(
                        text = stringResource(R.string.share_this_hadith),
                        icon = R.drawable.ic_share,
                    ) {
                        HadithHelper.shareHadith(
                            context,
                            hwc = data.hwc,
                            collectionName = data.cwt?.getTitlePair(translationLangCode),
                            bookName = data.bwt?.getTitlePair(translationLangCode),
                            translationLangCode = translationLangCode,
                        )

                        onClose()
                    },
                    BottomSheetMenuItem(
                        text = stringResource(R.string.report_issue),
                        icon = R.drawable.ic_flag,
                    ) {
                        context.copyToClipboard(data.hwc.hadithId.toString())
                        MessageUtils.showClipboardMessage(
                            context,
                            resources.getString(R.string.paste_reference_github_issue)
                        )
                        NavigationHelper.openGithubIssuesHadithReport(context)

                        onClose()
                    },
                )
            }
        },
    )
}
