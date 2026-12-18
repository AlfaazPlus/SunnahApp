package com.alfaazplus.sunnah.ui.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.repository.topics.TopicDetail
import com.alfaazplus.sunnah.repository.topics.TopicSummary
import com.alfaazplus.sunnah.repository.topics.TopicsRepository
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

data class ExploreUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val rootTopics: List<TopicSummary> = emptyList(),
    val searchResults: List<TopicSummary> = emptyList(),
)

data class TopicDetailUiState(
    val isLoading: Boolean = true,
    val detail: TopicDetail? = null,
    val hadiths: List<HadithWithContents> = emptyList(),
    val collectionNames: Map<String, String> = emptyMap(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class TopicsViewModel @Inject constructor(
    val topicsRepository: TopicsRepository,
    val hadithRepository: HadithRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val exploreState: StateFlow<ExploreUiState> = combine(
        ReaderPreferences.hadithTranslationFlow().distinctUntilChanged(),
        _query.debounce(120.milliseconds).distinctUntilChanged(),
    ) { langCode, q -> langCode to q }
        .flatMapLatest { [langCode, q] ->
            flow {
                val roots = topicsRepository.getRootTopics(langCode)
                val results = if (q.isNotBlank()) {
                    topicsRepository.searchTopics(q, langCode)
                } else {
                    emptyList()
                }
                emit(
                    ExploreUiState(
                        isLoading = false,
                        query = q,
                        rootTopics = roots,
                        searchResults = results,
                    )
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ExploreUiState(),
        )

    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }

    suspend fun loadTopicDetail(topicId: Int, langCode: String): TopicDetailUiState {
        val detail = topicsRepository.getTopicDetail(topicId, langCode)
            ?: return TopicDetailUiState(isLoading = false)

        val hadiths = if (detail.directHadithUrns.isNotEmpty()) {
            topicsRepository.getHadithsForUrns(detail.directHadithUrns, langCode)
        } else {
            emptyList()
        }

        val collectionIds = hadiths.map { it.hadith.collectionId }.distinct()
        val collectionNames = if (collectionIds.isNotEmpty()) {
            hadithRepository.getCollectionsByIds(collectionIds, langCode)
                .associate { it.collection.id to it.getTitle(langCode).orEmpty() }
        } else {
            emptyMap()
        }

        return TopicDetailUiState(
            isLoading = false,
            detail = detail,
            hadiths = hadiths,
            collectionNames = collectionNames,
        )
    }
}
