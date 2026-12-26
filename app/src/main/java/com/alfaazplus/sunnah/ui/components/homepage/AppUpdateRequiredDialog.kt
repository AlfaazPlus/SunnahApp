package com.alfaazplus.sunnah.ui.components.homepage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialog
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogAction
import com.alfaazplus.sunnah.ui.components.dialogs.AlertDialogActionStyle
import com.alfaazplus.sunnah.ui.helpers.NavigationHelper
import com.alfaazplus.sunnah.ui.utils.app.UpdateManager

@Composable
fun AppUpdateRequiredDialog() {
    val context = LocalContext.current
    val bannerDecision by UpdateManager.bannerDecision.collectAsStateWithLifecycle()

    val isCritical = bannerDecision.showCriticalDialog
    val isMajor = bannerDecision.showMajorDialog
    if (!isCritical && !isMajor) return

    val notedUpdates = remember(bannerDecision.availableUpdates) {
        bannerDecision.availableUpdates.filter { it.hasNotes }
    }

    val actions = if (isCritical) {
        listOf(
            AlertDialogAction(
                text = stringResource(R.string.update),
                style = AlertDialogActionStyle.Danger,
                dismissOnClick = false,
                onClick = { NavigationHelper.openPlayStoreListing(context) },
            ),
        )
    } else {
        listOf(
            AlertDialogAction(
                text = stringResource(R.string.later),
                style = AlertDialogActionStyle.Default,
                onClick = UpdateManager::dismissMajorDialog,
            ),
            AlertDialogAction(
                text = stringResource(R.string.update),
                style = AlertDialogActionStyle.Primary,
                onClick = {
                    UpdateManager.dismissMajorDialog()
                    NavigationHelper.openPlayStoreListing(context)
                },
            ),
        )
    }

    AlertDialog(
        isOpen = true,
        onClose = {
            if (!isCritical) {
                UpdateManager.dismissMajorDialog()
            }
        },
        title = "",
        properties = DialogProperties(
            dismissOnBackPress = !isCritical,
            dismissOnClickOutside = !isCritical,
            usePlatformDefaultWidth = false,
        ),
        actions = actions,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_update_app),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(60.dp),
            )

            Text(
                text = stringResource(
                    if (isCritical) R.string.msgUpdateAvailable2Continue
                    else R.string.msgUpdateAvailable4Dialog
                ),
                style = typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = colorScheme.onSurface,
            )

            if (notedUpdates.isNotEmpty()) {
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    notedUpdates.forEachIndexed { index, update ->
                        if (index > 0) {
                            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }

                        AppUpdateNoteSection(update)
                    }
                }
            }
        }
    }
}
