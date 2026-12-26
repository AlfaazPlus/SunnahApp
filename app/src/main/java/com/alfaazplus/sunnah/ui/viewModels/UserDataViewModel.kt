package com.alfaazplus.sunnah.ui.viewModels

import android.app.Application
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.core.text.parseAsHtml
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.application
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import com.alfaazplus.sunnah.db.entities.userdata.v2.ReadHistory
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserBookmark
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionItem
import com.alfaazplus.sunnah.db.entities.userdata.v2.UserCollectionWithCount
import com.alfaazplus.sunnah.db.entities.v2.IdCodes
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.repository.userdata.UserRepository
import com.alfaazplus.sunnah.ui.models.userdata.ReadHistoryNormalized
import com.alfaazplus.sunnah.ui.models.userdata.UserBookmarkNormalized
import com.alfaazplus.sunnah.ui.models.userdata.UserCollectionItemNormalized
import com.alfaazplus.sunnah.ui.models.userdata.UserDataUserItem
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.preferences.HadithTextOption
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import com.alfaazplus.sunnah.ui.utils.text.textStyleForLang
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class UserDataViewModel @Inject constructor(
    application: Application,
    val repo: UserRepository,
    private val hadithRepo: HadithRepository,
) : AndroidViewModel(application) {
    private val ctx get() = application.applicationContext
    private val deviceProfile get() = DeviceProfile.of(ctx)
    private val bookmarkCache = lruCache<Int, StateFlow<Boolean>>(deviceProfile.caches.flowCacheEntries)
    private val collectionCountCache = lruCache<Int, StateFlow<Int>>(deviceProfile.caches.flowCacheEntries)
    private var collectionItemsJob: Job? = null

    private val displayConfigFlow = combine(
        ReaderPreferences.hadithTranslationFlow(),
        ReaderPreferences.hadithTextOptionFlow(),
        ReaderPreferences.isSerifFontStyleFlow(),
    ) { translation, textOption, isSerif ->
        val langCode = if (textOption == HadithTextOption.ONLY_ARABIC) "ar" else translation
        langCode to isSerif
    }.distinctUntilChanged()

    val allReadHistory: StateFlow<List<ReadHistoryNormalized>?> = combine(
        repo.dao
            .observeReadHistory()
            .distinctUntilChanged(),
        displayConfigFlow,
    ) { items, [langCode, isSerif] ->
        normalizeReadHistory(items, true, langCode, isSerif)
    }.stateIn(
        viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    val recentReadHistory: StateFlow<List<ReadHistoryNormalized>?> = combine(
        repo.dao
            .observeRecentReadHistory()
            .distinctUntilChanged(),
        displayConfigFlow,
    ) { items, [langCode, isSerif] ->
        normalizeReadHistory(items, false, langCode, isSerif)
    }.stateIn(
        viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    val recentUserCollections: StateFlow<List<UserCollectionWithCount>?> = repo.dao
        .observeRecentUserCollections()
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    fun searchUserCollections(query: String): StateFlow<List<UserCollectionWithCount>?> = repo.dao
        .observeUserCollectionsByName(query)
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    fun pageUserCollections(query: String) = Pager(
        config = PagingConfig(
            pageSize = deviceProfile.paging.listPageSize,
            initialLoadSize = deviceProfile.paging.listPageSize,
            prefetchDistance = deviceProfile.paging.listPrefetchDistance,
            enablePlaceholders = false,
        ),
        pagingSourceFactory = { repo.dao.pageUserCollections(query) },
    ).flow.cachedIn(viewModelScope)

    val allUserBookmarks: StateFlow<List<UserBookmarkNormalized>?> = combine(
        repo.dao
            .observeUserBookmarks()
            .distinctUntilChanged(),
        displayConfigFlow,
    ) { items, [langCode, isSerif] ->
        normalizeBookmarks(items, true, langCode, isSerif)
    }.stateIn(
        viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    val recentUserBookmarks: StateFlow<List<UserBookmarkNormalized>?> = combine(
        repo.dao
            .observeRecentUserBookmarks()
            .distinctUntilChanged(),
        displayConfigFlow,
    ) { items, [langCode, isSerif] ->
        normalizeBookmarks(items, false, langCode, isSerif)
    }.stateIn(
        viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    private val _collectionItems = MutableStateFlow<List<UserCollectionItemNormalized>>(emptyList())
    val collectionItems: StateFlow<List<UserCollectionItemNormalized>> = _collectionItems

    fun isBookmarked(hadithId: Int): StateFlow<Boolean> {
        return bookmarkCache.getOrPut(hadithId) {
            repo
                .observeUserBookmark(hadithId)
                .map { it != null }
                .distinctUntilChanged()
                .stateIn(
                    viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = false,
                )
        }
    }

    fun getCollectionCount(hadithId: Int): StateFlow<Int> {
        return collectionCountCache.getOrPut(hadithId) {
            repo.dao
                .observeUserCollectionCountForHadith(hadithId)
                .distinctUntilChanged()
                .stateIn(
                    viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = 0,
                )
        }
    }

    fun loadCollectionItems(collectionId: Long) {
        collectionItemsJob?.cancel()
        collectionItemsJob = viewModelScope.launch {
            combine(
                repo.dao
                    .observeUserCollectionItems(collectionId)
                    .distinctUntilChanged(),
                displayConfigFlow,
            ) { items, [langCode, isSerif] ->
                normalizeCollectionItems(items, langCode, isSerif)
            }.collect { normalized ->
                _collectionItems.value = normalized
            }
        }
    }

    private suspend fun normalizeReadHistory(
        items: List<ReadHistory>,
        withText: Boolean,
        langCode: String,
        serifFontStyle: Boolean,
    ): List<ReadHistoryNormalized> {
        return normalizeItems(
            items
                .map { it.hadithId }
                .distinct(),
            withText,
            langCode = langCode,
            serifFontStyle = serifFontStyle,
        ) { index, ui ->
            ReadHistoryNormalized(
                items[index], ui
            )
        }
    }

    private suspend fun normalizeBookmarks(
        items: List<UserBookmark>,
        withText: Boolean,
        langCode: String,
        serifFontStyle: Boolean,
    ): List<UserBookmarkNormalized> {
        return normalizeItems(
            items
                .map { it.hadithId }
                .distinct(),
            withText,
            langCode = langCode,
            serifFontStyle = serifFontStyle,
        ) { index, ui ->
            UserBookmarkNormalized(
                items[index], ui
            )
        }
    }

    private suspend fun normalizeCollectionItems(
        items: List<UserCollectionItem>,
        langCode: String,
        serifFontStyle: Boolean,
    ): List<UserCollectionItemNormalized> {
        return normalizeItems(
            items
                .map { it.hadithId }
                .distinct(),
            true,
            langCode = langCode,
            serifFontStyle = serifFontStyle,
        ) { index, ui ->
            UserCollectionItemNormalized(
                items[index], ui
            )
        }
    }

    suspend fun getBookmarkViewerItem(hadithId: Int): UserDataUserItem? {
        val textOption = ReaderPreferences.getHadithTextOption()
        val langCode = if (textOption == HadithTextOption.ONLY_ARABIC) {
            "ar"
        } else {
            ReaderPreferences.getHadithTranslation()
        }
        val serifFontStyle = ReaderPreferences.getIsSerifFontStyle()

        return normalizeItems(
            hadithIds = listOf(hadithId),
            withText = true,
            truncateText = false,
            langCode = langCode,
            serifFontStyle = serifFontStyle,
        ) { _, item -> item }.firstOrNull()
    }

    private suspend fun <RESULT : Any> normalizeItems(
        hadithIds: List<Int>,
        withText: Boolean,
        truncateText: Boolean = true,
        langCode: String,
        serifFontStyle: Boolean,
        transform: (Int, UserDataUserItem) -> RESULT,
    ): List<RESULT> = withContext(Dispatchers.IO) {
        if (hadithIds.isEmpty()) return@withContext emptyList()

        val hadiths = hadithRepo.getHadithsByIds(
            hadithIds,
            langCode,
        )

        val collectionsDeferred = async {
            hadithRepo.getCollectionsByIds(
                hadiths
                    .map { it.collectionId }
                    .distinct(),
                langCode,
            )
        }

        val booksDeferred = async {
            hadithRepo.getBooksByIds(
                hadiths
                    .map { it.bookId }
                    .distinct(),
                langCode,
            )
        }

        val hadithsMap = hadiths.associateBy { it.hadithId }

        val collectionNamesMap = collectionsDeferred
            .await()
            .associate { it.collection.id to (it.getTitle(langCode) ?: it.getTitle("ar")) }

        val bookNamesMap = booksDeferred
            .await()
            .associate { it.book.id to (it.getTitle(langCode) ?: it.getTitle("ar")) }


        val trTextStyle = textStyleForLang(
            langCode,
            isSerifFontStyle = serifFontStyle,
        )
        val trParagraphStyle = trTextStyle.toParagraphStyle();
        val trSpanStyle = trTextStyle.toSpanStyle();

        return@withContext hadithIds.mapIndexed { index, hadithId ->
            val hwc = hadithsMap[hadithId] ?: return@mapIndexed transform(
                index, UserDataUserItem(
                    hwc = null,
                    numbering = AnnotatedString("?"),
                    bookTitle = "?",
                    langCode = langCode,
                    translationText = null,
                )
            )

            val collectionName = collectionNamesMap[hwc.collectionId]

            val hadithText = if (withText) {
                val langId = IdCodes.langCode(langCode)
                val content = hwc.contents.firstOrNull { content -> content.lang == langId }

                content?.let { content ->
                    val text = buildString {
                        val blocks = content.blocks

                        blocks.forEachIndexed { index, block ->
                            if (!block.text.isNullOrEmpty()) {
                                append(block.text.parseAsHtml())

                                if (index < blocks.lastIndex) {
                                    append(" ")
                                }
                            }
                        }
                    }.let { raw ->
                        if (truncateText && raw.length > 250) raw.take(300) + StringUtils.ELLIPSIS else raw
                    }

                    buildAnnotatedString {
                        withStyle(trParagraphStyle) {
                            withStyle(trSpanStyle) {
                                append(text)
                            }
                        }
                    }
                } ?: TranslationUtils.getNoTranslationMessage(ctx, langCode)
            } else null

            transform(
                index, UserDataUserItem(
                    hwc = hwc,
                    numbering = ReaderItemsBuilder.buildNumbering(
                        collectionName,
                        hwc.hadith.number,
                        langCode,
                    ),
                    bookTitle = bookNamesMap[hwc.bookId] ?: "?",
                    langCode = langCode,
                    translationText = hadithText,
                )
            )
        }
    }

    private companion object {
        fun <K, V> lruCache(maxSize: Int): MutableMap<K, V> =
            object : LinkedHashMap<K, V>(maxSize, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean {
                    return size > maxSize
                }
            }
    }
}
