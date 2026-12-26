package com.alfaazplus.sunnah.ui.screens.onboarding

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.app.LocalAppLocale
import com.alfaazplus.sunnah.ui.utils.app.normalizedLanguageCode
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val onboardingPages = listOf(
    R.string.app_langauge to R.string.onboardDescLanguage,
    R.string.app_theme to R.string.onboardDescTheme,
    R.string.selectTranslation to R.string.onboardDescTranslation,
)

@Composable
fun OnboardingScreen(
    onComplete: (pendingTranslation: String?) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    val items = onboardingPages
    val pageCount = items.size

    var savedPage by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(
        initialPage = savedPage,
        initialPageOffsetFraction = 0f,
        pageCount = { pageCount },
    )

    val appLangCode = LocalAppLocale.current.platformLocale.language.normalizedLanguageCode()
    val matchedTranslation = remember(appLangCode) {
        TranslationUtils
            .getAvailableTranslations()
            .firstOrNull { !it.isComingSoon && it.id.normalizedLanguageCode() == appLangCode }
    }
    val autoTranslationId = matchedTranslation?.id ?: TranslationUtils.DEFAULT_TRANSLATION.langCode
    val autoTranslationLabel = matchedTranslation?.label ?: TranslationUtils.DEFAULT_TRANSLATION.label
    val autoNeedsDownload = !TranslationUtils.isBuiltInTranslation(autoTranslationId)

    var followAppLanguage by rememberSaveable { mutableStateOf(true) }
    var selectedTranslation by rememberSaveable { mutableStateOf(autoTranslationId) }

    LaunchedEffect(autoTranslationId, followAppLanguage) {
        if (followAppLanguage) {
            selectedTranslation = autoTranslationId
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collectLatest { savedPage = it }
    }

    BackHandler {
        if (pagerState.currentPage > 0) {
            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
        } else {
            activity?.finish()
        }
    }

    val lastPage = pageCount - 1

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colorScheme.background,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            val page = pagerState.currentPage

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_step_progress, page + 1, pageCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )

                    TextButton(
                        onClick = { onComplete(null) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.skip),
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 18.dp)
                        .clearAndSetSemantics {},
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(pageCount) { index ->
                        val segmentColor by animateColorAsState(
                            targetValue = if (index <= page) {
                                colorScheme.primary
                            } else {
                                colorScheme.outlineVariant.alpha(0.45f)
                            },
                            animationSpec = tween(220),
                            label = "stepSegment",
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(segmentColor),
                        )
                    }
                }

                AnimatedContent(
                    targetState = page,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
                    label = "onboardingTitle",
                ) { p ->
                    val item = items[p]

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(item.first),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = stringResource(item.second),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = false,
                    verticalAlignment = Alignment.Top,
                ) { pageIndex ->
                    when (pageIndex) {
                        0 -> OnboardingLanguagePage()
                        1 -> OnboardingThemePage()
                        2 -> OnboardingTranslationsPage(
                            followAppLanguage = followAppLanguage,
                            autoTranslationLabel = autoTranslationLabel,
                            autoNeedsDownload = autoNeedsDownload,
                            selectedId = selectedTranslation,
                            onFollowAppLanguageSelected = {
                                followAppLanguage = true
                                selectedTranslation = autoTranslationId
                            },
                            onSelected = {
                                followAppLanguage = false
                                selectedTranslation = it
                            },
                        )
                    }
                }
            }

            HorizontalDivider(
                color = colorScheme.outlineVariant.alpha(0.35f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colorScheme.background)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(contentAlignment = Alignment.CenterStart) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = page > 0,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(140)),
                    ) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(page - 1)
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = colorScheme.onSurfaceVariant,
                            ),
                            contentPadding = PaddingValues(start = 8.dp, end = 14.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_left),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )

                            Spacer(modifier = Modifier.width(2.dp))

                            Text(
                                text = stringResource(R.string.back),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (page == lastPage) {
                            val effectiveTranslation = if (followAppLanguage) {
                                autoTranslationId
                            } else {
                                selectedTranslation
                            }

                            scope.launch {
                                ReaderPreferences.setFollowAppLanguage(followAppLanguage)
                                onComplete(effectiveTranslation)
                            }
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(page + 1)
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .widthIn(min = 132.dp),
                ) {
                    Text(
                        text = if (page == lastPage) {
                            stringResource(R.string.getStarted)
                        } else {
                            stringResource(R.string.next)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
