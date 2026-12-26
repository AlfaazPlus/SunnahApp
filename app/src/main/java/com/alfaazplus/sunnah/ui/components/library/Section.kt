package com.alfaazplus.sunnah.ui.components.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.isWidthAtLeastMedium

private const val LIBRARY_PREVIEW_COUNT = 3
private const val LIBRARY_PREVIEW_GRID_COUNT = 4
private const val LIBRARY_PREVIEW_GRID_COLUMNS = 2

@Composable
fun <T> LibraryPreviewList(
    items: List<T>,
    itemContent: @Composable (T) -> Unit,
) {
    val wide = isWidthAtLeastMedium()
    val visibleCount = minOf(
        items.size,
        if (wide) LIBRARY_PREVIEW_GRID_COUNT else LIBRARY_PREVIEW_COUNT,
    )
    if (visibleCount == 0) return

    if (wide) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (rowStart in 0 until visibleCount step LIBRARY_PREVIEW_GRID_COLUMNS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    for (column in 0 until LIBRARY_PREVIEW_GRID_COLUMNS) {
                        val index = rowStart + column
                        if (index < visibleCount) {
                            LibraryPreviewSurface(Modifier.weight(1f)) {
                                itemContent(items[index])
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    } else {
        LibraryPreviewSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column {
                for (index in 0 until visibleCount) {
                    itemContent(items[index])
                    if (index < visibleCount - 1) {
                        HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.3f))
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPreviewSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(shapes.medium)
            .border(1.dp, colorScheme.outlineVariant.alpha(0.3f), shapes.medium),
        color = colorScheme.surfaceContainerLow,
        content = content,
    )
}

@Composable
fun SectionEmptyMessage(
    message: String,
    horizontalPadding: Dp = 16.dp,
) {
    Box(
        modifier = Modifier
            .padding(horizontal = horizontalPadding)
            .border(1.dp, colorScheme.outlineVariant.alpha(0.6f), shapes.medium)
            .padding(20.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            message, style = MaterialTheme.typography.bodyMedium, color = colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SectionHeaderActionButton(
    text: String,
    icon: Int? = null,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(
            contentColor = colorScheme.onBackground.alpha(0.85f),
        ),
        border = BorderStroke(
            width = 1.dp,
            color = colorScheme.outline.alpha(0.25f),
        ),
        shape = shapes.small,
        modifier = Modifier.heightIn(min = 28.dp),
        contentPadding = PaddingValues(
            start = if (icon != null) 6.dp else 10.dp,
            end = 10.dp,
            top = 4.dp,
            bottom = 4.dp,
        ),
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(16.dp),
            )
        }

        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
fun SectionHeaderViewAll(
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(
            contentColor = colorScheme.onBackground.alpha(0.85f),
        ),
        border = BorderStroke(
            width = 1.dp,
            color = colorScheme.outline.alpha(0.25f),
        ),
        shape = shapes.small,
        modifier = Modifier.heightIn(min = 28.dp),
        contentPadding = PaddingValues(
            start = 10.dp,
            end = 5.dp,
            top = 4.dp,
            bottom = 4.dp,
        ),
    ) {
        Text(
            text = stringResource(R.string.viewAll),
            style = MaterialTheme.typography.labelMedium,
        )

        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
    }
}
