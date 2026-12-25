package com.alfaazplus.sunnah.ui.components.reader.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.components.explore.CompactHadithRow
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Immutable
data class HadithExplanationsRequest(
    val hadithId: Int,
    val referenceLabel: String? = null,
)

@HiltViewModel
class HadithExplanationsPickerViewModel @Inject constructor(
    private val explanationsRepo: ExplanationsRepository,
) : ViewModel() {
    suspend fun loadSummaries(
        hadithId: Int,
        preferredLang: String,
    ): List<ExplanationSummaryRow> = withContext(Dispatchers.IO) {
        runCatching {
            explanationsRepo.getSummariesForHadith(hadithId, preferredLang)
        }.getOrDefault(emptyList())
    }
}

@Composable
fun HadithExplanationsSheet(
    request: HadithExplanationsRequest?,
    vm: HadithExplanationsPickerViewModel = hiltViewModel(),
    onClose: () -> Unit,
) {
    val navController = LocalNavHostController.current
    val translationLang = ReaderPreferences.observeHadithTranslation()
    val sizePercent = ReaderPreferences.observeTextSizePercentTranslation()
    val isSerif = ReaderPreferences.observeIsSerifFontStyle()

    val summaries by produceState<List<ExplanationSummaryRow>>(
        initialValue = emptyList(),
        request,
        translationLang,
    ) {
        val current = request ?: run {
            value = emptyList()
            return@produceState
        }

        value = vm.loadSummaries(current.hadithId, translationLang)
    }

    BottomSheet(
        isOpen = request != null,
        onDismiss = onClose,
    ) {
        if (request != null) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 8.dp,
                            bottom = 14.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(shapes.medium)
                            .background(colorScheme.surfaceVariant.alpha(0.7f)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_book),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.explore_explanations_for_hadith),
                            style = typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )

                        if (!request.referenceLabel.isNullOrEmpty()) {
                            Text(
                                text = request.referenceLabel,
                                style = typography.labelMedium,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.6f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                ) {
                    summaries.forEachIndexed { index, row ->
                        CompactHadithRow(
                            item = row,
                            sizePercent = sizePercent,
                            isSerif = isSerif,
                            contentPadding = PaddingValues(
                                horizontal = 20.dp,
                                vertical = 12.dp,
                            ),
                            onClick = {
                                navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(row.id))
                            },
                        )

                        if (index < summaries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                color = colorScheme.outlineVariant.alpha(0.4f),
                            )
                        }
                    }
                }
            }
        }
    }
}
