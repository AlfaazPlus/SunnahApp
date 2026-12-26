package com.alfaazplus.sunnah.ui.components.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.SwitchItem
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences.KEY_HIDE_TASHKEEL
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences.KEY_IS_JUSTIFY_TEXT
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences.KEY_IS_SERIF_FONT_STYLE
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences.KEY_TEXT_SIZE_PER_ARABIC
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences.KEY_TEXT_SIZE_PER_TRANSLATION
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import com.alfaazplus.sunnah.ui.utils.shared_preference.PrefKey
import com.alfaazplus.sunnah.ui.utils.text.ArabicTextStyleParams
import com.alfaazplus.sunnah.ui.utils.text.TranslationTextStyleParams
import com.alfaazplus.sunnah.ui.utils.text.getArabicTextStyle
import com.alfaazplus.sunnah.ui.utils.text.getTranslationTextStyle
import kotlinx.coroutines.launch


@Composable
fun TextSizeSheet(isOpen: Boolean, onDismiss: () -> Unit) {
    val coroutineScope = rememberCoroutineScope()

    val translationId = ReaderPreferences.observeHadithTranslation()
    val isSerifFontStyle = ReaderPreferences.observeIsSerifFontStyle()
    val isJustifyText = ReaderPreferences.observeIsJustifyText()
    val hideTashkeel = ReaderPreferences.observeHideTashkeel()

    BottomSheet(
        isOpen = isOpen,
        onDismiss = onDismiss,
        icon = R.drawable.ic_text_size,
        title = stringResource(R.string.text_size_and_style),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            TextSizeSlider(
                KEY_TEXT_SIZE_PER_TRANSLATION,
                R.string.translation_text_size,
                translationId,
                isSerifFontStyle,
                isJustifyText,
            )

            TextSizeSlider(
                KEY_TEXT_SIZE_PER_ARABIC,
                R.string.arabic_text_size,
                translationId,
                isJustify = isJustifyText,
                hideTashkeel = hideTashkeel,
            )

            SwitchItem(
                modifier = Modifier.padding(top = 16.dp),
                title = R.string.hide_tashkeel,
                checked = hideTashkeel,
            ) {
                coroutineScope.launch {
                    DataStoreManager.write(KEY_HIDE_TASHKEEL, it)
                }
            }

            SwitchItem(
                modifier = Modifier.padding(top = 16.dp),
                title = R.string.serif_font_style,
                checked = isSerifFontStyle,
            ) {
                coroutineScope.launch {
                    DataStoreManager.write(KEY_IS_SERIF_FONT_STYLE, it)
                }
            }

            SwitchItem(
                modifier = Modifier.padding(top = 8.dp),
                title = R.string.justify_text,
                checked = isJustifyText,
            ) {
                coroutineScope.launch {
                    DataStoreManager.write(KEY_IS_JUSTIFY_TEXT, it)
                }
            }
        }
    }
}

@Composable
private fun TextSizeSlider(
    key: PrefKey<Int>,
    title: Int,
    translationId: String,
    isSerif: Boolean = false,
    isJustify: Boolean = false,
    hideTashkeel: Boolean = false,
) {
    val coroutineScope = rememberCoroutineScope()
    val textSizePercent = DataStoreManager.observe(key)

    val min = 50f
    val max = 200f
    val steps = max.toInt() - min.toInt()
    val sliderState = rememberSliderState(
        value = textSizePercent.toFloat(),
        steps = steps,
        trackRange = min..max,
    )

    LaunchedEffect(textSizePercent) {
        if (sliderState.value.toInt() != textSizePercent) {
            sliderState.value = textSizePercent.toFloat()
        }
    }

    ListItemCategoryLabel(stringResource(title))

    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        Slider(
            state = sliderState,
            onValueChange = {
                sliderState.value = it
                coroutineScope.launch {
                    DataStoreManager.write(key, it.toInt())
                }
            },
            modifier = Modifier.weight(1f),
        )

        Text(
            text = "${textSizePercent}%",
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 12.dp, horizontal = 16.dp)
    ) {
        HadithTextPreview(
            translationId,
            textSizePercent,
            key == KEY_TEXT_SIZE_PER_ARABIC,
            isSerif,
            isJustify,
            hideTashkeel,
        )
    }
}

private const val ENGLISH_PREVIEW =
    "Whoever fasts Ramadan out of faith and in the hope of reward, he will be forgiven his previous sins."
private const val ARABIC_PREVIEW_WITH_TASHKEEL =
    "مَنْ صَامَ رَمَضَانَ إِيمَانًا وَاحْتِسَابًا غُفِرَ لَهُ مَا تَقَدَّمَ مِنْ ذَنْبِهِ"
private val ARABIC_PREVIEW_NO_TASHKEEL by lazy {
    StringUtils.stripArabicTashkeel(ARABIC_PREVIEW_WITH_TASHKEEL)
}

@Composable
fun HadithTextPreview(
    translationId: String,
    sizePercent: Int,
    isArabic: Boolean,
    isSerif: Boolean,
    isJustify: Boolean = false,
    hideTashkeel: Boolean = false,
) {
    // hadith id = nasai_urn_1122120, Nasai: 2203
    val previewText = remember(translationId, isArabic, hideTashkeel) {
        when {
            isArabic -> if (hideTashkeel) ARABIC_PREVIEW_NO_TASHKEEL else ARABIC_PREVIEW_WITH_TASHKEEL
            translationId == TranslationUtils.ENGLISH_LANG -> ENGLISH_PREVIEW
            else -> ResourceUpdateManager.getTranslationPack(
                translationId
            )?.previewText?.takeIf { it.isNotBlank() } ?: ENGLISH_PREVIEW
        }
    }

    val style = if (isArabic) {
        getArabicTextStyle(
            params = ArabicTextStyleParams(
                sizePercent = sizePercent,
                isJustify = isJustify,
            )
        )
    } else {
        getTranslationTextStyle(
            params = TranslationTextStyleParams(
                translationId = translationId,
                sizePercent = sizePercent,
                isSerif = isSerif,
                isJustify = isJustify,
            )
        )
    }

    Text(
        previewText,
        modifier = Modifier.fillMaxWidth(),
        style = style,
    )
}
