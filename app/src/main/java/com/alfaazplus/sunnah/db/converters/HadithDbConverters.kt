package com.alfaazplus.sunnah.db.converters

import androidx.room3.ColumnTypeConverter
import com.alfaazplus.sunnah.db.entities.v2.CollectionType
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeType
import com.alfaazplus.sunnah.db.entities.v2.HadithReferenceType

class HadithDbConverters {
    @ColumnTypeConverter
    fun valueToGrade(value: String): HadithGradeType = HadithGradeType.fromValue(value)

    @ColumnTypeConverter
    fun valueFromGrade(grade: HadithGradeType): String = grade.type

    @ColumnTypeConverter
    fun valueToReferenceType(value: String): HadithReferenceType = HadithReferenceType.fromValue(value)

    @ColumnTypeConverter
    fun valueFromReferenceType(type: HadithReferenceType): String = type.type

    @ColumnTypeConverter
    fun valueToCollectionType(value: String): CollectionType = CollectionType.fromType(value)

    @ColumnTypeConverter
    fun valueFromCollectionType(type: CollectionType): String = type.type
}
