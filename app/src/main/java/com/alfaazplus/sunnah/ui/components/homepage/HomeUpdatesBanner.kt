package com.alfaazplus.sunnah.ui.components.homepage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.helpers.NavigationHelper
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.utils.app.MockUpdateManager
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.app.UpdateBannerDecision
import com.alfaazplus.sunnah.ui.utils.app.UpdateManager

@Immutable
private data class HomeUpdatesSummary(
    val bannerDecision: UpdateBannerDecision,
    val translationUpdateCount: Int,
) {
    val showAppUpdate: Boolean = bannerDecision.showInlineBanner
    val hasResourceUpdates: Boolean = translationUpdateCount > 0
    val hasAnyUpdate: Boolean = showAppUpdate || hasResourceUpdates
    val updateCount: Int = (if (showAppUpdate) 1 else 0) + (if (translationUpdateCount > 0) 1 else 0)
}

@Composable
fun HomeUpdatesBanner() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current

    val bannerDecision by UpdateManager.bannerDecision.collectAsStateWithLifecycle()
    val resourceSummary by ResourceUpdateManager.updatesSummary.collectAsStateWithLifecycle()
    val mockResources = remember { MockUpdateManager.mockResourceCounts() }

    val summary = remember(bannerDecision, resourceSummary, mockResources) {
        HomeUpdatesSummary(
            bannerDecision = bannerDecision,
            translationUpdateCount = mockResources?.translations ?: resourceSummary.outdatedTranslationCount,
        )
    }

    if (!summary.hasAnyUpdate) return

    var showNotesSheet by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 10.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = colorScheme.surface,
        ),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.18f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_update_app),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(28.dp),
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.updateAvailable),
                        style = typography.titleSmall,
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Text(
                        text = pluralStringResource(
                            R.plurals.n_updates,
                            summary.updateCount,
                            summary.updateCount,
                        ),
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                Icon(
                    painter = painterResource(R.drawable.ic_chevron_down),
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
                )
            }

            if (expanded) {
                HorizontalDivider(
                    color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    var renderedRows = 0

                    if (summary.showAppUpdate) {
                        UpdateListRow(
                            title = stringResource(R.string.app_name),
                            subtitle = bannerDecision.latestUpdate?.versionName?.takeIf { it.isNotBlank() },
                            action = stringResource(
                                if (bannerDecision.hasNotes) R.string.whats_new else R.string.update
                            ),
                            onClick = {
                                if (bannerDecision.hasNotes) {
                                    showNotesSheet = true
                                } else {
                                    NavigationHelper.openPlayStoreListing(context)
                                }
                            },
                        )
                        renderedRows++
                    }

                    if (summary.translationUpdateCount > 0) {
                        if (renderedRows > 0) {
                            HorizontalDivider(
                                color = colorScheme.outlineVariant.copy(alpha = 0.4f),
                            )
                        }

                        UpdateListRow(
                            title = stringResource(R.string.translations),
                            subtitle = pluralStringResource(
                                R.plurals.n_updates,
                                summary.translationUpdateCount,
                                summary.translationUpdateCount,
                            ),
                            onClick = {
                                navigator.navigate(AppRoute.SettingsTranslations)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showNotesSheet && bannerDecision.hasNotes) {
        AppUpdateNotesSheet(
            isOpen = true,
            updates = bannerDecision.availableUpdates,
            onDismiss = { showNotesSheet = false },
            onUpdateClick = { NavigationHelper.openPlayStoreListing(context) },
        )
    }
}

@Composable
private fun UpdateListRow(
    title: String,
    subtitle: String? = null,
    action: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = typography.labelMedium,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }

        if (action != null) {
            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.primaryContainer,
            ) {
                Text(
                    text = action,
                    color = colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = typography.labelSmall,
                    maxLines = 1,
                )
            }
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
