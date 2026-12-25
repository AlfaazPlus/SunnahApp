package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.alfaazplus.sunnah.ui.utils.preferences.HadithLayout
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.ChangeConfig
import com.alfaazplus.sunnah.ui.utils.reader.ReaderChangeManager
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.reader.ReaderPreparedData
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

private const val READER_PAGE_SIZE = 40
private const val READER_PREFETCH_DISTANCE = 8

@HiltViewModel
class ReaderViewModel @Inject constructor(
    private val repo: HadithRepository,
    private val userRepo: UserRepository,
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

    private val _activeBookId = savedStateHandle.getMutableStateFlow<Int?>("bookId", null)
    val activeBookId: StateFlow<Int?> = _activeBookId.asStateFlow()

    private val _activeHadithId = savedStateHandle.getMutableStateFlow<Int?>("hadithId", null)
    val activeHadithId: StateFlow<Int?> = _activeHadithId.asStateFlow()

    private var _lastPersistedHadithId = mutableStateOf<Int?>(null)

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
        .map { bookId ->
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
        .map { [bookId, langCode, filter] ->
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
            started = SharingStarted.Eagerly,
            initialValue = emptyList(),
        )

    private val _preparedData = MutableStateFlow<ReaderPreparedData?>(null)
    val preparedData: StateFlow<ReaderPreparedData?> = _preparedData.asStateFlow()

    private val _navigateToHadith = MutableStateFlow<Int?>(null)
    val navigateToHadith: StateFlow<Int?> = _navigateToHadith.asStateFlow()

    private val initReaderMutex = Mutex()
    private val pageLoadMutex = Mutex()

    private var activeBuildParams: TextBuilderParams? = null
    private var lastBuiltChangeConfig: ChangeConfig? = null
    private var lastBuiltGradeFilter: Set<HadithGradeCategory>? = null
    private var nextPageOffset: Int = 0
    private var isPageLoadComplete: Boolean = false
    private var currentArgs: Pair<Int, Int?>? = null

    init {
        startNewSession()
    }

    private fun startNewSession() {
        _lastPersistedHadithId.value = null
    }

    suspend fun onArguments(bookId: String, startHadithId: String? = null) {
        val parsedBookId = bookId.toIntOrNull() ?: return
        val parsedHadithId = startHadithId?.toIntOrNull()
        onArguments(parsedBookId, parsedHadithId)
    }

    suspend fun onArguments(bookId: Int, startHadithId: Int? = null) {
        val newArgs = bookId to startHadithId

        if (currentArgs == newArgs) {
            return
        }

        currentArgs = newArgs

        initReader(bookId, startHadithId)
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

            if (bookId == null) return@collectLatest

            val currentData = _preparedData.value
            if (
                currentData != null &&
                currentData.bookId == bookId &&
                lastBuiltChangeConfig == config &&
                lastBuiltGradeFilter == filter
            ) {
                return@collectLatest
            }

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

    suspend fun initReader(bookId: Int, startHadithId: Int? = null) {
        initReaderMutex.withLock {
            if (_activeBookId.value != bookId) {
                _activeBookId.value = bookId
            }

            startHadithId?.let { requestHadithNavigation(it) }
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

            val targetHadithId = _navigateToHadith.value ?: _activeHadithId.value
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
                loadPageContainingHadithLocked(
                    bookId = activeBookId,
                    hadithId = hadithId,
                    params = params,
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
                _navigateToHadith.value = null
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
        val emittedChapterIds = currentItems
            .filterIsInstance<ReaderLayoutItem.HadithUI>()
            .mapNotNull { it.chapterUi?.chapter?.chapter?.id }
            .toSet()

        val page = ReaderItemsBuilder.buildPage(
            repo = repo,
            bookId = bookId,
            params = params,
            offset = offset,
            limit = READER_PAGE_SIZE,
            emittedChapterIds = emittedChapterIds,
            gradeFilter = gradeFilter,
        )

        if (page == null) {
            isPageLoadComplete = true
            return
        }

        nextPageOffset = page.nextOffset
        isPageLoadComplete = page.nextOffset >= page.totalHadithCount || page.items.isEmpty()

        _preparedData.value = ReaderPreparedData(
            bookId = bookId,
            items = currentItems + page.items,
            totalHadithCount = page.totalHadithCount,
            unfilteredBookHadithCount = page.unfilteredBookHadithCount,
            isComplete = isPageLoadComplete,
        )
    }

    fun handleHadithLayoutTransition(_to: HadithLayout) {
        val hadithId = _activeHadithId.value ?: return

        // reset if any
        consumeHadithNavigation()
        requestHadithNavigation(hadithId)
    }

    fun requestHadithNavigation(hadithId: Int) {
        _navigateToHadith.value = hadithId
    }

    fun consumeHadithNavigation() {
        val navigatedHadithId = _navigateToHadith.value

        if (navigatedHadithId != null) {
            _activeHadithId.value = navigatedHadithId
        }

        _navigateToHadith.value = null
    }

    fun updateLastKnownHadith(index: Int) {
        val items = _preparedData.value?.items ?: return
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
        val lastHadithId = _lastPersistedHadithId.value
        if (lastHadithId == hadithId) return

        _lastPersistedHadithId.value = hadithId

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
