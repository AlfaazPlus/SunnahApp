package com.alfaazplus.sunnah.ui.components.reader.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.components.explore.ExplanationSummaryCard
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class HadithExplanationRequest(
    val hadithId: String,
    val urn: Long?,
)

@HiltViewModel
class HadithExplanationsSheetViewModel @Inject constructor(
    val explanationsRepo: ExplanationsRepository,
) : ViewModel()

@Composable
fun HadithExplanationsSheet(
    request: HadithExplanationRequest?,
    viewModel: HadithExplanationsSheetViewModel = hiltViewModel(),
    onClose: () -> Unit,
) {
    val navController = LocalNavHostController.current
    val preferredLang = ReaderPreferences.observeHadithTranslation()

    val summaries by produceState<List<ExplanationSummaryRow>?>(
        initialValue = null,
        request,
        preferredLang,
    ) {
        val req = request ?: return@produceState
        value = withContext(Dispatchers.IO) {
            viewModel.explanationsRepo.getSummariesForHadith(
                hadithId = req.hadithId,
                urn = req.urn,
                preferredLang = preferredLang,
            )
        }
    }

    LaunchedEffect(summaries, request) {
        val list = summaries ?: return@LaunchedEffect
        if (request != null && list.size == 1) {
            onClose()
            navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(list[0].id))
        }
    }

    val shouldShowSheet = request != null && (summaries == null || summaries!!.size != 1)

    BottomSheet(
        isOpen = shouldShowSheet,
        onDismiss = onClose,
        title = stringResource(R.string.explore_explanations_for_hadith),
    ) {
        val list = summaries
        when {
            list == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Loader()
                }
            }

            list.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.no_explanations_found),
                        style = typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = list,
                        key = { "hexp-${it.id}" },
                    ) { item ->
                        ExplanationSummaryCard(
                            item = item,
                            preferredLang = preferredLang,
                            onClick = {
                                onClose()
                                navController.safeNavigate(
                                    Routes.EXPLANATION_DETAIL.arg(item.id),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
