package com.alfaazplus.sunnah.ui.components.homepage

import android.text.TextUtils
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.api.models.AppUpdate
import com.alfaazplus.sunnah.ui.components.common.MarkdownText
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheetBare
import com.alfaazplus.sunnah.ui.theme.FontRole
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.utils.app.appPlatformLocale
import java.util.Locale

@Composable
fun AppUpdateNotesSheet(
    isOpen: Boolean,
    updates: List<AppUpdate>,
    onDismiss: () -> Unit,
    onUpdateClick: () -> Unit,
) {
    val notedUpdates = remember(updates) {
        updates.filter { it.hasNotes }
    }

    BottomSheetBare(
        isOpen = isOpen,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.whats_new),
                style = typography.titleLarge,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                notedUpdates.forEachIndexed { index, update ->
                    if (index > 0) {
                        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }

                    AppUpdateNoteSection(update)
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    onUpdateClick()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.update),
                    style = typography.labelLarge,
                )
            }
        }
    }
}

@Composable
internal fun AppUpdateNoteSection(update: AppUpdate) {
    val locale = appPlatformLocale()
    val resolvedNote = remember(update.updateNotes, locale) {
        update.resolveNotes(locale)
    } ?: return

    val fontRevision = LanguageFontRegistry.fontRevision
    val titleFontFamily = remember(resolvedNote.langCode, fontRevision) {
        LanguageFontRegistry.get(resolvedNote.langCode, FontRole.TITLE)
    }
    val bodyFontFamily = remember(resolvedNote.langCode, fontRevision) {
        LanguageFontRegistry.get(resolvedNote.langCode, FontRole.BODY)
    }
    val bodyMetrics = remember(resolvedNote.langCode, fontRevision) {
        LanguageFontRegistry.getMetrics(resolvedNote.langCode, FontRole.BODY)
    }
    val noteLayoutDirection = remember(resolvedNote.langCode) {
        val dir = TextUtils.getLayoutDirectionFromLocale(Locale.forLanguageTag(resolvedNote.langCode))
        if (dir == View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
    }

    val versionLabel = update.versionName?.takeIf { it.isNotBlank() } ?: update.version.toString()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = versionLabel,
            style = typography.labelLarge,
            color = colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )

        CompositionLocalProvider(LocalLayoutDirection provides noteLayoutDirection) {
            MarkdownText(
                markdown = resolvedNote.markdown,
                titleFontFamily = titleFontFamily,
                bodyFontFamily = bodyFontFamily,
                bodyMetrics = bodyMetrics,
            )
        }
    }
}
