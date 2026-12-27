package com.alfaazplus.sunnah.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.components.common.IconButton
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.components.reader.ReaderProvider
import com.alfaazplus.sunnah.ui.components.settings.DailyReminderSheet
import com.alfaazplus.sunnah.ui.models.HadithOfTheDay
import com.alfaazplus.sunnah.ui.theme.FontRole
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.theme.tightTextStyle
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import com.alfaazplus.sunnah.ui.utils.text.HadithRichTextColors
import com.alfaazplus.sunnah.ui.utils.text.buildHadithAnnotatedString
import com.alfaazplus.sunnah.ui.utils.text.forLanguage
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import com.alfaazplus.sunnah.ui.utils.text.textDirectionForLang
import com.alfaazplus.sunnah.ui.viewModels.HotdViewModel

private data class HotdPalette(
    val gradient: List<Color>,
    val titleContainer: Color,
    val mutedSurface: Color,
    val link: Color,
)

@Composable
private fun rememberHotdPalette(): HotdPalette {
    val scheme = MaterialTheme.colorScheme
    val primary = scheme.primary
    val base = if (scheme.primaryContainer.luminance() < 0.45f) {
        lerp(
            scheme.primaryContainer,
            primary,
            0.45f,
        )
    } else {
        primary
    }

    return remember(
        primary,
        base,
    ) {
        HotdPalette(
            gradient = listOf(
                lerp(
                    base,
                    Color.Black,
                    0.48f,
                ),
                lerp(
                    base,
                    Color.Black,
                    0.62f,
                ),
            ),
            titleContainer = lerp(
                base,
                Color.Black,
                0.32f,
            ),
            mutedSurface = lerp(
                base,
                Color.Black,
                0.42f,
            ),
            link = primary,
        )
    }
}

@Composable
fun HadithOfTheDay(
    vm: HotdViewModel = hiltViewModel(),
) {
    ReaderProvider {
        HotdCard(vm = vm)
    }
}

@Composable
private fun HotdCard(
    vm: HotdViewModel,
) {
    val hotdState by vm.hotdFlow.collectAsStateWithLifecycle()
    val hotd = hotdState ?: return
    val hadithActions = LocalHadithActions.current
    val hideTashkeel = ReaderPreferences.observeHideTashkeel()
    val palette = rememberHotdPalette()

    val richTextColors = remember(palette.link) {
        HadithRichTextColors(
            link = palette.link,
            muted = Color.White.copy(alpha = 0.78f),
            speaker = Color.White,
            quranVerse = Color.White,
        )
    }

    val rawMainText = remember(hotd) { hotd.mainHadithText() }
    if (rawMainText.isBlank()) return

    val stripTashkeel = hotd.lang == "ar" && hideTashkeel
    val annotatedText = remember(rawMainText, richTextColors, hadithActions, stripTashkeel) {
        buildHadithAnnotatedString(
            text = rawMainText,
            colors = richTextColors,
            actions = hadithActions,
            stripTashkeel = stripTashkeel,
        )
    }

    val fontRevision = LanguageFontRegistry.fontRevision
    val isSerif = ReaderPreferences.observeIsSerifFontStyle()
    val baseBodyStyle = MaterialTheme.typography.bodyLarge
    val textStyle = remember(hotd.lang, fontRevision, isSerif, baseBodyStyle) {
        baseBodyStyle
            .forLanguage(
                langCode = hotd.lang,
                role = FontRole.BODY,
                isSerif = isSerif,
            )
            .copy(
                color = Color.White,
                textAlign = TextAlign.Center,
                textDirection = textDirectionForLang(hotd.lang),
            )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .background(
                brush = Brush.linearGradient(
                    colors = palette.gradient,
                    start = Offset(0f, 0f),
                    end = Offset(1000f, 1000f),
                ),
                shape = MaterialTheme.shapes.medium,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = 6.dp,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HotdTitle(palette)
                ReadButton(
                    explanationId = hotd.explanationId,
                    palette = palette,
                )
            }

            SelectionContainer {
                Text(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    text = annotatedText,
                    style = textStyle,
                )
            }

            HotdFooter(
                hotd = hotd,
                rawMainText = rawMainText,
                palette = palette,
            )
        }
    }
}

@Composable
private fun HotdFooter(
    hotd: HadithOfTheDay,
    rawMainText: String,
    palette: HotdPalette,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val iconTint = Color.LightGray
    val hotdEnabled = DataStoreManager.observe(booleanPreferencesKey(Keys.DAILY_REMINDER), false)

    var showDailyReminderSheet by remember { mutableStateOf(false) }

    HorizontalDivider(
        color = palette.mutedSurface,
        thickness = 1.dp,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (!hotd.referenceLabel.isNullOrBlank()) {
            Text(
                text = hotd.referenceLabel,
                style = MaterialTheme.typography.labelMedium
                    .merge(tightTextStyle)
                    .copy(
                        textDirection = textDirectionForLang(hotd.lang),
                    ),
                color = iconTint,
            )
        }

        Spacer(Modifier.weight(1f))

        IconButton(
            painter = painterResource(id = R.drawable.bell),
            contentDescription = stringResource(R.string.daily_reminder),
            tint = if (hotdEnabled) MaterialTheme.colorScheme.primary else iconTint,
            small = true,
        ) {
            showDailyReminderSheet = true
        }

        IconButton(
            painter = painterResource(id = R.drawable.ic_share),
            tint = iconTint,
            small = true,
        ) {
            val shareText = buildString {
                appendLine(rawMainText.stripHtml())
                appendLine()
                if (!hotd.referenceLabel.isNullOrBlank()) {
                    appendLine(hotd.referenceLabel)
                }
                append(ExplanationsRepository.sourceUrl(hotd.explanationId, hotd.lang))
            }

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }

            context.startActivity(
                Intent.createChooser(intent, resources.getString(R.string.share_via)),
            )
        }
    }

    DailyReminderSheet(
        isOpen = showDailyReminderSheet,
        onClose = {
            showDailyReminderSheet = false
        },
    )
}

@Composable
private fun HotdTitle(palette: HotdPalette) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = palette.titleContainer,
            contentColor = Color.White,
        ),
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 6.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                modifier = Modifier.size(16.dp),
                painter = painterResource(id = R.drawable.ic_heart),
                contentDescription = null,
                tint = Color.White,
            )
            Text(
                text = stringResource(R.string.hadith_of_the_day),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun ReadButton(
    explanationId: Int,
    palette: HotdPalette,
) {
    val navigator = LocalNavigator.current

    Card(
        colors = CardDefaults.cardColors(
            containerColor = palette.mutedSurface,
            contentColor = Color.White,
        ),
        shape = MaterialTheme.shapes.small,
        onClick = {
            navigator.navigate(AppRoute.ExplanationDetail(explanationId))
        },
    ) {
        Text(
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 6.dp,
            ),
            text = stringResource(R.string.read_hadith),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
