package com.alfaazplus.sunnah.ui.components.library

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.common.TextButton
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialog
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogAction
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogActionStyle
import com.alfaazplus.sunnah.ui.components.dialogs.ModalBottomSheetHost
import com.alfaazplus.sunnah.ui.components.reader.HadithActionBarMode
import com.alfaazplus.sunnah.ui.components.reader.HadithItemView
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.components.reader.ReaderProvider
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.models.userdata.UserDataUserItem
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.ReaderChangeManager
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import com.alfaazplus.sunnah.ui.viewModels.AppViewModel
import com.alfaazplus.sunnah.ui.viewModels.UserDataViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date


data class BookmarkViewerData(
    val hadithId: Int,
    val openInReader: Boolean,
    val initialTab: BookmarkTab? = null,
)

enum class BookmarkTab {
    Note,
    Hadith,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarkViewerSheet(
    data: BookmarkViewerData?,
    onClose: () -> Unit,
) {
    var activeData by remember { mutableStateOf(data) }
    if (data != null) {
        activeData = data
    }

    ModalBottomSheetHost(
        isOpen = data != null,
        onDismiss = onClose,
    ) { sheetState, onDismissRequest ->
        val currentData = activeData ?: return@ModalBottomSheetHost

        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            containerColor = colorScheme.surface,
            contentColor = colorScheme.onSurface,
            dragHandle = {},
        ) {
            Content(
                data = currentData,
                onClose = onClose,
            )
        }
    }
}


@Composable
private fun Content(
    data: BookmarkViewerData,
    onClose: () -> Unit,
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    val hadithId = data.hadithId
    val hadithUi = remember(hadithId) { mutableStateOf<ReaderLayoutItem.HadithUI?>(null) }
    val isHadithLoading = remember(hadithId) { mutableStateOf(true) }
    val translationLangCode = ReaderPreferences.observeHadithTranslation()

    val hadithItem = produceState<UserDataUserItem?>(
        initialValue = null,
        hadithId,
        translationLangCode,
    ) {
        value = viewModel.getBookmarkViewerItem(hadithId)
    }.value

    val oBookmark by viewModel.repo
        .observeUserBookmark(hadithId)
        .collectAsState(initial = null)

    val bookmark = oBookmark ?: return
    var isEditing by remember(data) { mutableStateOf(false) }
    var note by remember(bookmark.id) { mutableStateOf(bookmark.remark) }
    var showDeleteConfirm by remember(bookmark.id) { mutableStateOf(false) }
    var selectedTab by remember(
        data,
        bookmark.id
    ) {
        mutableStateOf(
            when {
                data.initialTab != null -> data.initialTab
                bookmark.remark.isNotBlank() -> BookmarkTab.Note
                else -> BookmarkTab.Hadith
            }
        )
    }

    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val navigator = LocalNavigator.current

    Column(
        modifier = Modifier.fillMaxHeight(0.9f),
    ) {
        BookmarkHeader(
            numbering = hadithItem?.numbering ?: AnnotatedString(""),
            bookTitle = hadithItem?.bookTitle.orEmpty(),
            onDelete = { showDeleteConfirm = true },
        )

        SecondaryTabRow(selectedTabIndex = selectedTab.ordinal) {
            Tab(
                selected = selectedTab == BookmarkTab.Note,
                onClick = { selectedTab = BookmarkTab.Note },
                text = { Text(stringResource(R.string.note)) })

            Tab(
                selected = selectedTab == BookmarkTab.Hadith,
                onClick = { selectedTab = BookmarkTab.Hadith },
                text = { Text(stringResource(R.string.hadiths)) })
        }

        HorizontalDivider()

        when (selectedTab) {
            BookmarkTab.Note -> {
                BookmarkNoteTab(
                    note = note,
                    editing = isEditing,
                    focusRequester = focusRequester,
                    onEdit = { isEditing = true },
                    onNoteChange = { note = it },
                    onDone = {
                        scope.launch {
                            viewModel.repo.updateUserBookmark(
                                bookmark.copy(
                                    remark = note,
                                    updatedAt = Date()
                                )
                            )
                        }
                        isEditing = false
                    },
                )
            }

            BookmarkTab.Hadith -> BookmarkHadithTab(
                hadithId = hadithId,
                item = hadithUi,
                isLoading = isHadithLoading,
                modifier = Modifier.weight(1f),
            )
        }

        if (!isEditing && data.openInReader) {
            TextButton(
                text = stringResource(R.string.open_in_reader),
                fullWidth = true,
                modifier = Modifier.padding(16.dp),
            ) {
                val bookId = hadithItem?.hwc?.bookId ?: return@TextButton
                navigator.navigate(
                    AppRoute.Reader(
                        bookId = bookId,
                        hadithId = hadithId,
                    ),
                )
            }
        }
    }


    AlertDialog(
        isOpen = showDeleteConfirm,
        onClose = { showDeleteConfirm = false },
        title = stringResource(R.string.delete_bookmark_confirmation),
        actions = listOf(
            AlertDialogAction(text = stringResource(R.string.cancel)),
            AlertDialogAction(
                text = stringResource(R.string.delete),
                style = AlertDialogActionStyle.Danger,
                onClick = {
                    scope.launch {
                        viewModel.repo.deleteUserBookmark(bookmark.id)
                        onClose()
                    }
                },
            ),
        ),
        content = { Text(stringResource(R.string.action_cannot_be_undone)) },
    )
}

@Composable
private fun BookmarkHeader(
    numbering: AnnotatedString,
    bookTitle: String,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 16.dp,
                vertical = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = numbering,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
            )

            Text(
                text = bookTitle,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.basicMarquee()
            )
        }

        IconButton(onClick = onDelete) {
            Icon(
                painterResource(R.drawable.ic_delete),
                stringResource(R.string.remove),
                tint = colorScheme.error,
            )
        }
    }
}

@Composable
private fun BookmarkNoteTab(
    note: String,
    editing: Boolean,
    focusRequester: FocusRequester,
    onEdit: () -> Unit,
    onNoteChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = 16.dp,
                vertical = 16.dp
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.note),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.TextButton(onClick = if (editing) onDone else onEdit) {
                Text(stringResource(if (editing) R.string.done else R.string.edit))
            }
        }

        if (editing) {
            OutlinedTextField(
                value = note,
                onValueChange = onNoteChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 150.dp)
                    .focusRequester(focusRequester),
                placeholder = { Text(stringResource(R.string.optional_note)) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
            )
        } else {
            val hasNote = note.isNotBlank()
            Text(
                text = if (hasNote) note else stringResource(R.string.no_note),
                style = MaterialTheme.typography.bodyLarge,
                color = if (hasNote) colorScheme.onSurface else colorScheme.onSurface.alpha(0.6f),
                fontStyle = if (hasNote) FontStyle.Normal else FontStyle.Italic,
            )
        }
    }
}

@Composable
private fun BookmarkHadithTab(
    hadithId: Int,
    item: MutableState<ReaderLayoutItem.HadithUI?>,
    isLoading: MutableState<Boolean>,
    modifier: Modifier = Modifier,
    appViewModel: AppViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val colors = colorScheme

    ReaderProvider {
        val hadithActions = LocalHadithActions.current

        LaunchedEffect(
            hadithId,
            hadithActions,
            colors
        ) {
            ReaderChangeManager
                .changeFlow()
                .collectLatest { config ->
                    isLoading.value = true

                    item.value = withContext(Dispatchers.IO) {
                        ReaderItemsBuilder
                            .buildQuickReferenceItems(
                                repo = appViewModel.repo,
                                hadithIds = listOf(hadithId),
                                params = TextBuilderParams(
                                    uiConfig = ComposeUiConfig(
                                        context,
                                        colors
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
                                ),
                            )
                            .firstOrNull()
                    }

                    isLoading.value = false
                }
        }

        Box(modifier = modifier.fillMaxWidth()) {
            when {
                isLoading.value -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Loader()
                }

                item.value != null -> androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val hadith = item.value ?: return@LazyColumn
                    item(key = hadith.key) {
                        HadithItemView(
                            hadithUi = hadith,
                            isVertical = true,
                            actionBarMode = HadithActionBarMode.Minimal,
                        )
                    }
                }

                else -> Text(
                    text = stringResource(R.string.quick_reference_not_found),
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
