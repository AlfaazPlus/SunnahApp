package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.ExplanationSearchResult
import com.alfaazplus.sunnah.repository.hadith.SearchRepository
import com.alfaazplus.sunnah.ui.components.explore.formatExplanationShareText
import com.alfaazplus.sunnah.ui.components.explore.parseExplanationBlocks
import com.alfaazplus.sunnah.ui.components.explore.parseExplanationHints
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

data class ExplanationsExploreState(
    val isLoading: Boolean = true,
    val preferredLang: String = "en",
    val rootCategories: List<ExplanationCategoryModel> = emptyList(),
    val recentExplanation: ExplanationSummaryRow? = null,
)

data class ExploreInlineSearchState(
    val isSearching: Boolean = false,
    val query: String = "",
    val results: List<ExplanationSearchResult> = emptyList(),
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

    val exploreState: StateFlow<ExplanationsExploreState> = combine(
        ReaderPreferences.hadithTranslationFlow(),
        AppPreferences.lastExplanationIdFlow(),
    ) { langCode, lastId -> langCode to lastId }
        .mapLatest { [langCode, lastId] ->
            withContext(Dispatchers.IO) {
                val categories = repository.getCategories(preferredLang = langCode)

                val recent = if (lastId > 0) {
                    repository.getSummaryById(lastId, preferredLang = langCode)
                } else {
                    null
                }

                ExplanationsExploreState(
                    isLoading = false,
                    preferredLang = langCode,
                    rootCategories = categories.filter { it.parentId == null },
                    recentExplanation = recent,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ExplanationsExploreState(),
        )

    val inlineSearchState: StateFlow<ExploreInlineSearchState> = combine(
        _searchQuery
            .debounce(250.milliseconds)
            .distinctUntilChanged(),
        ReaderPreferences.hadithTranslationFlow(),
        _highlightColor,
    ) { query, langCode, highlight -> Triple(query, langCode, highlight) }
        .transformLatest { [query, langCode, highlight] ->
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                emit(ExploreInlineSearchState(query = ""))
                return@transformLatest
            }

            emit(ExploreInlineSearchState(isSearching = true, query = trimmed))

            val results = withContext(Dispatchers.IO) {
                searchRepository.searchExplanationsInline(
                    query = trimmed,
                    displayLangCode = langCode,
                    highlightColor = highlight,
                    limit = 25,
                )
            }
            emit(
                ExploreInlineSearchState(
                    isSearching = false,
                    query = trimmed,
                    results = results,
                ),
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ExploreInlineSearchState(),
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
                blocks = parseExplanationBlocks(model.blocksJson),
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
