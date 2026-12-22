package com.alfaazplus.sunnah.ui.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.repository.explanations.ExplanationDetailModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.components.explore.parseExplanationBlocks
import com.alfaazplus.sunnah.ui.components.explore.parseExplanationHints
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.text.HadithRichTextPart
import com.alfaazplus.sunnah.ui.utils.text.parseHadithText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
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
    val numberingLabel: String,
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
)

data class ExplanationDetailUiState(
    val isLoading: Boolean = true,
    val preferredLang: String = "en",
    val primary: ParsedDetailContent? = null,
    val arabic: ParsedDetailContent? = null,
    val connectedHadiths: List<ConnectedHadithUi> = emptyList(),
    val relatedExplanations: List<ExplanationSummaryRow> = emptyList(),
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
            }.collectLatest { (id, preferredLang) ->
                val explanationId = id ?: return@collectLatest
                loadDetail(explanationId, preferredLang)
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
        _state.value = _state.value.copy(isLoading = true, preferredLang = preferredLang)

        val result = withContext(Dispatchers.IO) {
            val pair = explanationsRepo.getDetailPair(
                explanationId = explanationId,
                preferredLang = preferredLang,
            ) ?: return@withContext ExplanationDetailUiState(
                isLoading = false,
                preferredLang = preferredLang,
            )

            AppPreferences.setLastExplanationId(explanationId)

            val connected = resolveConnectedHadiths(pair.primary, preferredLang)
            val related = explanationsRepo.getRelatedSummaries(
                explanationId = explanationId,
                preferredLang = preferredLang,
                limit = 5,
            )

            val (primaryParsed, arabicParsed) = withContext(Dispatchers.Default) {
                parseModel(pair.primary) to pair.arabic?.let(::parseModel)
            }

            ExplanationDetailUiState(
                isLoading = false,
                preferredLang = preferredLang,
                primary = primaryParsed,
                arabic = arabicParsed,
                connectedHadiths = connected,
                relatedExplanations = related,
            )
        }

        _state.value = result
    }

    private fun parseModel(model: ExplanationDetailModel): ParsedDetailContent {
        val blocks = parseExplanationBlocks(model.blocksJson)
        val parsedBlocks = blocks.mapNotNull { block ->
            val text = block.text?.trim().orEmpty()
            if (text.isEmpty()) null
            else ParsedHadithBlock(block, parseHadithText(text))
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
        )
    }

    private suspend fun resolveConnectedHadiths(
        detail: ExplanationDetailModel,
        preferredLang: String,
    ): List<ConnectedHadithUi> {
        val ids = detail.linkedHadiths.map { it.hadithId }.distinct()
        if (ids.isEmpty()) return emptyList()

        val hadiths = hadithRepo.getHadithsByIds(ids, preferredLang)
        if (hadiths.isEmpty()) return emptyList()

        val collectionIds = hadiths.map { it.collectionId }.distinct()
        val collectionsById = hadithRepo
            .getCollectionsByIds(collectionIds, preferredLang)
            .associateBy { it.collection.id }

        val byId = hadiths.associateBy { it.hadithId }
        return ids.mapNotNull { hadithId ->
            val hwc = byId[hadithId] ?: return@mapNotNull null
            val colName = collectionsById[hwc.collectionId]?.getTitle(preferredLang)
                ?: hwc.collectionId
            ConnectedHadithUi(
                hadithId = hwc.hadithId,
                collectionName = colName,
                numberingLabel = StringUtils.formatCollectionNumbering(
                    colName,
                    hwc.hadith.number,
                    preferredLang,
                ),
            )
        }
    }
}
