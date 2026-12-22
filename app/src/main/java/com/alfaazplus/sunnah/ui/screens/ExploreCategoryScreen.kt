package com.alfaazplus.sunnah.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExplanationSortOrder
import com.alfaazplus.sunnah.repository.explanations.ExploreFilterMode
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.explore.ExplanationSummaryCard
import com.alfaazplus.sunnah.ui.components.explore.LanguageBadgeChip
import com.alfaazplus.sunnah.ui.components.explore.layoutDirectionForLang
import com.alfaazplus.sunnah.ui.components.explore.resolveLanguageDisplayName
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.viewModels.ExploreCategoryViewModel
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun ExploreCategoryScreen(
    categoryId: Int,
    filterMode: String?,
    viewModel: ExploreCategoryViewModel = hiltViewModel(),
) {
    val navController = LocalNavHostController.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val breadcrumbListState = rememberLazyListState()

    LaunchedEffect(categoryId, filterMode) {
        viewModel.initArgs(categoryId, filterMode)
    }

    BackHandler(enabled = state.breadcrumbs.size > 1) {
        viewModel.navigateUpBreadcrumb()
    }

    LaunchedEffect(state.currentCategory?.id, state.filterMode, state.gradeFilter, state.sortOrder) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(state.breadcrumbs.size) {
        if (state.breadcrumbs.isNotEmpty()) {
            breadcrumbListState.animateScrollToItem(state.breadcrumbs.lastIndex)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 5
        }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd) {
                    viewModel.loadMore()
                }
            }
    }

    val title = when (state.filterMode) {
        ExploreFilterMode.CATEGORY -> state.currentCategory?.title ?: stringResource(R.string.explore)
        ExploreFilterMode.ALL -> stringResource(R.string.explore_filter_all)
        ExploreFilterMode.LINKED_HADITH -> stringResource(R.string.explore_filter_linked_hadith)
        ExploreFilterMode.SAHIH -> stringResource(R.string.explore_filter_sahih)
    }

    Scaffold(
        containerColor = colorScheme.background,
        topBar = {
            AppBar(
                title = title,
                shadowElevation = 0.dp,
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colorScheme.surfaceContainer)
                    .bottomBorder(color = colorScheme.outlineVariant.alpha(0.45f)),
            ) {
                if (state.breadcrumbs.isNotEmpty()) {
                    BreadcrumbStrip(
                        breadcrumbs = state.breadcrumbs,
                        listState = breadcrumbListState,
                        onSelectCategory = viewModel::openCategory,
                    )
                }

                FilterAndSortRow(
                    selectedGrade = state.gradeFilter,
                    sortOrder = state.sortOrder,
                    onSelectGrade = viewModel::setGradeFilter,
                    onToggleSort = {
                        val next = if (state.sortOrder == ExplanationSortOrder.DEFAULT) {
                            ExplanationSortOrder.TITLE
                        } else {
                            ExplanationSortOrder.DEFAULT
                        }
                        viewModel.setSortOrder(next)
                    },
                )
            }

            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Loader(fill = true)
                    }
                }

                state.subcategories.isEmpty() && state.explanations.isEmpty() -> {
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
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = 48.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.subcategories.isNotEmpty()) {
                            item(key = "subcategories_group") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.explore_subcategories),
                                        style = typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.semantics { heading() },
                                    )

                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = shapes.medium,
                                        color = colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, colorScheme.outlineVariant.alpha(0.45f)),
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            state.subcategories.forEachIndexed { index, sub ->
                                                SubcategoryRow(
                                                    category = sub,
                                                    preferredLang = state.preferredLang,
                                                    onClick = { viewModel.openCategory(sub.id) },
                                                )
                                                if (index < state.subcategories.lastIndex) {
                                                    HorizontalDivider(
                                                        color = colorScheme.outlineVariant.alpha(0.4f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (state.explanations.isNotEmpty()) {
                            item(key = "explanations_heading") {
                                Text(
                                    text = stringResource(R.string.explanations),
                                    style = typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(top = if (state.subcategories.isNotEmpty()) 10.dp else 0.dp)
                                        .semantics { heading() },
                                )
                            }

                            items(
                                items = state.explanations,
                                key = { "exp-${it.id}" },
                            ) { exp ->
                                ExplanationSummaryCard(
                                    item = exp,
                                    preferredLang = state.preferredLang,
                                    onClick = {
                                        navController.safeNavigate(
                                            Routes.EXPLANATION_DETAIL.arg(exp.id),
                                        )
                                    },
                                )
                            }
                        }

                        if (state.isLoadingMore) {
                            item(key = "loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.dp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BreadcrumbStrip(
    breadcrumbs: List<ExplanationCategoryModel>,
    listState: LazyListState,
    onSelectCategory: (Int) -> Unit,
) {
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            count = breadcrumbs.size,
            key = { index -> "crumb-${breadcrumbs[index].id}" },
        ) { index ->
            val crumb = breadcrumbs[index]
            val isLast = index == breadcrumbs.lastIndex

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(shapes.small)
                        .clickable(enabled = !isLast) { onSelectCategory(crumb.id) }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(crumb.lang)) {
                        Text(
                            text = crumb.title,
                            style = typography.labelMedium,
                            fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isLast) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!isLast) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant.alpha(0.6f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterAndSortRow(
    selectedGrade: HadithGradeCategory?,
    sortOrder: ExplanationSortOrder,
    onSelectGrade: (HadithGradeCategory?) -> Unit,
    onToggleSort: () -> Unit,
) {
    val gradeOptions = listOf(
        null to R.string.explore_filter_all,
        HadithGradeCategory.SAHIH to R.string.hadith_grade_sahih,
        HadithGradeCategory.HASAN to R.string.hadith_grade_hasan,
        HadithGradeCategory.DAIF to R.string.hadith_grade_daif,
    )

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            items = gradeOptions,
            key = { it.first?.name ?: "all" },
        ) { (grade, labelRes) ->
            FilterChip(
                selected = selectedGrade == grade,
                onClick = { onSelectGrade(grade) },
                label = {
                    Text(
                        text = stringResource(labelRes),
                        style = typography.labelMedium,
                    )
                },
            )
        }

        item(key = "sort_toggle") {
            val isTitleSort = sortOrder == ExplanationSortOrder.TITLE
            FilterChip(
                selected = isTitleSort,
                onClick = onToggleSort,
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_filter),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                },
                label = {
                    Text(
                        text = stringResource(
                            if (isTitleSort) R.string.explore_sort_title else R.string.explore_sort_default,
                        ),
                        style = typography.labelMedium,
                    )
                },
            )
        }
    }
}

@Composable
private fun SubcategoryRow(
    category: ExplanationCategoryModel,
    preferredLang: String,
    onClick: () -> Unit,
) {
    val showFallbackBadge = category.lang != preferredLang
    val countText = pluralStringResource(R.plurals.explanation_count, category.count, category.count)
    val subText = if (category.subcategoryCount > 0) {
        "$countText · ${pluralStringResource(R.plurals.subcategory_count, category.subcategoryCount, category.subcategoryCount)}"
    } else {
        countText
    }
    val a11yDescription = buildString {
        append(category.title)
        append(", ")
        append(subText)
        if (showFallbackBadge) {
            append(", ")
            append(resolveLanguageDisplayName(category.lang))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.col_folder_open),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )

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
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }

                if (showFallbackBadge) {
                    LanguageBadgeChip(langCode = category.lang)
                }
            }

            Text(
                text = subText,
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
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
