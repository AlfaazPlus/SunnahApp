package com.alfaazplus.sunnah.ui.screens.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.navigation.MainTab

sealed class MainScreenBase(
    val tab: MainTab,
    @StringRes val resourceId: Int,
    @DrawableRes val icon: Int,
) {
    data object Home : MainScreenBase(MainTab.Home, R.string.home, R.drawable.ic_home)
    data object Explore : MainScreenBase(MainTab.Explore, R.string.explore, R.drawable.ic_explore)
    data object Library : MainScreenBase(MainTab.Library, R.string.library, R.drawable.ic_library)
    data object Search : MainScreenBase(MainTab.Search, R.string.search, R.drawable.ic_search)
}
