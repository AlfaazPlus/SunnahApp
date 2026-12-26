package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.CheckboxItem
import com.alfaazplus.sunnah.ui.components.common.RadioItem
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.search.SearchFilters
import com.alfaazplus.sunnah.ui.search.SearchMatchingStrategy
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.viewModels.CollectionListViewModel
import com.alfaazplus.sunnah.ui.viewModels.SearchViewModel


@Composable
fun SearchFilterSheet(
    isOpen: Boolean,
    onClose: () -> Unit,
    currentFilters: SearchFilters,
    searchVm: SearchViewModel,
    vm: CollectionListViewModel = hiltViewModel(),
) {
    val availableCollections by vm.collections.collectAsState()
    var draft by remember(currentFilters, isOpen) { mutableStateOf(currentFilters) }
    val density = LocalDensity.current
    val containerHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val maxListHeight = (containerHeight * 0.7f).coerceAtLeast(240.dp)

    BottomSheet(
        title = stringResource(R.string.search_filter),
        icon = R.drawable.ic_filter,
        isOpen = isOpen,
        onDismiss = onClose,
    ) {
        fun applyFilters() {
            // cleanup
            val finalSelection: Set<String>? = draft.selectedCollections?.let {
                when {
                    it.isEmpty() -> emptySet()
                    it.size == availableCollections.size -> null
                    else -> it.toSet()
                }
            }

            searchVm.setFilters(
                draft.copy(
                    selectedCollections = finalSelection
                )
            )

            onClose()
        }

        val translationLangCode = ReaderPreferences.observeHadithTranslation()
        val effectiveSelected: Set<String> = remember(draft.selectedCollections, availableCollections) {
            draft.selectedCollections ?: availableCollections
                .map { it.collection.id.toString() }
                .toSet()
        }
        val allSelected = effectiveSelected.size == availableCollections.size

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxListHeight),
            contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
        ) {
            item(key = "matching_strategy") {
                MatchingStrategySection(
                    draft = draft,
                    onChange = { draft = it },
                )
            }

            item(key = "collections_header") {
                CollectionsHeader(
                    allSelected = allSelected,
                    hasCollections = availableCollections.isNotEmpty(),
                    onToggleAll = {
                        draft = draft.copy(
                            selectedCollections = if (allSelected) {
                            emptySet()
                        } else {
                            availableCollections
                                .map { it.collection.id.toString() }
                                .toSet()
                        })
                    },
                )
            }

            items(
                items = availableCollections,
                key = { it.collection.id },
            ) { option ->
                val collectionId = option.collection.id.toString()
                val checked = effectiveSelected.contains(collectionId)

                CheckboxItem(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    title = "${option.getTitle(translationLangCode) ?: ""} (${option.getTitle("ar") ?: ""})",
                    checked = checked,
                    onCheckedChange = {
                        val next = effectiveSelected
                            .toMutableSet()
                            .apply {
                                if (checked) remove(collectionId) else add(collectionId)
                            }

                        draft = draft.copy(selectedCollections = next)
                    },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colorScheme.surfaceContainer)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { draft = SearchFilters() }) {
                Text(stringResource(R.string.reset))
            }

            Button(
                enabled = draft.isValid && draft != currentFilters,
                onClick = { applyFilters() },
            ) {
                Text(stringResource(R.string.apply_filter))
            }
        }
    }
}

@Composable
private fun MatchingStrategySection(
    draft: SearchFilters,
    onChange: (SearchFilters) -> Unit,
) {
    Column {
        SectionTitle(
            stringResource(R.string.search_match),
            modifier = Modifier.padding(bottom = 10.dp),
        )

        SearchMatchingStrategy.entries.forEach { strategy ->
            RadioItem(
                modifier = Modifier.padding(horizontal = 10.dp),
                title = when (strategy) {
                    SearchMatchingStrategy.ANY_WORD -> R.string.search_match_any_words
                    SearchMatchingStrategy.ALL_WORDS -> R.string.search_match_all_words
                    SearchMatchingStrategy.EXACT_PHRASE -> R.string.search_match_exact_phrase
                },
                subtitle = when (strategy) {
                    SearchMatchingStrategy.ANY_WORD -> R.string.search_match_any_words_desc
                    SearchMatchingStrategy.ALL_WORDS -> R.string.search_match_all_words_desc
                    SearchMatchingStrategy.EXACT_PHRASE -> R.string.search_match_exact_phrase_desc
                },
                selected = draft.matchingStrategy == strategy,
                onClick = {
                    onChange(draft.copy(matchingStrategy = strategy))
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun CollectionsHeader(
    allSelected: Boolean,
    hasCollections: Boolean,
    onToggleAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.weight(1f)
        ) {
            SectionTitle(stringResource(R.string.search_in))
        }

        if (hasCollections) {
            TextButton(onClick = onToggleAll) {
                Text(
                    text = stringResource(
                        if (allSelected) R.string.clear
                        else R.string.selectAll
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.primary,
        modifier = modifier.padding(horizontal = 16.dp),
    )
}
