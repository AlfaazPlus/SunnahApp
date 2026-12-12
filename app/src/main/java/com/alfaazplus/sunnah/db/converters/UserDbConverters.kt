package com.alfaazplus.sunnah.db.converters

import androidx.room3.ColumnTypeConverter
import java.util.Date

class UserDbConverters {
    @ColumnTypeConverter
    fun fromTimestamp(value: Long?): Date? = value?.let { Date(it) }

    @ColumnTypeConverter
    fun dateToTimestamp(date: Date?): Long? = date?.time
}
