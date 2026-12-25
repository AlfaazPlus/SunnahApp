package com.alfaazplus.sunnah.ui.screens

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeCategory
import com.alfaazplus.sunnah.repository.explanations.ExplanationCategoryModel
import com.alfaazplus.sunnah.repository.explanations.ExploreFilterMode
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.common.SearchTextField
import com.alfaazplus.sunnah.ui.components.explore.CompactHadithRow
import com.alfaazplus.sunnah.ui.components.explore.ExplanationSummaryCard
import com.alfaazplus.sunnah.ui.components.explore.ExploreCategoryRow
import com.alfaazplus.sunnah.ui.components.explore.ExploreSectionLabel
import com.alfaazplus.sunnah.ui.components.explore.LanguageBadgeChip
import com.alfaazplus.sunnah.ui.components.explore.layoutDirectionForLang
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.text.buildHadithAnnotatedString
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import com.alfaazplus.sunnah.ui.utils.text.toHadithRichTextColors
import com.alfaazplus.sunnah.ui.viewModels.ExploreCategoryViewModel
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun ExploreCategoryScreen(
    categoryId: Int,
    filterMode: String?,
    viewModel: ExploreCategoryViewModel = hiltViewModel(),
) {
    Logger.d(categoryId)

    val navController = LocalNavHostController.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val isLargeFontScale = LocalDensity.current.fontScale >= 1.3f
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    // Observe font pack changes once at the screen root.
    val fontRevision = LanguageFontRegistry.fontRevision
    val arabicSizePercent = ReaderPreferences.observeTextSizePercentArabic()
    val translationSizePercent = ReaderPreferences.observeTextSizePercentTranslation()
    val isSerif = ReaderPreferences.observeIsSerifFontStyle()
    val primaryColor = colorScheme.primary

    LaunchedEffect(primaryColor) {
        viewModel.updateHighlightColor(primaryColor)
    }

    LaunchedEffect(categoryId, filterMode) {
        viewModel.initArgs(categoryId, filterMode)
    }

    BackHandler(enabled = searchExpanded) {
        searchExpanded = false
        if (state.searchQuery.isNotEmpty()) {
            viewModel.setSearchQuery(
                query = "",
                currentScrollIndex = listState.firstVisibleItemIndex,
                currentScrollOffset = listState.firstVisibleItemScrollOffset,
            )
        }
    }

    DisposableEffect(listState) {
        onDispose {
            viewModel.saveCurrentScroll(
                index = listState.firstVisibleItemIndex,
                offset = listState.firstVisibleItemScrollOffset,
            )
        }
    }

    LaunchedEffect(state.scrollRestore) {
        val target = state.scrollRestore ?: return@LaunchedEffect
        listState.scrollToItem(target.index, target.offset)
        viewModel.consumeScrollRestore(target.seq)
    }

    LaunchedEffect(listState, viewModel) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - viewModel.prefetchDistance
        }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd) {
                    viewModel.loadMore()
                }
            }
    }

    val headerTitle = when (state.filterMode) {
        ExploreFilterMode.CATEGORY -> state.currentCategory?.title ?: stringResource(R.string.explore)
        ExploreFilterMode.ALL -> stringResource(R.string.explore_filter_all)
        ExploreFilterMode.SAHIH -> stringResource(R.string.explore_filter_sahih)
    }

    val headerLang = if (state.filterMode == ExploreFilterMode.CATEGORY) {
        state.currentCategory?.lang ?: state.preferredLang
    } else {
        state.preferredLang
    }

    val headerDirection = layoutDirectionForLang(headerLang)
    val headerTitleFont = remember(headerLang, fontRevision) {
        LanguageFontRegistry.titleFont(headerLang)
    }
    val arabicTitleFont = remember(fontRevision) {
        LanguageFontRegistry.titleFont("ar")
    }
    val arabicTitle = if (state.filterMode == ExploreFilterMode.CATEGORY) {
        state.currentCategory?.arabicTitle
    } else {
        null
    }

    val isScrolledPastHeader by remember {
        derivedStateOf { listState.firstVisibleItemIndex >= 1 }
    }
    val filterStickyIndex = 1 + (if (state.subcategories.isNotEmpty()) 1 + state.subcategories.size else 0) + 1
    val isFilterBarStuck by remember(filterStickyIndex) {
        derivedStateOf { listState.firstVisibleItemIndex >= filterStickyIndex }
    }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            searchFocusRequester.requestFocus()
        }
    }

    val showTitleInAppBar = searchExpanded || isScrolledPastHeader
    val showHadithsSection =
        state.explanations.isNotEmpty() || state.searchResults.isNotEmpty() || state.gradeFilter != null || state.searchQuery.isNotBlank() || searchExpanded

    val onOpenCategory: (Int) -> Unit = { targetId ->
        searchExpanded = false
        navController.safeNavigate(
            Routes.EXPLORE_CATEGORY.args(
                targetId,
                ExploreFilterMode.CATEGORY.value,
            ),
        ) {
            launchSingleTop = false
            restoreState = false
        }
    }

    val onSelectBreadcrumb: (Int) -> Unit = { targetId ->
        searchExpanded = false

        @SuppressLint("RestrictedApi")
        val backStack = navController.currentBackStack.value
        val targetIndex = backStack.indexOfLast { entry ->
            entry.destination.route == Routes.EXPLORE_CATEGORY() && entry.savedStateHandle.get<Int>(
                Keys.EXPLORE_CATEGORY_ID
            ) == targetId && (entry.savedStateHandle.get<String>(
                Keys.EXPLORE_FILTER_MODE
            ) ?: ExploreFilterMode.CATEGORY.value) == ExploreFilterMode.CATEGORY.value
        }

        if (targetIndex in 0 until backStack.lastIndex) {
            repeat(backStack.lastIndex - targetIndex) {
                navController.popBackStack()
            }
        } else {
            onOpenCategory(targetId)
        }
    }

    val onSelectGrade: (HadithGradeCategory?) -> Unit = { grade ->
        viewModel.setGradeFilter(
            grade = grade,
            currentScrollIndex = listState.firstVisibleItemIndex,
            currentScrollOffset = listState.firstVisibleItemScrollOffset,
        )
    }

    val onSearchQueryChange: (String) -> Unit = { query ->
        viewModel.setSearchQuery(
            query = query,
            currentScrollIndex = listState.firstVisibleItemIndex,
            currentScrollOffset = listState.firstVisibleItemScrollOffset,
        )
    }

    val onOpenSearch: () -> Unit = {
        viewModel.saveCurrentScroll(
            index = listState.firstVisibleItemIndex,
            offset = listState.firstVisibleItemScrollOffset,
        )
        searchExpanded = true
    }

    val closeSearch: () -> Unit = {
        searchExpanded = false
        if (state.searchQuery.isNotEmpty()) {
            onSearchQueryChange("")
        }
    }

    val onClearFilters: () -> Unit = {
        searchExpanded = false
        viewModel.clearFilters(
            currentScrollIndex = listState.firstVisibleItemIndex,
            currentScrollOffset = listState.firstVisibleItemScrollOffset,
        )
    }

    val filterBar: @Composable (Boolean, Modifier) -> Unit = { expanded, modifier ->
        FilterAndSearchRow(
            selectedGrade = state.gradeFilter,
            searchExpanded = expanded,
            searchQuery = state.searchQuery,
            searchFocusRequester = searchFocusRequester,
            onSelectGrade = onSelectGrade,
            onOpenSearch = onOpenSearch,
            onCloseSearch = closeSearch,
            onSearchQueryChange = onSearchQueryChange,
            modifier = modifier,
        )
    }

    val hadithsCount = when {
        state.filterMode == ExploreFilterMode.CATEGORY && state.gradeFilter == null && state.searchQuery.isBlank() -> state.currentCategory?.count
        !state.hasMore -> if (state.searchQuery.isNotBlank()) state.searchResults.size else state.explanations.size
        else -> null
    }

    Scaffold(
        containerColor = colorScheme.surface,
        topBar = {
            AppBar(
                titleContent = {
                    AnimatedVisibility(
                        visible = showTitleInAppBar,
                        enter = fadeIn(animationSpec = tween(150)),
                        exit = fadeOut(animationSpec = tween(120)),
                    ) {
                        val appBarBaseStyle = typography.titleMedium

                        CompositionLocalProvider(LocalLayoutDirection provides headerDirection) {
                            Text(
                                text = remember(headerTitle) { headerTitle.stripHtml() },
                                style = if (headerTitleFont != null) {
                                    appBarBaseStyle.copy(
                                        fontFamily = headerTitleFont,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                } else {
                                    appBarBaseStyle.copy(fontWeight = FontWeight.SemiBold)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                containerColor = colorScheme.surface,
                shadowElevation = 0.dp,
            )
        },
    ) { paddingValues ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                ) {
                    Loader(fill = true)
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .imePadding(),
                ) {
                    if (searchExpanded) {
                        filterBar(
                            true,
                            Modifier
                                .fillMaxWidth()
                                .background(colorScheme.surface)
                                .bottomBorder(color = colorScheme.outlineVariant.alpha(0.55f))
                                .padding(bottom = 4.dp),
                        )
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 64.dp),
                    ) {
                        if (!searchExpanded) {
                            item(key = "header", contentType = "header") {
                                CategoryHeader(
                                    title = headerTitle,
                                    arabicTitle = arabicTitle,
                                    lang = headerLang,
                                    direction = headerDirection,
                                    titleFont = headerTitleFont,
                                    arabicTitleFont = arabicTitleFont,
                                    showFallbackBadge = state.filterMode == ExploreFilterMode.CATEGORY && state.currentCategory != null && state.currentCategory?.lang != state.preferredLang,
                                    ancestors = if (state.breadcrumbs.size > 1) {
                                        state.breadcrumbs.dropLast(1)
                                    } else {
                                        emptyList()
                                    },
                                    onSelectCategory = onSelectBreadcrumb,
                                    modifier = Modifier.padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        bottom = 8.dp,
                                    ),
                                )
                            }
                        }

                        if (!searchExpanded && state.subcategories.isEmpty() && !showHadithsSection) {
                            item(key = "empty", contentType = "empty") {
                                EmptyCategoryState(
                                    hasActiveFilter = false,
                                    onClearFilter = onClearFilters,
                                )
                            }
                        } else {
                            if (!searchExpanded && state.subcategories.isNotEmpty()) {
                                item(key = "subcategories_heading", contentType = "section_heading") {
                                    ExploreSectionLabel(
                                        text = stringResource(R.string.explore_subcategories),
                                        count = state.subcategories.size,
                                        lang = headerLang,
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
                                    items = state.subcategories,
                                    key = { _, sub -> "sub-${sub.id}" },
                                    contentType = { _, _ -> "subcategory" },
                                ) { index, sub ->
                                    ExploreCategoryRow(
                                        category = sub,
                                        preferredLang = state.preferredLang,
                                        fontRevision = fontRevision,
                                        isLargeFontScale = isLargeFontScale,
                                        onClick = { onOpenCategory(sub.id) },
                                    )

                                    if (index < state.subcategories.lastIndex) {
                                        HorizontalDivider(
                                            color = colorScheme.outlineVariant.alpha(0.4f),
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                }
                            }

                            if (showHadithsSection) {
                                if (!searchExpanded) {
                                    item(key = "hadiths_heading", contentType = "section_heading") {
                                        ExploreSectionLabel(
                                            text = stringResource(R.string.hadiths),
                                            count = hadithsCount,
                                            lang = headerLang,
                                            fontRevision = fontRevision,
                                            modifier = Modifier.padding(
                                                start = 16.dp,
                                                end = 16.dp,
                                                top = if (state.subcategories.isNotEmpty()) 28.dp else 20.dp,
                                                bottom = 4.dp,
                                            ),
                                        )
                                    }

                                    stickyHeader(key = "filters", contentType = "filters") {
                                        val stickyModifier = if (isFilterBarStuck) {
                                            Modifier
                                                .fillMaxWidth()
                                                .background(colorScheme.surface)
                                                .bottomBorder(color = colorScheme.outlineVariant.alpha(0.55f))
                                        } else {
                                            Modifier
                                                .fillMaxWidth()
                                                .background(colorScheme.surface)
                                        }

                                        filterBar(
                                            false,
                                            stickyModifier.padding(bottom = 4.dp),
                                        )
                                    }
                                }

                                if (state.searchQuery.isNotBlank()) {
                                    if (state.isSearching && state.searchResults.isEmpty()) {
                                        item(key = "searching", contentType = "loading") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 48.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(28.dp),
                                                    strokeWidth = 2.5.dp,
                                                )
                                            }
                                        }
                                    } else if (state.searchResults.isEmpty()) {
                                        item(key = "empty_filtered", contentType = "empty") {
                                            EmptyCategoryState(
                                                hasActiveFilter = true,
                                                onClearFilter = onClearFilters,
                                            )
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = state.searchResults,
                                            key = { _, result -> "exp-search-${result.summary.id}" },
                                            contentType = { _, _ -> "explanation_result" },
                                        ) { index, result ->
                                            ExplanationSummaryCard(
                                                item = result.summary,
                                                preferredLang = state.preferredLang,
                                                snippet = result.snippet,
                                                highlightedTitle = result.highlightedTitle,
                                                containerColor = colorScheme.surface,
                                                fontRevision = fontRevision,
                                                isSerif = isSerif,
                                                modifier = Modifier.padding(
                                                    start = 16.dp,
                                                    end = 16.dp,
                                                    top = if (index == 0) 8.dp else 6.dp,
                                                    bottom = 6.dp,
                                                ),
                                                onClick = {
                                                    navController.safeNavigate(
                                                        Routes.EXPLANATION_DETAIL.arg(result.summary.id),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                } else if (state.explanations.isEmpty()) {
                                    item(key = "empty_filtered", contentType = "empty") {
                                        EmptyCategoryState(
                                            hasActiveFilter = state.gradeFilter != null,
                                            onClearFilter = onClearFilters,
                                        )
                                    }
                                } else {
                                    itemsIndexed(
                                        items = state.explanations,
                                        key = { _, exp -> "exp-${exp.id}" },
                                        contentType = { _, _ -> "hadith" },
                                    ) { index, exp ->
                                        CompactHadithRow(
                                            item = exp,
                                            sizePercent = if (exp.lang == "ar") arabicSizePercent else translationSizePercent,
                                            isSerif = isSerif,
                                            onClick = {
                                                navController.safeNavigate(
                                                    Routes.EXPLANATION_DETAIL.arg(exp.id),
                                                )
                                            },
                                        )

                                        if (index < state.explanations.lastIndex) {
                                            HorizontalDivider(
                                                color = colorScheme.outlineVariant.alpha(0.4f),
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.isLoadingMore) {
                                item(key = "loading_more", contentType = "loading_more") {
                                    val loadingLabel = stringResource(R.string.explore_loading_more)

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp)
                                            .semantics {
                                                liveRegion = LiveRegionMode.Polite
                                                contentDescription = loadingLabel
                                            },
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
}

@Composable
private fun CategoryHeader(
    title: String,
    arabicTitle: String?,
    lang: String,
    direction: LayoutDirection,
    titleFont: FontFamily?,
    arabicTitleFont: FontFamily?,
    showFallbackBadge: Boolean,
    ancestors: List<ExplanationCategoryModel>,
    onSelectCategory: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .bottomBorder(color = colorScheme.outlineVariant.alpha(0.55f))
                .padding(top = 4.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (ancestors.isNotEmpty()) {
                BreadcrumbStrip(
                    ancestors = ancestors,
                    onSelectCategory = onSelectCategory,
                )
            }

            val baseTitleStyle = typography.displayMedium
            val scheme = colorScheme
            val richTextColors = remember(scheme) { scheme.toHadithRichTextColors() }
            val displayTitle = remember(title, richTextColors) {
                buildHadithAnnotatedString(
                    text = title,
                    colors = richTextColors,
                )
            }

            Text(
                text = displayTitle,
                style = if (titleFont != null) {
                    baseTitleStyle.copy(
                        fontFamily = titleFont,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    baseTitleStyle.copy(fontWeight = FontWeight.SemiBold)
                },
                color = colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )

            if (!arabicTitle.isNullOrBlank()) {
                val baseArabicStyle = typography.titleMedium
                val arabicStyle = (if (arabicTitleFont != null) {
                    baseArabicStyle.copy(fontFamily = arabicTitleFont)
                } else {
                    baseArabicStyle
                }).copy(
                    textDirection = TextDirection.Rtl,
                    textAlign = if (direction == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left,
                )
                val displayArabicTitle = remember(arabicTitle, richTextColors) {
                    buildHadithAnnotatedString(
                        text = arabicTitle,
                        colors = richTextColors,
                    )
                }

                Text(
                    text = displayArabicTitle,
                    style = arabicStyle,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (showFallbackBadge) {
                LanguageBadgeChip(
                    langCode = lang,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

private const val BREADCRUMB_CHEVRON_ID = "breadcrumb_chevron"

@Composable
private fun BreadcrumbStrip(
    ancestors: List<ExplanationCategoryModel>,
    onSelectCategory: (Int) -> Unit,
) {
    val labelColor = colorScheme.onSurfaceVariant.alpha(0.65f)
    val labelStyle = typography.labelMedium

    val annotated = remember(ancestors, labelColor, onSelectCategory) {
        buildAnnotatedString {
            ancestors.forEachIndexed { index, crumb ->
                val link = LinkAnnotation.Clickable(
                    tag = "crumb_${crumb.id}",
                    styles = TextLinkStyles(
                        style = SpanStyle(color = labelColor),
                    ),
                ) {
                    onSelectCategory(crumb.id)
                }

                withLink(link) {
                    append(crumb.title.stripHtml())
                }

                // Keep chevron attached to the preceding word so it never orphans on a new line.
                append('\u00A0')
                appendInlineContent(BREADCRUMB_CHEVRON_ID, ">")

                if (index < ancestors.lastIndex) {
                    append(' ')
                }
            }
        }
    }

    val inlineContent = remember(labelColor) {
        mapOf(
            BREADCRUMB_CHEVRON_ID to InlineTextContent(
                placeholder = Placeholder(
                    width = 14.sp,
                    height = 14.sp,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = labelColor,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )
    }

    Text(
        text = annotated,
        inlineContent = inlineContent,
        style = labelStyle,
        color = labelColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}

@Composable
private fun FilterAndSearchRow(
    selectedGrade: HadithGradeCategory?,
    searchExpanded: Boolean,
    searchQuery: String,
    searchFocusRequester: FocusRequester,
    onSelectGrade: (HadithGradeCategory?) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gradeOptions = remember {
        listOf(
            null to R.string.explore_filter_all,
            HadithGradeCategory.SAHIH to R.string.hadith_grade_sahih,
            HadithGradeCategory.HASAN to R.string.hadith_grade_hasan,
            HadithGradeCategory.DAIF to R.string.hadith_grade_daif,
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (searchExpanded) {
            SearchTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = stringResource(R.string.explore_search_placeholder),
                minHeight = 40.dp,
                leadingIcon = {
                    IconButton(
                        onClick = onCloseSearch,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_left),
                            contentDescription = stringResource(R.string.goBack),
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
                onClearClick = { onSearchQueryChange("") },
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .focusRequester(searchFocusRequester),
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(
                        items = gradeOptions,
                        key = { it.first?.name ?: "all" },
                    ) { [grade, labelRes] ->
                        FilterChip(
                            selected = selectedGrade == grade,
                            onClick = { onSelectGrade(grade) },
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

                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = stringResource(R.string.search),
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyCategoryState(
    hasActiveFilter: Boolean,
    onClearFilter: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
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

        if (hasActiveFilter) {
            Button(
                onClick = onClearFilter,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(R.string.clear_filter))
            }
        }
    }
}
