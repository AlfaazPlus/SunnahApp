package com.alfaazplus.sunnah.ui.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey

@Stable
class AppNavigator(
    val backStack: NavBackStack<NavKey>,
) {
    fun navigate(
        route: AppRoute,
        singleTop: Boolean = true,
    ) {
        val top = backStack.lastOrNull()

        if (singleTop && top != null && top::class == route::class) {
            if (top != route) {
                backStack[backStack.lastIndex] = route
            }

            return
        }

        backStack.add(route)
    }

    fun replaceTop(route: AppRoute) {
        if (backStack.isNotEmpty()) {
            backStack[backStack.lastIndex] = route
        } else {
            backStack.add(route)
        }
    }

    fun popBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    fun popToOrNavigate(
        fallback: AppRoute,
        predicate: (NavKey) -> Boolean,
    ) {
        val targetIndex = backStack.indexOfLast(predicate)

        if (targetIndex in 0 until backStack.lastIndex) {
            while (backStack.lastIndex > targetIndex) {
                backStack.removeAt(backStack.lastIndex)
            }
        } else {
            navigate(fallback, singleTop = false)
        }
    }
}

val LocalNavigator = compositionLocalOf<AppNavigator> {
    error("AppNavigator is not provided")
}
