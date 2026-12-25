package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.db.entities.v2.toQueryArgs
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.repository.userdata.UserRepository
import com.alfaazplus.sunnah.ui.components.reader.HadithActions
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.utils.preferences.HadithLayout
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.ChangeConfig
import com.alfaazplus.sunnah.ui.utils.reader.ReaderChangeManager
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.reader.ReaderPreparedData
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

private const val READER_PAGE_SIZE = 40
private const val READER_PREFETCH_DISTANCE = 8

data class HadithScrollRequest(
    val requestId: Long,
    val hadithId: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReaderViewModel @Inject constructor(
    private val repo: HadithRepository,
    private val userRepo: UserRepository,
    private val explanationsRepo: ExplanationsRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val layoutMode = ReaderPreferences
        .hadithLayoutFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null,
        )

    var selectedNavigationTabIndex = mutableIntStateOf(1)

    private val _activeBookId = savedStateHandle.getMutableStateFlow<Int?>(
        "bookId",
        savedStateHandle
            .get<String>(Keys.BOOK_ID)
            ?.toIntOrNull(),
    )
    val activeBookId: StateFlow<Int?> = _activeBookId.asStateFlow()

    private val _activeHadithId = savedStateHandle.getMutableStateFlow<Int?>(
        "hadithId",
        savedStateHandle
            .get<String>(Keys.HADITH_ID)
            ?.toIntOrNull(),
    )
    val activeHadithId: StateFlow<Int?> = _activeHadithId.asStateFlow()

    private var lastPersistedHadithId: Int? = null

    val books = _activeBookId
        .combine(ReaderPreferences.hadithTranslationFlow()) { bookId, langCode ->
            if (bookId != null) {
                repo.loadSisterBooksFromBookId(bookId, langCode)
            } else {
                emptyList()
            }
        }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            initialValue = emptyList(),
        )

    val activeCollectionKey: StateFlow<String?> = _activeBookId
        .map { bookId ->
            if (bookId != null) repo.dao.getCollectionByBookId(bookId)?.key else null
        }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val _gradeFilter = MutableStateFlow<Set<HadithGradeCategory>>(emptySet())
    val gradeFilter: StateFlow<Set<HadithGradeCategory>> = _gradeFilter.asStateFlow()

    val bookGradeCounts: StateFlow<Map<HadithGradeCategory, Int>> = _activeBookId
        .mapLatest { bookId ->
            if (bookId != null) repo.getBookGradeCounts(bookId) else emptyMap()
        }
        .stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap(),
        )

    val hadithNavigationItems = combine(
        _activeBookId,
        ReaderPreferences.hadithTranslationFlow(),
        _gradeFilter,
    ) { bookId, langCode, filter ->
        Triple(bookId, langCode, filter)
    }
        .distinctUntilChanged()
        .mapLatest { [bookId, langCode, filter] ->
            if (bookId != null) {
                val items = if (filter.isEmpty()) {
                    repo.dao.getHadithNavigationItemsForBook(bookId)
                } else {
                    val args = filter.toQueryArgs()
                    repo.dao.getHadithNavigationItemsForBookFiltered(
                        bookId = bookId,
                        gradeIds = args.gradeIds,
                        hasGradeFilter = args.hasGradeFilter,
                        includeUngraded = args.includeUngraded,
                    )
                }

                items.map { item ->
                    item.also {
                        it.visibleNumbering = StringUtils.formatNumbering(item.number, langCode)
                    }
                }
            } else {
                emptyList()
            }
        }
        .stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _preparedData = MutableStateFlow<ReaderPreparedData?>(null)
    val preparedData: StateFlow<ReaderPreparedData?> = _preparedData.asStateFlow()

    private var nextScrollRequestId: Long = 0L
    private val _scrollRequest = MutableStateFlow<HadithScrollRequest?>(null)
    val scrollRequest: StateFlow<HadithScrollRequest?> = _scrollRequest.asStateFlow()

    private val pageLoadMutex = Mutex()

    private var pendingBookJob: Job? = null
    private var activeBuildParams: TextBuilderParams? = null
    private var lastBuiltChangeConfig: ChangeConfig? = null
    private var lastBuiltGradeFilter: Set<HadithGradeCategory>? = null
    private val emittedChapterIds = HashSet<Int>()
    private var firstPageOffset: Int = 0
    private var nextPageOffset: Int = 0
    private var isPageLoadComplete: Boolean = false

    init {
        val initialHadithId = _activeHadithId.value
        if (initialHadithId != null) {
            requestHadithNavigation(initialHadithId)
        }
    }

    /**
     * Collects UI-driving prefs and rebuilds reader content. Intended to run only while this
     * screen is visible.
     */
    suspend fun observeChanges(
        uiConfig: ComposeUiConfig,
        hadithActions: HadithActions,
    ) {
        combine(
            _activeBookId,
            ReaderChangeManager.changeFlow(),
            _gradeFilter,
        ) { bookId, config, filter ->
            Triple(bookId, config, filter)
        }.collectLatest { [bookId, config, filter] ->
            if (bookId == null) return@collectLatest

            val currentData = _preparedData.value
            if (currentData != null && currentData.bookId == bookId && lastBuiltChangeConfig == config && lastBuiltGradeFilter == filter) {
                return@collectLatest
            }

            val params = TextBuilderParams(
                translationId = config.selectedTranslationLangCode,
                uiConfig = uiConfig,
                hadithActions = hadithActions,
                arabicSizePercent = config.txtSizePercentArabic,
                translationSizePercent = config.txtSizePercentTranslation,
                hadithTextOption = config.hadithTextOption,
                isSanadEnabled = config.isSanadEnabled,
                isSerifFontStyle = config.isSerifFontStyle,
                isJustifyText = config.isJustifyText,
                hideTashkeel = config.hideTashkeel,
            )

            rebuildItems(
                bookId = bookId,
                params = params,
                changeConfig = config,
                gradeFilter = filter,
            )
        }
    }

    fun setGradeFilter(filter: Set<HadithGradeCategory>) {
        val normalized = if (filter.size == HadithGradeCategory.entries.size) emptySet() else filter
        _gradeFilter.value = normalized
    }

    fun clearGradeFilter() {
        _gradeFilter.value = emptySet()
    }

    fun initReader(bookId: Int, startHadithId: Int? = null) {
        pendingBookJob?.cancel()
        pendingBookJob = null

        val isChangingBook = _activeBookId.value != bookId

        if (startHadithId != null) {
            requestHadithNavigation(startHadithId)
        } else if (isChangingBook) {
            _scrollRequest.value = null
        }

        if (isChangingBook) {
            _activeHadithId.value = startHadithId
            _activeBookId.value = bookId
        }
    }

    fun openPreviousBook(bookId: Int) {
        if (_activeBookId.value == bookId) return

        pendingBookJob?.cancel()
        pendingBookJob = viewModelScope.launch {
            val lastHadithId = resolveLastHadithId(bookId)
            pendingBookJob = null
            initReader(bookId, startHadithId = lastHadithId)
        }
    }

    private suspend fun resolveLastHadithId(bookId: Int): Int? {
        val filter = _gradeFilter.value

        return if (filter.isEmpty()) {
            repo.dao.getLastHadithIdForBook(bookId)
        } else {
            val args = filter.toQueryArgs()
            repo.dao
                .getHadithNavigationItemsForBookFiltered(
                    bookId = bookId,
                    gradeIds = args.gradeIds,
                    hasGradeFilter = args.hasGradeFilter,
                    includeUngraded = args.includeUngraded,
                )
                .lastOrNull()?.hadithId
        }
    }

    private suspend fun rebuildItems(
        bookId: Int,
        params: TextBuilderParams,
        changeConfig: ChangeConfig,
        gradeFilter: Set<HadithGradeCategory>,
    ) {
        Logger.d("REBUILDING")
        pageLoadMutex.withLock {
            activeBuildParams = params
            lastBuiltChangeConfig = changeConfig
            lastBuiltGradeFilter = gradeFilter
            _preparedData.value = null

            val targetHadithId = _scrollRequest.value?.hadithId ?: _activeHadithId.value
            if (targetHadithId != null) {
                loadPageContainingHadithLocked(
                    bookId = bookId,
                    hadithId = targetHadithId,
                    params = params,
                    gradeFilter = gradeFilter,
                )
            } else {
                loadPageFromOffsetLocked(
                    bookId = bookId,
                    params = params,
                    offset = 0,
                    replaceCurrentItems = true,
                    gradeFilter = gradeFilter,
                )
            }
        }
    }

    fun loadMoreItemsIfNeeded(lastVisibleIndex: Int) {
        val data = _preparedData.value ?: return
        if (data.isComplete || isPageLoadComplete) return
        if (data.items.lastIndex - lastVisibleIndex > READER_PREFETCH_DISTANCE) return

        val params = activeBuildParams ?: return

        viewModelScope.launch {
            pageLoadMutex.withLock {
                val activeBookId = _activeBookId.value ?: return@withLock
                if (activeBookId != data.bookId) return@withLock
                if (isPageLoadComplete) return@withLock

                loadNextPageLocked(activeBookId, params)
            }
        }
    }

    fun loadPreviousItemsIfNeeded(firstVisibleIndex: Int) {
        val data = _preparedData.value ?: return
        if (!data.hasPreviousPage || firstPageOffset <= 0) return
        if (firstVisibleIndex > READER_PREFETCH_DISTANCE) return

        val params = activeBuildParams ?: return

        viewModelScope.launch {
            pageLoadMutex.withLock {
                val activeBookId = _activeBookId.value ?: return@withLock
                if (activeBookId != data.bookId) return@withLock
                if (firstPageOffset <= 0) return@withLock

                loadPreviousPageLocked(activeBookId, params)
            }
        }
    }

    fun loadPageContainingHadithIfNeeded(hadithId: Int) {
        val data = _preparedData.value ?: return

        val isAlreadyLoaded = data.items.any { item ->
            item is ReaderLayoutItem.HadithUI && item.hadithId == hadithId
        }
        if (isAlreadyLoaded) return

        val params = activeBuildParams ?: return

        viewModelScope.launch {
            pageLoadMutex.withLock {
                val activeBookId = _activeBookId.value ?: return@withLock
                if (activeBookId != data.bookId) return@withLock

                val currentItems = _preparedData.value?.items ?: return@withLock
                if (currentItems.any { it is ReaderLayoutItem.HadithUI && it.hadithId == hadithId }) {
                    return@withLock
                }

                loadPageContainingHadithLocked(
                    bookId = activeBookId,
                    hadithId = hadithId,
                    params = params,
                    gradeFilter = _gradeFilter.value,
                )
            }
        }
    }

    private suspend fun loadNextPageLocked(
        bookId: Int,
        params: TextBuilderParams,
    ) {
        loadPageFromOffsetLocked(
            bookId = bookId,
            params = params,
            offset = nextPageOffset,
            replaceCurrentItems = false,
            gradeFilter = _gradeFilter.value,
        )
    }

    private suspend fun loadPreviousPageLocked(
        bookId: Int,
        params: TextBuilderParams,
    ) {
        val currentData = _preparedData.value ?: return
        val prevOffset = (firstPageOffset - READER_PAGE_SIZE).coerceAtLeast(0)
        val limit = firstPageOffset - prevOffset
        if (limit <= 0) return

        val page = ReaderItemsBuilder.buildPage(
            repo = repo,
            bookId = bookId,
            params = params,
            offset = prevOffset,
            limit = limit,
            emittedChapterIds = emptySet(),
            gradeFilter = _gradeFilter.value,
            explanationsRepo = explanationsRepo,
        ) ?: return

        if (page.items.isEmpty()) {
            firstPageOffset = 0
            return
        }

        var lastPrependedChapterId: Int? = null
        for (i in page.items.lastIndex downTo 0) {
            val item = page.items[i]
            if (item is ReaderLayoutItem.HadithUI) {
                val chapterId = item.chapterUi?.chapter?.chapter?.id
                if (chapterId != null) {
                    lastPrependedChapterId = chapterId
                    break
                }
            }
        }

        val existingItems = if (lastPrependedChapterId != null && currentData.items.isNotEmpty()) {
            val firstExisting = currentData.items.first()
            if (firstExisting is ReaderLayoutItem.HadithUI && firstExisting.chapterUi?.chapter?.chapter?.id == lastPrependedChapterId) {
                currentData.items
                    .toMutableList()
                    .apply {
                        this[0] = firstExisting.copy(chapterUi = null)
                    }
            } else {
                currentData.items
            }
        } else {
            currentData.items
        }

        recordEmittedChapters(page.items)

        firstPageOffset = page.startOffset

        _preparedData.value = ReaderPreparedData(
            bookId = bookId,
            items = page.items + existingItems,
            totalHadithCount = page.totalHadithCount,
            unfilteredBookHadithCount = page.unfilteredBookHadithCount,
            firstOffset = firstPageOffset,
            nextOffset = nextPageOffset,
            isComplete = isPageLoadComplete,
        )
    }

    private suspend fun loadPageContainingHadithLocked(
        bookId: Int,
        hadithId: Int,
        params: TextBuilderParams,
        gradeFilter: Set<HadithGradeCategory> = _gradeFilter.value,
    ) {
        val pageOffset = if (gradeFilter.isEmpty()) {
            val targetOffset = repo.dao.getHadithOffsetInBook(bookId, hadithId)
            (targetOffset / READER_PAGE_SIZE) * READER_PAGE_SIZE
        } else {
            val args = gradeFilter.toQueryArgs()
            val matches = repo.dao.hadithMatchesGradeFilter(
                bookId = bookId,
                hadithId = hadithId,
                gradeIds = args.gradeIds,
                hasGradeFilter = args.hasGradeFilter,
                includeUngraded = args.includeUngraded,
            )

            if (matches) {
                val targetOffset = repo.dao.getHadithOffsetInBookFiltered(
                    bookId = bookId,
                    hadithId = hadithId,
                    gradeIds = args.gradeIds,
                    hasGradeFilter = args.hasGradeFilter,
                    includeUngraded = args.includeUngraded,
                )
                (targetOffset / READER_PAGE_SIZE) * READER_PAGE_SIZE
            } else {
                // Target hadith is excluded by active filter; start from first matching page.
                _scrollRequest.value = null
                _activeHadithId.value = null
                0
            }
        }

        loadPageFromOffsetLocked(
            bookId = bookId,
            params = params,
            offset = pageOffset,
            replaceCurrentItems = true,
            gradeFilter = gradeFilter,
        )
    }

    private suspend fun loadPageFromOffsetLocked(
        bookId: Int,
        params: TextBuilderParams,
        offset: Int,
        replaceCurrentItems: Boolean,
        gradeFilter: Set<HadithGradeCategory>,
    ) {
        val currentData = _preparedData.value
        val currentItems = if (replaceCurrentItems) emptyList() else currentData?.items.orEmpty()

        if (replaceCurrentItems) {
            emittedChapterIds.clear()
        }

        val page = ReaderItemsBuilder.buildPage(
            repo = repo,
            bookId = bookId,
            params = params,
            offset = offset,
            limit = READER_PAGE_SIZE,
            emittedChapterIds = emittedChapterIds,
            gradeFilter = gradeFilter,
            explanationsRepo = explanationsRepo,
        )

        if (page == null) {
            isPageLoadComplete = true
            return
        }

        recordEmittedChapters(page.items)

        if (replaceCurrentItems) {
            firstPageOffset = page.startOffset
        }

        nextPageOffset = page.nextOffset
        isPageLoadComplete = page.nextOffset >= page.totalHadithCount || page.items.isEmpty()

        _preparedData.value = ReaderPreparedData(
            bookId = bookId,
            items = currentItems + page.items,
            totalHadithCount = page.totalHadithCount,
            unfilteredBookHadithCount = page.unfilteredBookHadithCount,
            firstOffset = firstPageOffset,
            nextOffset = nextPageOffset,
            isComplete = isPageLoadComplete,
        )
    }

    private fun recordEmittedChapters(items: List<ReaderLayoutItem>) {
        items.forEach { item ->
            if (item is ReaderLayoutItem.HadithUI) {
                item.chapterUi?.chapter?.chapter?.id?.let { emittedChapterIds.add(it) }
            }
        }
    }

    fun handleHadithLayoutTransition(_to: HadithLayout) {
        val hadithId = _activeHadithId.value ?: return

        requestHadithNavigation(hadithId)
    }

    fun requestHadithNavigation(hadithId: Int) {
        _scrollRequest.value = HadithScrollRequest(
            requestId = ++nextScrollRequestId,
            hadithId = hadithId,
        )
    }

    fun consumeHadithNavigation(requestId: Long? = null) {
        val current = _scrollRequest.value ?: return

        if (requestId != null && current.requestId != requestId) {
            return
        }

        _activeHadithId.value = current.hadithId
        _scrollRequest.value = null
    }

    fun updateLastKnownHadith(index: Int) {
        if (_scrollRequest.value != null) {
            return
        }

        val items = _preparedData.value?.items ?: return
        if (index < 0 || index > items.lastIndex) {
            return
        }

        var hadithItem: ReaderLayoutItem.HadithUI? = null

        var target = index
        while (target <= items.lastIndex) {
            val item = items[target]

            if (item is ReaderLayoutItem.HadithUI) {
                hadithItem = item
                break
            } else {
                target++
            }
        }

        if (hadithItem != null) {
            _activeHadithId.value = hadithItem.hadithId
        }
    }

    fun saveReadHistory() {
        val hadithId = _activeHadithId.value ?: return
        val lastHadithId = lastPersistedHadithId
        if (lastHadithId == hadithId) return

        lastPersistedHadithId = hadithId

        viewModelScope.launch {
            if (lastHadithId != null) {
                userRepo.deleteReadHistoryItem(lastHadithId)
            }

            userRepo.saveReadHistoryItem(
                hadithId = hadithId,
            )
        }
    }
}
