package com.alfaazplus.sunnah.db.entities.userdata.v2

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.Ignore
import androidx.room3.Index
import androidx.room3.PrimaryKey
import java.util.Date

@Entity(
    tableName = "user_collections",
    indices = [Index(value = ["stable_id"], unique = true)],
)
data class UserCollection(
    @ColumnInfo(name = "id")
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "description")
    val description: String? = null,
    @ColumnInfo(name = "color")
    val color: String? = null,
    @ColumnInfo(name = "icon_key")
    val iconKey: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Date = Date(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: Date = Date(),
    @ColumnInfo(name = "stable_id")
    val stableId: String = newStableId(),
) {
    @Ignore
    var itemsCount: Int = 0
}

data class UserCollectionWithCount(
    @Embedded val collection: UserCollection,
    @ColumnInfo(name = "items_count") val itemsCount: Int,
)
