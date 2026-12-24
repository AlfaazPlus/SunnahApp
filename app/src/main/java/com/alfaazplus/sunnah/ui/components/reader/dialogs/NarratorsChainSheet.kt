package com.alfaazplus.sunnah.ui.components.reader.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.scholars.Scholar
import com.alfaazplus.sunnah.helpers.ScholarsHelper
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.viewModels.NarratorsViewModel


@Composable
fun NarratorsChainSheet(
    hadithId: String?,
    onClose: () -> Unit,
) {

    BottomSheet(
        isOpen = hadithId != null,
        onDismiss = onClose,
        title = stringResource(R.string.narrators_chain),
    ) {
        if (hadithId != null) {
            Content(hadithId)
        }
    }
}

@Composable
private fun Content(
    hadithId: String,
    vm: NarratorsViewModel = hiltViewModel(),
) {
    LaunchedEffect(hadithId) {
        if (hadithId.isNotBlank()) {
            vm.setHadithId(hadithId)
        }
    }

    val narrators by vm.narrators.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier.fillMaxWidth(),
    ) {
        val items = narrators
        when {
            items == null -> {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }

            items.isEmpty() -> {
                Text(
                    text = stringResource(R.string.no_results_found),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                )
            }

            else -> {
                NarratorsChainList(items)
            }
        }
    }
}


@Composable
fun NarratorsChainList(
    narrators: List<Scholar>,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val totalNarrators = narrators.size

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 32.dp,
        ),
    ) {
        items(
            count = totalNarrators,
            key = { "${narrators[it].id}_idx_$it" },
        ) { i ->
            NarratorTimelineItem(
                narrator = narrators[i],
                stepNumber = i + 1,
                isFirst = i == 0,
                isLast = i == totalNarrators - 1,
            )
        }
    }
}

@Composable
private fun NarratorTimelineItem(
    narrator: Scholar,
    stepNumber: Int,
    isFirst: Boolean,
    isLast: Boolean,
) {
    val rankColor = ScholarsHelper.getScholarRankColor(narrator.rank)
    val railColor = MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        Column(
            modifier = Modifier
                .width(32.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(if (isFirst) MaterialTheme.colorScheme.surface.alpha(0f) else railColor),
            )

            Surface(
                shape = CircleShape,
                color = rankColor.alpha(0.18f),
                border = BorderStroke(1.5.dp, rankColor.alpha(0.7f)),
                modifier = Modifier.size(24.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stepNumber.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(if (isLast) MaterialTheme.colorScheme.surface.alpha(0f) else railColor),
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 5.dp),
        ) {
            NarratorCard(narrator)
        }
    }
}

@Composable
private fun NarratorCard(
    narrator: Scholar,
) {
    val navController = LocalNavHostController.current
    val rankColor = ScholarsHelper.getScholarRankColor(narrator.rank)
    val rankName = ScholarsHelper.getScholarRankName(narrator.rank)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = rankColor.alpha(0.08f),
        ),
        border = BorderStroke(
            color = rankColor.alpha(0.4f),
            width = 1.dp,
        ),
        onClick = {
            navController.safeNavigate(route = Routes.SCHOLAR_INFO.arg(narrator.id))
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = narrator.shortName ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                if (!narrator.arabic.isNullOrBlank()) {
                    val showTashkeel = ReaderPreferences.observeShowTashkeel()
                    val arabicName = if (showTashkeel) {
                        narrator.arabic
                    } else {
                        StringUtils.stripArabicTashkeel(narrator.arabic)
                    }

                    Text(
                        text = arabicName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = LanguageFontRegistry.bodyFont("ar"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (!rankName.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = rankColor.alpha(0.16f),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Text(
                            text = rankName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(16.dp),
            )
        }
    }
}
