package com.alfaazplus.sunnah.db.relations

import androidx.room3.Ignore

data class HadithNavigationItem(
    val hadithId: Int,
    val bookId: Int,
    val number: String?,
) {
    @Ignore
    var visibleNumbering: String = ""
}
