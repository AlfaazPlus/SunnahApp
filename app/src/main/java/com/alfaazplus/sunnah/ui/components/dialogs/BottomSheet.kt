package com.alfaazplus.sunnah.ui.components.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

private val BOTTOM_SHEET_HIDE_TIMEOUT = 200.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheetHost(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    sheetContent: @Composable (
        sheetState: SheetState,
        onDismissRequest: () -> Unit,
    ) -> Unit,
) {
    var keepComposed by remember { mutableStateOf(isOpen) }
    val showSheet = isOpen || keepComposed

    if (!showSheet) return

    val sheetState = rememberBottomSheetState(
        SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    LaunchedEffect(isOpen) {
        if (isOpen) {
            keepComposed = true
        } else {
            try {
                // Sheet is visually offscreen before Material3's spring finishes settling;
                // cap the wait so the invisible Dialog window does not keep blocking touches.
                withTimeoutOrNull(BOTTOM_SHEET_HIDE_TIMEOUT) {
                    sheetState.hide()
                }
            } finally {
                keepComposed = false
            }
        }
    }

    sheetContent(sheetState) {
        keepComposed = false
        onDismiss()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetBare(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    header: (@Composable () -> Unit)? = null,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = {
        BottomSheetDefaults.modalWindowInsets
    },
    sheetGesturesEnabled: Boolean = true,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheetHost(
        isOpen = isOpen,
        onDismiss = onDismiss,
    ) { sheetState, onDismissRequest ->
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            scrimColor = colorScheme.scrim.copy(alpha = 0.5f),
            containerColor = colorScheme.surface,
            contentColor = colorScheme.onSurface,
            dragHandle = if (sheetGesturesEnabled) dragHandle else null,
            contentWindowInsets = contentWindowInsets,
            sheetGesturesEnabled = sheetGesturesEnabled && dismissible,
            properties = ModalBottomSheetProperties(
                shouldDismissOnBackPress = dismissible,
                shouldDismissOnClickOutside = dismissible,
            ),
        ) {
            header?.invoke()
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheet(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    icon: Int? = null,
    title: String? = null,
    titleStyle: TextStyle? = null,
    headerArrangement: Arrangement.Horizontal = Arrangement.Center,
    actions: (@Composable RowScope.() -> Unit)? = null,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = {
        BottomSheetDefaults.modalWindowInsets
    },
    sheetGesturesEnabled: Boolean = true,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dh = if (sheetGesturesEnabled) dragHandle else null
    BottomSheetBare(
        isOpen = isOpen,
        onDismiss = onDismiss,
        dragHandle = dh,
        header = {
            BottomSheetHeader(icon, title, titleStyle, headerArrangement, dh != null, actions)
        },
        contentWindowInsets = contentWindowInsets,
        sheetGesturesEnabled = sheetGesturesEnabled,
        dismissible = dismissible,
        content = content,
    )
}

@Composable
fun BottomSheetHeader(
    icon: Int? = null,
    title: String? = null,
    titleStyle: TextStyle? = null,
    headerArrangement: Arrangement.Horizontal = Arrangement.Center,
    hasDragHandle: Boolean,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    if (icon != null || title != null || actions != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = if (hasDragHandle) 0.dp else 16.dp,
                    bottom = if (actions == null) 16.dp else 4.dp,
                    start = 16.dp,
                    end = if (actions == null) 16.dp else 8.dp,
                ),
            horizontalArrangement = if (actions == null) headerArrangement else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    painter = painterResource(id = icon),
                    contentDescription = title,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }

            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.merge(titleStyle),
                    maxLines = if (actions != null) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (actions != null) Modifier.weight(1f) else Modifier,
                )
            }

            actions?.invoke(this)
        }
    }
}
