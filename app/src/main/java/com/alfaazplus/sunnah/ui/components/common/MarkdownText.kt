package com.alfaazplus.sunnah.ui.components.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.alfaazplus.sunnah.api.models.FontMetricsMeta
import com.mikepenz.markdown.coil3.Coil3ImageTransformerImpl
import com.mikepenz.markdown.compose.LocalImageWidth
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.ImageData
import com.mikepenz.markdown.model.ImageTransformer
import com.mikepenz.markdown.model.ImageWidth
import com.mikepenz.markdown.model.PlaceholderConfig

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    titleFontFamily: FontFamily? = null,
    bodyFontFamily: FontFamily? = null,
    bodyMetrics: FontMetricsMeta? = null,
) {
    if (markdown.isBlank()) return

    val baseBody = typography.bodyMedium
    val baseTitleLarge = typography.titleLarge
    val baseTitleMedium = typography.titleMedium
    val baseTitleSmall = typography.titleSmall

    val [resolvedBody, resolvedH1, resolvedH2, resolvedH3] = remember(
        baseBody,
        baseTitleLarge,
        baseTitleMedium,
        baseTitleSmall,
        titleFontFamily,
        bodyFontFamily,
        bodyMetrics,
    ) {
        val opticalScale = bodyMetrics?.opticalScale?.takeIf { it > 0f } ?: 1f
        val lineHeightMult = bodyMetrics?.lineHeight?.takeIf { it > 0f }

        val scaledBodySize = if (opticalScale != 1f) baseBody.fontSize * opticalScale else baseBody.fontSize
        val bodyLineHeight = if (lineHeightMult != null) scaledBodySize * lineHeightMult else baseBody.lineHeight

        val body = baseBody.copy(
            fontFamily = bodyFontFamily ?: baseBody.fontFamily,
            fontSize = scaledBodySize,
            lineHeight = bodyLineHeight,
        )

        val h1 = baseTitleLarge.copy(
            fontFamily = titleFontFamily ?: baseTitleLarge.fontFamily,
            fontWeight = FontWeight.Bold,
        )
        val h2 = baseTitleMedium.copy(
            fontFamily = titleFontFamily ?: baseTitleMedium.fontFamily,
            fontWeight = FontWeight.SemiBold,
        )
        val h3 = baseTitleSmall.copy(
            fontFamily = titleFontFamily ?: baseTitleSmall.fontFamily,
            fontWeight = FontWeight.SemiBold,
        )

        arrayOf(body, h1, h2, h3)
    }

    val mdTypography = markdownTypography(
        h1 = resolvedH1,
        h2 = resolvedH2,
        h3 = resolvedH3,
        h4 = resolvedH3,
        h5 = resolvedH3,
        h6 = resolvedH3,
        text = resolvedBody,
        paragraph = resolvedBody,
        bullet = resolvedBody,
        ordered = resolvedBody,
        list = resolvedBody,
        quote = resolvedBody,
    )

    CompositionLocalProvider(LocalImageWidth provides ImageWidth.MAX_WIDTH) {
        Markdown(
            content = markdown,
            typography = mdTypography,
            imageTransformer = FullWidthCoil3ImageTransformer,
            modifier = modifier.fillMaxWidth(),
        )
    }
}

private object FullWidthCoil3ImageTransformer : ImageTransformer {
    @Composable
    override fun transform(link: String): ImageData {
        return Coil3ImageTransformerImpl.transform(link).copy(
            modifier = Modifier.fillMaxWidth(),
            contentScale = ContentScale.FillWidth,
        )
    }

    @Composable
    override fun intrinsicSize(painter: Painter): Size {
        return Coil3ImageTransformerImpl.intrinsicSize(painter)
    }

    override fun placeholderConfig(
        link: String,
        density: Density,
        containerSize: Size,
        imageWidth: ImageWidth,
        imageSize: Size,
        imageSizeChanged: ((link: String, Size) -> Unit)?,
    ): PlaceholderConfig {
        return Coil3ImageTransformerImpl.placeholderConfig(
            link = link,
            density = density,
            containerSize = containerSize,
            imageWidth = imageWidth,
            imageSize = imageSize,
            imageSizeChanged = imageSizeChanged,
        )
    }
}
