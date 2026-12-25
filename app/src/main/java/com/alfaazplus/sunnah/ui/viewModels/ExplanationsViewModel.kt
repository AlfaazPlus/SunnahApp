package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.ExplanationSearchResult
import com.alfaazplus.sunnah.repository.hadith.SearchRepository
import com.alfaazplus.sunnah.ui.components.explore.formatExplanationShareText
import com.alfaazplus.sunnah.ui.components.explore.parseExplanationHints
import com.alfaazplus.sunnah.ui.search.SearchMatchingStrategy
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

data class ExplanationsExploreState(
    val isLoading: Boolean = true,
    val preferredLang: String = "en",
    val rootCategories: List<ExplanationCategoryModel> = emptyList(),
    val recentExplanations: List<ExplanationSummaryRow> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class ExplanationsViewModel @Inject constructor(
    private val repository: ExplanationsRepository,
    private val searchRepository: SearchRepository,
) : ViewModel() {
    private val _highlightColor = MutableStateFlow(Color.Unspecified)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _appliedSearchQuery = MutableStateFlow("")
    val appliedSearchQuery: StateFlow<String> = _appliedSearchQuery.asStateFlow()

    val exploreState: StateFlow<ExplanationsExploreState> = combine(
        ReaderPreferences.hadithTranslationFlow(),
        AppPreferences.lastExplanationIdsFlow(),
    ) { langCode, recentIds -> langCode to recentIds }
        .mapLatest { [langCode, recentIds] ->
            withContext(Dispatchers.IO) {
                val categories = repository.getCategories(preferredLang = langCode)
                val recent = repository.getRecentSummariesByIds(
                    explanationIds = recentIds,
                    preferredLang = langCode,
                )

                ExplanationsExploreState(
                    isLoading = false,
                    preferredLang = langCode,
                    rootCategories = categories.filter { it.parentId == null },
                    recentExplanations = recent,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ExplanationsExploreState(),
        )

    val inlineSearchResults: Flow<PagingData<ExplanationSearchResult>> = combine(
        _searchQuery
            .debounce(250.milliseconds)
            .distinctUntilChanged(),
        ReaderPreferences.hadithTranslationFlow(),
        _highlightColor,
    ) { query, langCode, highlight -> Triple(query, langCode, highlight) }
        .flatMapLatest { (query, langCode, highlight) ->
            val trimmed = query.trim()
            _appliedSearchQuery.value = trimmed
            if (trimmed.isEmpty()) {
                flowOf(PagingData.empty())
            } else {
                searchRepository.searchExplanations(
                    query = trimmed,
                    matchingStrategy = SearchMatchingStrategy.ALL_WORDS,
                    displayLangCode = langCode,
                    highlightColor = highlight,
                )
            }
        }
        .cachedIn(viewModelScope)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = PagingData.empty(),
        )

    fun updateHighlightColor(color: Color) {
        if (_highlightColor.value != color) {
            _highlightColor.value = color
        }
    }

    suspend fun loadShareText(explanationId: Int, preferredLang: String): String? {
        return withContext(Dispatchers.IO) {
            val pair = repository.getDetailPair(
                explanationId = explanationId,
                preferredLang = preferredLang,
            ) ?: return@withContext null

            val model = pair.primary
            formatExplanationShareText(
                title = model.title,
                attribution = model.attribution,
                blocks = model.blocks,
                explanation = model.explanation,
                hints = parseExplanationHints(model.hintsJson),
                explanationId = model.id,
                displayedLang = model.lang,
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }
}
