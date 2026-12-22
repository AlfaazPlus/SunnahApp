package com.alfaazplus.sunnah.ui.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationSortOrder
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.explanations.ExploreFilterMode
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val CATEGORY_PAGE_SIZE = 30

data class ExploreCategoryState(
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val preferredLang: String = "en",
    val filterMode: ExploreFilterMode = ExploreFilterMode.CATEGORY,
    val currentCategory: ExplanationCategoryModel? = null,
    val breadcrumbs: List<ExplanationCategoryModel> = emptyList(),
    val subcategories: List<ExplanationCategoryModel> = emptyList(),
    val explanations: List<ExplanationSummaryRow> = emptyList(),
    val gradeFilter: HadithGradeCategory? = null,
    val sortOrder: ExplanationSortOrder = ExplanationSortOrder.DEFAULT,
)

@HiltViewModel
class ExploreCategoryViewModel @Inject constructor(
    private val repository: ExplanationsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ExploreCategoryState())
    val state: StateFlow<ExploreCategoryState> = _state.asStateFlow()

    private val _categoryId = MutableStateFlow<Int?>(null)
    private val _filterMode = MutableStateFlow(ExploreFilterMode.CATEGORY)
    private val _gradeFilter = MutableStateFlow<HadithGradeCategory?>(null)
    private val _sortOrder = MutableStateFlow(ExplanationSortOrder.DEFAULT)

    private var cachedLang: String? = null
    private var cachedCategories: List<ExplanationCategoryModel> = emptyList()
    private var categoriesById: Map<Int, ExplanationCategoryModel> = emptyMap()
    private var childrenByParent: Map<Int, List<ExplanationCategoryModel>> = emptyMap()

    private val pagingMutex = Mutex()
    private var nextOffset = 0
    private var loadGeneration = 0
    private var initializedArgs: Pair<Int, ExploreFilterMode>? = null

    init {
        viewModelScope.launch {
            combine(
                _categoryId,
                _filterMode,
                _gradeFilter,
                _sortOrder,
                ReaderPreferences.hadithTranslationFlow(),
            ) { catId, mode, grade, sort, lang ->
                LoadRequest(catId, mode, grade, sort, lang)
            }.collectLatest { req ->
                val categoryId = req.categoryId ?: return@collectLatest
                reload(req.copy(categoryId = categoryId))
            }
        }
    }

    fun initArgs(categoryId: Int, filterModeRaw: String?) {
        val mode = ExploreFilterMode.fromValue(filterModeRaw)
        val args = categoryId to mode
        if (initializedArgs == args) return
        initializedArgs = args

        _filterMode.value = mode
        _gradeFilter.value = if (mode == ExploreFilterMode.SAHIH) HadithGradeCategory.SAHIH else null
        _sortOrder.value = ExplanationSortOrder.DEFAULT
        _categoryId.value = categoryId
    }

    fun openCategory(categoryId: Int) {
        if (_categoryId.value == categoryId && _filterMode.value == ExploreFilterMode.CATEGORY) return
        _filterMode.value = ExploreFilterMode.CATEGORY
        _categoryId.value = categoryId
    }

    fun navigateUpBreadcrumb(): Boolean {
        val crumbs = _state.value.breadcrumbs
        if (crumbs.size <= 1) return false
        openCategory(crumbs[crumbs.size - 2].id)
        return true
    }

    fun setGradeFilter(grade: HadithGradeCategory?) {
        _gradeFilter.value = grade
    }

    fun setSortOrder(sort: ExplanationSortOrder) {
        _sortOrder.value = sort
    }

    fun loadMore() {
        val current = _state.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return

        val gen = loadGeneration
        val categoryId = _categoryId.value ?: return
        val mode = _filterMode.value
        val grade = _gradeFilter.value
        val sort = _sortOrder.value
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
                        sort = sort,
                        offset = nextOffset,
                    )
                }

                if (gen != loadGeneration) return@withLock
                nextOffset += page.size

                _state.update { st ->
                    val existingIds = st.explanations.mapTo(HashSet(st.explanations.size)) { it.id }
                    val merged = ArrayList<ExplanationSummaryRow>(st.explanations.size + page.size)
                    merged.addAll(st.explanations)
                    for (row in page) {
                        if (existingIds.add(row.id)) merged.add(row)
                    }
                    st.copy(
                        isLoadingMore = false,
                        hasMore = page.size >= CATEGORY_PAGE_SIZE,
                        explanations = merged,
                    )
                }
            }
        }
    }

    private suspend fun reload(req: LoadRequest) {
        val gen = ++loadGeneration
        val categoryId = req.categoryId ?: return

        _state.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                preferredLang = req.lang,
                filterMode = req.mode,
                gradeFilter = req.grade,
                sortOrder = req.sort,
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
                sort = req.sort,
                offset = 0,
            )
            ReloadResult(cat, crumbs, subs, page)
        }

        if (gen != loadGeneration) return
        nextOffset = firstPage.size

        _state.value = ExploreCategoryState(
            isLoading = false,
            isLoadingMore = false,
            hasMore = firstPage.size >= CATEGORY_PAGE_SIZE,
            preferredLang = req.lang,
            filterMode = req.mode,
            currentCategory = currentCat,
            breadcrumbs = breadcrumbs,
            subcategories = subcategories,
            explanations = firstPage,
            gradeFilter = req.grade,
            sortOrder = req.sort,
        )
    }

    private suspend fun ensureCategoriesLoaded(lang: String) {
        if (cachedLang == lang && cachedCategories.isNotEmpty()) return
        val cats = repository.getCategories(preferredLang = lang)
        cachedLang = lang
        cachedCategories = cats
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

    private suspend fun fetchPage(
        categoryId: Int,
        mode: ExploreFilterMode,
        lang: String,
        grade: HadithGradeCategory?,
        sort: ExplanationSortOrder,
        offset: Int,
    ): List<ExplanationSummaryRow> {
        return when (mode) {
            ExploreFilterMode.CATEGORY -> repository.getSummariesForCategoryPaged(
                categoryId = categoryId,
                preferredLang = lang,
                gradeFilter = grade,
                sortOrder = sort,
                limit = CATEGORY_PAGE_SIZE,
                offset = offset,
            )

            ExploreFilterMode.ALL -> repository.getAllSummariesPaged(
                preferredLang = lang,
                onlyWithHadithLink = false,
                gradeFilter = grade,
                sortOrder = sort,
                limit = CATEGORY_PAGE_SIZE,
                offset = offset,
            )

            ExploreFilterMode.LINKED_HADITH -> repository.getAllSummariesPaged(
                preferredLang = lang,
                onlyWithHadithLink = true,
                gradeFilter = grade,
                sortOrder = sort,
                limit = CATEGORY_PAGE_SIZE,
                offset = offset,
            )

            ExploreFilterMode.SAHIH -> repository.getAllSummariesPaged(
                preferredLang = lang,
                onlyWithHadithLink = false,
                gradeFilter = grade ?: HadithGradeCategory.SAHIH,
                sortOrder = sort,
                limit = CATEGORY_PAGE_SIZE,
                offset = offset,
            )
        }
    }

    private data class LoadRequest(
        val categoryId: Int?,
        val mode: ExploreFilterMode,
        val grade: HadithGradeCategory?,
        val sort: ExplanationSortOrder,
        val lang: String,
    )

    private data class ReloadResult(
        val currentCat: ExplanationCategoryModel?,
        val breadcrumbs: List<ExplanationCategoryModel>,
        val subcategories: List<ExplanationCategoryModel>,
        val firstPage: List<ExplanationSummaryRow>,
    )
}
