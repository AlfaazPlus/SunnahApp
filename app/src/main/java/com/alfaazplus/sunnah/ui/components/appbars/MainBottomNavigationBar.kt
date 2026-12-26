package com.alfaazplus.sunnah.ui.components.appbars

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.ui.navigation.MainTab
import com.alfaazplus.sunnah.ui.screens.main.MainScreenBase

@Composable
fun MainBottomNavigationBar(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
) {
    val items = listOf(
        MainScreenBase.Home,
        MainScreenBase.Explore,
        MainScreenBase.Library,
        MainScreenBase.Search,
    )

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
    ) {
        items.forEach { screen ->
            NavigationBarItem(
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
                icon = { Icon(painterResource(id = screen.icon), null) },
                label = { Text(stringResource(screen.resourceId)) },
                selected = currentTab == screen.tab,
                onClick = { onSelectTab(screen.tab) },
            )
        }
    }
}
