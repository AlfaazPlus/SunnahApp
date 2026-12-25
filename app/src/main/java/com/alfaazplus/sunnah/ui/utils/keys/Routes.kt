/*
 * --------------------------------------------------------------------------
 * Project: SunnahApp
 * Created by Faisal Khan (http://github.com/faisalcodes) on July 06, 2023
 *
 * Copyright (c) 2023 All rights reserved.
 * --------------------------------------------------------------------------
 */


package com.alfaazplus.sunnah.ui.utils.keys

import android.net.Uri

data class SingleArgRoute(private val route: String, private val argName: String) {
    operator fun invoke() = "$route/{$argName}"

    fun arg(arg: Any) = "$route/${Uri.encode(arg.toString())}"
}

data class MultiArgRoute(private val route: String, private val argNames: List<String>) {
    operator fun invoke() = "$route?${argNames.joinToString("&") { "$it={$it}" }}"

    fun args(vararg args: Any) = "$route?${
        argNames
            .zip(args)
            .joinToString("&") { "${it.first}=${Uri.encode(it.second.toString())}" }
    }"
}

object Routes {
    const val MAIN = "main"
    const val HOME = "home"
    const val EXPLORE = "explore"
    const val LIBRARY = "library"
    const val SEARCH = "search"
    val SEARCH_WITH_QUERY = MultiArgRoute(
        "search",
        listOf(
            Keys.SEARCH_QUERY,
            Keys.SEARCH_TAB,
        )
    )
    val SETTINGS = SingleArgRoute(
        "settings",
        Keys.SHOW_READER_SETTINGS_ONLY
    )
    const val SETTINGS_THEME = "settings_theme"
    const val SETTINGS_ADVANCED = "settings_advanced"
    const val SETTINGS_LANGUAGE = "settings_language"
    const val SETTINGS_TRANSLATIONS = "settings_translations"

    const val APP_LOGS = "app_logs"
    val BOOKS_INDEX = SingleArgRoute(
        "books_index",
        Keys.COLLECTION_ID
    )
    val READER = MultiArgRoute(
        "reader",
        listOf(
            Keys.BOOK_ID,
            Keys.HADITH_ID
        )
    )
    val SCHOLAR_INFO = SingleArgRoute(
        "scholar_info",
        Keys.SCHOLAR_ID
    )
    const val READING_HISTORY = "reading_history"
    const val BOOKMARKS = "bookmarks"
    const val COLLECTIONS = "collections"
    val SINGLE_COLLECTION = MultiArgRoute(
        "single_collection",
        listOf(
            Keys.USER_COLLECTION_ID,
            Keys.USER_COLLECTION_NAME,
        )
    )
    val RELATED_HADITHS = SingleArgRoute(
        "related_hadiths",
        Keys.HADITH_ID
    )
    val REFERENCE = SingleArgRoute(
        "reference",
        Keys.REFERENCE_KEY
    )
    val EXPLORE_CATEGORY = MultiArgRoute(
        "explore_category",
        listOf(
            Keys.EXPLORE_CATEGORY_ID,
            Keys.EXPLORE_FILTER_MODE,
        )
    )
    val EXPLANATION_DETAIL = SingleArgRoute(
        "explanation_detail",
        Keys.EXPLANATION_ID
    )
    const val ABOUT_US = "about_us"
}
