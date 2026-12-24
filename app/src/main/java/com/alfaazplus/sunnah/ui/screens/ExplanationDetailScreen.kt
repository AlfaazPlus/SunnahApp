package com.alfaazplus.sunnah.ui.screens

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.Logger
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
import com.alfaazplus.sunnah.ui.components.hadith.HadithQuickLinkChip
import com.alfaazplus.sunnah.ui.components.reader.ActionsProvider
import com.alfaazplus.sunnah.ui.components.reader.HadithActions
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.components.reader.dialogs.accentColor
import com.alfaazplus.sunnah.ui.safeNavigate
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.app.LocalAppLocale
import com.alfaazplus.sunnah.ui.utils.browseLink
import com.alfaazplus.sunnah.ui.utils.extension.bottomBorder
import com.alfaazplus.sunnah.ui.utils.keys.Routes
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.text.HadithRichTextColors
import com.alfaazplus.sunnah.ui.utils.text.HadithRichTextPart
import com.alfaazplus.sunnah.ui.utils.text.buildHadithAnnotatedString
import com.alfaazplus.sunnah.ui.utils.text.textStyle
import com.alfaazplus.sunnah.ui.utils.text.textStyleForLang
import com.alfaazplus.sunnah.ui.utils.text.toHadithRichTextColors
import com.alfaazplus.sunnah.ui.viewModels.ConnectedHadithUi
import com.alfaazplus.sunnah.ui.viewModels.ExplanationDetailViewModel
import com.alfaazplus.sunnah.ui.viewModels.ParsedDetailContent
import com.alfaazplus.sunnah.ui.viewModels.ParsedHadithBlock
import kotlinx.coroutines.launch
import java.util.Locale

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplanationDetailContent(
    explanationId: Int,
    viewModel: ExplanationDetailViewModel,
) {
    Logger.d(explanationId)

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
        primary, arabic
    ) {
        buildList {
            if (primary != null) add(primary)
            if (arabic != null) add(arabic)
        }
    }
    val hasTwoTabs = pages.size == 2
    val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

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
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colorScheme.surface,
        topBar = {
            AppBar(
                title = stringResource(R.string.explanation),
                shadowElevation = 0.dp,
                scrollBehavior = scrollBehavior,
                actions = {
                    if (shareText != null) {
                        val shareLabel = stringResource(R.string.explore_share_explanation)

                        SimpleTooltip(text = shareLabel) {
                            IconButton(onClick = {
                                sharePlainText(
                                    context, shareText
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
                                navController.safeNavigate(Routes.SETTINGS.arg(false))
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
        val onOpenRelated: (Int) -> Unit = { id ->
            navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(id)) {
                launchSingleTop = false
                restoreState = false
            }
        }

        val onOpenAdjacent: (Int) -> Unit = { id ->
            navController.popBackStack()
            navController.safeNavigate(Routes.EXPLANATION_DETAIL.arg(id)) {
                launchSingleTop = false
                restoreState = false
            }
        }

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
                    PrimaryTabRow(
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
                                resolveLanguageDisplayName(
                                    langCode = page.model.lang,
                                    displayLocale = LocalAppLocale.current.platformLocale,
                                )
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
                            showFallbackBadge = pageIndex == 0 && page.model.lang != state.preferredLang,
                            connectedHadiths = page.connectedHadiths,
                            relatedExplanations = if (page.model.lang == "ar") {
                                state.arabicRelatedExplanations
                            } else {
                                state.relatedExplanations
                            },
                            previousExplanationId = state.previousExplanationId,
                            nextExplanationId = state.nextExplanationId,
                            arabicSizePercent = arabicSizePercent,
                            translationSizePercent = translationSizePercent,
                            isSerif = isSerif,
                            isJustify = isJustify,
                            hadithActions = hadithActions,
                            onOpenRelated = onOpenRelated,
                            onOpenAdjacent = onOpenAdjacent,
                            onOpenSource = { url ->
                                browseLink(
                                    context, url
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
                        showFallbackBadge = primary.model.lang != state.preferredLang,
                        connectedHadiths = primary.connectedHadiths,
                        relatedExplanations = state.relatedExplanations,
                        previousExplanationId = state.previousExplanationId,
                        nextExplanationId = state.nextExplanationId,
                        arabicSizePercent = arabicSizePercent,
                        translationSizePercent = translationSizePercent,
                        isSerif = isSerif,
                        isJustify = isJustify,
                        hadithActions = hadithActions,
                        onOpenRelated = onOpenRelated,
                        onOpenAdjacent = onOpenAdjacent,
                        onOpenSource = { url ->
                            browseLink(
                                context, url
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplanationDetailPage(
    content: ParsedDetailContent,
    showFallbackBadge: Boolean,
    connectedHadiths: List<ConnectedHadithUi>,
    relatedExplanations: List<ExplanationSummaryRow>,
    previousExplanationId: Int?,
    nextExplanationId: Int?,
    arabicSizePercent: Int,
    translationSizePercent: Int,
    isSerif: Boolean,
    isJustify: Boolean,
    hadithActions: HadithActions,
    onOpenRelated: (Int) -> Unit,
    onOpenAdjacent: (Int) -> Unit,
    onOpenSource: (String) -> Unit,
) {
    val lang = content.model.lang
    val showTashkeel = ReaderPreferences.observeShowTashkeel()
    val stripArabicTashkeel = lang == "ar" && !showTashkeel
    val direction = layoutDirectionForLang(lang)
    val context = LocalContext.current
    val resources = LocalResources.current

    val localizedResources = remember(
        lang, resources
    ) {
        if (lang == "ar") {
            val config = Configuration(resources.configuration).apply {
                setLocale(Locale.forLanguageTag("ar"))
            }
            context.createConfigurationContext(config).resources
        } else {
            null
        }
    }

    val explanationLabel = localizedResources?.getString(R.string.explore_section_explanation) ?: stringResource(
        R.string.explore_section_explanation
    )
    val benefitsLabel = localizedResources?.getString(R.string.explore_section_benefits) ?: stringResource(
        R.string.explore_section_benefits
    )
    val relatedLabel = localizedResources?.getString(R.string.explore_section_related) ?: stringResource(
        R.string.explore_section_related
    )
    val referencesLabel = localizedResources?.getString(R.string.explore_section_references) ?: stringResource(
        R.string.explore_section_references
    )
    val previousLabel = localizedResources?.getString(R.string.previous) ?: stringResource(
        R.string.previous
    )
    val nextLabel = localizedResources?.getString(R.string.next) ?: stringResource(
        R.string.next
    )
    // Reading fontRevision once here updates the page if a remote font pack finishes installing.
    val fontRevision = LanguageFontRegistry.fontRevision
    val headerTitleFont = remember(
        lang, fontRevision
    ) { LanguageFontRegistry.titleFont(lang) }
    val scheme = colorScheme
    val richTextColors = remember(scheme) { scheme.toHadithRichTextColors() }
    val listState = rememberLazyListState()

    val bodyStyle = remember(
        lang, arabicSizePercent, translationSizePercent, isSerif, isJustify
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
        richTextColors,
        stripArabicTashkeel,
    ) {
        buildHadithBlocksAnnotated(
            blocks = content.parsedBlocks,
            style = bodyStyle,
            colors = richTextColors,
            actions = hadithActions,
            stripTashkeel = stripArabicTashkeel,
        )
    }

    val explanationText = remember(
        content.parsedExplanationParts,
        bodyStyle,
        richTextColors,
        stripArabicTashkeel,
    ) {
        buildRichParagraphAnnotated(
            parts = content.parsedExplanationParts,
            style = bodyStyle,
            colors = richTextColors,
            actions = hadithActions,
            stripTashkeel = stripArabicTashkeel,
        )
    }

    val hintsText = remember(
        content.parsedHintsParts,
        bodyStyle,
        richTextColors,
        stripArabicTashkeel,
    ) {
        content.parsedHintsParts.map { parts ->
            buildRichParagraphAnnotated(
                parts = parts,
                style = bodyStyle,
                colors = richTextColors,
                actions = hadithActions,
                stripTashkeel = stripArabicTashkeel,
            )
        }
    }

    val hintNumberStyle = remember(bodyStyle, scheme.primary) {
        val numberFontSize = if (bodyStyle.fontSize.isSpecified) {
            bodyStyle.fontSize * 0.8f
        } else {
            13.sp
        }

        TextStyle(
            color = scheme.primary,
            fontFamily = bodyStyle.fontFamily,
            fontSize = numberFontSize,
            lineHeight = numberFontSize,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            fontFeatureSettings = "tnum",
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            bottom = 64.dp, start = 16.dp, end = 16.dp
        ),
    ) {
        item(key = "header") {
            val gradeAccent = gradeCategoryForId(content.model.gradeId)?.accentColor(
                colorScheme.onSurfaceVariant
            ) ?: colorScheme.onSurfaceVariant
            val gradeText = content.model.gradeLabel

            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bottomBorder(color = colorScheme.outlineVariant.alpha(0.55f))
                        .padding(
                            top = 20.dp,
                            bottom = 10.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SelectionContainer {
                        val baseTitleSize = typography.titleLarge.fontSize
                        val headerTitleStyle = remember(
                            lang,
                            baseTitleSize,
                            headerTitleFont,
                        ) {
                            val base = textStyle(
                                langCode = lang,
                                fontSize = baseTitleSize,
                                fontWeight = FontWeight.SemiBold,
                            )

                            if (headerTitleFont != null) base.copy(fontFamily = headerTitleFont) else base
                        }

                        val headerTitle = remember(content.model.title, stripArabicTashkeel) {
                            if (stripArabicTashkeel) {
                                StringUtils.stripArabicTashkeel(content.model.title)
                            } else {
                                content.model.title
                            }
                        }

                        Text(
                            text = headerTitle,
                            style = headerTitleStyle,
                            color = colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                    }

                    val attribution = content.model.attribution
                    if (attribution.isNotBlank() || gradeText.isNotBlank() || showFallbackBadge) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (attribution.isNotBlank() || gradeText.isNotBlank()) {
                                val metaText = remember(
                                    attribution,
                                    gradeText,
                                    gradeAccent,
                                    scheme.onSurfaceVariant,
                                ) {
                                    buildAnnotatedString {
                                        if (attribution.isNotBlank()) {
                                            withStyle(SpanStyle(color = scheme.onSurfaceVariant.alpha(0.75f))) {
                                                append(attribution)
                                            }
                                        }

                                        if (attribution.isNotBlank() && gradeText.isNotBlank()) {
                                            withStyle(SpanStyle(color = scheme.onSurfaceVariant.alpha(0.6f))) {
                                                append(" • ")
                                            }
                                        }

                                        if (gradeText.isNotBlank()) {
                                            withStyle(SpanStyle(color = gradeAccent.alpha(0.9f))) {
                                                append(gradeText)
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = metaText,
                                    style = typography.bodyMedium,
                                )
                            }

                            if (showFallbackBadge) {
                                LanguageBadgeChip(langCode = lang)
                            }
                        }
                    }

                    if (connectedHadiths.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            connectedHadiths.forEach { item ->
                                HadithQuickLinkChip(
                                    numberingLabel = item.numberingLabel,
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

        if (hadithText.isNotEmpty() || explanationText.isNotEmpty() || hintsText.isNotEmpty()) {
            item(key = "content") {
                SelectionContainer {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (hadithText.isNotEmpty()) {
                            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                                Text(
                                    text = hadithText,
                                    color = colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 28.dp),
                                )
                            }
                        }

                        if (explanationText.isNotEmpty()) {
                            SectionLabel(
                                text = explanationLabel,
                                lang = lang,
                                modifier = Modifier.padding(top = 28.dp, bottom = 16.dp),
                            )

                            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                                Text(
                                    text = explanationText,
                                    modifier = Modifier.fillMaxWidth(),
                                    color = colorScheme.onSurface,
                                )
                            }
                        }

                        if (hintsText.isNotEmpty()) {
                            SectionLabel(
                                text = benefitsLabel,
                                lang = lang,
                                modifier = Modifier.padding(top = 28.dp, bottom = 16.dp),
                            )

                            val badgeBackground = colorScheme.primary.alpha(0.10f)
                            val badgeBorder = colorScheme.primary.alpha(0.20f)
                            val badgeShape = shapes.small

                            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    hintsText.forEachIndexed { index, hintText ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .defaultMinSize(
                                                        minWidth = 26.dp,
                                                        minHeight = 26.dp,
                                                    )
                                                    .background(
                                                        color = badgeBackground,
                                                        shape = badgeShape,
                                                    )
                                                    .border(
                                                        width = 1.dp,
                                                        color = badgeBorder,
                                                        shape = badgeShape,
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = StringUtils.formatNumbering(
                                                        "${index + 1}", lang
                                                    ),
                                                    style = hintNumberStyle,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }

                                            Text(
                                                text = hintText,
                                                color = colorScheme.onSurface,
                                                modifier = Modifier.weight(1f),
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



        if (previousExplanationId != null || nextExplanationId != null) {
            item(key = "navigation") {
                NavigationFooter(
                    modifier = Modifier.padding(
                        top = 28.dp,
                    ),
                    previousId = previousExplanationId,
                    nextId = nextExplanationId,
                    previousLabel = previousLabel,
                    nextLabel = nextLabel,
                    lang = lang,
                    onOpenAdjacent = onOpenAdjacent,
                )
            }
        }

        if (relatedExplanations.isNotEmpty()) {
            item(key = "related") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = 28.dp,
                        ),
                ) {
                    SectionLabel(
                        text = relatedLabel,
                        lang = lang,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )

                    relatedExplanations.forEachIndexed { index, related ->
                        CompactRelatedRow(
                            item = related,
                            sizePercent = if (related.lang == "ar") arabicSizePercent else translationSizePercent,
                            isSerif = isSerif,
                            onClick = { onOpenRelated(related.id) },
                        )

                        if (index < relatedExplanations.lastIndex) {
                            HorizontalDivider(color = colorScheme.outlineVariant.alpha(0.4f))
                        }
                    }
                }
            }
        }

        item(key = "footer") {
            ReferencesAndSourceFooter(
                content = content,
                lang = lang,
                referencesLabel = referencesLabel,
                onOpenSource = onOpenSource,
                modifier = Modifier.padding(
                    top = 28.dp,
                ),
            )
        }
    }
}

@Composable
private fun SectionLabel(
    modifier: Modifier = Modifier,
    text: String,
    lang: String = LocalAppLocale.current.platformLocale.language,
) {
    val fontRevision = LanguageFontRegistry.fontRevision
    val titleFont = remember(
        lang, fontRevision
    ) { LanguageFontRegistry.titleFont(lang) }

    val labelStyle = typography.titleLarge

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = colorScheme.outlineVariant,
        )

        Text(
            text = text,
            color = colorScheme.onSurface.alpha(0.75f),
            style = if (titleFont != null) labelStyle.copy(fontFamily = titleFont) else labelStyle,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .semantics { heading() },
        )

        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun CompactRelatedRow(
    item: ExplanationSummaryRow,
    sizePercent: Int,
    isSerif: Boolean,
    onClick: () -> Unit,
) {
    val fontRevision = LanguageFontRegistry.fontRevision
    val titleStyle = remember(
        item.lang,
        sizePercent,
        isSerif,
        fontRevision,
    ) {
        val base = textStyleForLang(
            langCode = item.lang,
            sizePercent = sizePercent,
            isSerifFontStyle = isSerif,
        )

        val customFont = LanguageFontRegistry.titleFont(item.lang)
        if (customFont != null) base.copy(fontFamily = customFont) else base
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(
                horizontal = 14.dp, vertical = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(item.lang)) {
            Text(
                modifier = Modifier.weight(1f),
                text = item.title,
                style = titleStyle,
                color = colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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
    referencesLabel: String,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier,
    lang: String,
) {
    val referencesRaw = content.model.referencesRaw
    val sourceUrl = ExplanationsRepository.sourceUrl(
        content.model.id, lang
    )

    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "ref_chevron",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (referencesRaw.isNotBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = shapes.medium,
                color = colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp, colorScheme.outlineVariant.alpha(0.45f)
                ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(lang)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expanded = !expanded }
                                .padding(
                                    horizontal = 16.dp, vertical = 12.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = referencesLabel,
                                style = typography.titleSmall,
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
        }

        Row(
            modifier = Modifier
                .clip(shapes.small)
                .clickable { onOpenSource(sourceUrl) }
                .padding(
                    horizontal = 12.dp, vertical = 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                6.dp, Alignment.CenterHorizontally
            ),
        ) {
            Text(
                text = stringResource(R.string.explore_source_hadeethenc),
                style = typography.labelSmall,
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

@Composable
private fun NavigationFooter(
    modifier: Modifier = Modifier,
    previousId: Int?,
    nextId: Int?,
    previousLabel: String,
    nextLabel: String,
    lang: String,
    onOpenAdjacent: (Int) -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirectionForLang(lang)) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (previousId != null) {
                AdjacentNavButton(
                    label = previousLabel,
                    iconRes = R.drawable.ic_chevron_left,
                    iconFirst = true,
                    onClick = { onOpenAdjacent(previousId) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(modifier = Modifier.weight(1f))
            }

            if (nextId != null) {
                AdjacentNavButton(
                    label = nextLabel,
                    iconRes = R.drawable.ic_chevron_right,
                    iconFirst = false,
                    onClick = { onOpenAdjacent(nextId) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AdjacentNavButton(
    label: String,
    iconRes: Int,
    iconFirst: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = colorScheme.outlineVariant.alpha(0.45f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (iconFirst) {
                Arrangement.spacedBy(8.dp, Alignment.Start)
            } else {
                Arrangement.spacedBy(8.dp, Alignment.End)
            },
        ) {
            if (iconFirst) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            Text(
                text = label,
                style = typography.labelLarge,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!iconFirst) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun buildHadithBlocksAnnotated(
    blocks: List<ParsedHadithBlock>,
    style: TextStyle,
    colors: HadithRichTextColors,
    actions: HadithActions,
    stripTashkeel: Boolean,
): AnnotatedString = buildAnnotatedString {
    if (blocks.isEmpty()) return@buildAnnotatedString

    withStyle(style.toParagraphStyle()) {
        blocks.forEachIndexed { index, parsed ->
            val partText = buildHadithAnnotatedString(
                parts = parsed.parts,
                colors = colors,
                actions = actions,
                stripTashkeel = stripTashkeel,
            )

            when (parsed.block.type) {
                HadithBlockType.NARRATOR, HadithBlockType.SANAD -> {
                    withStyle(
                        style
                            .toSpanStyle()
                            .copy(color = colors.muted)
                    ) {
                        append(partText)
                    }

                    if (index < blocks.lastIndex) append("\n\n")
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
    colors: HadithRichTextColors,
    actions: HadithActions,
    stripTashkeel: Boolean,
): AnnotatedString {
    if (parts.isEmpty()) return AnnotatedString("")
    return buildAnnotatedString {
        withStyle(style.toParagraphStyle()) {
            withStyle(style.toSpanStyle()) {
                append(
                    buildHadithAnnotatedString(
                        parts = parts,
                        colors = colors,
                        actions = actions,
                        stripTashkeel = stripTashkeel,
                    ),
                )
            }
        }
    }
}
