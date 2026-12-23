package com.alfaazplus.sunnah.ui.utils.text

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.alfaazplus.sunnah.ui.components.reader.HadithActions
import com.alfaazplus.sunnah.ui.theme.fontBengali
import com.alfaazplus.sunnah.ui.theme.fontUrdu
import com.alfaazplus.sunnah.ui.theme.fontUthmani
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.app.isUrduLanguageCode
import com.alfaazplus.sunnah.ui.utils.preferences.HadithTextOption
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils

data class ComposeUiConfig(
    val context: Context,
    val colors: ColorScheme,
)

data class TextBuilderParams(
    val translationId: String,
    val uiConfig: ComposeUiConfig,
    val hadithActions: HadithActions,
    val hadithTextOption: HadithTextOption,
    val isSanadEnabled: Boolean,
    val arabicSizePercent: Int,
    val translationSizePercent: Int,
    val isSerifFontStyle: Boolean,
    val isJustifyText: Boolean = false,
)

data class TranslationTextStyleParams(
    val translationId: String,
    val isSerif: Boolean,
    val sizePercent: Int,
    val isJustify: Boolean = false,
)

data class ArabicTextStyleParams(
    val sizePercent: Int,
    val isJustify: Boolean = false,
)

private val TranslationBaselineFontSize = 16.sp
private val ArabicBaselineFontSize = 20.sp

fun getTranslationTextStyle(
    params: TranslationTextStyleParams,
): TextStyle {
    val baselineFontSize = TranslationBaselineFontSize
    val resolvedFontSize = baselineFontSize * params.sizePercent / 100
    val langCode = TranslationUtils.langCodeFromId(params.translationId)
    val isUrdu = langCode.isUrduLanguageCode()
    val lineHeightMultiplier = if (isUrdu) 2.5f else 1.5f

    val fontFamily = when (langCode) {
        "ur" -> fontUrdu
        "bn" -> fontBengali
        else -> if (params.isSerif) FontFamily.Serif
        else FontFamily.SansSerif
    }

    return TextStyle(
        fontFamily = fontFamily,
        textAlign = if (params.isJustify) TextAlign.Justify else TextAlign.Unspecified,
        textDirection = textDirectionForLang(langCode),
        platformStyle = PlatformTextStyle(
            includeFontPadding = true
        ),
        fontSize = resolvedFontSize,
        lineHeight = resolvedFontSize * lineHeightMultiplier,
    )
}

fun getArabicTextStyle(
    params: ArabicTextStyleParams,
): TextStyle {
    val baselineFontSize = ArabicBaselineFontSize
    val resolvedFontSize = baselineFontSize * params.sizePercent / 100

    return TextStyle(
        fontFamily = fontUthmani,
        fontSize = resolvedFontSize,
        textAlign = if (params.isJustify) TextAlign.Justify else TextAlign.Unspecified,
        textDirection = TextDirection.Rtl,
        lineHeight = resolvedFontSize * 1.8f,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both,
            mode = LineHeightStyle.Mode.Tight,
        ),
    )
}

fun textDirectionForLang(
    langCode: String,
): TextDirection {
    return if (StringUtils.isRtlLanguage(langCode)) TextDirection.Rtl else TextDirection.Ltr
}

fun textStyleForLang(
    langCode: String,
    sizePercent: Int = 100,
    isSerifFontStyle: Boolean = false,
    isJustifyText: Boolean = false,
): TextStyle {
    return if (langCode == "ar") {
        getArabicTextStyle(
            ArabicTextStyleParams(
                sizePercent = sizePercent,
                isJustify = isJustifyText,
            ),
        )
    } else {
        getTranslationTextStyle(
            TranslationTextStyleParams(
                translationId = langCode,
                sizePercent = sizePercent,
                isSerif = isSerifFontStyle,
                isJustify = isJustifyText,
            ),
        )
    }
}

fun textStyle(
    langCode: String,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
): TextStyle {
    val base = textStyleForLang(langCode)

    val sized = if (fontSize == TextUnit.Unspecified) {
        base
    } else {
        val targetFontSize = if (langCode == TranslationUtils.ARABIC_LANG) {
            (fontSize.value * ArabicBaselineFontSize.value / TranslationBaselineFontSize.value).sp
        } else {
            fontSize
        }
        scaleTextStyleFontSize(base, targetFontSize)
    }

    return if (fontWeight != null) {
        sized.copy(fontWeight = fontWeight)
    } else {
        sized
    }
}

private fun scaleTextStyleFontSize(
    base: TextStyle,
    fontSize: TextUnit,
): TextStyle {
    val baseFontSize = base.fontSize
    val baseLineHeight = base.lineHeight

    if (baseFontSize == TextUnit.Unspecified || baseLineHeight == TextUnit.Unspecified) {
        return base.copy(fontSize = fontSize)
    }

    val lineHeightScale = fontSize.value / baseFontSize.value

    return base.copy(
        fontSize = fontSize,
        lineHeight = (baseLineHeight.value * lineHeightScale).sp,
    )
}

fun buildStyledHadithAnnotatedString(
    text: String,
    langCode: String,
    colors: ColorScheme,
    sizePercent: Int,
    isSerifFontStyle: Boolean,
    actions: HadithActions,
    isJustifyText: Boolean = false,
): AnnotatedString {
    val raw = buildHadithAnnotatedString(
        text = text,
        colors = colors.toHadithRichTextColors(),
        actions = actions,
    )

    val textStyle = textStyleForLang(
        langCode = langCode,
        sizePercent = sizePercent,
        isSerifFontStyle = isSerifFontStyle,
        isJustifyText = isJustifyText,
    )

    return buildAnnotatedString {
        withStyle(textStyle.toParagraphStyle()) {
            withStyle(textStyle.toSpanStyle()) {
                append(raw)
            }
        }
    }
}
