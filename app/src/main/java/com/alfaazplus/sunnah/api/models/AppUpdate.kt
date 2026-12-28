/*
 * Copyright (c) Faisal Khan (https://github.com/faisalcodes)
 * Created on 3/2/2023.
 * All rights reserved.
 */

package com.alfaazplus.sunnah.api.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale

data class ResolvedUpdateNote(
    val langCode: String,
    val markdown: String,
)

@Serializable
data class AppUpdate(
    val version: Long,
    @SerialName("update_priority")
    val priority: Int,
    @SerialName("version_name")
    val versionName: String? = null,
    @SerialName("update_notes")
    val updateNotes: Map<String, String> = emptyMap(),
) {
    val hasNotes: Boolean
        get() = updateNotes.values.any { it.isNotBlank() }

    /**
     * Resolves the best note for [locale] using order:
     * exact BCP-47 tag -> normalized base language -> "en" -> first non-blank entry.
     */
    fun resolveNotes(locale: Locale): ResolvedUpdateNote? {
        if (updateNotes.isEmpty()) return null

        findNote(locale.toLanguageTag())?.let { return it }
        findNote(normalizeLang(locale.language))?.let { return it }
        findNote(FALLBACK_LANG)?.let { return it }

        for ((key, value) in updateNotes) {
            if (value.isNotBlank()) {
                return ResolvedUpdateNote(
                    langCode = normalizeLang(key),
                    markdown = value,
                )
            }
        }

        return null
    }

    private fun findNote(candidate: String): ResolvedUpdateNote? {
        if (candidate.isBlank()) return null

        val direct = updateNotes[candidate]
        if (!direct.isNullOrBlank()) {
            return ResolvedUpdateNote(
                langCode = normalizeLang(candidate),
                markdown = direct,
            )
        }

        for ((key, value) in updateNotes) {
            if (key.equals(candidate, ignoreCase = true) && value.isNotBlank()) {
                return ResolvedUpdateNote(
                    langCode = normalizeLang(key),
                    markdown = value,
                )
            }
        }

        return null
    }

    companion object {
        private const val FALLBACK_LANG = "en"

        private fun normalizeLang(raw: String): String {
            val lower = raw
                .trim()
                .lowercase(Locale.ROOT)
            val base = lower
                .substringBefore('-')
                .substringBefore('_')

            return when (base) {
                "in" -> "id"
                "iw" -> "he"
                "ji" -> "yi"
                else -> base
            }
        }
    }
}
