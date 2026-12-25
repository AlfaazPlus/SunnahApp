package com.alfaazplus.sunnah.ui.screens.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.repository.explanations.ExploreFilterMode
import com.alfaazplus.sunnah.repository.hadith.ExplanationSearchResult
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.IndexMenuButton
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.common.SearchTextField
import com.alfaazplus.sunnah.ui.components.explore.ExplanationSummaryCard
import com.alfaazplus.sunnah.ui.components.explore.ExploreCategoryRow
import com.alfaazplus.sunnah.ui.components.explore.ExploreSectionLabel
import com.alfaazplus.sunnah.ui.components.explore.LanguageBadgeChip
import com.alfaazplus.sunnah.ui.components.explore.layoutDirectionForLang
import com.alfaazplus.sunnah.ui.components.explore.resolveLanguageDisplayName
import com.alfaazplus.sunnah.ui.components.search.SearchResultTab
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.FontRole
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.app.LocalAppLocale
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.text.HadithRichTextColors
import com.alfaazplus.sunnah.ui.utils.text.buildHadithAnnotatedString
import com.alfaazplus.sunnah.ui.utils.text.forLanguage
import com.alfaazplus.sunnah.ui.utils.text.toHadithRichTextColors
import com.alfaazplus.sunnah.ui.viewModels.ExplanationsViewModel

@Composable
fun ExploreScreen(
    viewModel: ExplanationsViewModel = hiltViewModel(),
) {
    val navController = LocalNavHostController.current
    val state by viewModel.exploreState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val appliedSearchQuery by viewModel.appliedSearchQuery.collectAsStateWithLifecycle()
    val inlineSearchResults = viewModel.inlineSearchResults.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val fontRevision = LanguageFontRegistry.fontRevision
    val isLargeFontScale = LocalDensity.current.fontScale >= 1.3f
    val arabicSizePercent = ReaderPreferences.observeTextSizePercentArabic()
    val translationSizePercent = ReaderPreferences.observeTextSizePercentTranslation()
    val isSerif = ReaderPreferences.observeIsSerifFontStyle()
    val primaryColor = colorScheme.primary

    LaunchedEffect(primaryColor) {
        viewModel.updateHighlightColor(primaryColor)
    }

    Scaffold(
        containerColor = colorScheme.surface,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
        ),
        topBar = {
            AppBar(
                title = stringResource(R.string.explore),
                showNavigationIcon = false,
                shadowElevation = 0.dp,
                actions = {
                    IndexMenuButton()
                },
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colorScheme.surfaceContainer)
                    .bottomBorder(color = colorScheme.outlineVariant.alpha(0.55f))
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 12.dp,
                    ),
            ) {
                SearchTextField(
                    value = searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = stringResource(R.string.search_hint),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClearClick = viewModel::clearSearch,
                )
            }

            when {
                searchQuery.isNotBlank() -> {
                    ExploreInlineSearchResults(
                        results = inlineSearchResults,
                        isPendingQuery = searchQuery.trim() != appliedSearchQuery,
                        listState = searchListState,
                        preferredLang = state.preferredLang,
                        fontRevision = fontRevision,
                        isSerif = isSerif,
                        onOpenDetail = { id ->
                            navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(id))
                        },
                        onOpenGlobalSearch = {
                            val trimmed = searchQuery.trim()
                            if (trimmed.isNotEmpty()) {
                                navController.safeNavigate(
                                    Routes.SEARCH_WITH_QUERY.args(trimmed, SearchResultTab.Explanations.type),
                                )
                            } else {
                                navController.safeNavigate(Routes.SEARCH)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .consumeWindowInsets(WindowInsets.navigationBars)
                            .consumeWindowInsets(PaddingValues(bottom = 80.dp))
                            .imePadding(),
                    )
                }

                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Loader(fill = true)
                    }
                }

                state.rootCategories.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.no_explanations_found),
                            style = typography.bodyLarge,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            top = 12.dp,
                            bottom = 120.dp,
                        ),
                    ) {
                        item(key = "quick_pills", contentType = "quick_pills") {
                            QuickBrowsePills(
                                onSelectMode = { mode ->
                                    navController.safeNavigate(
                                        Routes.EXPLORE_CATEGORY.args(
                                            0,
                                            mode.value,
                                        ),
                                    )
                                },
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                        }

                        if (state.recentExplanations.isNotEmpty()) {
                            item(key = "recent", contentType = "recent") {
                                ContinueReadingSection(
                                    items = state.recentExplanations,
                                    preferredLang = state.preferredLang,
                                    fontRevision = fontRevision,
                                    isLargeFontScale = isLargeFontScale,
                                    onItemClick = { item ->
                                        navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(item.id))
                                    },
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                        }

                        item(key = "categories_heading", contentType = "section_heading") {
                            ExploreSectionLabel(
                                text = stringResource(R.string.explore_categories),
                                count = state.rootCategories.size,
                                lang = state.preferredLang,
                                fontRevision = fontRevision,
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 20.dp,
                                    bottom = 8.dp,
                                ),
                            )
                        }

                        itemsIndexed(
                            items = state.rootCategories,
                            key = { _, category -> "cat-${category.id}" },
                            contentType = { _, _ -> "category" },
                        ) { index, category ->
                            ExploreCategoryRow(
                                category = category,
                                preferredLang = state.preferredLang,
                                fontRevision = fontRevision,
                                isLargeFontScale = isLargeFontScale,
                                onClick = {
                                    navController.safeNavigate(
                                        Routes.EXPLORE_CATEGORY.args(
                                            category.id,
                                            ExploreFilterMode.CATEGORY.value,
                                        ),
                                    )
                                },
                            )

                            if (index < state.rootCategories.lastIndex) {
                                HorizontalDivider(
                                    color = colorScheme.outlineVariant.alpha(0.4f),
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreInlineSearchResults(
    results: LazyPagingItems<ExplanationSearchResult>,
    isPendingQuery: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    preferredLang: String,
    fontRevision: Int,
    isSerif: Boolean,
    onOpenDetail: (Int) -> Unit,
    onOpenGlobalSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLoading = isPendingQuery || results.loadState.refresh is LoadState.Loading
    val refreshError = (results.loadState.refresh as? LoadState.Error)?.error

    if (isLoading) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.5.dp,
            )
        }
        return
    }

    if (refreshError != null && results.itemCount == 0) {
        Column(
            modifier = modifier.padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = refreshError.localizedMessage ?: stringResource(R.string.no_explanations_found),
                style = typography.bodyLarge,
                color = colorScheme.error,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = onOpenGlobalSearch) {
                Text(text = stringResource(R.string.explore_open_global_search))
            }
        }
        return
    }

    if (results.itemCount == 0) {
        Column(
            modifier = modifier.padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(
                12.dp,
                Alignment.CenterVertically,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.no_explanations_found),
                style = typography.bodyLarge,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                },
            )
            TextButton(onClick = onOpenGlobalSearch) {
                Text(text = stringResource(R.string.explore_open_global_search))
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 24.dp,
        ),
    ) {
        item(key = "results_heading", contentType = "section_heading") {
            ExploreSectionLabel(
                text = stringResource(R.string.hadiths),
                count = results.itemCount,
                lang = preferredLang,
                fontRevision = fontRevision,
            )
        }

        items(
            count = results.itemCount,
            key = { index ->
                val item = results[index]
                "${item?.summary?.id ?: "placeholder"}-$index"
            },
            contentType = { "explanation_result" },
        ) { index ->
            val result = results[index]
            if (result != null) {
                ExplanationSummaryCard(
                    item = result.summary,
                    preferredLang = preferredLang,
                    snippet = result.snippet,
                    highlightedTitle = result.highlightedTitle,
                    containerColor = colorScheme.surface,
                    fontRevision = fontRevision,
                    isSerif = isSerif,
                    onClick = { onOpenDetail(result.summary.id) },
                )
            }
        }

        item(key = "global_search_link", contentType = "footer_link") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(onClick = onOpenGlobalSearch) {
                    Text(
                        text = stringResource(R.string.explore_open_global_search),
                        style = typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueReadingSection(
    items: List<ExplanationSummaryRow>,
    preferredLang: String,
    fontRevision: Int,
    isLargeFontScale: Boolean,
    onItemClick: (ExplanationSummaryRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = colorScheme
    val richTextColors = remember(scheme) { scheme.toHadithRichTextColors() }

    if (items.size == 1) {
        val recent = items[0]
        ContinueReadingRow(
            item = recent,
            preferredLang = preferredLang,
            fontRevision = fontRevision,
            isLargeFontScale = isLargeFontScale,
            richTextColors = richTextColors,
            onClick = { onItemClick(recent) },
            modifier = modifier.padding(horizontal = 16.dp),
        )
        return
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = items,
            key = { it.id },
        ) { recent ->
            ContinueReadingRow(
                item = recent,
                preferredLang = preferredLang,
                fontRevision = fontRevision,
                isLargeFontScale = isLargeFontScale,
                richTextColors = richTextColors,
                onClick = { onItemClick(recent) },
                modifier = Modifier.width(280.dp),
            )
        }
    }
}

@Composable
private fun ContinueReadingRow(
    item: ExplanationSummaryRow,
    preferredLang: String,
    fontRevision: Int,
    isLargeFontScale: Boolean,
    richTextColors: HadithRichTextColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showFallbackBadge = item.lang != preferredLang
    val baseTitleStyle = typography.bodyMedium
    val titleStyle = remember(item.lang, fontRevision, baseTitleStyle) {
        baseTitleStyle.forLanguage(
            langCode = item.lang,
            role = FontRole.BODY,
        )
    }

    val displayTitle = remember(item.title, richTextColors) {
        buildHadithAnnotatedString(
            text = item.title,
            colors = richTextColors,
        )
    }

    val continueLabel = stringResource(R.string.explore_continue_reading)
    val displayLocale = LocalAppLocale.current.platformLocale
    val a11yDescription =
        remember(continueLabel, displayTitle, item.gradeLabel, showFallbackBadge, item.lang, displayLocale) {
            buildString {
                append(continueLabel)
                append(", ")
                append(displayTitle.text)
                if (item.gradeLabel.isNotBlank()) {
                    append(", ")
                    append(item.gradeLabel)
                }
                if (showFallbackBadge) {
                    append(", ")
                    append(resolveLanguageDisplayName(item.lang, displayLocale))
                }
            }
        }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11yDescription
            },
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = colorScheme.outlineVariant.alpha(0.45f),
        ),
        onClick = onClick,
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(item.lang)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_history),
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )

                        Text(
                            text = continueLabel,
                            style = typography.labelMedium,
                            color = colorScheme.primary,
                        )
                    }

                    Text(
                        text = displayTitle,
                        style = titleStyle,
                        color = colorScheme.onSurface,
                        maxLines = if (isLargeFontScale) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (showFallbackBadge) {
                    LanguageBadgeChip(langCode = item.lang)
                }

                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant.alpha(0.65f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickBrowsePills(
    onSelectMode: (ExploreFilterMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pills = remember {
        listOf(
            ExploreFilterMode.ALL to R.string.explore_filter_all,
            ExploreFilterMode.SAHIH to R.string.explore_filter_sahih,
        )
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            items = pills,
            key = { it.first.value },
        ) { [mode, labelRes] ->
            FilterChip(
                selected = false,
                onClick = { onSelectMode(mode) },
                modifier = Modifier.minimumInteractiveComponentSize(),
                label = {
                    Text(
                        text = stringResource(labelRes),
                        style = typography.labelMedium,
                    )
                },
            )
        }
    }
}
