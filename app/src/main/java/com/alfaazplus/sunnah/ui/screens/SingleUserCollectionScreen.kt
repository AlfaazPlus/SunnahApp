package com.alfaazplus.sunnah.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollection
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialog
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogAction
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogActionStyle
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheetMenu
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheetMenuItem
import com.alfaazplus.sunnah.ui.components.library.CreateUpdateCollectionSheet
import com.alfaazplus.sunnah.ui.components.library.collectionIcon
import com.alfaazplus.sunnah.ui.models.userdata.UserCollectionItemNormalized
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.formatDateTimeShort
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.text.textDirectionForLang
import com.alfaazplus.sunnah.ui.viewModels.UserDataViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date


@Composable
fun SingleUserCollectionScreen(
    userCollectionId: Long,
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    var showDeleteAlert by remember { mutableStateOf(false) }
    var showUpdateCollectionSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val navController = LocalNavHostController.current

    val scope = rememberCoroutineScope()

    val uCollection by viewModel.repo
        .observeUserCollectionById(userCollectionId)
        .collectAsState(null)

    val bgColor = remember(uCollection?.color) {
        uCollection?.color?.let { Color(it.toColorInt()) } ?: Color.DarkGray
    }

    val isDarkHeader = bgColor.luminance() < 0.5f
    val textColor = if (isDarkHeader) Color.White else Color.Black
    val isDarkTheme = ThemeUtils.observeDarkTheme()

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(isDarkTheme, isDarkHeader) {
            val window = (view.context as Activity).window
            val controller = WindowCompat.getInsetsController(window, view)

            controller.isAppearanceLightNavigationBars = !isDarkHeader
            controller.isAppearanceLightStatusBars = !isDarkHeader

            onDispose {
                controller.isAppearanceLightNavigationBars = isDarkTheme
                controller.isAppearanceLightStatusBars = isDarkTheme
            }
        }
    }

    val userCollection = uCollection ?: return

    Scaffold(
        topBar = {
            AppBar(
                titleContent = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(collectionIcon(userCollection.iconKey)),
                            contentDescription = null,
                            tint = textColor,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(userCollection.name)
                    }
                },
                containerColor = bgColor,
                contentColor = textColor,
                actions = {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ellipsis_vertical),
                            contentDescription = stringResource(R.string.more_options),
                            tint = textColor,
                        )
                    }

                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit)) },
                            leadingIcon = {
                                Icon(painterResource(R.drawable.pencil_line), contentDescription = null)
                            },
                            onClick = {
                                showUpdateCollectionSheet = true
                                showMoreMenu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            leadingIcon = {
                                Icon(painterResource(R.drawable.ic_delete), contentDescription = null)
                            },
                            onClick = {
                                showDeleteAlert = true
                                showMoreMenu = false
                            },
                        )
                    }
                },
                shadowElevation = 0.dp,
            )
        },
    ) { paddingValues ->
        Content(
            paddingValues,
            userCollection,
            bgColor,
            textColor,
        )
    }

    CreateUpdateCollectionSheet(
        showUpdateCollectionSheet,
        onClose = { showUpdateCollectionSheet = false },
        collectionToUpdate = userCollection,
    )

    AlertDialog(
        isOpen = showDeleteAlert,
        onClose = { showDeleteAlert = false },
        title = stringResource(R.string.delete_collection),
        actions = listOf(
            AlertDialogAction(
                text = stringResource(R.string.cancel),
            ),
            AlertDialogAction(
                text = stringResource(R.string.delete),
                style = AlertDialogActionStyle.Danger,
                onClick = {
                    navController.popBackStack()

                    scope.launch {
                        viewModel.repo.deleteUserCollection(userCollectionId)

                        withContext(Dispatchers.Main) {
                            Toast
                                .makeText(context, R.string.msg_collection_deleted, Toast.LENGTH_LONG)
                                .show()
                        }
                    }
                },
            ),
        ),
        content = {
            Text(
                text = stringResource(R.string.msg_delete_user_collection),
            )
        },
    )
}

@Composable
private fun Content(
    paddingValues: PaddingValues,
    userCollection: UserCollection,
    bgColor: Color,
    textColor: Color,
    viewModel: UserDataViewModel = hiltViewModel(),
) {

    LaunchedEffect(userCollection.id) {
        viewModel.loadCollectionItems(userCollection.id)
    }

    val collectionItems by viewModel.collectionItems.collectAsState()

    val gradientColors = listOf(
        bgColor,
        bgColor,
        colorScheme.background,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (collectionItems.isEmpty()) 0.2f else 0.4f)
                .background(
                    brush = Brush.verticalGradient(gradientColors),
                ),
        )

        if (collectionItems.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = colorScheme.surface,
                    contentColor = colorScheme.onSurface,
                ),
            ) {
                Icon(
                    painter = painterResource(collectionIcon(userCollection.iconKey)),
                    contentDescription = null,
                    modifier = Modifier
                        .size(64.dp)
                        .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 8.dp)
                        .align(Alignment.CenterHorizontally),
                )

                Text(
                    text = stringResource(R.string.no_collection_items),
                    modifier = Modifier
                        .padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 8.dp)
                        .align(Alignment.CenterHorizontally),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            CollectionItems(
                header = {
                    if (!userCollection.description.isNullOrBlank()) {
                        Text(
                            text = userCollection.description,
                            color = textColor,
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                    }

                    Text(
                        formatDateTimeShort(userCollection.updatedAt),
                        color = textColor,
                        style = typography.labelMedium,
                        modifier = Modifier.alpha(0.8f),
                        fontStyle = FontStyle.Italic,
                    )
                },
                collectionItems = collectionItems,
            )
        }
    }
}

@Composable
private fun CollectionItems(
    collectionItems: List<UserCollectionItemNormalized>,
    header: @Composable () -> Unit,
) {
    val navController = LocalNavHostController.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(
            start = 16.dp, top = 16.dp, end = 16.dp, bottom = 128.dp
        ),
    ) {
        item { header() }
        items(collectionItems.size) { index ->
            CollectionItemCard(collectionItems[index]) { item ->
                val bookId = item.ui.hwc?.bookId ?: return@CollectionItemCard
                navController.navigate(
                    Routes.READER.args(
                        bookId,
                        item.item.hadithId,
                    )
                )
            }
        }
    }
}


@Composable
private fun CollectionItemCard(
    item: UserCollectionItemNormalized,
    onClick: (UserCollectionItemNormalized) -> Unit,
) {
    var isMenuOpen by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = colorScheme.surface,
            contentColor = colorScheme.onSurface,
        ),
        border = CardDefaults.outlinedCardBorder(),
        onClick = { onClick(item) },
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberingCard(
                    numbering = item.ui.numbering,
                )

                Spacer(modifier = Modifier.weight(1f))

                IconButton(
                    modifier = Modifier
                        .padding(0.dp)
                        .size(32.dp),
                    onClick = {
                        isMenuOpen = true
                    },
                ) {
                    Icon(
                        modifier = Modifier.padding(6.dp),
                        painter = painterResource(R.drawable.ic_ellipsis_vertical),
                        contentDescription = stringResource(R.string.desc_hadith_options),
                    )
                }
            }

            if (!item.ui.translationText.isNullOrEmpty()) {
                Text(
                    text = item.ui.translationText,
                    style = typography.bodyMedium,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    CollectionItemMenu(
        item = item,
        isOpen = isMenuOpen,
        onClose = { isMenuOpen = false },
    )
}

@Composable
fun NumberingCard(
    numbering: AnnotatedString,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = numbering,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CollectionItemMenu(
    item: UserCollectionItemNormalized,
    isOpen: Boolean,
    onClose: () -> Unit,
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    val scope = rememberCoroutineScope()
    var showRemoveConfirmation by remember(item.item.id) { mutableStateOf(false) }

    BottomSheetMenu(
        title = item.ui.numbering.toString(),
        titleStyle = TextStyle(textDirection = textDirectionForLang(item.ui.langCode)),
        isOpen = isOpen,
        onDismiss = onClose,
        headerArrangement = Arrangement.Center,
        items = {
            listOf(
                BottomSheetMenuItem(
                    text = stringResource(R.string.remove_from_collection),
                    icon = R.drawable.ic_delete,
                ) {
                    showRemoveConfirmation = true
                },
            )
        },
    )

    AlertDialog(
        isOpen = showRemoveConfirmation,
        onClose = { showRemoveConfirmation = false },
        title = stringResource(R.string.confirm_remove_hadith_from_collection),
        actions = listOf(
            AlertDialogAction(text = stringResource(R.string.cancel)),
            AlertDialogAction(
                text = stringResource(R.string.remove_from_collection),
                style = AlertDialogActionStyle.Danger,
                onClick = {
                    scope.launch {
                        viewModel.repo.removeItemFromUserCollections(
                            userCollectionIds = listOf(item.item.userCollectionId),
                            hadithId = item.item.hadithId,
                        )
                        viewModel.repo.dao.updateUserCollectionsTimestamp(
                            ids = listOf(item.item.userCollectionId),
                            updatedAt = Date(),
                        )
                        onClose()
                    }
                },
            ),
        ),
    )
}
