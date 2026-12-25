package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.explanations.ExploreFilterMode
import com.alfaazplus.sunnah.repository.hadith.ExplanationSearchResult
import com.alfaazplus.sunnah.repository.hadith.SearchRepository
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val MAX_SAVED_SCROLL_ENTRIES = 16

data class ScrollRestoreTarget(
    val seq: Int,
    val index: Int,
    val offset: Int,
)

data class ExploreCategoryState(
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isSearching: Boolean = false,
    val hasMore: Boolean = false,
    val preferredLang: String = "en",
    val filterMode: ExploreFilterMode = ExploreFilterMode.CATEGORY,
    val currentCategory: ExplanationCategoryModel? = null,
    val breadcrumbs: List<ExplanationCategoryModel> = emptyList(),
    val subcategories: List<ExplanationCategoryModel> = emptyList(),
    val explanations: List<ExplanationSummaryRow> = emptyList(),
    val searchResults: List<ExplanationSearchResult> = emptyList(),
    val gradeFilter: HadithGradeCategory? = null,
    val searchQuery: String = "",
    val scrollRestore: ScrollRestoreTarget? = null,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class ExploreCategoryViewModel @Inject constructor(
    private val repository: ExplanationsRepository,
    private val searchRepository: SearchRepository,
    deviceProfile: DeviceProfile,
) : ViewModel() {
    private val pageSize: Int = deviceProfile.paging.listPageSize
    val prefetchDistance: Int = deviceProfile.paging.listPrefetchDistance

    private val _state = MutableStateFlow(ExploreCategoryState())
    val state: StateFlow<ExploreCategoryState> = _state.asStateFlow()

    private val _categoryId = MutableStateFlow<Int?>(null)
    private val _filterMode = MutableStateFlow(ExploreFilterMode.CATEGORY)
    private val _gradeFilter = MutableStateFlow<HadithGradeCategory?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _highlightColor = MutableStateFlow(Color.Unspecified)

    private var cachedLang: String? = null
    private var categoriesById: Map<Int, ExplanationCategoryModel> = emptyMap()
    private var childrenByParent: Map<Int, List<ExplanationCategoryModel>> = emptyMap()
    private var cachedScopeKey: ScopeKey? = null
    private var cachedScopeIds: IntArray? = null

    private val pagingMutex = Mutex()
    private var nextOffset = 0
    private var loadGeneration = 0
    private var scrollRestoreSeq = 0
    private var activeScrollKey: ScrollKey? = null
    private var initializedArgs: Pair<Int, ExploreFilterMode>? = null

    private val savedScrolls = object : LinkedHashMap<ScrollKey, SavedScrollState>(
        MAX_SAVED_SCROLL_ENTRIES,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ScrollKey, SavedScrollState>?): Boolean {
            return size > MAX_SAVED_SCROLL_ENTRIES
        }
    }

    init {
        viewModelScope.launch {
            val debouncedQuery = _searchQuery
                .map { it.trim() }
                .distinctUntilChanged()
                .debounce { query -> if (query.isEmpty()) 0L else 180L }

            combine(
                _categoryId,
                _filterMode,
                _gradeFilter,
                debouncedQuery,
                ReaderPreferences.hadithTranslationFlow(),
            ) { catId, mode, grade, query, lang ->
                LoadRequest(catId, mode, grade, query, lang)
            }.collectLatest { req ->
                val categoryId = req.categoryId ?: return@collectLatest
                reload(req.copy(categoryId = categoryId))
            }
        }
    }

    fun updateHighlightColor(color: Color) {
        if (_highlightColor.value != color) {
            _highlightColor.value = color
        }
    }

    fun initArgs(categoryId: Int, filterModeRaw: String?) {
        val mode = ExploreFilterMode.fromValue(filterModeRaw)
        val args = categoryId to mode
        if (initializedArgs == args) return
        initializedArgs = args

        _filterMode.value = mode
        _gradeFilter.value = if (mode == ExploreFilterMode.SAHIH) HadithGradeCategory.SAHIH else null
        _searchQuery.value = ""
        _categoryId.value = categoryId
    }

    fun saveCurrentScroll(index: Int, offset: Int) {
        val key = activeScrollKey ?: return
        savedScrolls[key] = SavedScrollState(
            index = index,
            offset = offset,
            loadedCount = nextOffset.coerceAtLeast(pageSize),
        )
    }

    fun consumeScrollRestore(seq: Int) {
        _state.update { st ->
            if (st.scrollRestore?.seq == seq) st.copy(scrollRestore = null) else st
        }
    }

    fun setGradeFilter(
        grade: HadithGradeCategory?,
        currentScrollIndex: Int = 0,
        currentScrollOffset: Int = 0,
    ) {
        if (_gradeFilter.value == grade) return
        saveCurrentScroll(currentScrollIndex, currentScrollOffset)
        _gradeFilter.value = grade
    }

    fun setSearchQuery(
        query: String,
        currentScrollIndex: Int = 0,
        currentScrollOffset: Int = 0,
    ) {
        if (_searchQuery.value == query) return
        saveCurrentScroll(currentScrollIndex, currentScrollOffset)
        _searchQuery.value = query
        _state.update {
            it.copy(
                searchQuery = query,
                isSearching = query.isNotBlank(),
            )
        }
    }

    fun clearFilters(
        currentScrollIndex: Int = 0,
        currentScrollOffset: Int = 0,
    ) {
        if (_gradeFilter.value == null && _searchQuery.value.isEmpty()) return
        saveCurrentScroll(currentScrollIndex, currentScrollOffset)
        _searchQuery.value = ""
        _gradeFilter.value = null
        _state.update {
            it.copy(
                searchQuery = "",
                isSearching = false,
                gradeFilter = null,
            )
        }
    }

    fun loadMore() {
        val current = _state.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return

        val gen = loadGeneration
        val categoryId = _categoryId.value ?: return
        val mode = _filterMode.value
        val grade = _gradeFilter.value
        val query = _searchQuery.value.trim()
        val lang = current.preferredLang

        viewModelScope.launch {
            pagingMutex.withLock {
                if (gen != loadGeneration || _state.value.isLoadingMore || !_state.value.hasMore) return@withLock
                _state.update { it.copy(isLoadingMore = true) }

                val page = withContext(Dispatchers.IO) {
                    fetchPage(
                        categoryId = categoryId,
                        mode = mode,
                        lang = lang,
                        grade = grade,
                        searchQuery = query,
                        offset = nextOffset,
                    )
                }

                if (gen != loadGeneration) return@withLock
                nextOffset += page.size

                _state.update { st ->
                    if (query.isNotBlank()) {
                        val existingIds = st.searchResults.mapTo(HashSet(st.searchResults.size)) { it.summary.id }
                        val merged = ArrayList<ExplanationSearchResult>(st.searchResults.size + page.searchResults.size)
                        merged.addAll(st.searchResults)
                        for (row in page.searchResults) {
                            if (existingIds.add(row.summary.id)) merged.add(row)
                        }
                        st.copy(
                            isLoadingMore = false,
                            hasMore = page.size >= pageSize,
                            searchResults = merged,
                        )
                    } else {
                        val existingIds = st.explanations.mapTo(HashSet(st.explanations.size)) { it.id }
                        val merged = ArrayList<ExplanationSummaryRow>(st.explanations.size + page.explanations.size)
                        merged.addAll(st.explanations)
                        for (row in page.explanations) {
                            if (existingIds.add(row.id)) merged.add(row)
                        }
                        st.copy(
                            isLoadingMore = false,
                            hasMore = page.size >= pageSize,
                            explanations = merged,
                        )
                    }
                }
            }
        }
    }

    private suspend fun reload(req: LoadRequest) {
        val gen = ++loadGeneration
        val categoryId = req.categoryId ?: return
        val newScrollKey = ScrollKey(
            categoryId = categoryId,
            mode = req.mode,
            grade = req.grade,
            searchQuery = req.searchQuery,
        )
        val savedScroll = savedScrolls[newScrollKey]
        val initialLimit = savedScroll?.loadedCount?.coerceAtLeast(pageSize) ?: pageSize
        val isSameCategoryAndMode =
            !_state.value.isLoading && _state.value.currentCategory?.id == categoryId && _state.value.filterMode == req.mode
        val isSearchOnlyChange =
            isSameCategoryAndMode && activeScrollKey?.categoryId == categoryId && activeScrollKey?.mode == req.mode && activeScrollKey?.grade == req.grade && activeScrollKey?.searchQuery != req.searchQuery

        _state.update {
            it.copy(
                isLoading = !isSameCategoryAndMode && it.currentCategory == null && it.explanations.isEmpty(),
                isLoadingMore = false,
                preferredLang = req.lang,
                filterMode = req.mode,
                gradeFilter = req.grade,
                searchQuery = _searchQuery.value,
            )
        }

        val (currentCat, breadcrumbs, subcategories, firstPage) = withContext(Dispatchers.IO) {
            ensureCategoriesLoaded(req.lang)

            val cat = if (req.mode == ExploreFilterMode.CATEGORY) categoriesById[categoryId] else null
            val crumbs = if (req.mode == ExploreFilterMode.CATEGORY && cat != null) {
                buildBreadcrumbs(cat)
            } else {
                emptyList()
            }

            val subs = if (req.mode == ExploreFilterMode.CATEGORY) {
                childrenByParent[categoryId].orEmpty()
            } else {
                emptyList()
            }

            val page = fetchPage(
                categoryId = categoryId,
                mode = req.mode,
                lang = req.lang,
                grade = req.grade,
                searchQuery = req.searchQuery,
                limit = initialLimit,
                offset = 0,
            )

            ReloadResult(cat, crumbs, subs, page)
        }

        if (gen != loadGeneration) return
        nextOffset = firstPage.size
        activeScrollKey = newScrollKey

        val restoreTarget = if (isSearchOnlyChange && savedScroll == null) {
            null
        } else {
            ScrollRestoreTarget(
                seq = ++scrollRestoreSeq,
                index = savedScroll?.index ?: 0,
                offset = savedScroll?.offset ?: 0,
            )
        }

        _state.value = ExploreCategoryState(
            isLoading = false,
            isLoadingMore = false,
            isSearching = false,
            hasMore = firstPage.size >= initialLimit,
            preferredLang = req.lang,
            filterMode = req.mode,
            currentCategory = currentCat,
            breadcrumbs = breadcrumbs,
            subcategories = subcategories,
            explanations = firstPage.explanations,
            searchResults = firstPage.searchResults,
            gradeFilter = req.grade,
            searchQuery = _searchQuery.value,
            scrollRestore = restoreTarget,
        )
    }

    private suspend fun ensureCategoriesLoaded(lang: String) {
        if (cachedLang == lang && categoriesById.isNotEmpty()) return
        val cats = repository.getCategories(preferredLang = lang)
        cachedLang = lang
        categoriesById = cats.associateBy { it.id }
        childrenByParent = cats
            .filter { it.parentId != null }
            .groupBy { it.parentId!! }
    }

    private fun buildBreadcrumbs(target: ExplanationCategoryModel): List<ExplanationCategoryModel> {
        val chain = ArrayList<ExplanationCategoryModel>(5)
        var node: ExplanationCategoryModel? = target
        val seen = HashSet<Int>(6)
        while (node != null && seen.add(node.id)) {
            chain.add(node)
            node = node.parentId?.let { categoriesById[it] }
        }
        chain.reverse()
        return chain
    }

    private suspend fun resolveScopeIds(
        categoryId: Int,
        mode: ExploreFilterMode,
        grade: HadithGradeCategory?,
    ): IntArray? {
        val effectiveGrade = if (mode == ExploreFilterMode.SAHIH) {
            grade ?: HadithGradeCategory.SAHIH
        } else {
            grade
        }

        if (mode == ExploreFilterMode.ALL && effectiveGrade == null) {
            return null
        }

        val key = ScopeKey(categoryId, mode, effectiveGrade)
        val cached = cachedScopeIds

        if (cachedScopeKey == key && cached != null) {
            return cached
        }

        val ids = when (mode) {
            ExploreFilterMode.CATEGORY -> repository.getExplanationIdsForCategory(
                categoryId = categoryId,
                gradeFilter = effectiveGrade,
            )

            ExploreFilterMode.ALL,
            ExploreFilterMode.SAHIH,
            -> repository.getHadithLinkedExplanationIds(
                gradeFilter = effectiveGrade,
            )
        }

        cachedScopeKey = key
        cachedScopeIds = ids
        return ids
    }

    private suspend fun fetchPage(
        categoryId: Int,
        mode: ExploreFilterMode,
        lang: String,
        grade: HadithGradeCategory?,
        searchQuery: String,
        limit: Int = pageSize,
        offset: Int,
    ): FetchedPage {
        if (searchQuery.isNotBlank()) {
            val allowedIds = resolveScopeIds(categoryId, mode, grade)
            val results = searchRepository.searchExplanationsInScope(
                query = searchQuery,
                allowedIds = allowedIds,
                displayLangCode = lang,
                highlightColor = _highlightColor.value,
                limit = limit,
                offset = offset,
            )

            return FetchedPage(searchResults = results)
        }

        val rows = when (mode) {
            ExploreFilterMode.CATEGORY -> repository.getSummariesForCategoryPaged(
                categoryId = categoryId,
                preferredLang = lang,
                gradeFilter = grade,
                limit = limit,
                offset = offset,
            )

            ExploreFilterMode.ALL -> repository.getAllSummariesPaged(
                preferredLang = lang,
                gradeFilter = grade,
                limit = limit,
                offset = offset,
            )

            ExploreFilterMode.SAHIH -> repository.getAllSummariesPaged(
                preferredLang = lang,
                gradeFilter = grade ?: HadithGradeCategory.SAHIH,
                limit = limit,
                offset = offset,
            )
        }

        return FetchedPage(explanations = rows)
    }

    private data class ScopeKey(
        val categoryId: Int,
        val mode: ExploreFilterMode,
        val grade: HadithGradeCategory?,
    )

    private data class ScrollKey(
        val categoryId: Int,
        val mode: ExploreFilterMode,
        val grade: HadithGradeCategory?,
        val searchQuery: String,
    )

    private data class SavedScrollState(
        val index: Int,
        val offset: Int,
        val loadedCount: Int,
    )

    private data class LoadRequest(
        val categoryId: Int?,
        val mode: ExploreFilterMode,
        val grade: HadithGradeCategory?,
        val searchQuery: String,
        val lang: String,
    )

    private data class FetchedPage(
        val explanations: List<ExplanationSummaryRow> = emptyList(),
        val searchResults: List<ExplanationSearchResult> = emptyList(),
    ) {
        val size: Int
            get() = if (searchResults.isNotEmpty()) searchResults.size else explanations.size
    }

    private data class ReloadResult(
        val currentCat: ExplanationCategoryModel?,
        val breadcrumbs: List<ExplanationCategoryModel>,
        val subcategories: List<ExplanationCategoryModel>,
        val firstPage: FetchedPage,
    )
}
