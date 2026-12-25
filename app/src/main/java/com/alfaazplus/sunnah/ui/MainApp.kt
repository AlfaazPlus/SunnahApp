package com.alfaazplus.sunnah.ui

import android.content.Intent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDeepLink
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.alfaazplus.sunnah.ui.components.search.SearchResultTab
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
import com.alfaazplus.sunnah.ui.screens.settings.SettingsLanguageScreen
import com.alfaazplus.sunnah.ui.screens.settings.SettingsScreen
import com.alfaazplus.sunnah.ui.screens.settings.SettingsThemeScreen
import com.alfaazplus.sunnah.ui.screens.settings.SettingsTranslationsScreen
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.utils.keys.Routes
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

val predictivePopEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition =
    { _ -> popEnterTransition }

val predictivePopExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition =
    { _ -> popExitTransition }

fun NavController.safeNavigate(
    route: String,
    builder: NavOptionsBuilder.() -> Unit = {},
) {
    val currentState = currentBackStackEntry?.lifecycle?.currentState
    if (currentState != null && currentState != Lifecycle.State.RESUMED) {
        return
    }

    navigate(route) {
        launchSingleTop = true
        restoreState = true

        builder()
    }
}

private fun NavGraphBuilder.route(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    deepLinks: List<NavDeepLink> = emptyList(),
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable(
        route = route, arguments = arguments, deepLinks = deepLinks, enterTransition = { enterTransition },
               exitTransition = { exitTransition }, popEnterTransition = { popEnterTransition },
               popExitTransition = { popExitTransition }, content = content
    )
}

@Composable
fun MainApp(intentFlow: StateFlow<Intent?>) {
    val navController = rememberNavController()
    val intentState = intentFlow.collectAsState(initial = null)

    LaunchedEffect(intentState.value) {
        val intent = intentState.value ?: return@LaunchedEffect
        val startDestination = intent.getStringExtra(Keys.NAV_DESTINATION)

        if (startDestination != null) {
            intent.removeExtra(Keys.NAV_DESTINATION)
            navController.navigate(startDestination) {
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    CompositionLocalProvider(LocalNavHostController provides navController) {
        Surface(
            modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.MAIN,
//                startDestination = Routes.EXPLORE_CATEGORY.args(5),
//                startDestination = Routes.EXPLANATION_DETAIL.arg(3410),
//                startDestination = Routes.READER.args("ibnmajah_b4"),
//                startDestination = Routes.RELATED_HADITHS.arg("ibnmajah_urn_1304610"),
                predictivePopEnterTransition = predictivePopEnterTransition,
                predictivePopExitTransition = predictivePopExitTransition,
            ) {
                route(Routes.MAIN) { MainScreen() }
                route(Routes.SEARCH) { SearchScreen() }
                route(
                    Routes.SEARCH_WITH_QUERY(),
                    arguments = listOf(
                        navArgument(Keys.SEARCH_QUERY) {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument(Keys.SEARCH_TAB) {
                            type = NavType.IntType
                            defaultValue = 0
                        },
                    ),
                ) { entry ->
                    SearchScreen(
                        initialQuery = entry.savedStateHandle.get<String>(Keys.SEARCH_QUERY),
                        initialTab = SearchResultTab.fromType(
                            entry.savedStateHandle.get<Int>(Keys.SEARCH_TAB) ?: 0,
                        ),
                    )
                }
                route(
                    Routes.SETTINGS(), arguments = listOf(
                        navArgument(Keys.SHOW_READER_SETTINGS_ONLY) { type = NavType.BoolType },
                    )
                ) { rsEntry ->
                    SettingsScreen(
                        rsEntry.savedStateHandle.get<Boolean>(Keys.SHOW_READER_SETTINGS_ONLY) ?: false
                    )
                }
                route(Routes.SETTINGS_THEME) { SettingsThemeScreen() }
                route(Routes.SETTINGS_ADVANCED) { AdvancedSettingsScreen() }
                route(Routes.SETTINGS_LANGUAGE) { SettingsLanguageScreen() }
                route(Routes.SETTINGS_TRANSLATIONS) { SettingsTranslationsScreen() }
                route(Routes.APP_LOGS) { AppLogsScreen() }

                route(
                    Routes.BOOKS_INDEX(),
                    arguments = listOf(navArgument(Keys.COLLECTION_ID) { type = NavType.StringType }),
                ) { bsEntry ->
                    BooksIndexScreen(collectionId = bsEntry.savedStateHandle.get<String>(Keys.COLLECTION_ID) ?: "")
                }

                route(
                    Routes.READER(),
                    arguments = listOf(
                        navArgument(Keys.BOOK_ID) { type = NavType.StringType },
                        navArgument(Keys.HADITH_ID) {
                            type = NavType.StringType
                            defaultValue = null
                            nullable = true
                        },
                    ),
                ) { rsEntry ->
                    ReaderScreen(
                        bookId = rsEntry.savedStateHandle.get<String>(Keys.BOOK_ID) ?: "",
                        hadithId = rsEntry.savedStateHandle.get<String>(Keys.HADITH_ID),
                    )
                }
                route(
                    Routes.SCHOLAR_INFO(),
                    arguments = listOf(navArgument(Keys.SCHOLAR_ID) { type = NavType.IntType }),
                ) { bsEntry ->
                    ScholarInfoScreen(scholarId = bsEntry.savedStateHandle.get<Int>(Keys.SCHOLAR_ID) ?: 0)
                }
                route(Routes.READING_HISTORY) { ReadingHistoryScreen() }
                route(Routes.BOOKMARKS) { BookmarksScreen() }
                route(Routes.COLLECTIONS) { CollectionsScreen() }
                route(
                    Routes.SINGLE_COLLECTION(),
                    arguments = listOf(
                        navArgument(Keys.USER_COLLECTION_ID) { type = NavType.LongType },
                        navArgument(Keys.USER_COLLECTION_NAME) { type = NavType.StringType },
                    ),
                ) { bsEntry ->
                    SingleUserCollectionScreen(
                        userCollectionId = bsEntry.savedStateHandle.get<Long>(Keys.USER_COLLECTION_ID) ?: 0L,
                    )
                }
                route(
                    Routes.RELATED_HADITHS(),
                    arguments = listOf(
                        navArgument(Keys.HADITH_ID) { type = NavType.StringType },
                    ),
                ) { bsEntry ->
                    RelatedHadithsScreen(
                        hadithId = bsEntry.savedStateHandle.get<String>(Keys.HADITH_ID) ?: "",
                    )
                }
                route(
                    Routes.REFERENCE(),
                    arguments = listOf(
                        navArgument(Keys.REFERENCE_KEY) { type = NavType.StringType },
                    ),
                ) { bsEntry ->
                    ReferenceScreen(
                        refKey = bsEntry.savedStateHandle.get<String>(Keys.REFERENCE_KEY) ?: "",
                    )
                }
                route(
                    Routes.EXPLORE_CATEGORY(),
                    arguments = listOf(
                        navArgument(Keys.EXPLORE_CATEGORY_ID) { type = NavType.IntType },
                        navArgument(Keys.EXPLORE_FILTER_MODE) {
                            type = NavType.StringType
                            defaultValue = "category"
                        },
                    ),
                ) { bsEntry ->
                    ExploreCategoryScreen(
                        categoryId = bsEntry.savedStateHandle.get<Int>(Keys.EXPLORE_CATEGORY_ID) ?: 0,
                        filterMode = bsEntry.savedStateHandle.get<String>(Keys.EXPLORE_FILTER_MODE),
                    )
                }
                route(
                    Routes.EXPLANATION_DETAIL(),
                    arguments = listOf(
                        navArgument(Keys.EXPLANATION_ID) { type = NavType.IntType },
                    ),
                ) { bsEntry ->
                    ExplanationDetailScreen(
                        explanationId = bsEntry.savedStateHandle.get<Int>(Keys.EXPLANATION_ID) ?: 0,
                    )
                }
                route(Routes.ABOUT_US) { AboutScreen() }
            }
        }
    }
}
