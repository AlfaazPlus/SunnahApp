package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.ExplanationSearchResult
import com.alfaazplus.sunnah.repository.hadith.SearchRepository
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
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject

data class ExplanationsExploreState(
    val isLoading: Boolean = true,
    val preferredLang: String = "en",
    val rootCategories: List<ExplanationCategoryModel> = emptyList(),
    val featuredExplanation: ExplanationSummaryRow? = null,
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
    var highlightColor: Color = Color.Unspecified

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val exploreState: StateFlow<ExplanationsExploreState> = combine(
        ReaderPreferences.hadithTranslationFlow(),
        AppPreferences.lastExplanationIdFlow(),
    ) { langCode, lastId -> langCode to lastId }
        .mapLatest { (langCode, lastId) ->
            withContext(Dispatchers.IO) {
                val categories = repository.getCategories(preferredLang = langCode)
                val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
                val featured = repository.getDailyExplanationSummary(
                    dayOfYear = dayOfYear,
                    preferredLang = langCode,
                )
                val recent = if (lastId > 0) {
                    repository.getSummaryById(lastId, preferredLang = langCode)
                } else {
                    null
                }
                ExplanationsExploreState(
                    isLoading = false,
                    preferredLang = langCode,
                    rootCategories = categories.filter { it.parentId == null },
                    featuredExplanation = featured,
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
            .debounce(250)
            .distinctUntilChanged(),
        ReaderPreferences.hadithTranslationFlow(),
    ) { query, langCode -> query to langCode }
        .mapLatest { (query, langCode) ->
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                return@mapLatest ExploreInlineSearchState(query = "")
            }

            val results = withContext(Dispatchers.IO) {
                searchRepository.searchExplanationsInline(
                    query = trimmed,
                    displayLangCode = langCode,
                    highlightColor = highlightColor,
                    limit = 25,
                )
            }
            ExploreInlineSearchState(
                isSearching = false,
                query = trimmed,
                results = results,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ExploreInlineSearchState(),
        )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }
}
