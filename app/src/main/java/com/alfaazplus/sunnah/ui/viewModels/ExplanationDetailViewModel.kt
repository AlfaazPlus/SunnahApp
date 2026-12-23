package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.db.relations.CollectionWithTranslation
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.repository.explanations.ExplanationDetailModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.components.explore.parseExplanationBlocks
import com.alfaazplus.sunnah.ui.components.explore.parseExplanationHints
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.ReaderItemsBuilder
import com.alfaazplus.sunnah.ui.utils.text.HadithRichTextPart
import com.alfaazplus.sunnah.ui.utils.text.parseHadithText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class ConnectedHadithUi(
    val hadithId: String,
    val collectionName: String,
    val numberingLabel: AnnotatedString,
)

data class ParsedHadithBlock(
    val block: HadithBlock,
    val parts: List<HadithRichTextPart>,
)

data class ParsedDetailContent(
    val model: ExplanationDetailModel,
    val rawBlocks: List<HadithBlock>,
    val parsedBlocks: List<ParsedHadithBlock>,
    val parsedExplanationParts: List<HadithRichTextPart>,
    val rawHints: List<String>,
    val parsedHintsParts: List<List<HadithRichTextPart>>,
    val connectedHadiths: List<ConnectedHadithUi> = emptyList(),
)

data class ExplanationDetailUiState(
    val isLoading: Boolean = true,
    val preferredLang: String = "en",
    val primary: ParsedDetailContent? = null,
    val arabic: ParsedDetailContent? = null,
    val relatedExplanations: List<ExplanationSummaryRow> = emptyList(),
    val arabicRelatedExplanations: List<ExplanationSummaryRow> = emptyList(),
    val previousExplanationId: Int? = null,
    val nextExplanationId: Int? = null,
)

private data class NavMetadata(
    val related: List<ExplanationSummaryRow>,
    val arabicRelated: List<ExplanationSummaryRow>,
    val previousId: Int?,
    val nextId: Int?,
)

@HiltViewModel
class ExplanationDetailViewModel @Inject constructor(
    private val explanationsRepo: ExplanationsRepository,
    private val hadithRepo: HadithRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ExplanationDetailUiState())
    val state: StateFlow<ExplanationDetailUiState> = _state.asStateFlow()

    private val _explanationId = MutableStateFlow<Int?>(null)
    private var initializedId: Int? = null

    init {
        viewModelScope.launch {
            combine(
                _explanationId,
                ReaderPreferences.hadithTranslationFlow(),
            ) { id, preferredLang ->
                id to preferredLang
            }.collectLatest { [id, preferredLang] ->
                val explanationId = id ?: return@collectLatest
                loadDetail(
                    explanationId, preferredLang
                )
            }
        }
    }

    fun initArgs(explanationId: Int) {
        if (initializedId == explanationId) return
        initializedId = explanationId
        _explanationId.value = explanationId
    }

    private suspend fun loadDetail(
        explanationId: Int,
        preferredLang: String,
    ) {
        _state.value = _state.value.copy(
            isLoading = true, preferredLang = preferredLang
        )

        val result = coroutineScope {
            val pair = withContext(Dispatchers.IO) {
                explanationsRepo.getDetailPair(
                    explanationId = explanationId,
                    preferredLang = preferredLang,
                )
            } ?: return@coroutineScope ExplanationDetailUiState(
                isLoading = false,
                preferredLang = preferredLang,
            )

            AppPreferences.setLastExplanationId(explanationId)

            val hadithSourcesDeferred = async(Dispatchers.IO) {
                val [hadithsById, collectionsById, ids] = loadConnectedHadithSources(
                    detail = pair.primary,
                    langCode = pair.primary.lang,
                )

                val primaryConnected = buildConnectedHadiths(
                    ids = ids,
                    hadithsById = hadithsById,
                    collectionsById = collectionsById,
                    langCode = pair.primary.lang,
                )

                val arabicConnected = pair.arabic?.let {
                    buildConnectedHadiths(
                        ids = ids,
                        hadithsById = hadithsById,
                        collectionsById = collectionsById,
                        langCode = it.lang,
                    )
                } ?: emptyList()

                primaryConnected to arabicConnected
            }

            // Keep related + adjacent queries on the same explanations_db coroutine
            // to avoid SQLite connection contention on low-end devices.
            val navMetadataDeferred = async(Dispatchers.IO) {
                val related = explanationsRepo.getRelatedSummaries(
                    explanationId = explanationId,
                    preferredLang = preferredLang,
                    fallbackLang = if (preferredLang == "ar") "ar" else "en",
                    limit = 5,
                )

                val arabicRelated = if (pair.arabic != null) {
                    explanationsRepo.getRelatedSummaries(
                        explanationId = explanationId,
                        preferredLang = "ar",
                        fallbackLang = "ar",
                        limit = 5,
                    )
                } else {
                    emptyList()
                }

                val previousExplanationId = explanationsRepo.getPreviousExplanationId(explanationId)
                val nextExplanationId = explanationsRepo.getNextExplanationId(explanationId)

                NavMetadata(
                    related = related,
                    arabicRelated = arabicRelated,
                    previousId = previousExplanationId,
                    nextId = nextExplanationId,
                )
            }

            val primaryParsedDeferred = async(Dispatchers.Default) {
                parseModel(
                    model = pair.primary,
                    connectedHadiths = emptyList(),
                )
            }

            val arabicParsedDeferred = pair.arabic?.let { arabicModel ->
                async(Dispatchers.Default) {
                    parseModel(
                        model = arabicModel,
                        connectedHadiths = emptyList(),
                    )
                }
            }

            val [primaryConnected, arabicConnected] = hadithSourcesDeferred.await()
            val navMetadata = navMetadataDeferred.await()
            val primaryParsed = primaryParsedDeferred
                .await()
                .copy(
                    connectedHadiths = primaryConnected,
                )
            val arabicParsed = arabicParsedDeferred
                ?.await()
                ?.copy(
                    connectedHadiths = arabicConnected,
                )

            ExplanationDetailUiState(
                isLoading = false,
                preferredLang = preferredLang,
                primary = primaryParsed,
                arabic = arabicParsed,
                relatedExplanations = navMetadata.related,
                arabicRelatedExplanations = navMetadata.arabicRelated,
                previousExplanationId = navMetadata.previousId,
                nextExplanationId = navMetadata.nextId,
            )
        }

        _state.value = result
    }

    private fun parseModel(
        model: ExplanationDetailModel,
        connectedHadiths: List<ConnectedHadithUi>,
    ): ParsedDetailContent {
        val blocks = parseExplanationBlocks(model.blocksJson)
        val parsedBlocks = blocks.mapNotNull { block ->
            val text = block.text
                ?.trim()
                .orEmpty()
            if (text.isEmpty()) null
            else ParsedHadithBlock(
                block, parseHadithText(text)
            )
        }
        val expParts = parseHadithText(model.explanation.trim())
        val hints = parseExplanationHints(model.hintsJson)
        val hintsParts = hints.map { parseHadithText(it) }
        return ParsedDetailContent(
            model = model,
            rawBlocks = blocks,
            parsedBlocks = parsedBlocks,
            parsedExplanationParts = expParts,
            rawHints = hints,
            parsedHintsParts = hintsParts,
            connectedHadiths = connectedHadiths,
        )
    }

    private suspend fun loadConnectedHadithSources(
        detail: ExplanationDetailModel,
        langCode: String,
    ): Triple<Map<String, HadithWithContents>, Map<String, CollectionWithTranslation>, List<String>> {
        val ids = detail.linkedHadiths
            .map { it.hadithId }
            .distinct()
        if (ids.isEmpty()) return Triple(
            emptyMap(), emptyMap(), emptyList()
        )

        val hadiths = hadithRepo.getHadithsByIds(
            ids, langCode
        )
        if (hadiths.isEmpty()) return Triple(
            emptyMap(), emptyMap(), emptyList()
        )

        val collectionIds = hadiths
            .map { it.collectionId }
            .distinct()
        val collectionsById = hadithRepo
            .getCollectionsByIds(
                collectionIds, langCode
            )
            .associateBy { it.collection.id }

        return Triple(
            hadiths.associateBy { it.hadithId }, collectionsById, ids
        )
    }

    private fun buildConnectedHadiths(
        ids: List<String>,
        hadithsById: Map<String, HadithWithContents>,
        collectionsById: Map<String, CollectionWithTranslation>,
        langCode: String,
    ): List<ConnectedHadithUi> {
        if (ids.isEmpty() || hadithsById.isEmpty()) return emptyList()

        return ids.mapNotNull { hadithId ->
            val hwc = hadithsById[hadithId] ?: return@mapNotNull null
            val colName =
                collectionsById[hwc.collectionId]?.getTitle(langCode) ?: collectionsById[hwc.collectionId]?.getTitle(
                    "ar"
                ) ?: hwc.collectionId

            ConnectedHadithUi(
                hadithId = hwc.hadithId,
                collectionName = colName,
                numberingLabel = ReaderItemsBuilder.buildNumbering(
                    colName,
                    hwc.hadith.number,
                    langCode,
                ),
            )
        }
    }
}
