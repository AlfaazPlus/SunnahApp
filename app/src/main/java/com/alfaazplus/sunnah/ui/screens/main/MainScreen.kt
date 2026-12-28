package com.alfaazplus.sunnah.ui.screens.main

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.alfaazplus.sunnah.ui.components.LastCrashReportDialog
import com.alfaazplus.sunnah.ui.components.appbars.MainBottomNavigationBar
import com.alfaazplus.sunnah.ui.components.homepage.AppUpdateRequiredDialog
import com.alfaazplus.sunnah.ui.components.reader.SettingUpOverlay
import com.alfaazplus.sunnah.ui.forwardTransitionSpec
import com.alfaazplus.sunnah.ui.navigation.MainTab
import com.alfaazplus.sunnah.ui.popTransitionSpec
import com.alfaazplus.sunnah.ui.utils.app.ResourceUpdateManager
import com.alfaazplus.sunnah.ui.utils.app.UpdateManager
import com.alfaazplus.sunnah.ui.viewModels.HadithSetupViewModel

@Composable
private fun Content() {
    val tabBackStack = rememberNavBackStack(MainTab.Home)
    val currentTab = tabBackStack.lastOrNull() as? MainTab ?: MainTab.Home

    Column {
        NavDisplay(
            backStack = tabBackStack,
            onBack = {
                if (tabBackStack.size > 1) {
                    tabBackStack.removeAt(tabBackStack.lastIndex)
                }
            },
            modifier = Modifier.weight(1f),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            transitionSpec = { forwardTransitionSpec },
            popTransitionSpec = { popTransitionSpec },
            predictivePopTransitionSpec = { _ -> popTransitionSpec },
            entryProvider = entryProvider {
                entry<MainTab.Home> { HomeScreen() }
                entry<MainTab.Explore> { ExploreScreen() }
                entry<MainTab.Library> { LibraryScreen() }
                entry<MainTab.Search> { SearchScreen(withBackButton = false) }
            },
        )

        MainBottomNavigationBar(
            currentTab = currentTab,
            onSelectTab = { tab ->
                if (tabBackStack.lastOrNull() != tab) {
                    tabBackStack.remove(tab)
                    tabBackStack.add(tab)
                }
            },
        )
    }
}

@Composable
fun MainScreen(
    setupVm: HadithSetupViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val isSettingUp by setupVm.isSettingUp.collectAsStateWithLifecycle()
    val setupOverlay by setupVm.setupOverlay.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        // Process-start fetch already ran in manager init; this is a later re-check.
        UpdateManager.ensureAppUpdatesRefreshed()
        setupVm.initializeHadiths(context)
        // Setup can change which translations are installed.
        ResourceUpdateManager.reconcileOutdatedState()
    }

    if (isSettingUp) {
        SettingUpOverlay(state = setupOverlay)
    } else {
        Content()
    }

    LastCrashReportDialog()
    AppUpdateRequiredDialog()
}
