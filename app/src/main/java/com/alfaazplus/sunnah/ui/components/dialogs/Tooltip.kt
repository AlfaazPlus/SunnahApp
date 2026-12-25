package com.alfaazplus.sunnah.ui.components.dialogs

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider

private class ClampedTooltipPositionProvider(
    private val spacingPx: Int,
    private val edgeMarginPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val x = (anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2).coerceIn(edgeMarginPx, maxX)

        val aboveY = anchorBounds.top - popupContentSize.height - spacingPx
        val belowY = anchorBounds.bottom + spacingPx
        val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx).coerceAtLeast(edgeMarginPx)

        val y = if (aboveY >= edgeMarginPx) {
            aboveY
        } else {
            belowY.coerceIn(edgeMarginPx, maxY)
        }

        return IntOffset(x, y)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleTooltip(
    text: String,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val positionProvider = remember(density) {
        with(density) {
            ClampedTooltipPositionProvider(
                spacingPx = 8.dp.roundToPx(),
                edgeMarginPx = 12.dp.roundToPx(),
            )
        }
    }

    TooltipBox(
        positionProvider = positionProvider,
        tooltip = {
            PlainTooltip {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        },
        state = rememberTooltipState(),
        content = content,
    )
}
