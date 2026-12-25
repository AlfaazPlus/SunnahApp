package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.dao.HadithRefMeta
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.models.ReaderLayoutItem
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithModel
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithSource
import com.alfaazplus.sunnah.ui.models.reference.ReferenceHadithStore
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.TextBuilderParams
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val REFERENCE_HADITH_CHUNK_SIZE = 24
private const val SQLITE_IN_CHUNK_SIZE = 900

data class ReferenceCollectionChip(
    val collectionId: Int,
    val title: String,
)

/**
 * Lightweight value key representing only the formatting settings that affect
 * parsed hadith text — never holds Context, colors, or action lambdas.
 */
data class ReferenceRenderKey(
    val translationId: String,
    val hadithTextOption: Any?,
    val isSanadEnabled: Boolean,
    val arabicSizePercent: Int,
    val translationSizePercent: Int,
    val isSerifFontStyle: Boolean,
    val isJustifyText: Boolean = false,
    val hideTashkeel: Boolean = false,
)

data class ReferenceUiState(
    val isIndexReady: Boolean = false,
    val isLoadingFirstChunk: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMoreChunks: Boolean = false,
    val selectedCollectionId: Int? = null,
    val collectionChips: List<ReferenceCollectionChip> = emptyList(),
    val filteredCount: Int = 0,
    val isMissingModel: Boolean = false,
)

@HiltViewModel
class ReferenceViewModel @Inject constructor(
    private val hadithRepository: HadithRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReferenceUiState())
    val uiState: StateFlow<ReferenceUiState> = _uiState.asStateFlow()

    val loadedItems = mutableStateListOf<ReaderLayoutItem.HadithUI>()

    private var boundRefKey: String? = null
    private var refModel: ReferenceHadithModel? = null
    private var allMetas: List<HadithRefMeta> = emptyList()
    private var filteredIds: List<Int> = emptyList()
    private var loadedOffset: Int = 0
    private var activeRenderKey: ReferenceRenderKey? = null
    private var activeParams: TextBuilderParams? = null
    private var indexLangCode: String? = null
    private var loadJob: Job? = null

    fun bind(refKey: String): ReferenceHadithModel? {
        if (boundRefKey == refKey && refModel != null) {
            return refModel
        }

        val model = ReferenceHadithStore.get(refKey)
        boundRefKey = refKey
        refModel = model
        allMetas = emptyList()
        filteredIds = emptyList()
        loadedOffset = 0
        loadedItems.clear()
        indexLangCode = null
        activeRenderKey = null

        _uiState.value = ReferenceUiState(
            isMissingModel = model == null,
            isLoadingFirstChunk = model != null,
        )
        return model
    }

    fun ensureLoaded(renderKey: ReferenceRenderKey, params: TextBuilderParams) {
        val model = refModel ?: return
        activeParams = params

        val needsIndex = indexLangCode != renderKey.translationId || !_uiState.value.isIndexReady
        val needsReload = activeRenderKey != renderKey

        if (!needsIndex && !needsReload) {
            return
        }

        activeRenderKey = renderKey
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (needsIndex) {
                val (metas, chips) = withContext(Dispatchers.IO) {
                    resolveReferenceIndex(model, renderKey.translationId)
                }
                allMetas = metas
                indexLangCode = renderKey.translationId
                _uiState.value = _uiState.value.copy(
                    isIndexReady = true,
                    collectionChips = chips,
                )
            }

            resetFilteredList(_uiState.value.selectedCollectionId)
            loadNextChunkInternal(params, isInitial = true)
        }
    }

    fun selectCollection(collectionId: Int?) {
        val current = _uiState.value.selectedCollectionId
        if (current == collectionId) return

        val params = activeParams ?: return
        _uiState.value = _uiState.value.copy(selectedCollectionId = collectionId)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            resetFilteredList(collectionId)
            loadNextChunkInternal(params, isInitial = true)
        }
    }

    fun loadNextChunk() {
        val params = activeParams ?: return
        val state = _uiState.value
        if (!state.isIndexReady || state.isLoadingMore || state.isLoadingFirstChunk || !state.hasMoreChunks) {
            return
        }

        loadJob = viewModelScope.launch {
            loadNextChunkInternal(params, isInitial = false)
        }
    }

    private fun resetFilteredList(collectionId: Int?) {
        filteredIds = if (collectionId == null) {
            allMetas.map { it.hadithId }
        } else {
            allMetas.asSequence()
                .filter { it.collectionId == collectionId }
                .map { it.hadithId }
                .toList()
        }
        loadedOffset = 0
        loadedItems.clear()
        _uiState.value = _uiState.value.copy(
            filteredCount = filteredIds.size,
            hasMoreChunks = filteredIds.isNotEmpty(),
            isLoadingFirstChunk = filteredIds.isNotEmpty(),
            isLoadingMore = false,
        )
    }

    private suspend fun loadNextChunkInternal(
        params: TextBuilderParams,
        isInitial: Boolean,
    ) {
        if (filteredIds.isEmpty() || loadedOffset >= filteredIds.size) {
            _uiState.value = _uiState.value.copy(
                isLoadingFirstChunk = false,
                isLoadingMore = false,
                hasMoreChunks = false,
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            isLoadingFirstChunk = isInitial,
            isLoadingMore = !isInitial,
        )

        val start = loadedOffset
        val end = (start + REFERENCE_HADITH_CHUNK_SIZE).coerceAtMost(filteredIds.size)
        val idSlice = filteredIds.subList(start, end)
        val isLastChunk = end >= filteredIds.size

        val builtItems = withContext(Dispatchers.IO) {
            val items = ReaderItemsBuilder.buildQuickReferenceItems(
                repo = hadithRepository,
                hadithIds = idSlice,
                params = params,
            )
            val byId = items.associateBy { it.hadithId }
            buildList(idSlice.size) {
                for (id in idSlice) {
                    val item = byId[id] ?: continue
                    add(item)
                }
            }
        }

        if (builtItems.isNotEmpty()) {
            val lastIndex = builtItems.lastIndex
            for ((idx, item) in builtItems.withIndex()) {
                loadedItems.add(
                    item.copy(
                        showDivider = if (isLastChunk) idx != lastIndex else true,
                    ),
                )
            }
        }

        loadedOffset = end
        _uiState.value = _uiState.value.copy(
            isLoadingFirstChunk = false,
            isLoadingMore = false,
            hasMoreChunks = end < filteredIds.size,
        )
    }

    private suspend fun resolveReferenceIndex(
        model: ReferenceHadithModel,
        langCode: String,
    ): Pair<List<HadithRefMeta>, List<ReferenceCollectionChip>> {
        val metas = ArrayList<HadithRefMeta>()
        val seenIds = HashSet<Int>()
        val collectionOrder = LinkedHashSet<Int>()

        fun addUnique(resolved: List<HadithRefMeta>) {
            for (meta in resolved) {
                if (seenIds.add(meta.hadithId)) {
                    metas.add(meta)
                    collectionOrder.add(meta.collectionId)
                }
            }
        }

        if (model.groups.isNotEmpty()) {
            for (group in model.groups) {
                addUnique(resolveMetas(group.source))
            }
        } else if (model.source != null) {
            addUnique(resolveMetas(model.source))
        }

        val collectionNames = if (collectionOrder.isNotEmpty()) {
            hadithRepository.getCollectionsByIds(collectionOrder.toList(), langCode)
                .associate { it.collection.id to it.getTitle(langCode).orEmpty() }
        } else {
            emptyMap()
        }

        val chips = collectionOrder.map { id ->
            ReferenceCollectionChip(
                collectionId = id,
                title = collectionNames[id].orEmpty().ifBlank { id.toString() },
            )
        }

        return metas to chips
    }

    private suspend fun resolveMetas(source: ReferenceHadithSource): List<HadithRefMeta> {
        return when (source) {
            is ReferenceHadithSource.HadithUrns -> {
                if (source.urns.isEmpty()) return emptyList()
                val byUrn = HashMap<Long, HadithRefMeta>(source.urns.size)
                for (chunk in source.urns.chunked(SQLITE_IN_CHUNK_SIZE)) {
                    for (row in hadithRepository.dao.getHadithRefMetaByUrns(chunk.map { it.toInt() })) {
                        byUrn[row.urn] = row
                    }
                }
                source.urns.mapNotNull(byUrn::get)
            }

            is ReferenceHadithSource.HadithIds -> {
                if (source.ids.isEmpty()) return emptyList()
                val intIds = source.ids.mapNotNull { it.toIntOrNull() }
                if (intIds.isEmpty()) return emptyList()
                val byId = HashMap<Int, HadithRefMeta>(intIds.size)
                for (chunk in intIds.chunked(SQLITE_IN_CHUNK_SIZE)) {
                    for (row in hadithRepository.dao.getHadithRefMetaByIds(chunk)) {
                        byId[row.hadithId] = row
                    }
                }
                intIds.mapNotNull(byId::get)
            }
        }
    }
}
