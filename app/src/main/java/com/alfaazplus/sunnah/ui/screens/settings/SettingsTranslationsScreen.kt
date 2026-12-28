package com.alfaazplus.sunnah.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.helpers.BundleErrorCode
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.rememberWavyStroke
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialog
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogAction
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogActionStyle
import com.alfaazplus.sunnah.ui.components.dialogs.SimpleTooltip
import com.alfaazplus.sunnah.ui.components.settings.ListItemCategoryLabel
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupCard
import com.alfaazplus.sunnah.ui.components.settings.SettingsGroupDivider
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioButton
import com.alfaazplus.sunnah.ui.components.settings.SettingsRadioCard
import com.alfaazplus.sunnah.ui.utils.app.LocalAppLocale
import com.alfaazplus.sunnah.ui.utils.managers.ResourceDownloadStatus
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import com.alfaazplus.sunnah.ui.viewModels.TranslationDownloadViewModel
import com.alfaazplus.sunnah.ui.viewModels.TranslationUiModel
import com.alfaazplus.sunnah.ui.components.common.IconButton as AppIconButton

@Composable
fun SettingsTranslationsScreen(
    downloadVm: TranslationDownloadViewModel = hiltViewModel(),
) {
    val uiState by downloadVm.uiState.collectAsStateWithLifecycle()
    var deleteDialogData by remember { mutableStateOf<TranslationUiModel?>(null) }
    var offerFollowDownload by remember { mutableStateOf(false) }
    val downloadStates = uiState.downloadStates

    val isAnyDownloading = remember(downloadStates) {
        downloadStates.values.any {
            it is ResourceDownloadStatus.Started || it is ResourceDownloadStatus.InProgress
        }
    }

    val [installedRows, availableRows, comingSoonRows] = remember(uiState.rows) {
        val installed = mutableListOf<TranslationUiModel>()
        val available = mutableListOf<TranslationUiModel>()
        val comingSoon = mutableListOf<TranslationUiModel>()

        uiState.rows.forEach { row ->
            when {
                row.isComingSoon -> comingSoon.add(row)
                row.isDownloaded || TranslationUtils.isBuiltInTranslation(row.id) -> installed.add(row)
                else -> available.add(row)
            }
        }

        Triple(installed, available, comingSoon)
    }

    val appLocale = LocalAppLocale.current.platformLocale
    val appLanguageLabel = remember(appLocale) {
        appLocale
            .getDisplayLanguage(appLocale)
            .replaceFirstChar { it.uppercase(appLocale) }
    }
    val followAppLanguageReady = downloadVm.isFollowAppLanguageReady()
    val followAppLanguageSelected = uiState.followAppLanguage && followAppLanguageReady
    val followDownloadRow = downloadVm.matchingAppLanguageRow()

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(R.string.selectTranslation),
                actions = {
                    val refreshLabel = stringResource(R.string.refresh)

                    SimpleTooltip(text = refreshLabel) {
                        IconButton(
                            onClick = downloadVm::refreshCatalog,
                            enabled = !uiState.isRefreshing && !isAnyDownloading,
                        ) {
                            if (uiState.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_refresh),
                                    contentDescription = refreshLabel,
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 80.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "follow_app_language", contentType = "auto_card") {
                SettingsRadioCard(
                    title = stringResource(R.string.same_as_app_language),
                    subtitle = appLanguageLabel.ifBlank { null },
                    selected = followAppLanguageSelected,
                    onClick = {
                        if (followAppLanguageReady) {
                            downloadVm.selectFollowAppLanguage()
                        } else if (
                            followDownloadRow != null &&
                            !followDownloadRow.isComingSoon &&
                            !followDownloadRow.requiresAppUpdate
                        ) {
                            offerFollowDownload = true
                        }
                    },
                )
            }

            if (installedRows.isNotEmpty()) {
                item(key = "header_installed", contentType = "section_header") {
                    ListItemCategoryLabel(
                        title = stringResource(R.string.downloaded),
                    )
                }

                item(key = "card_installed", contentType = "group_card") {
                    SettingsGroupCard {
                        installedRows.forEachIndexed { index, row ->
                            val status = downloadStates[row.id] ?: ResourceDownloadStatus.Idle

                            InstalledTranslationRow(
                                row = row,
                                downloadStatus = status,
                                isSelected = !followAppLanguageSelected && row.id == uiState.selectedTranslation,
                                isAnyDownloading = isAnyDownloading,
                                onSelect = { downloadVm.selectLanguage(row.id) },
                                onUpdate = { downloadVm.startDownload(row.id) },
                                onRetryFonts = { downloadVm.retryFonts(row.id) },
                                onCancel = { downloadVm.cancelDownload(row.id) },
                                onDeleteRequest = { deleteDialogData = row },
                            )

                            if (index < installedRows.lastIndex) {
                                SettingsGroupDivider(startPadding = 52.dp)
                            }
                        }
                    }
                }
            }

            if (availableRows.isNotEmpty()) {
                item(key = "header_available", contentType = "section_header") {
                    ListItemCategoryLabel(
                        title = stringResource(R.string.available_to_download),
                    )
                }

                item(key = "card_available", contentType = "group_card") {
                    SettingsGroupCard {
                        availableRows.forEachIndexed { index, row ->
                            val status = downloadStates[row.id] ?: ResourceDownloadStatus.Idle

                            AvailableTranslationRow(
                                row = row,
                                downloadStatus = status,
                                isAnyDownloading = isAnyDownloading,
                                onDownload = { downloadVm.startDownload(row.id) },
                                onCancel = { downloadVm.cancelDownload(row.id) },
                            )

                            if (index < availableRows.lastIndex) {
                                SettingsGroupDivider(startPadding = 16.dp)
                            }
                        }
                    }
                }
            }

            if (comingSoonRows.isNotEmpty()) {
                item(key = "header_coming_soon", contentType = "section_header") {
                    ListItemCategoryLabel(
                        title = stringResource(R.string.comingSoon),
                    )
                }

                item(key = "card_coming_soon", contentType = "group_card") {
                    SettingsGroupCard {
                        comingSoonRows.forEachIndexed { index, row ->
                            ComingSoonRow(row = row)

                            if (index < comingSoonRows.lastIndex) {
                                SettingsGroupDivider(startPadding = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    AlertDialog(
        isOpen = deleteDialogData != null,
        onClose = { deleteDialogData = null },
        title = stringResource(R.string.deleteTranslation),
        actions = listOf(
            AlertDialogAction(
                text = stringResource(R.string.cancel),
            ),
            AlertDialogAction(
                text = stringResource(R.string.delete),
                style = AlertDialogActionStyle.Danger,
                dismissOnClick = false,
                onClick = {
                    if (deleteDialogData != null) {
                        downloadVm.deleteTranslation(deleteDialogData!!.id)
                    }

                    deleteDialogData = null
                },
            ),
        ),
    ) {
        Text(deleteDialogData?.title ?: "")
    }

    if (offerFollowDownload && followDownloadRow != null) {
        AlertDialog(
            isOpen = true,
            onClose = { offerFollowDownload = false },
            title = stringResource(R.string.download_language_resources_title, followDownloadRow.title),
            actions = listOf(
                AlertDialogAction(
                    text = stringResource(R.string.later),
                ),
                AlertDialogAction(
                    text = stringResource(R.string.download),
                    style = AlertDialogActionStyle.Primary,
                    onClick = {
                        downloadVm.downloadAndSelectFollowAppLanguage()
                    },
                ),
            ),
        ) {
            Text(
                text = stringResource(R.string.download_language_resources_msg, followDownloadRow.title),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurface,
            )
        }
    }

    val downloadError = uiState.downloadError
    if (downloadError != null) {
        DownloadErrorDialog(
            errorCode = downloadError.errorCode,
            onDismiss = downloadVm::dismissDownloadError,
            onRetry = { downloadVm.startDownload(downloadError.translationId) },
        )
    }
}

@Composable
private fun InstalledTranslationRow(
    row: TranslationUiModel,
    downloadStatus: ResourceDownloadStatus,
    isSelected: Boolean,
    isAnyDownloading: Boolean,
    onSelect: () -> Unit,
    onUpdate: () -> Unit,
    onRetryFonts: () -> Unit,
    onCancel: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val platformLocale = LocalAppLocale.current.platformLocale
    val isBuiltIn = TranslationUtils.isBuiltInTranslation(row.id)

    val subtitle = when {
        downloadStatus is ResourceDownloadStatus.InProgress -> String.format(
            platformLocale,
            "%1\$s %2\$d%%",
            stringResource(R.string.downloading),
            downloadStatus.progress,
        )

        downloadStatus is ResourceDownloadStatus.Started -> stringResource(R.string.downloading)
        downloadStatus is ResourceDownloadStatus.Failed -> stringResource(R.string.download_failed)
        row.requiresAppUpdate -> stringResource(R.string.updateApp)
        row.hasUpdate -> stringResource(R.string.updateAvailable)
        row.hasMissingFonts -> stringResource(R.string.download_fonts_pending)
        else -> null
    }

    val subtitleColor = when {
        downloadStatus is ResourceDownloadStatus.Failed -> colorScheme.error
        row.hasUpdate || row.hasMissingFonts -> colorScheme.primary
        else -> colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onSelect)
            .padding(
                start = 16.dp,
                end = if (isBuiltIn) 16.dp else 8.dp,
                top = 8.dp,
                bottom = 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SettingsRadioButton(
            selected = isSelected,
            onClick = onSelect,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (!isBuiltIn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (downloadStatus) {
                    is ResourceDownloadStatus.InProgress -> {
                        DownloadProgressControl(
                            progress = downloadStatus.progress,
                            onCancel = onCancel,
                        )
                    }

                    is ResourceDownloadStatus.Started -> {
                        DownloadStartedIndicator()
                    }

                    else -> {
                        if (row.hasUpdate && !row.requiresAppUpdate) {
                            AppIconButton(
                                painter = painterResource(R.drawable.ic_download),
                                small = true,
                                enabled = !isAnyDownloading,
                                tint = colorScheme.primary,
                                contentDescription = stringResource(R.string.update),
                                onClick = onUpdate,
                            )
                        } else if (row.hasMissingFonts) {
                            AppIconButton(
                                painter = painterResource(R.drawable.ic_download),
                                small = true,
                                enabled = !isAnyDownloading,
                                tint = colorScheme.primary,
                                contentDescription = stringResource(R.string.download_fonts_pending),
                                onClick = onRetryFonts,
                            )
                        }

                        AppIconButton(
                            painter = painterResource(R.drawable.ic_delete),
                            small = true,
                            enabled = !isAnyDownloading,
                            tint = colorScheme.onSurfaceVariant,
                            contentDescription = stringResource(R.string.delete),
                            onClick = onDeleteRequest,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AvailableTranslationRow(
    row: TranslationUiModel,
    downloadStatus: ResourceDownloadStatus,
    isAnyDownloading: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    val platformLocale = LocalAppLocale.current.platformLocale
    val canStartDownload =
        !isAnyDownloading && !row.requiresAppUpdate && downloadStatus !is ResourceDownloadStatus.Started && downloadStatus !is ResourceDownloadStatus.InProgress

    val subtitle = when {
        downloadStatus is ResourceDownloadStatus.InProgress -> String.format(
            platformLocale,
            "%1\$s %2\$d%%",
            stringResource(R.string.downloading),
            downloadStatus.progress,
        )

        downloadStatus is ResourceDownloadStatus.Started -> stringResource(R.string.downloading)
        downloadStatus is ResourceDownloadStatus.Failed -> stringResource(R.string.download_failed)
        row.requiresAppUpdate -> stringResource(R.string.updateApp)
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = canStartDownload, onClick = onDownload)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = if (row.requiresAppUpdate) colorScheme.onSurfaceVariant else colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (downloadStatus is ResourceDownloadStatus.Failed) {
                        colorScheme.error
                    } else {
                        colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        when (downloadStatus) {
            is ResourceDownloadStatus.InProgress -> {
                DownloadProgressControl(
                    progress = downloadStatus.progress,
                    onCancel = onCancel,
                )
            }

            is ResourceDownloadStatus.Started -> {
                DownloadStartedIndicator()
            }

            else -> {
                AppIconButton(
                    painter = painterResource(R.drawable.ic_download),
                    small = true,
                    enabled = canStartDownload,
                    contentDescription = stringResource(R.string.download),
                    onClick = onDownload,
                )
            }
        }
    }
}

@Composable
private fun ComingSoonRow(
    row: TranslationUiModel,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .alpha(0.6f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = row.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Normal,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DownloadProgressControl(
    progress: Int,
    onCancel: () -> Unit,
) {
    val animatedProgress = animateFloatAsState(
        targetValue = (progress / 100f).coerceIn(0f, 1f),
        animationSpec = WavyProgressIndicatorDefaults.ProgressAnimationSpec,
        label = "download_progress",
    )
    val progressStroke = rememberWavyStroke(2.dp)
    val progressScale = 32.dp / WavyProgressIndicatorDefaults.CircularContainerSize

    Box(
        modifier = Modifier.size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularWavyProgressIndicator(
            progress = { animatedProgress.value },
            modifier = Modifier.size(32.dp),
            stroke = progressStroke,
            trackStroke = progressStroke,
            wavelength = WavyProgressIndicatorDefaults.CircularWavelength * progressScale,
            gapSize = WavyProgressIndicatorDefaults.CircularIndicatorTrackGapSize * progressScale,
        )

        AppIconButton(
            painterResource(R.drawable.ic_x),
            small = true,
            contentDescription = stringResource(R.string.cancel),
            onClick = onCancel,
        )
    }
}

@Composable
private fun DownloadStartedIndicator() {
    val stroke = rememberWavyStroke(2.dp)
    val scale = 20.dp / WavyProgressIndicatorDefaults.CircularContainerSize

    Box(
        modifier = Modifier.size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularWavyProgressIndicator(
            modifier = Modifier.size(20.dp),
            stroke = stroke,
            trackStroke = stroke,
            wavelength = WavyProgressIndicatorDefaults.CircularWavelength * scale,
            gapSize = WavyProgressIndicatorDefaults.CircularIndicatorTrackGapSize * scale,
        )
    }
}

@Composable
private fun DownloadErrorDialog(
    errorCode: BundleErrorCode,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    val [titleRes, messageRes, canRetry] = when (errorCode) {
        BundleErrorCode.NETWORK_ERROR -> Triple(
            R.string.download_error_network_title,
            R.string.download_error_network_desc,
            true,
        )

        BundleErrorCode.INSUFFICIENT_STORAGE -> Triple(
            R.string.download_error_storage_title,
            R.string.download_error_storage_desc,
            false,
        )

        BundleErrorCode.APP_UPDATE_REQUIRED,
        BundleErrorCode.UNSUPPORTED_FORMAT,
        BundleErrorCode.UNSUPPORTED_SCHEMA,
            -> Triple(
            R.string.download_error_update_title,
            R.string.download_error_update_desc,
            false,
        )

        BundleErrorCode.CHECKSUM_MISMATCH,
        BundleErrorCode.CORRUPT_BUNDLE,
            -> Triple(
            R.string.download_error_incomplete_title,
            R.string.download_error_incomplete_desc,
            true,
        )

        BundleErrorCode.UNKNOWN -> Triple(
            R.string.download_failed,
            R.string.download_error_unknown_desc,
            true,
        )
    }

    val actions = if (canRetry) {
        listOf(
            AlertDialogAction(
                text = stringResource(R.string.close),
            ),
            AlertDialogAction(
                text = stringResource(R.string.retry),
                style = AlertDialogActionStyle.Primary,
                onClick = onRetry,
            ),
        )
    } else {
        listOf(
            AlertDialogAction(
                text = stringResource(R.string.close),
                style = AlertDialogActionStyle.Primary,
            ),
        )
    }

    AlertDialog(
        isOpen = true,
        onClose = onDismiss,
        title = stringResource(titleRes),
        actions = actions,
    ) {
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
