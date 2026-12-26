package com.alfaazplus.sunnah.ui.viewModels

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.alfaazplus.sunnah.db.entities.scholars.Scholar
import com.alfaazplus.sunnah.db.entities.userdata.v2.SearchHistory
import com.alfaazplus.sunnah.repository.hadith.ExplanationSearchResult
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.repository.hadith.SearchRepository
import com.alfaazplus.sunnah.repository.userdata.UserRepository
import com.alfaazplus.sunnah.ui.search.BookSearchQuickResult
import com.alfaazplus.sunnah.ui.search.BooksSearchResult
import com.alfaazplus.sunnah.ui.search.HadithSearchQuickResult
import com.alfaazplus.sunnah.ui.search.HadithSearchResult
import com.alfaazplus.sunnah.ui.search.SearchFilters
import com.alfaazplus.sunnah.ui.search.SearchFiltersStore
import com.alfaazplus.sunnah.ui.search.SearchIndexMonitor
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
open class SearchViewModel @Inject constructor(
    @ApplicationContext
    private val appContext: Context,
    private val repo: HadithRepository,
    private val searchRepo: SearchRepository,
    private val userRepo: UserRepository,
) : ViewModel() {
    var primaryColor = Color.Unspecified

    private val indexingFlow = SearchIndexMonitor.isIndexingFlow(appContext)

    val isSearchIndexing = indexingFlow.stateIn(
        viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    private val ftsIndexGeneration = MutableStateFlow(0)
    private val historyCommitMutex = Mutex()
    private var sessionHistoryId: Long? = null
    private var sessionHistoryKey: String? = null
    private var suppressNextAutoCommit = false

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    val searchHistory: StateFlow<List<SearchHistory>> = userRepo
        .observeSearchHistory()
        .stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _currentFilters = MutableStateFlow(SearchFiltersStore.read())
    val currentFilters = _currentFilters.asStateFlow()

    init {
        viewModelScope.launch {
            var wasIndexing = false

            indexingFlow.collect { indexing ->
                if (wasIndexing && !indexing) {
                    ftsIndexGeneration.update { it + 1 }
                }

                wasIndexing = indexing
            }
        }

        // Auto-save settled queries during keystroke search, replacing partial refinements in-place.
        viewModelScope.launch {
            _searchQuery
                .debounce(2.5.seconds)
                .distinctUntilChanged()
                .collect { query ->
                    if (suppressNextAutoCommit) {
                        suppressNextAutoCommit = false
                        return@collect
                    }

                    if (isWorthSavingQuery(query)) {
                        commitSearchQueryInternal(query, allowReplace = true)
                    }
                }
        }
    }

    val hadithsSearchResults: Flow<PagingData<HadithSearchResult>> = combine(
        _currentFilters,
        _searchQuery
            .debounce(300.milliseconds)
            .distinctUntilChanged(),
        ReaderPreferences.hadithTranslationFlow(),
        ftsIndexGeneration,
    ) { filters, query, langCode, _ ->
        Triple(filters, query, langCode)
    }
        .flatMapLatest { [filters, query, langCode] ->
            searchRepo.searchHadiths(
                query,
                collectionIds = filters.selectedCollections
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.toSet()
                    ?.takeIf { it.isNotEmpty() },
                matchingStrategy = filters.matchingStrategy,
                primaryColor,
                langCode,
            )
        }
        .cachedIn(viewModelScope)
        .stateIn(
            viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = PagingData.empty(),
        )


    val booksSearchResults: Flow<PagingData<BooksSearchResult>> = combine(
        _currentFilters,
        _searchQuery
            .debounce(300.milliseconds)
            .distinctUntilChanged(),
        ReaderPreferences.hadithTranslationFlow(),
    ) { filters, query, langCode ->
        Triple(filters, query, langCode)
    }
        .flatMapLatest { [filters, query, langCode] ->
            searchRepo.searchBooks(
                query,
                collectionIds = filters.selectedCollections
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.toSet()
                    ?.takeIf { it.isNotEmpty() },
                langCode,
            )
        }
        .cachedIn(viewModelScope)
        .stateIn(
            viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = PagingData.empty(),
        )

    val scholarsSearchResults: Flow<PagingData<Scholar>> = _searchQuery
        .debounce(300.milliseconds)
        .distinctUntilChanged()
        .flatMapLatest { query ->
            repo.searchScholars(query)
        }
        .cachedIn(viewModelScope)
        .stateIn(
            viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = PagingData.empty(),
        )

    val explanationsSearchResults: Flow<PagingData<ExplanationSearchResult>> = combine(
        _currentFilters,
        _searchQuery
            .debounce(300.milliseconds)
            .distinctUntilChanged(),
        ReaderPreferences.hadithTranslationFlow(),
        ftsIndexGeneration,
    ) { filters, query, langCode, _ ->
        Triple(filters, query, langCode)
    }
        .flatMapLatest { [filters, query, langCode] ->
            searchRepo.searchExplanations(
                query = query,
                matchingStrategy = filters.matchingStrategy,
                displayLangCode = langCode,
                highlightColor = primaryColor,
            )
        }
        .cachedIn(viewModelScope)
        .stateIn(
            viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = PagingData.empty(),
        )

    val quickHadithResults: StateFlow<List<HadithSearchQuickResult>> = combine(
        _currentFilters,
        _searchQuery
            .debounce(300.milliseconds)
            .distinctUntilChanged(),
        ReaderPreferences.hadithTranslationFlow(),
    ) { filters, query, langCode -> Triple(filters, query, langCode) }
        .mapLatest { [filters, query, langCode] ->
            repo.getQuickHadithSearchResults(
                query = query,
                collectionIds = filters.selectedCollections
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.toSet()
                    ?.takeIf { it.isNotEmpty() },
                displayLangCode = langCode,
            )
        }
        .stateIn(
            viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList(),
        )

    val quickBookResults: StateFlow<List<BookSearchQuickResult>> = combine(
        _currentFilters,
        _searchQuery
            .debounce(300.milliseconds)
            .distinctUntilChanged(),
        ReaderPreferences.hadithTranslationFlow(),
    ) { filters, query, langCode -> Triple(filters, query, langCode) }
        .mapLatest { [filters, query, langCode] ->
            repo.getQuickBookSearchResults(
                query = query,
                collectionIds = filters.selectedCollections
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.toSet()
                    ?.takeIf { it.isNotEmpty() },
                displayLangCode = langCode,
            )
        }
        .stateIn(
            viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList(),
        )

    fun onSearchQueryChanged(query: String) {
        if (query.isBlank()) {
            resetHistorySession()
        }

        suppressNextAutoCommit = false
        _searchQuery.value = query
    }

    fun selectSearchQuery(query: String) {
        val normalized = normalizeQueryForHistory(query) ?: return

        resetHistorySession()
        suppressNextAutoCommit = true
        _searchQuery.value = normalized

        viewModelScope.launch {
            commitSearchQueryInternal(normalized, allowReplace = false)
        }
    }

    fun commitSearchQuery(query: String = _searchQuery.value) {
        if (!isWorthSavingQuery(query)) return

        viewModelScope.launch {
            commitSearchQueryInternal(query, allowReplace = true)
        }
    }

    private suspend fun commitSearchQueryInternal(
        rawQuery: String,
        allowReplace: Boolean,
    ) {
        val normalized = normalizeQueryForHistory(rawQuery) ?: return
        val newKey = normalized.lowercase(Locale.ROOT)

        historyCommitMutex.withLock {
            val prevId = sessionHistoryId
            val prevKey = sessionHistoryKey

            if (prevId != null && prevKey == newKey) {
                return
            }

            val replaceId = if (allowReplace && prevId != null && prevKey != null && isQueryRefinement(prevKey, newKey)) {
                prevId
            } else {
                null
            }

            val savedId = userRepo.saveSearchHistory(normalized, replaceId = replaceId)

            sessionHistoryId = savedId
            sessionHistoryKey = if (savedId != null) newKey else null
        }
    }

    private fun resetHistorySession() {
        sessionHistoryId = null
        sessionHistoryKey = null
    }

    fun removeSearchHistory(id: Long) {
        if (sessionHistoryId == id) {
            resetHistorySession()
        }

        viewModelScope.launch {
            userRepo.deleteSearchHistory(id)
        }
    }

    fun clearSearchHistory() {
        resetHistorySession()

        viewModelScope.launch {
            userRepo.clearSearchHistory()
        }
    }

    private fun normalizeQueryForHistory(rawQuery: String): String? {
        val normalized = rawQuery.trim().replace(WHITESPACE_REGEX, " ")
        return normalized.takeIf { it.isNotEmpty() }
    }

    private fun isWorthSavingQuery(rawQuery: String): Boolean {
        val normalized = normalizeQueryForHistory(rawQuery) ?: return false

        if (!normalized.any { it.isLetterOrDigit() }) {
            return false
        }

        // Allow single-digit lookups (e.g. "1"), skip single-letter keystroke noise (e.g. "a").
        if (normalized.length == 1 && !normalized[0].isDigit()) {
            return false
        }

        return true
    }

    private fun isQueryRefinement(previousKey: String, newKey: String): Boolean {
        return newKey.startsWith(previousKey) || previousKey.startsWith(newKey)
    }

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")
    }

    fun historySuggestionsForDisplay(
        query: String,
        history: List<SearchHistory>,
    ): List<SearchHistory> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || history.isEmpty()) return emptyList()

        val lower = trimmed.lowercase()
        val prefix = ArrayList<SearchHistory>(5)
        val contains = ArrayList<SearchHistory>(5)

        for (entry in history) {
            if (entry.queryKey == lower) continue

            if (entry.query.startsWith(trimmed, ignoreCase = true)) {
                if (prefix.size < 5) {
                    prefix.add(entry)
                }
            } else if (entry.query.contains(trimmed, ignoreCase = true)) {
                if (contains.size < 5) {
                    contains.add(entry)
                }
            }
        }

        if (prefix.size >= 5) return prefix

        return (prefix + contains).take(5)
    }

    fun setFilters(filters: SearchFilters) {
        _currentFilters.value = filters

        viewModelScope.launch {
            SearchFiltersStore.write(filters)
        }
    }
}
