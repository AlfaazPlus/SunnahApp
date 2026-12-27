package com.alfaazplus.sunnah.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.ui.components.reader.LocalHadithActions
import com.alfaazplus.sunnah.ui.components.reader.LocalReader
import com.alfaazplus.sunnah.ui.components.reader.ReaderAppBar
import com.alfaazplus.sunnah.ui.components.reader.ReaderLayout
import com.alfaazplus.sunnah.ui.components.reader.ReaderNavigator
import com.alfaazplus.sunnah.ui.components.reader.ReaderProvider
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.text.ComposeUiConfig
import com.alfaazplus.sunnah.ui.viewModels.ReaderViewModel

class ReaderScaffoldController {
    var bottomBar by mutableStateOf<(@Composable () -> Unit)?>(null)
}

val LocalReaderScaffoldController = compositionLocalOf<ReaderScaffoldController> {
    error("LocalReaderBottomBarController not provided")
}

@Composable
fun ReaderScreen(
    bookId: String,
    hadithId: String? = null,
    readerVm: ReaderViewModel = hiltViewModel(),
) {
    Logger.d(bookId)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors by rememberUpdatedState(colorScheme)
    val shouldKeepScreenOn = ReaderPreferences.observeKeepScreenOn()

    val showTwoPane = currentWindowAdaptiveInfoV2().windowSizeClass.isAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
        WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND,
    )

    LaunchedEffect(bookId, hadithId) {
        val parsedBookId = bookId.toIntOrNull() ?: return@LaunchedEffect
        val parsedHadithId = hadithId?.toIntOrNull()

        if (readerVm.activeBookId.value == null) {
            readerVm.initReader(parsedBookId, parsedHadithId)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                readerVm.saveReadHistory()
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    ReaderProvider {
        val scaffoldController = remember { ReaderScaffoldController() }

        CompositionLocalProvider(
            LocalReaderScaffoldController provides scaffoldController
        ) {
            val reader = LocalReader.current
            val hadithActions = LocalHadithActions.current
            val density = LocalDensity.current

            LaunchedEffect(lifecycleOwner, colors) {
                lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    readerVm.observeChanges(
                        uiConfig = ComposeUiConfig(
                            context = context,
                            colors = colors,
                        ),
                        hadithActions,
                    )
                }
            }

            val readerTopBarState = rememberTopAppBarState()

            LaunchedEffect(bookId) {
                readerTopBarState.heightOffset = 0f
            }

            val headerScrollConnection = remember(readerTopBarState) {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (consumed.y != 0f) {
                            readerTopBarState.heightOffset = (readerTopBarState.heightOffset + consumed.y).coerceIn(
                                    readerTopBarState.heightOffsetLimit, 0f
                                )
                        }

                        return Offset.Zero
                    }
                }
            }
            val statusBarTopPadding = WindowInsets.statusBars
                .asPaddingValues()
                .calculateTopPadding()
            var collapsingBarHeightPx by remember { mutableIntStateOf(0) }
            val topBarHeight = statusBarTopPadding + with(density) { collapsingBarHeightPx.toDp() }

            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (shouldKeepScreenOn) Modifier.keepScreenOn() else Modifier)
                        .nestedScroll(headerScrollConnection),
                    containerColor = reader.containerColor,
                    contentColor = reader.contentColor,
                    bottomBar = {
                        scaffoldController.bottomBar?.invoke()
                    },
                ) { padding ->
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = padding.calculateBottomPadding())

                    Box(modifier = contentModifier) {
                        if (collapsingBarHeightPx > 0) {
                            if (showTwoPane) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    ReaderWideSidebar(
                                        readerVm = readerVm,
                                        modifier = Modifier.padding(top = topBarHeight),
                                    )

                                    VerticalDivider(
                                        modifier = Modifier.padding(top = topBarHeight),
                                        color = colors.outlineVariant.alpha(0.6f),
                                    )

                                    ReaderLayout(
                                        readerVm = readerVm,
                                        topContentPadding = topBarHeight,
                                    )
                                }
                            } else {
                                ReaderLayout(
                                    readerVm = readerVm,
                                    topContentPadding = topBarHeight,
                                )
                            }
                        }

                        // Clip only below the pinned status bar so the header glides behind it
                        // without exposing scrolled text under the status bar icons.
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .clipToBounds(),
                        ) {
                            ReaderAppBar(
                                readerVm = readerVm,
                                isWideScreen = showTwoPane,
                                modifier = Modifier
                                    .onSizeChanged { size ->
                                        val newHeight = size.height

                                        if (collapsingBarHeightPx != newHeight) {
                                            collapsingBarHeightPx = newHeight
                                        }

                                        val limit = -newHeight.toFloat()

                                        if (readerTopBarState.heightOffsetLimit != limit) {
                                            readerTopBarState.heightOffsetLimit = limit
                                        }
                                    }
                                    .graphicsLayer {
                                        val offset = readerTopBarState.heightOffset
                                        val limit = readerTopBarState.heightOffsetLimit
                                        translationY = offset.coerceIn(limit, 0f)
                                    },
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .windowInsetsTopHeight(WindowInsets.statusBars)
                                .background(colors.surfaceContainer),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderWideSidebar(
    readerVm: ReaderViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(360.dp)
            .background(colorScheme.surfaceContainerLow),
    ) {
        ReaderNavigator(
            readerVm = readerVm,
            isInModal = false,
            onClose = {},
        )
    }
}
