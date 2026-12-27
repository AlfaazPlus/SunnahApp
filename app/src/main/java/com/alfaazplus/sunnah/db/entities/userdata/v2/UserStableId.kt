package com.alfaazplus.sunnah.db.entities.userdata.v2

import kotlin.uuid.Uuid

fun newStableId(): String = Uuid.random().toString()

fun UserBookmark.withStableId(): UserBookmark {
    return if (stableId.isBlank()) copy(stableId = newStableId()) else this
}

fun UserCollection.withStableId(): UserCollection {
    return if (stableId.isBlank()) copy(stableId = newStableId()) else this
}
