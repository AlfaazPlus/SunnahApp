package com.alfaazplus.sunnah.ui.models

import java.util.Calendar

/**
 * Persists the current Hadith of the Day selections per language for a single day.
 * Format: "<dayKey>|en:1234,ar:1234,fr:5678"
 *
 * The day rolls over at typical Fajr time (05:00 local time) instead of midnight.
 */
data class HadithOfTheDayHolder(
    val dayKey: Long,
    val idByLang: Map<String, Int>,
) {
    override fun toString(): String {
        if (idByLang.isEmpty()) return dayKey.toString()

        return buildString(16 + idByLang.size * 10) {
            append(dayKey)
            append('|')

            var first = true
            for ((lang, id) in idByLang) {
                if (!first) append(',')
                first = false
                append(lang)
                append(':')
                append(id)
            }
        }
    }

    fun withEntry(lang: String, explanationId: Int): HadithOfTheDayHolder {
        val updated = LinkedHashMap<String, Int>(idByLang.size + 1)
        updated.putAll(idByLang)
        updated[lang] = explanationId

        return HadithOfTheDayHolder(
            dayKey = dayKey,
            idByLang = updated,
        )
    }

    fun withoutLang(lang: String): HadithOfTheDayHolder {
        if (lang !in idByLang) return this

        val updated = LinkedHashMap<String, Int>(idByLang)
        updated.remove(lang)

        return HadithOfTheDayHolder(
            dayKey = dayKey,
            idByLang = updated,
        )
    }

    companion object {
        private const val FAJR_BOUNDARY_HOUR = 5
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        const val MAX_RECENT_IDS = 30
        val EMPTY_INT_ARRAY = IntArray(0)

        /**
         * Returns a monotonic local-day integer that rolls over at 05:00 local time.
         * Uses [Calendar] for API 24 compatibility without core library desugaring.
         */
        fun currentDayKey(nowMillis: Long = System.currentTimeMillis()): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = nowMillis
            cal.add(Calendar.HOUR_OF_DAY, -FAJR_BOUNDARY_HOUR)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)

            val utcOffsetMillis = cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET)

            return (cal.timeInMillis + utcOffsetMillis) / MILLIS_PER_DAY
        }

        fun parseRecentIds(raw: String, maxSize: Int = MAX_RECENT_IDS): IntArray {
            if (raw.isBlank() || maxSize <= 0) return EMPTY_INT_ARRAY

            val temp = IntArray(maxSize)
            var count = 0
            var start = 0
            val len = raw.length

            while (start < len && count < maxSize) {
                val comma = raw.indexOf(',', start)
                val end = if (comma == -1) len else comma
                val parsed = raw.substring(start, end).toIntOrNull()

                if (parsed != null && parsed > 0 && !containsInt(temp, count, parsed)) {
                    temp[count++] = parsed
                }

                start = if (comma == -1) len else comma + 1
            }

            return if (count == 0) EMPTY_INT_ARRAY else temp.copyOf(count)
        }

        fun formatRecentWithPrepended(
            existing: IntArray,
            newId: Int,
            maxSize: Int = MAX_RECENT_IDS,
        ): String {
            if (newId <= 0 || maxSize <= 0) return ""

            return buildString(maxSize * 6) {
                append(newId)
                var count = 1

                for (id in existing) {
                    if (count >= maxSize) break
                    if (id > 0 && id != newId) {
                        append(',')
                        append(id)
                        count++
                    }
                }
            }
        }

        fun containsInt(array: IntArray, size: Int = array.size, value: Int): Boolean {
            for (i in 0 until size) {
                if (array[i] == value) return true
            }

            return false
        }

        fun parse(value: String, todayKey: Long = currentDayKey()): HadithOfTheDayHolder {
            if (value.isBlank()) {
                return HadithOfTheDayHolder(todayKey, emptyMap())
            }

            val sep = value.indexOf('|')
            val dayPart = if (sep == -1) value else value.substring(0, sep)
            val parsedDay = dayPart.toLongOrNull()

            if (parsedDay == null || parsedDay != todayKey || sep == -1) {
                return HadithOfTheDayHolder(todayKey, emptyMap())
            }

            val entriesPart = value.substring(sep + 1)
            if (entriesPart.isBlank()) {
                return HadithOfTheDayHolder(todayKey, emptyMap())
            }

            val map = LinkedHashMap<String, Int>()
            var start = 0
            val len = entriesPart.length

            while (start < len) {
                val comma = entriesPart.indexOf(',', start)
                val end = if (comma == -1) len else comma
                val colon = entriesPart.indexOf(':', start)

                if (colon != -1 && colon > start && colon < end) {
                    val lang = entriesPart.substring(start, colon)
                    val id = entriesPart.substring(colon + 1, end).toIntOrNull()

                    if (lang.isNotEmpty() && id != null && id > 0) {
                        map[lang] = id
                    }
                }

                start = if (comma == -1) len else comma + 1
            }

            return HadithOfTheDayHolder(todayKey, map)
        }
    }
}
