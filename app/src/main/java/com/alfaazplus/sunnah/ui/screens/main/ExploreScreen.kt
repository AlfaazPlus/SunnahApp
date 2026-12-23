package com.alfaazplus.sunnah.ui.screens.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExploreFilterMode
import com.alfaazplus.sunnah.repository.hadith.ExplanationSearchResult
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.IndexMenuButton
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.common.SearchTextField
import com.alfaazplus.sunnah.ui.components.explore.ExplanationGradePill
import com.alfaazplus.sunnah.ui.components.explore.ExplanationSummaryCard
import com.alfaazplus.sunnah.ui.components.explore.LanguageBadgeChip
import com.alfaazplus.sunnah.ui.components.explore.layoutDirectionForLang
import com.alfaazplus.sunnah.ui.components.explore.resolveLanguageDisplayName
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.viewModels.ExplanationsViewModel

@Composable
fun ExploreScreen(
    viewModel: ExplanationsViewModel = hiltViewModel(),
) {
    val navController = LocalNavHostController.current
    val state by viewModel.exploreState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.inlineSearchState.collectAsStateWithLifecycle()
    viewModel.highlightColor = colorScheme.primary

    Scaffold(
        containerColor = colorScheme.background,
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
            // Reuses SunnahApp's native SearchTextField inside surfaceContainer band
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colorScheme.surfaceContainer)
                    .bottomBorder(color = colorScheme.outlineVariant.alpha(0.45f))
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 12.dp
                    ),
            ) {
                SearchTextField(
                    value = searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = stringResource(R.string.explore_search_placeholder),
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
                        query = searchState.query,
                        results = searchState.results,
                        preferredLang = state.preferredLang,
                        onOpenDetail = { id ->
                            navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(id))
                        },
                        onOpenGlobalSearch = {
                            navController.safeNavigate(Routes.SEARCH)
                        },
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
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = 120.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        state.featuredExplanation?.let { featured ->
                            item(key = "featured") {
                                FeaturedExplanationCard(
                                    item = featured,
                                    preferredLang = state.preferredLang,
                                    onClick = {
                                        navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(featured.id))
                                    },
                                )
                            }
                        }

                        state.recentExplanation?.let { recent ->
                            item(key = "recent") {
                                ContinueReadingRow(
                                    item = recent,
                                    preferredLang = state.preferredLang,
                                    onClick = {
                                        navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(recent.id))
                                    },
                                )
                            }
                        }

                        item(key = "categories_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.explore_categories),
                                    style = typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.semantics { heading() },
                                )

                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = shapes.medium,
                                    color = colorScheme.surfaceContainerLow,
                                    border = BorderStroke(
                                        1.dp,
                                        colorScheme.outlineVariant.alpha(0.45f)
                                    ),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        state.rootCategories.forEachIndexed { index, category ->
                                            ExplanationRootCategoryRow(
                                                category = category,
                                                preferredLang = state.preferredLang,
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
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "quick_pills") {
                            QuickBrowsePills(
                                onSelectMode = { mode ->
                                    navController.safeNavigate(
                                        Routes.EXPLORE_CATEGORY.args(
                                            0,
                                            mode.value
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreInlineSearchResults(
    query: String,
    results: List<ExplanationSearchResult>,
    preferredLang: String,
    onOpenDetail: (Int) -> Unit,
    onOpenGlobalSearch: () -> Unit,
) {
    if (query.isNotEmpty() && results.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(
                12.dp,
                Alignment.CenterVertically
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.no_explanations_found),
                style = typography.titleMedium,
                color = colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpenGlobalSearch) {
                Text(text = stringResource(R.string.explore_open_global_search))
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 120.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = results,
            key = { "search-${it.summary.id}" },
        ) { result ->
            ExplanationSummaryCard(
                item = result.summary,
                preferredLang = preferredLang,
                snippet = result.snippet,
                onClick = { onOpenDetail(result.summary.id) },
            )
        }

        if (results.isNotEmpty()) {
            item(key = "global_search_link") {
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
}

@Composable
private fun FeaturedExplanationCard(
    item: ExplanationSummaryRow,
    preferredLang: String,
    onClick: () -> Unit,
) {
    val showFallbackBadge = item.lang != preferredLang

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            colorScheme.outlineVariant.alpha(0.5f)
        ),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.col_star),
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.explore_featured_label),
                        style = typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                    )
                }

                if (showFallbackBadge) {
                    LanguageBadgeChip(langCode = item.lang)
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(item.lang)) {
                Text(
                    text = item.title,
                    style = typography.titleMedium,
                    color = colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ExplanationGradePill(
                    gradeId = item.gradeId,
                    gradeLabel = item.gradeLabel,
                )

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
private fun ContinueReadingRow(
    item: ExplanationSummaryRow,
    preferredLang: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            colorScheme.outlineVariant.alpha(0.45f)
        ),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 14.dp,
                    vertical = 12.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_history),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.explore_continue_reading),
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(item.lang)) {
                    Text(
                        text = item.title,
                        style = typography.bodyMedium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (item.lang != preferredLang) {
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

@Composable
private fun QuickBrowsePills(
    onSelectMode: (ExploreFilterMode) -> Unit,
) {
    val pills = listOf(
        ExploreFilterMode.ALL to R.string.explore_filter_all,
        ExploreFilterMode.LINKED_HADITH to R.string.explore_filter_linked_hadith,
        ExploreFilterMode.SAHIH to R.string.explore_filter_sahih,
    )

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            pills,
            key = { it.first.value }) { (mode, labelRes) ->
            FilterChip(
                selected = false,
                onClick = { onSelectMode(mode) },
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

@Composable
private fun ExplanationRootCategoryRow(
    category: ExplanationCategoryModel,
    preferredLang: String,
    onClick: () -> Unit,
) {
    val showFallbackBadge = category.lang != preferredLang
    val explanationCountLabel = pluralStringResource(
        R.plurals.explanation_count,
        category.count,
        category.count,
    )
    val subcategoryCountLabel = if (category.subcategoryCount > 0) {
        pluralStringResource(
            R.plurals.subcategory_count,
            category.subcategoryCount,
            category.subcategoryCount,
        )
    } else {
        null
    }
    val subtitle = if (subcategoryCountLabel != null) {
        "$explanationCountLabel · $subcategoryCountLabel"
    } else {
        explanationCountLabel
    }
    val a11yDescription = buildString {
        append(category.title)
        append(", ")
        append(subtitle)
        if (showFallbackBadge) {
            append(", ")
            append(resolveLanguageDisplayName(category.lang))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            }
            .padding(
                horizontal = 14.dp,
                vertical = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(category.lang)) {
                    Text(
                        text = category.title,
                        style = typography.titleSmall,
                        color = colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(
                            1f,
                            fill = false
                        ),
                    )
                }

                if (showFallbackBadge) {
                    LanguageBadgeChip(langCode = category.lang)
                }
            }

            Text(
                text = subtitle,
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant.alpha(0.65f),
            modifier = Modifier.size(18.dp),
        )
    }
}
