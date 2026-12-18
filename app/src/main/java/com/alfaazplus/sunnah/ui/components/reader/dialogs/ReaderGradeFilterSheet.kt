package com.alfaazplus.sunnah.ui.components.reader.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.ui.components.common.AlertCard
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.theme.tightTextStyle

fun HadithGradeCategory.labelRes(): Int = when (this) {
    HadithGradeCategory.SAHIH -> R.string.hadith_grade_sahih
    HadithGradeCategory.HASAN -> R.string.hadith_grade_hasan
    HadithGradeCategory.DAIF -> R.string.hadith_grade_daif
    HadithGradeCategory.MAWDU -> R.string.hadith_grade_mawdu
    HadithGradeCategory.OTHER -> R.string.hadith_grade_other
    HadithGradeCategory.UNGRADED -> R.string.hadith_grade_ungraded
}

fun HadithGradeCategory.accentColor(fallback: Color): Color = when (this) {
    HadithGradeCategory.SAHIH -> Color(
        76,
        175,
        80
    )

    HadithGradeCategory.HASAN -> Color(
        157,
        145,
        43
    )

    HadithGradeCategory.DAIF -> Color(
        244,
        67,
        54
    )

    HadithGradeCategory.MAWDU -> Color(
        158,
        11,
        0
    )

    HadithGradeCategory.OTHER -> fallback
    HadithGradeCategory.UNGRADED -> fallback
}

@Composable
fun ReaderGradeFilterSheet(
    isOpen: Boolean,
    currentFilter: Set<HadithGradeCategory>,
    gradeCounts: Map<HadithGradeCategory, Int>,
    onApply: (Set<HadithGradeCategory>) -> Unit,
    onClose: () -> Unit,
) {
    BottomSheet(
        title = stringResource(R.string.reader_grade_filter_title),
        icon = R.drawable.ic_filter,
        isOpen = isOpen,
        onDismiss = onClose,
    ) {
        val allCategories = HadithGradeCategory.entries
        var draft by remember(
            currentFilter,
            isOpen
        ) {
            mutableStateOf(currentFilter.takeIf { it.isNotEmpty() })
        }
        val effectiveSelected = remember(draft) {
            draft ?: allCategories.toSet()
        }
        val allSelected = effectiveSelected.size == allCategories.size
        val hasMatchingResults = gradeCounts.isEmpty() || effectiveSelected.any { (gradeCounts[it] ?: 0) > 0 }
        val fallbackAccent = colorScheme.onSurfaceVariant

        fun applySelection() {
            val normalized = if (allSelected) emptySet() else effectiveSelected
            onApply(normalized)
            onClose()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AlertCard(
                contentPadding = PaddingValues(
                    horizontal = 12.dp,
                    vertical = 10.dp
                ),
            ) {
                Text(
                    text = stringResource(R.string.reader_grade_filter_note),
                    color = colorScheme.onSurfaceVariant,
                    style = typography.bodyMedium,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                allCategories
                    .chunked(2)
                    .forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { category ->
                                val selected = category in effectiveSelected
                                GradeFilterTile(
                                    label = stringResource(category.labelRes()),
                                    count = gradeCounts[category],
                                    accent = category.accentColor(fallbackAccent),
                                    selected = selected,
                                    onClick = {
                                        val next = effectiveSelected
                                            .toMutableSet()
                                            .apply {
                                                if (selected) remove(category) else add(category)
                                            }
                                        draft = next.toSet()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = {
                        draft = if (allSelected) emptySet() else null
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (allSelected) R.string.clear else R.string.selectAll
                        ),
                        style = typography.labelLarge,
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                TextButton(
                    enabled = draft != null,
                    onClick = { draft = null },
                ) {
                    Text(stringResource(R.string.reset))
                }

                Button(
                    enabled = effectiveSelected.isNotEmpty() && hasMatchingResults && (if (allSelected) emptySet() else effectiveSelected) != currentFilter,
                    onClick = { applySelection() },
                ) {
                    Text(stringResource(R.string.apply_filter))
                }
            }
        }
    }
}

@Composable
private fun GradeFilterTile(
    label: String,
    count: Int?,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) accent.alpha(0.14f) else colorScheme.surfaceContainerLow
    val contentColor = if (selected) accent else colorScheme.onSurface
    val borderColor = if (selected) accent.alpha(0.45f) else colorScheme.outlineVariant.alpha(0.5f)

    Surface(
        modifier = modifier
            .clip(shapes.medium)
            .clickable(onClick = onClick),
        shape = shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(
            1.dp,
            borderColor
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 12.dp,
                    vertical = 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else accent.alpha(0.45f)),
            )

            Text(
                text = label,
                style = typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            if (count != null) {
                Text(
                    text = count.toString(),
                    style = typography.labelSmall,
                    color = if (selected) accent else colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun ReaderActiveGradeFilterBanner(
    activeFilter: Set<HadithGradeCategory>,
    matchedCount: Int,
    totalCount: Int,
    onEditClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (activeFilter.isEmpty()) return

    val labels = HadithGradeCategory.entries
        .filter { it in activeFilter }
        .map { stringResource(it.labelRes()) }
        .joinToString(" · ")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clickable(onClick = onEditClick)
            .padding(
                start = 16.dp,
                end = 6.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_filter),
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(15.dp),
        )

        Text(
            text = labels,
            style = typography.labelMedium.merge(tightTextStyle),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Box(
            modifier = Modifier
                .clip(shapes.small)
                .background(colorScheme.surfaceVariant)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = "$matchedCount/$totalCount",
                style = typography.labelSmall.merge(tightTextStyle),
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        IconButton(
            onClick = onClearClick,
            modifier = Modifier.size(30.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_x),
                contentDescription = stringResource(R.string.clear_filter),
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
