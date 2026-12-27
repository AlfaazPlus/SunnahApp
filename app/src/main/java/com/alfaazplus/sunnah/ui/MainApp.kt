package com.alfaazplus.sunnah.ui

import android.content.Intent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.alfaazplus.sunnah.ui.components.search.SearchResultTab
import com.alfaazplus.sunnah.ui.navigation.AppNavigator
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.navigation.LocalNavigator
import com.alfaazplus.sunnah.ui.screens.AboutScreen
import com.alfaazplus.sunnah.ui.screens.BookmarksScreen
import com.alfaazplus.sunnah.ui.screens.BooksIndexScreen
import com.alfaazplus.sunnah.ui.screens.CollectionsScreen
import com.alfaazplus.sunnah.ui.screens.ExplanationDetailScreen
import com.alfaazplus.sunnah.ui.screens.ExploreCategoryScreen
import com.alfaazplus.sunnah.ui.screens.ReaderScreen
import com.alfaazplus.sunnah.ui.screens.ReadingHistoryScreen
import com.alfaazplus.sunnah.ui.screens.ReferenceScreen
import com.alfaazplus.sunnah.ui.screens.RelatedHadithsScreen
import com.alfaazplus.sunnah.ui.screens.ScholarInfoScreen
import com.alfaazplus.sunnah.ui.screens.SingleUserCollectionScreen
import com.alfaazplus.sunnah.ui.screens.main.MainScreen
import com.alfaazplus.sunnah.ui.screens.main.SearchScreen
import com.alfaazplus.sunnah.ui.screens.settings.AdvancedSettingsScreen
import com.alfaazplus.sunnah.ui.screens.settings.AppLogsScreen
import com.alfaazplus.sunnah.ui.screens.settings.BackupScreen
import com.alfaazplus.sunnah.ui.screens.settings.SettingsLanguageScreen
import com.alfaazplus.sunnah.ui.screens.settings.SettingsScreen
import com.alfaazplus.sunnah.ui.screens.settings.SettingsThemeScreen
import com.alfaazplus.sunnah.ui.screens.settings.SettingsTranslationsScreen
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import kotlinx.coroutines.flow.StateFlow

val enterTransition = slideInHorizontally(
    initialOffsetX = { fullWidth -> fullWidth },
    animationSpec = tween(durationMillis = 100),
)

val exitTransition = slideOutHorizontally(
    targetOffsetX = { fullWidth -> -fullWidth },
    animationSpec = tween(durationMillis = 100),
)

val popEnterTransition = slideInHorizontally(
    initialOffsetX = { fullWidth -> -fullWidth },
    animationSpec = tween(durationMillis = 100),
)

val popExitTransition = slideOutHorizontally(
    targetOffsetX = { fullWidth -> fullWidth },
    animationSpec = tween(durationMillis = 100),
)

val forwardTransitionSpec: ContentTransform
    get() = enterTransition togetherWith exitTransition

val popTransitionSpec: ContentTransform
    get() = popEnterTransition togetherWith popExitTransition

@Composable
fun MainApp(intentFlow: StateFlow<Intent?>) {
    val backStack = rememberNavBackStack(AppRoute.Main)
    val navigator = remember(backStack) { AppNavigator(backStack) }
    val intentState = intentFlow.collectAsState(initial = null)

    LaunchedEffect(intentState.value) {
        val intent = intentState.value ?: return@LaunchedEffect
        val destination = intent.getStringExtra(Keys.NAV_DESTINATION)

        if (destination != null) {
            intent.removeExtra(Keys.NAV_DESTINATION)
            AppRoute.fromDeepLink(destination)?.let { route ->
                navigator.navigate(route)
            }
        }
    }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            NavDisplay(
                backStack = backStack,
                onBack = { navigator.popBack() },
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                transitionSpec = { forwardTransitionSpec },
                popTransitionSpec = { popTransitionSpec },
                predictivePopTransitionSpec = { _ -> popTransitionSpec },
                entryProvider = entryProvider {
                    entry<AppRoute.Main> {
                        MainScreen()
                    }
                    entry<AppRoute.Search> { route ->
                        SearchScreen(
                            initialQuery = route.initialQuery,
                            initialTab = SearchResultTab.fromType(route.initialTab),
                        )
                    }
                    entry<AppRoute.Settings> { route ->
                        SettingsScreen(route.showReaderSettingsOnly)
                    }
                    entry<AppRoute.SettingsTheme> {
                        SettingsThemeScreen()
                    }
                    entry<AppRoute.SettingsAdvanced> {
                        AdvancedSettingsScreen()
                    }
                    entry<AppRoute.Backup> {
                        BackupScreen()
                    }
                    entry<AppRoute.SettingsLanguage> {
                        SettingsLanguageScreen()
                    }
                    entry<AppRoute.SettingsTranslations> {
                        SettingsTranslationsScreen()
                    }
                    entry<AppRoute.AppLogs> {
                        AppLogsScreen()
                    }
                    entry<AppRoute.BooksIndex> { route ->
                        BooksIndexScreen(collectionId = route.collectionId)
                    }
                    entry<AppRoute.Reader> { route ->
                        ReaderScreen(
                            bookId = route.bookId.toString(),
                            hadithId = route.hadithId?.toString(),
                        )
                    }
                    entry<AppRoute.ScholarInfo> { route ->
                        ScholarInfoScreen(scholarId = route.scholarId)
                    }
                    entry<AppRoute.ReadingHistory> {
                        ReadingHistoryScreen()
                    }
                    entry<AppRoute.Bookmarks> {
                        BookmarksScreen()
                    }
                    entry<AppRoute.Collections> {
                        CollectionsScreen()
                    }
                    entry<AppRoute.SingleCollection> { route ->
                        SingleUserCollectionScreen(
                            userCollectionId = route.userCollectionId,
                        )
                    }
                    entry<AppRoute.RelatedHadiths> { route ->
                        RelatedHadithsScreen(
                            hadithId = route.hadithId.toString(),
                        )
                    }
                    entry<AppRoute.Reference> { route ->
                        ReferenceScreen(
                            refKey = route.refKey,
                        )
                    }
                    entry<AppRoute.ExploreCategory> { route ->
                        ExploreCategoryScreen(
                            categoryId = route.categoryId,
                            filterMode = route.filterMode,
                        )
                    }
                    entry<AppRoute.ExplanationDetail> { route ->
                        ExplanationDetailScreen(
                            explanationId = route.explanationId,
                        )
                    }
                    entry<AppRoute.AboutUs> {
                        AboutScreen()
                    }
                },
            )
        }
    }
}
