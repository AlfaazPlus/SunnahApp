package com.alfaazplus.sunnah.ui.components.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionItem
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionWithCount
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.common.SearchTextField
import com.alfaazplus.sunnah.ui.screens.main.CollectionsEmptyState
import com.alfaazplus.sunnah.ui.viewModels.UserDataViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToCollectionSheet(
    hadithId: String?,
    onClose: () -> Unit,
) {
    var showCreateCollectionSheet by remember { mutableStateOf(false) }
    CreateUpdateCollectionSheet(
        showCreateCollectionSheet,
        onClose = {
            showCreateCollectionSheet = false
        },
    )

    val sheetState = rememberModalBottomSheetState(true) { sheetValue ->
        when (sheetValue) {
            SheetValue.Hidden -> false
            SheetValue.Expanded,
            SheetValue.PartiallyExpanded,
                -> true
        }
    }

    if (hadithId == null) {
        return
    }

    ModalBottomSheet(
        onDismissRequest = {
            onClose()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = false,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 24.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 8.dp
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.add_to_collection),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = { showCreateCollectionSheet = true }) {
                Text(stringResource(R.string.create))
            }
        }

        Content(
            hadithId = hadithId,
            onClose = onClose,
            onCreateCollection = { showCreateCollectionSheet = true },
        )
    }
}


@Composable
private fun Content(
    hadithId: String,
    onClose: () -> Unit,
    onCreateCollection: () -> Unit,
    viewModel: UserDataViewModel = hiltViewModel(),
) {

    var initialCollectionIds by remember { mutableStateOf(setOf<Long>()) }
    var selectedCollectionIds by remember { mutableStateOf(setOf<Long>()) }
    var searchQuery by remember { mutableStateOf("") }
    var debouncedSearchQuery by remember { mutableStateOf("") }

    LaunchedEffect(searchQuery) {
        delay(250.milliseconds)
        debouncedSearchQuery = searchQuery
    }

    val collectionsFlow = remember(
        viewModel,
        debouncedSearchQuery
    ) {
        viewModel.searchUserCollections(debouncedSearchQuery)
    }
    val uCollections by collectionsFlow.collectAsState(initial = null)
    val userCollections = uCollections

    val scope = rememberCoroutineScope()

    LaunchedEffect(hadithId) {
        viewModel.repo
            .loadCollectionsForHadith(hadithId)
            .collect { items ->
                val currentSelectionIds = items
                    .map { it.id }
                    .toSet()

                initialCollectionIds = currentSelectionIds
                selectedCollectionIds = currentSelectionIds
            }
    }

    val isDeleting = initialCollectionIds.isNotEmpty() && selectedCollectionIds.isEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        SearchTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.padding(
                horizontal = 16.dp,
                vertical = 8.dp
            ),
            singleLine = true,
        )

        if (userCollections == null) {
            Box(
                modifier = Modifier.padding(36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Loader()
            }
        } else if (userCollections.isEmpty()) {
            if (searchQuery.isEmpty()) {
                CollectionsEmptyState(onCreateCollection = onCreateCollection)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.no_results_found),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                items(
                    userCollections.size,
                    key = { userCollections[it].collection.id }) { index ->
                    val collection = userCollections[index]
                    CollectionPickerRow(
                        collection = collection,
                        checked = collection.collection.id in selectedCollectionIds,
                        onToggle = {
                            selectedCollectionIds = if (collection.collection.id in selectedCollectionIds) {
                                selectedCollectionIds - collection.collection.id
                            } else {
                                selectedCollectionIds + collection.collection.id
                            }
                        },
                    )
                }
            }
        }
    }

    Button(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 16.dp,
                vertical = 8.dp
            ),
        onClick = {
            scope.launch {
                val removedCollectionIds = initialCollectionIds - selectedCollectionIds
                val addedOrUpdatedCollectionIds = selectedCollectionIds

                viewModel.repo.removeItemFromUserCollections(
                    userCollectionIds = removedCollectionIds.toList(),
                    hadithId = hadithId,
                )

                addedOrUpdatedCollectionIds.forEach {
                    viewModel.repo.addUserCollectionItem(
                        UserCollectionItem(
                            userCollectionId = it,
                            hadithId = hadithId,
                            remark = ""
                        )
                    )
                }

                val updateIds = (removedCollectionIds + addedOrUpdatedCollectionIds).distinct()
                if (updateIds.isNotEmpty()) {
                    viewModel.repo.dao.updateUserCollectionsTimestamp(
                        ids = updateIds,
                        updatedAt = Date(),
                    )
                }

                onClose()
            }
        },
        enabled = isDeleting || selectedCollectionIds.isNotEmpty(),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isDeleting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            contentColor = if (isDeleting) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Text(
            if (isDeleting) stringResource(R.string.remove)
            else if (initialCollectionIds.isEmpty()) stringResource(R.string.add_to_collection)
            else stringResource(R.string.update),
        )
    }
}

@Composable
private fun CollectionPickerRow(
    collection: UserCollectionWithCount,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val userCollection = collection.collection
    val collectionColor = userCollection.color?.let { androidx.compose.ui.graphics.Color(it.toColorInt()) }
        ?: MaterialTheme.colorScheme.primary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(
                horizontal = 16.dp,
                vertical = 8.dp
            ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() })

        Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(12.dp),
            color = collectionColor,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(collectionIcon(userCollection.iconKey)),
                    null,
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(22.dp)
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
                pluralStringResource(
                    R.plurals.item_count,
                    collection.itemsCount,
                    collection.itemsCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
