package com.alfaazplus.sunnah.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.backup.AutoBackup
import com.alfaazplus.sunnah.backup.BACKUP_FILE_NAME
import com.alfaazplus.sunnah.backup.BACKUP_MIME_TYPE
import com.alfaazplus.sunnah.backup.BackupDocuments
import com.alfaazplus.sunnah.backup.BackupPreferences
import com.alfaazplus.sunnah.backup.ExportKeys
import com.alfaazplus.sunnah.backup.exportBackup
import com.alfaazplus.sunnah.backup.importBackup
import com.alfaazplus.sunnah.backup.writeExport
import com.alfaazplus.sunnah.ui.components.common.AlertCard
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.ListItem
import com.alfaazplus.sunnah.ui.components.common.SwitchItem
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialog
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogAction
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogActionStyle
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.utils.message.MessageUtils
import com.alfaazplus.sunnah.ui.viewModels.UserDataViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class BackupOption(
    val key: String,
    val title: Int,
    val description: Int,
    val icon: Int,
)

private val exportSelectionSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

private fun backupOptions(forExport: Boolean) = listOf(
    BackupOption(
        ExportKeys.SETTINGS,
        R.string.settings,
        if (forExport) R.string.backup_export_settings else R.string.backup_import_settings,
        R.drawable.ic_settings,
    ),
    BackupOption(
        ExportKeys.BOOKMARKS,
        R.string.bookmarks,
        if (forExport) R.string.backup_export_bookmarks else R.string.backup_import_bookmarks,
        R.drawable.ic_bookmark,
    ),
    BackupOption(
        ExportKeys.COLLECTIONS,
        R.string.collections,
        if (forExport) R.string.backup_export_collections else R.string.backup_import_collections,
        R.drawable.ic_library,
    ),
)

private val scopeKeys = listOf(ExportKeys.SETTINGS, ExportKeys.BOOKMARKS, ExportKeys.COLLECTIONS)

private fun selectedScopes(selected: Set<String>): Map<String, Boolean> {
    return scopeKeys.associateWith { it in selected }
}

@Composable
fun BackupScreen(
    viewModel: UserDataViewModel = hiltViewModel(),
) {
    val tabs = listOf(R.string.backup_export, R.string.backup_import)
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val autoBackupEnabled = BackupPreferences.observeEnabled()
    var autoBackupOpen by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(R.string.backup_restore),
                actions = {
                    IconButton(onClick = { autoBackupOpen = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_auto_backup),
                            contentDescription = stringResource(R.string.auto_backup),
                            tint = if (autoBackupEnabled) colorScheme.primary else colorScheme.onSurface,
                        )
                    }
                },
                shadowElevation = 0.dp,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = colorScheme.surfaceContainer,
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        text = { Text(stringResource(title), style = typography.labelLarge) },
                        selected = pagerState.currentPage == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        selectedContentColor = colorScheme.primary,
                        unselectedContentColor = colorScheme.onSurface,
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
            ) { page ->
                if (page == 0) ExportPage(viewModel)
                if (page == 1) ImportPage(viewModel)
            }
        }
    }

    AutoBackupSheet(
        isOpen = autoBackupOpen,
        repository = viewModel.repo,
        onDismiss = { autoBackupOpen = false },
    )
}

@Composable
private fun ExportPage(viewModel: UserDataViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportBytes = remember { mutableStateOf(ByteArray(0)) }
    var selectedItems by rememberSaveable(stateSaver = exportSelectionSaver) {
        mutableStateOf(setOf<String>())
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            writeExport(context, uri.toString(), exportBytes.value)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            CategorySelection(
                forExport = true,
                selectedItems = selectedItems,
                onSelectedItemsChange = { selectedItems = it },
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        Button(
            onClick = {
                scope.launch(Dispatchers.IO) {
                    val bytes = exportBackup(context, selectedScopes(selectedItems), viewModel.repo)
                        ?: return@launch
                    withContext(Dispatchers.Main) {
                        exportBytes.value = bytes
                        createDocument.launch(BACKUP_FILE_NAME)
                    }
                }
            },
            enabled = selectedItems.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .height(52.dp),
        ) {
            Text(stringResource(R.string.backup_export_selected, selectedItems.size))
        }
    }
}

@Composable
private fun ImportPage(viewModel: UserDataViewModel) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    var importLocation by rememberSaveable { mutableStateOf<String?>(null) }
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedItems by rememberSaveable(stateSaver = exportSelectionSaver) {
        mutableStateOf(setOf<String>())
    }
    var confirmImport by rememberSaveable { mutableStateOf(false) }

    val pickDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val location = uri?.toString()
        importLocation = location
        fileName = null
        if (location == null) return@rememberLauncherForActivityResult

        scope.launch(Dispatchers.IO) {
            val name = BackupDocuments.label(appContext, location)
            withContext(Dispatchers.Main) {
                if (importLocation == location) fileName = name
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(
            onClick = {
                pickDocument.launch(arrayOf("application/json", "application/gzip", "application/x-gzip", "*/*"))
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.col_folder_open),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = when {
                    importLocation == null -> stringResource(R.string.backup_select_file)
                    else -> fileName ?: BACKUP_FILE_NAME
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        if (importLocation != null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                CategorySelection(
                    forExport = false,
                    selectedItems = selectedItems,
                    onSelectedItemsChange = { selectedItems = it },
                )
                if (ExportKeys.SETTINGS in selectedItems) {
                    Spacer(modifier = Modifier.height(16.dp))
                    AlertCard {
                        Text(
                            text = stringResource(R.string.backup_import_settings_warning),
                            style = typography.bodyMedium,
                        )
                    }
                }
            }

            Button(
                onClick = { confirmImport = true },
                enabled = selectedItems.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .height(52.dp),
            ) {
                Text(stringResource(R.string.backup_import_selected, selectedItems.size))
            }
        }
    }

    if (confirmImport) {
        AlertDialog(
            isOpen = true,
            onClose = { confirmImport = false },
            title = stringResource(R.string.backup_confirm_import),
            actions = listOf(
                AlertDialogAction(text = stringResource(R.string.cancel)),
                AlertDialogAction(
                    text = stringResource(R.string.backup_import),
                    style = AlertDialogActionStyle.Primary,
                    onClick = {
                        val location = importLocation
                        confirmImport = false
                        if (location != null) {
                            scope.launch(Dispatchers.IO) {
                                importBackup(context, location, selectedScopes(selectedItems), viewModel.repo)
                            }
                        }
                    },
                ),
            ),
        ) {
            if (ExportKeys.SETTINGS in selectedItems) {
                Text(
                    text = stringResource(R.string.backup_import_settings_warning),
                    style = typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun AutoBackupSheet(
    isOpen: Boolean,
    repository: com.alfaazplus.sunnah.repository.userdata.UserRepository,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val enabled = BackupPreferences.observeEnabled()
    val documentPath = BackupPreferences.observeDocumentPath()
    var fileName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(documentPath) {
        fileName = null
        if (documentPath.isBlank()) return@LaunchedEffect

        fileName = withContext(Dispatchers.IO) {
            AutoBackup.ensureAvailable(appContext)
            if (BackupDocuments.canAccess(appContext, documentPath)) {
                BackupDocuments.label(appContext, documentPath)
            } else {
                null
            }
        }
    }

    val pickFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val saved = try {
                AutoBackup.enable(appContext, uri.toString(), repository)
            } catch (error: Exception) {
                Logger.saveError(error, "AutoBackupSheet")
                false
            }
            withContext(Dispatchers.Main) {
                MessageUtils.showToast(
                    context,
                    if (saved) R.string.auto_backup_saved else R.string.auto_backup_failed,
                    Toast.LENGTH_LONG,
                )
            }
        }
    }

    BottomSheet(
        isOpen = isOpen,
        onDismiss = onDismiss,
        icon = R.drawable.ic_auto_backup,
        title = stringResource(R.string.auto_backup),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        ) {
            AlertCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = stringResource(R.string.auto_backup_details),
                    style = typography.bodyMedium,
                )
            }

            SwitchItem(
                modifier = Modifier.padding(8.dp),
                title = R.string.auto_backup,
                subtitle = if (enabled) R.string.enabled else R.string.disabled,
                checked = enabled,
                onCheckedChange = { checked ->
                    if (checked) {
                        pickFile.launch(BACKUP_FILE_NAME)
                    } else {
                        scope.launch(Dispatchers.IO) { AutoBackup.disable(appContext) }
                    }
                },
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = shapes.medium,
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
            ) {
                Column {
                    BackupInfoRow(
                        label = stringResource(R.string.auto_backup_file),
                        value = fileName ?: stringResource(R.string.auto_backup_no_file),
                    )
                    HorizontalDivider(color = colorScheme.outlineVariant)
                    BackupInfoRow(
                        label = stringResource(R.string.auto_backup_schedule),
                        value = stringResource(R.string.auto_backup_schedule_value),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val opened = documentPath.isNotBlank() && BackupDocuments.open(context, documentPath)
                        if (!opened) {
                            MessageUtils.showToast(context, R.string.auto_backup_open_failed, Toast.LENGTH_LONG)
                        }
                    },
                    enabled = fileName != null,
                ) {
                    Text(stringResource(R.string.auto_backup_view_file))
                }
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = { pickFile.launch(BACKUP_FILE_NAME) },
                ) {
                    Text(stringResource(R.string.auto_backup_change_file))
                }
            }
        }
    }
}

@Composable
private fun BackupInfoRow(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
        Text(text = value, style = typography.bodyLarge)
    }
}

@Composable
private fun CategorySelection(
    forExport: Boolean,
    selectedItems: Set<String>,
    onSelectedItemsChange: (Set<String>) -> Unit,
) {
    val options = backupOptions(forExport)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.medium,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
    ) {
        Column {
            options.forEachIndexed { index, option ->
                ListItem(
                    title = option.title,
                    subtitle = option.description,
                    leading = {
                        Icon(
                            painter = painterResource(option.icon),
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                        )
                    },
                    trailing = {
                        Switch(
                            checked = option.key in selectedItems,
                            onCheckedChange = { checked ->
                                onSelectedItemsChange(
                                    if (checked) selectedItems + option.key else selectedItems - option.key
                                )
                            },
                        )
                    },
                ) {
                    onSelectedItemsChange(
                        if (option.key in selectedItems) selectedItems - option.key else selectedItems + option.key
                    )
                }

                if (index < options.lastIndex) {
                    HorizontalDivider(color = colorScheme.outlineVariant)
                }
            }
        }
    }
}
