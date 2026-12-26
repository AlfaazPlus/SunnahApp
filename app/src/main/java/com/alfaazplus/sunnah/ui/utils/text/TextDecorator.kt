package com.alfaazplus.sunnah.ui.utils.text

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.alfaazplus.sunnah.ui.components.reader.HadithActions
import com.alfaazplus.sunnah.ui.theme.FontRole
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.preferences.HadithTextOption
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils

@Immutable
data class LanguageTextMetrics(
    val lineHeightMultiplier: Float,
    val opticalScale: Float = 1f,
    val textDirection: TextDirection = TextDirection.Ltr,
    val includeFontPadding: Boolean = true,
    val lineHeightStyle: LineHeightStyle? = null,
    val letterSpacingEm: Float = 0f,
)

private val PlatformTextStyleIncludePadding = PlatformTextStyle(includeFontPadding = true)
private val PlatformTextStyleNoPadding = PlatformTextStyle(includeFontPadding = false)

private val ArabicLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
    mode = LineHeightStyle.Mode.Tight,
)

private val DefaultLtrMetrics = LanguageTextMetrics(
    lineHeightMultiplier = 1.5f,
    textDirection = TextDirection.Ltr,
)

private val DefaultRtlMetrics = LanguageTextMetrics(
    lineHeightMultiplier = 1.6f,
    textDirection = TextDirection.Rtl,
)

private val ArabicMetrics = LanguageTextMetrics(
    lineHeightMultiplier = 1.8f,
    opticalScale = 20f / 16f,
    textDirection = TextDirection.Rtl,
    lineHeightStyle = ArabicLineHeightStyle,
)

fun metricsForLang(
    langCode: String,
    role: FontRole = FontRole.BODY,
): LanguageTextMetrics {
    val base = when {
        langCode == TranslationUtils.ARABIC_LANG -> ArabicMetrics
        StringUtils.isRtlLanguage(langCode) -> DefaultRtlMetrics
        else -> DefaultLtrMetrics
    }

    val override = LanguageFontRegistry.getMetrics(langCode, role) ?: return base

    val lineHeight = override.lineHeight?.takeIf { it > 0f } ?: base.lineHeightMultiplier
    val opticalScale = override.opticalScale?.takeIf { it > 0f } ?: base.opticalScale
    val includeFontPadding = override.includeFontPadding ?: base.includeFontPadding
    val letterSpacingEm = override.letterSpacing ?: base.letterSpacingEm

    if (lineHeight == base.lineHeightMultiplier &&
        opticalScale == base.opticalScale &&
        includeFontPadding == base.includeFontPadding &&
        letterSpacingEm == base.letterSpacingEm
    ) {
        return base
    }

    return base.copy(
        lineHeightMultiplier = lineHeight,
        opticalScale = opticalScale,
        includeFontPadding = includeFontPadding,
        letterSpacingEm = letterSpacingEm,
    )
}

fun TextStyle.forLanguage(
    langCode: String,
    role: FontRole = FontRole.BODY,
    isSerif: Boolean = false,
    fontWeight: FontWeight? = this.fontWeight,
    isJustify: Boolean = false,
    textAlign: TextAlign = if (isJustify) TextAlign.Justify else this.textAlign,
): TextStyle {
    val effectiveRole = if (isSerif) {
        when (role) {
            FontRole.TITLE -> FontRole.TITLE_SERIF
            FontRole.BODY -> FontRole.BODY_SERIF
            else -> role
        }
    } else {
        role
    }

    val metrics = metricsForLang(langCode, effectiveRole)
    val fontFamily = LanguageFontRegistry.get(langCode, effectiveRole)
        ?: when {
            isSerif -> FontFamily.Serif
            else -> this.fontFamily
        }
    val resolvedFontSize = if (fontSize.isSpecified && metrics.opticalScale != 1f) {
        (fontSize.value * metrics.opticalScale).sp
    } else {
        fontSize
    }
    val resolvedLineHeight = if (resolvedFontSize.isSpecified) {
        (resolvedFontSize.value * metrics.lineHeightMultiplier).sp
    } else {
        lineHeight
    }
    val rawLetterSpacing = if (resolvedFontSize.isSpecified && metrics.letterSpacingEm != 0f) {
        (resolvedFontSize.value * metrics.letterSpacingEm).sp
    } else {
        letterSpacing
    }
    val resolvedLetterSpacing = if (textAlign == TextAlign.Justify && rawLetterSpacing.isSpecified && rawLetterSpacing.value < 0f) {
        0.sp
    } else {
        rawLetterSpacing
    }

    return copy(
        fontFamily = fontFamily,
        fontSize = resolvedFontSize,
        fontWeight = fontWeight,
        lineHeight = resolvedLineHeight,
        letterSpacing = resolvedLetterSpacing,
        lineHeightStyle = metrics.lineHeightStyle ?: lineHeightStyle,
        textDirection = metrics.textDirection,
        textAlign = textAlign,
        platformStyle = if (metrics.includeFontPadding) PlatformTextStyleIncludePadding else PlatformTextStyleNoPadding,
    )
}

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
    val hideTashkeel: Boolean = false,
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

private val BaselineFontSize = 16.sp

private fun buildBaseTextStyle(
    langCode: String,
    role: FontRole,
    fontFamily: FontFamily?,
    baseFontSize: TextUnit,
    isJustify: Boolean,
): TextStyle {
    val metrics = metricsForLang(langCode, role)
    val resolvedFontSize = if (baseFontSize.isSpecified && metrics.opticalScale != 1f) {
        (baseFontSize.value * metrics.opticalScale).sp
    } else {
        baseFontSize
    }

    val resolvedLetterSpacing = when {
        isJustify && metrics.letterSpacingEm < 0f -> 0.sp
        metrics.letterSpacingEm != 0f -> resolvedFontSize * metrics.letterSpacingEm
        isJustify -> 0.sp
        else -> TextUnit.Unspecified
    }

    return TextStyle(
        fontFamily = fontFamily,
        fontSize = resolvedFontSize,
        textAlign = if (isJustify) TextAlign.Justify else TextAlign.Unspecified,
        textDirection = metrics.textDirection,
        lineHeight = resolvedFontSize * metrics.lineHeightMultiplier,
        letterSpacing = resolvedLetterSpacing,
        lineHeightStyle = metrics.lineHeightStyle,
        platformStyle = if (metrics.includeFontPadding) PlatformTextStyleIncludePadding else PlatformTextStyleNoPadding,
    )
}

fun getTranslationTextStyle(
    params: TranslationTextStyleParams,
): TextStyle {
    val langCode = TranslationUtils.langCodeFromId(params.translationId)
    val fontFamily = LanguageFontRegistry.bodyFont(langCode, isSerif = params.isSerif)
        ?: if (params.isSerif) FontFamily.Serif else FontFamily.SansSerif

    return buildBaseTextStyle(
        langCode = langCode,
        role = if (params.isSerif) FontRole.BODY_SERIF else FontRole.BODY,
        fontFamily = fontFamily,
        baseFontSize = BaselineFontSize * params.sizePercent / 100,
        isJustify = params.isJustify,
    )
}

fun getArabicTextStyle(
    params: ArabicTextStyleParams,
): TextStyle {
    return buildBaseTextStyle(
        langCode = TranslationUtils.ARABIC_LANG,
        role = FontRole.BODY,
        fontFamily = LanguageFontRegistry.bodyFont(TranslationUtils.ARABIC_LANG),
        baseFontSize = BaselineFontSize * params.sizePercent / 100,
        isJustify = params.isJustify,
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
    return if (langCode == TranslationUtils.ARABIC_LANG) {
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
        val opticalScale = metricsForLang(langCode).opticalScale
        val targetFontSize = if (opticalScale != 1f) {
            (fontSize.value * opticalScale).sp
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

    if (!baseFontSize.isSpecified || !baseLineHeight.isSpecified) {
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
    stripTashkeel: Boolean = false,
): AnnotatedString {
    val raw = buildHadithAnnotatedString(
        text = text,
        colors = colors.toHadithRichTextColors(),
        actions = actions,
        stripTashkeel = stripTashkeel,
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
