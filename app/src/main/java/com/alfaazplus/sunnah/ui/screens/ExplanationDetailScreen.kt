package com.alfaazplus.sunnah.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.dao.ExplanationSummaryRow
import com.alfaazplus.sunnah.db.entities.v2.HadithBlockType
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.dialogs.SimpleTooltip
import com.alfaazplus.sunnah.ui.components.explore.LanguageBadgeChip
import com.alfaazplus.sunnah.ui.components.explore.formatExplanationShareText
import com.alfaazplus.sunnah.ui.components.explore.gradeCategoryForId
import com.alfaazplus.sunnah.ui.components.explore.layoutDirectionForLang
import com.alfaazplus.sunnah.ui.components.explore.resolveLanguageDisplayName
import com.alfaazplus.sunnah.ui.components.explore.sharePlainText
import com.alfaazplus.sunnah.ui.components.reader.ActionsProvider
import com.alfaazplus.sunnah.ui.components.reader.HadithActions
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.components.reader.dialogs.accentColor
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.browseLink
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.text.HadithRichTextPart
import com.alfaazplus.sunnah.ui.utils.text.buildHadithAnnotatedString
import com.alfaazplus.sunnah.ui.utils.text.textStyleForLang
import com.alfaazplus.sunnah.ui.viewModels.ConnectedHadithUi
import com.alfaazplus.sunnah.ui.viewModels.ExplanationDetailViewModel
import com.alfaazplus.sunnah.ui.viewModels.ParsedDetailContent
import com.alfaazplus.sunnah.ui.viewModels.ParsedHadithBlock
import kotlinx.coroutines.launch

@Composable
fun ExplanationDetailScreen(
    explanationId: Int,
    viewModel: ExplanationDetailViewModel = hiltViewModel(),
) {
    ActionsProvider {
        ExplanationDetailContent(
            explanationId = explanationId,
            viewModel = viewModel,
        )
    }
}

@Composable
private fun ExplanationDetailContent(
    explanationId: Int,
    viewModel: ExplanationDetailViewModel,
) {
    val navController = LocalNavHostController.current
    val context = LocalContext.current
    val hadithActions = LocalHadithActions.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    val arabicSizePercent = ReaderPreferences.observeTextSizePercentArabic()
    val translationSizePercent = ReaderPreferences.observeTextSizePercentTranslation()
    val isSerif = ReaderPreferences.observeIsSerifFontStyle()
    val isJustify = ReaderPreferences.observeIsJustifyText()

    LaunchedEffect(explanationId) {
        viewModel.initArgs(explanationId)
    }

    val primary = state.primary
    val arabic = state.arabic
    val pages = remember(
        primary,
        arabic
    ) {
        buildList {
            if (primary != null) add(primary)
            if (arabic != null) add(arabic)
        }
    }
    val hasTwoTabs = pages.size == 2
    val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()

    val activePage = pages.getOrNull(pagerState.currentPage) ?: primary
    val shareText = remember(activePage) {
        activePage?.let {
            formatExplanationShareText(
                title = it.model.title,
                attribution = it.model.attribution,
                blocks = it.rawBlocks,
                explanation = it.model.explanation,
                hints = it.rawHints,
                explanationId = it.model.id,
                displayedLang = it.model.lang,
            )
        }
    }

    Scaffold(
        containerColor = colorScheme.background,
        topBar = {
            AppBar(
                title = stringResource(R.string.explanation),
                shadowElevation = 0.dp,
                actions = {
                    if (shareText != null) {
                        val shareLabel = stringResource(R.string.explore_share_explanation)
                        SimpleTooltip(text = shareLabel) {
                            IconButton(onClick = {
                                sharePlainText(
                                    context,
                                    shareText
                                )
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_share),
                                    contentDescription = shareLabel,
                                )
                            }
                        }
                    }

                    val settingsLabel = stringResource(R.string.settings)
                    SimpleTooltip(text = settingsLabel) {
                        IconButton(
                            onClick = {
                                navController.safeNavigate(Routes.SETTINGS.arg(true))
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = settingsLabel,
                            )
                        }
                    }
                },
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

            primary == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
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

            hasTwoTabs -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                ) {
                    SecondaryTabRow(
                        selectedTabIndex = pagerState.currentPage,
                        containerColor = colorScheme.surfaceContainer,
                        divider = {
                            HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.6f))
                        },
                    ) {
                        pages.forEachIndexed { index, page ->
                            val label = if (page.model.lang == "ar") {
                                stringResource(R.string.explore_tab_arabic)
                            } else {
                                resolveLanguageDisplayName(page.model.lang)
                            }
                            val selected = pagerState.currentPage == index
                            Tab(
                                selected = selected,
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(index)
                                    }
                                },
                                selectedContentColor = colorScheme.primary,
                                unselectedContentColor = colorScheme.onSurfaceVariant,
                                text = {
                                    Text(
                                        text = label,
                                        style = typography.labelLarge,
                                    )
                                },
                            )
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f),
                    ) { pageIndex ->
                        val page = pages[pageIndex]
                        ExplanationDetailPage(
                            content = page,
                            preferredLang = state.preferredLang,
                            showFallbackBadge = pageIndex == 0 && page.model.lang != state.preferredLang,
                            connectedHadiths = state.connectedHadiths,
                            relatedExplanations = state.relatedExplanations,
                            arabicSizePercent = arabicSizePercent,
                            translationSizePercent = translationSizePercent,
                            isSerif = isSerif,
                            isJustify = isJustify,
                            hadithActions = hadithActions,
                            onOpenRelated = { id ->
                                navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(id))
                            },
                            onOpenSource = { url ->
                                browseLink(
                                    context,
                                    url
                                )
                            },
                        )
                    }
                }
            }

            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                ) {
                    ExplanationDetailPage(
                        content = primary,
                        preferredLang = state.preferredLang,
                        showFallbackBadge = primary.model.lang != state.preferredLang,
                        connectedHadiths = state.connectedHadiths,
                        relatedExplanations = state.relatedExplanations,
                        arabicSizePercent = arabicSizePercent,
                        translationSizePercent = translationSizePercent,
                        isSerif = isSerif,
                        isJustify = isJustify,
                        hadithActions = hadithActions,
                        onOpenRelated = { id ->
                            navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(id))
                        },
                        onOpenSource = { url ->
                            browseLink(
                                context,
                                url
                            )
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExplanationDetailPage(
    content: ParsedDetailContent,
    preferredLang: String,
    showFallbackBadge: Boolean,
    connectedHadiths: List<ConnectedHadithUi>,
    relatedExplanations: List<ExplanationSummaryRow>,
    arabicSizePercent: Int,
    translationSizePercent: Int,
    isSerif: Boolean,
    isJustify: Boolean,
    hadithActions: HadithActions,
    onOpenRelated: (Int) -> Unit,
    onOpenSource: (String) -> Unit,
) {
    val lang = content.model.lang
    val direction = layoutDirectionForLang(lang)
    val linkColor = colorScheme.primary
    val mutedColor = colorScheme.onBackground.alpha(0.75f)
    val listState = rememberLazyListState()

    val bodyStyle = remember(
        lang,
        arabicSizePercent,
        translationSizePercent,
        isSerif,
        isJustify
    ) {
        val sizePercent = if (lang == "ar") arabicSizePercent else translationSizePercent
        textStyleForLang(
            langCode = lang,
            sizePercent = sizePercent,
            isSerifFontStyle = isSerif,
            isJustifyText = isJustify,
        )
    }

    val hadithText = remember(
        content.parsedBlocks,
        bodyStyle,
        linkColor,
        mutedColor
    ) {
        buildHadithBlocksAnnotated(
            blocks = content.parsedBlocks,
            style = bodyStyle,
            linkColor = linkColor,
            mutedColor = mutedColor,
            actions = hadithActions,
        )
    }

    val explanationText = remember(
        content.parsedExplanationParts,
        bodyStyle,
        linkColor
    ) {
        buildRichParagraphAnnotated(
            parts = content.parsedExplanationParts,
            style = bodyStyle,
            linkColor = linkColor,
            actions = hadithActions,
        )
    }

    val hintsText = remember(
        content.parsedHintsParts,
        bodyStyle,
        linkColor
    ) {
        content.parsedHintsParts.map { parts ->
            buildRichParagraphAnnotated(
                parts = parts,
                style = bodyStyle,
                linkColor = linkColor,
                actions = hadithActions,
            )
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 56.dp),
    ) {
        item(key = "header") {
            val gradeAccent = gradeCategoryForId(content.model.gradeId)?.accentColor(colorScheme.onSurfaceVariant)
                ?: colorScheme.onSurfaceVariant
            val gradeText = content.model.gradeLabel

            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colorScheme.surfaceContainer)
                        .bottomBorder(color = colorScheme.outlineVariant.alpha(0.55f))
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 20.dp,
                            bottom = 10.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = content.model.title,
                        style = typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )

                    if (content.model.attribution.isNotBlank() || gradeText.isNotBlank() || showFallbackBadge) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (content.model.attribution.isNotBlank()) {
                                Text(
                                    text = content.model.attribution,
                                    style = typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }

                            if (content.model.attribution.isNotBlank() && gradeText.isNotBlank()) {
                                Text(
                                    text = "•",
                                    style = typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant.alpha(0.6f),
                                )
                            }

                            if (gradeText.isNotBlank()) {
                                Text(
                                    text = gradeText,
                                    style = typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = gradeAccent.alpha(0.9f),
                                )
                            }

                            if (showFallbackBadge) {
                                LanguageBadgeChip(langCode = lang)
                            }
                        }
                    }

                    if (connectedHadiths.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            connectedHadiths.forEach { item ->
                                ConnectedHadithChip(
                                    item = item,
                                    onClick = {
                                        hadithActions.onQuickReferenceRequest(item.hadithId)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (hadithText.isNotEmpty()) {
            item(key = "hadith") {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    SelectionContainer {
                        Text(
                            text = hadithText,
                            color = colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = 16.dp,
                                    vertical = 20.dp
                                ),
                        )
                    }
                }
            }
        }

        if (explanationText.isNotEmpty()) {
            item(key = "explanation") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = 16.dp,
                            vertical = 8.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SectionLabel(stringResource(R.string.explore_section_explanation))

                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        SelectionContainer {
                            Text(
                                text = explanationText,
                                modifier = Modifier.fillMaxWidth(),
                                color = colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        if (hintsText.isNotEmpty()) {
            item(key = "benefits") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 28.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SectionLabel(stringResource(R.string.explore_section_benefits))

                    GroupedListContainer {
                        hintsText.forEachIndexed { index, hintText ->
                            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = 14.dp,
                                            vertical = 12.dp
                                        ),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Text(
                                        text = "${index + 1}.",
                                        style = bodyStyle.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.primary,
                                        ),
                                        modifier = Modifier.width(26.dp),
                                    )
                                    SelectionContainer(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = hintText,
                                            color = colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            if (index < hintsText.lastIndex) {
                                HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.4f))
                            }
                        }
                    }
                }
            }
        }

        if (relatedExplanations.isNotEmpty()) {
            item(key = "related") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 28.dp,
                            bottom = 8.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SectionLabel(stringResource(R.string.explore_section_related))

                    GroupedListContainer {
                        relatedExplanations.forEachIndexed { index, related ->
                            CompactRelatedRow(
                                item = related,
                                preferredLang = preferredLang,
                                onClick = { onOpenRelated(related.id) },
                            )
                            if (index < relatedExplanations.lastIndex) {
                                HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.4f))
                            }
                        }
                    }
                }
            }
        }

        item(key = "footer") {
            ReferencesAndSourceFooter(
                content = content,
                lang = lang,
                onOpenSource = onOpenSource,
                modifier = Modifier.padding(
                    horizontal = 16.dp,
                    vertical = 14.dp
                ),
            )
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    val ornamentTint = colorScheme.primary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.vector_1),
            contentDescription = null,
            modifier = Modifier.height(24.dp),
            colorFilter = ColorFilter.tint(ornamentTint),
        )

        Text(
            text = text,
            style = typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = ornamentTint,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .semantics { heading() },
        )

        Image(
            painter = painterResource(R.drawable.vector_1),
            contentDescription = null,
            modifier = Modifier
                .height(24.dp)
                .scale(
                    -1f,
                    1f
                ),
            colorFilter = ColorFilter.tint(ornamentTint),
        )
    }
}

@Composable
private fun GroupedListContainer(
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            colorScheme.outlineVariant.alpha(0.45f)
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun ConnectedHadithChip(
    item: ConnectedHadithUi,
    onClick: () -> Unit,
) {
    Surface(
        shape = shapes.small,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            colorScheme.outlineVariant.alpha(0.55f)
        ),
        onClick = onClick,
        modifier = Modifier.heightIn(min = 36.dp),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 7.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_book),
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = item.numberingLabel,
                style = typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactRelatedRow(
    item: ExplanationSummaryRow,
    preferredLang: String,
    onClick: () -> Unit,
) {
    val gradeAccent =
        gradeCategoryForId(item.gradeId)?.accentColor(colorScheme.onSurfaceVariant) ?: colorScheme.onSurfaceVariant
    val showFallback = item.lang != preferredLang

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(
                horizontal = 14.dp,
                vertical = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(item.lang)) {
                Text(
                    text = item.title,
                    style = typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (item.gradeLabel.isNotBlank() || showFallback) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.gradeLabel.isNotBlank()) {
                        Text(
                            text = item.gradeLabel,
                            style = typography.labelMedium,
                            color = gradeAccent.alpha(0.9f),
                        )
                    }
                    if (showFallback) {
                        Text(
                            text = item.lang.uppercase(),
                            style = typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant.alpha(0.65f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun ReferencesAndSourceFooter(
    content: ParsedDetailContent,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier,
    lang: String,
) {
    val referencesRaw = content.model.referencesRaw
    val sourceUrl = ExplanationsRepository.sourceUrl(
        content.model.id,
        lang
    )

    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "ref_chevron",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (referencesRaw.isNotBlank()) {
            GroupedListContainer {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { expanded = !expanded }
                        .padding(
                            horizontal = 14.dp,
                            vertical = 10.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.explore_section_references),
                        style = typography.labelLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_down),
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(rotation),
                    )
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(),
                    exit = shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.45f))
                        CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang("ar")) {
                            SelectionContainer {
                                Text(
                                    text = referencesRaw,
                                    style = typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(shapes.small)
                .clickable { onOpenSource(sourceUrl) }
                .padding(
                    horizontal = 6.dp,
                    vertical = 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Text(
                text = stringResource(R.string.explore_source_hadeethenc),
                style = typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
            )

            Icon(
                painter = painterResource(R.drawable.ic_open_external),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private fun buildHadithBlocksAnnotated(
    blocks: List<ParsedHadithBlock>,
    style: TextStyle,
    linkColor: Color,
    mutedColor: Color,
    actions: HadithActions,
): AnnotatedString = buildAnnotatedString {
    if (blocks.isEmpty()) return@buildAnnotatedString
    withStyle(style.toParagraphStyle()) {
        blocks.forEachIndexed { index, parsed ->
            val partText = buildHadithAnnotatedString(
                parts = parsed.parts,
                linkColor = linkColor,
                actions = actions,
            )
            when (parsed.block.type) {
                HadithBlockType.NARRATOR, HadithBlockType.SANAD -> {
                    withStyle(
                        style
                            .toSpanStyle()
                            .copy(color = mutedColor)
                    ) {
                        append(partText)
                    }
                    if (index < blocks.lastIndex) append("\n")
                }

                HadithBlockType.MATN -> {
                    withStyle(style.toSpanStyle()) {
                        append(partText)
                    }
                    if (index < blocks.lastIndex) append(" ")
                }

                else -> {
                    withStyle(style.toSpanStyle()) {
                        append(partText)
                    }
                    if (index < blocks.lastIndex) append("\n")
                }
            }
        }
    }
}

private fun buildRichParagraphAnnotated(
    parts: List<HadithRichTextPart>,
    style: TextStyle,
    linkColor: Color,
    actions: HadithActions,
): AnnotatedString {
    if (parts.isEmpty()) return AnnotatedString("")
    return buildAnnotatedString {
        withStyle(style.toParagraphStyle()) {
            withStyle(style.toSpanStyle()) {
                append(
                    buildHadithAnnotatedString(
                        parts = parts,
                        linkColor = linkColor,
                        actions = actions,
                    ),
                )
            }
        }
    }
}
