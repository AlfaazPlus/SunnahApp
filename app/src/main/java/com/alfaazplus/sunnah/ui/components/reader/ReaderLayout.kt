package com.alfaazplus.sunnah.ui.components.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.utils.preferences.HadithLayout
import com.alfaazplus.sunnah.ui.viewModels.ReaderViewModel

@Composable
fun ReaderLayout(
    readerVm: ReaderViewModel,
    nestedScrollConnection: NestedScrollConnection,
) {
    val currentBookId by readerVm.activeBookId.collectAsStateWithLifecycle()
    val gradeFilter by readerVm.gradeFilter.collectAsStateWithLifecycle()

    // Observe font pack changes once at the reader root instead of per hadith row.
    @Suppress(
        "UNUSED_VARIABLE",
        "unused"
    )
    val fontRevision = LanguageFontRegistry.fontRevision

    val _layoutMode by readerVm.layoutMode.collectAsStateWithLifecycle()
    val layoutMode = _layoutMode ?: return Loader(fill = true)

    val prevLayoutMode = remember { mutableStateOf(layoutMode) }

    LaunchedEffect(layoutMode) {
        val prev = prevLayoutMode.value
        prevLayoutMode.value = layoutMode

        if (prev != layoutMode) {
            readerVm.handleHadithLayoutTransition(layoutMode)
        }
    }

    val _preparedData by readerVm.preparedData.collectAsStateWithLifecycle()
    val preparedData = _preparedData

    if (preparedData == null || currentBookId != preparedData.bookId) {
        return Loader(fill = true)
    }

    if (preparedData.items.isEmpty() && gradeFilter.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(
                16.dp,
                Alignment.CenterVertically
            ),
        ) {
            Text(
                text = stringResource(R.string.reader_grade_filter_empty),
                style = typography.bodyLarge,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Button(onClick = { readerVm.clearGradeFilter() }) {
                Text(stringResource(R.string.clear_filter))
            }
        }
    } else {
        when (layoutMode) {
            HadithLayout.HORIZONTAL -> {
                HorizontalReader(
                    readerVm,
                    preparedData,
                    nestedScrollConnection
                )
            }

            HadithLayout.VERTICAL -> {
                VerticalReader(
                    readerVm,
                    preparedData,
                    nestedScrollConnection
                )
            }
        }
    }
}
