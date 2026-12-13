package com.alfaazplus.sunnah.ui.components.library

import androidx.annotation.DrawableRes
import com.alfaazplus.sunnah.R

data class CollectionIconOption(
    val key: String,
    @DrawableRes val drawable: Int,
)

val collectionIconOptions = listOf(
    CollectionIconOption("folder", R.drawable.col_folder_open),
    CollectionIconOption("reading", R.drawable.col_book_open),
    CollectionIconOption("growth", R.drawable.col_sprout),
    CollectionIconOption("day", R.drawable.col_sun),
    CollectionIconOption("devotion", R.drawable.col_heart),
    CollectionIconOption("saved", R.drawable.col_bookmark),
    CollectionIconOption("reflection", R.drawable.col_brain),
    CollectionIconOption("night", R.drawable.col_moon_star),
    CollectionIconOption("protection", R.drawable.col_shield_check),
    CollectionIconOption("favorite", R.drawable.col_star),
    CollectionIconOption("learning", R.drawable.col_graduation),
    CollectionIconOption("recitation", R.drawable.col_mic_vocal),
)

@DrawableRes
fun collectionIcon(iconKey: String?): Int =
    collectionIconOptions.firstOrNull { it.key == iconKey }?.drawable ?: R.drawable.col_folder_open

