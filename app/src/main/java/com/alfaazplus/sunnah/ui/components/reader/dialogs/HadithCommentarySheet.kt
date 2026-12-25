package com.alfaazplus.sunnah.ui.components.reader.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.HadithCommentaryContent
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class HadithCommentaryData(
    val hwc: HadithWithContents,
    val referenceLabel: AnnotatedString? = null,
)

@Composable
fun HadithCommentarySheet(
    data: HadithCommentaryData?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = colorScheme
    val hadithActions = LocalHadithActions.current
    val translationId = ReaderPreferences.observeHadithTranslation()
    val arabicSizePercent = ReaderPreferences.observeTextSizePercentArabic()
    val translationSizePercent = ReaderPreferences.observeTextSizePercentTranslation()
    val hadithTextOption = ReaderPreferences.observeHadithTextOption()
    val isSerifFontStyle = ReaderPreferences.observeIsSerifFontStyle()
    val isJustifyText = ReaderPreferences.observeIsJustifyText()
    val hideTashkeel = ReaderPreferences.observeHideTashkeel()

    val commentary by produceState<HadithCommentaryContent?>(
        initialValue = null,
        data,
        translationId,
        arabicSizePercent,
        translationSizePercent,
        hadithTextOption,
        isSerifFontStyle,
        isJustifyText,
        hideTashkeel,
        colors,
        hadithActions,
    ) {
        val current = data ?: run {
            value = null
            return@produceState
        }

        value = withContext(Dispatchers.IO) {
            ReaderItemsBuilder.parseCommentary(
                hwc = current.hwc,
                params = TextBuilderParams(
                    uiConfig = ComposeUiConfig(
                        context = context,
                        colors = colors,
                    ),
                    translationId = translationId,
                    hadithActions = hadithActions,
                    arabicSizePercent = arabicSizePercent,
                    translationSizePercent = translationSizePercent,
                    hadithTextOption = hadithTextOption,
                    isSanadEnabled = false,
                    isSerifFontStyle = isSerifFontStyle,
                    isJustifyText = isJustifyText,
                    hideTashkeel = hideTashkeel,
                ),
            )
        }
    }

    BottomSheet(
        isOpen = data != null,
        onDismiss = onClose,
    ) {
        if (data != null) {
            val content = commentary

            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 8.dp,
                            bottom = 14.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(shapes.medium)
                            .background(colorScheme.surfaceVariant.alpha(0.7f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.message_circle_text),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.commentary),
                            style = typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )

                        if (!data.referenceLabel.isNullOrEmpty()) {
                            Text(
                                text = data.referenceLabel,
                                style = typography.labelMedium,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.6f))

                if (content != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                top = 16.dp,
                                bottom = 28.dp,
                            ),
                    ) {
                        SelectionContainer {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                if (!content.translation.isNullOrEmpty()) {
                                    Text(
                                        text = content.translation,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                if (!content.translation.isNullOrEmpty() && !content.arabic.isNullOrEmpty()) {
                                    HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.4f))
                                }

                                if (!content.arabic.isNullOrEmpty()) {
                                    Text(
                                        text = content.arabic,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
