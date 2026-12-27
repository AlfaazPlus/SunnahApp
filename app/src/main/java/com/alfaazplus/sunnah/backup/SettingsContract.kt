package com.alfaazplus.sunnah.backup

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull

enum class SettingKind { BOOLEAN, NUMBER, TEXT }

data class SettingSpec(
    val path: String,
    val kind: SettingKind,
    val allowed: (String) -> Boolean = { it.isNotBlank() },
    val range: ClosedFloatingPointRange<Double>? = null,
)

sealed class SettingValue {
    data class Bool(val value: Boolean) : SettingValue()
    data class Num(val value: Double) : SettingValue()
    data class Text(val value: String) : SettingValue()
}

data class AcceptedSetting(val path: String, val value: SettingValue)

data class SettingsRead(
    val accepted: List<AcceptedSetting>,
    val issues: List<String>,
)

object SettingsContract {
    const val LOCALE = "app.locale"
    const val DAILY_REMINDER = "app.dailyReminder"
    const val DOWNLOAD_SOURCE = "downloads.sourceId"
    const val THEME = "appearance.themeId"
    const val THEME_COLOR = "appearance.colorId"
    const val DYNAMIC_COLOR = "appearance.dynamicColor"
    const val AMOLED = "appearance.amoled"
    const val LAYOUT = "reader.layoutId"
    const val TEXT_OPTION = "reader.textOptionId"
    const val ARABIC_SCALE = "reader.arabicScale"
    const val TRANSLATION_SCALE = "reader.translationScale"
    const val SHOW_SANAD = "reader.showSanad"
    const val KEEP_SCREEN_ON = "reader.keepScreenOn"
    const val SERIF_FONT = "reader.serifFont"
    const val JUSTIFY_TEXT = "reader.justifyText"
    const val HIDE_TASHKEEL = "reader.hideTashkeel"
    const val TRANSLATION = "reader.translationId"
    const val FOLLOW_APP_LANGUAGE = "reader.followAppLanguage"

    private val textScale = 50.0..200.0
    private val localePattern = Regex("^[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8})*$")
    private val tokenPattern = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")
    private val themeModes = setOf("default", "light", "dark")
    private val downloadSources = setOf("auto", "alfaazplus", "github", "jsdelivr")
    private val layouts = setOf("hadith_layout_horizontal", "hadith_layout_vertical")
    private val textOptions = setOf(
        "hadith_text_option_arabic",
        "hadith_text_option_translation",
        "hadith_text_option_both",
    )

    val specs: List<SettingSpec> = listOf(
        SettingSpec(LOCALE, SettingKind.TEXT, allowed = ::localeAllowed),
        SettingSpec(DAILY_REMINDER, SettingKind.BOOLEAN),
        SettingSpec(DOWNLOAD_SOURCE, SettingKind.TEXT, allowed = downloadSources::contains),
        SettingSpec(THEME, SettingKind.TEXT, allowed = themeModes::contains),
        SettingSpec(THEME_COLOR, SettingKind.TEXT, allowed = ::tokenAllowed),
        SettingSpec(DYNAMIC_COLOR, SettingKind.BOOLEAN),
        SettingSpec(AMOLED, SettingKind.BOOLEAN),
        SettingSpec(LAYOUT, SettingKind.TEXT, allowed = layouts::contains),
        SettingSpec(TEXT_OPTION, SettingKind.TEXT, allowed = textOptions::contains),
        SettingSpec(ARABIC_SCALE, SettingKind.NUMBER, range = textScale),
        SettingSpec(TRANSLATION_SCALE, SettingKind.NUMBER, range = textScale),
        SettingSpec(SHOW_SANAD, SettingKind.BOOLEAN),
        SettingSpec(KEEP_SCREEN_ON, SettingKind.BOOLEAN),
        SettingSpec(SERIF_FONT, SettingKind.BOOLEAN),
        SettingSpec(JUSTIFY_TEXT, SettingKind.BOOLEAN),
        SettingSpec(HIDE_TASHKEEL, SettingKind.BOOLEAN),
        SettingSpec(TRANSLATION, SettingKind.TEXT, allowed = ::tokenAllowed),
        SettingSpec(FOLLOW_APP_LANGUAGE, SettingKind.BOOLEAN),
    )

    private val byPath = specs.associateBy { it.path }
    private val objectPaths = specs.flatMap { prefixes(it.path) }.toSet()

    fun nest(values: Map<String, JsonElement>): JsonObject {
        val root = mutableMapOf<String, Any?>()

        for ((path, value) in values) {
            val parts = path.split('.')
            var node = root
            for (part in parts.dropLast(1)) {
                @Suppress("UNCHECKED_CAST")
                node = node.getOrPut(part) { mutableMapOf<String, Any?>() } as MutableMap<String, Any?>
            }
            node[parts.last()] = value
        }

        return toJsonObject(root)
    }

    fun read(settings: JsonObject): SettingsRead {
        val accepted = linkedMapOf<String, AcceptedSetting>()
        val issues = mutableListOf<String>()

        walk(settings, "", byPath, objectPaths, accepted, issues)

        return SettingsRead(accepted.values.toList(), issues)
    }

    private fun walk(
        node: JsonObject,
        prefix: String,
        byPath: Map<String, SettingSpec>,
        objectPaths: Set<String>,
        accepted: MutableMap<String, AcceptedSetting>,
        issues: MutableList<String>,
    ) {
        for ((key, value) in node) {
            val path = if (prefix.isEmpty()) key else "$prefix.$key"
            val spec = byPath[path]

            when {
                spec != null -> accept(spec, value, accepted, issues)
                path in objectPaths && value is JsonObject -> {
                    walk(value, path, byPath, objectPaths, accepted, issues)
                }
                else -> issues += path
            }
        }
    }

    private fun accept(
        spec: SettingSpec,
        value: JsonElement,
        accepted: MutableMap<String, AcceptedSetting>,
        issues: MutableList<String>,
    ) {
        val parsed = parse(spec, value)

        if (parsed == null) {
            issues += spec.path
        } else {
            accepted[spec.path] = AcceptedSetting(spec.path, parsed)
        }
    }

    private fun parse(spec: SettingSpec, value: JsonElement): SettingValue? {
        return when (spec.kind) {
            SettingKind.BOOLEAN -> value.booleanOrNull()?.let(SettingValue::Bool)
            SettingKind.NUMBER -> numberOrNull(value)
                ?.takeIf { spec.range == null || it in spec.range }
                ?.let(SettingValue::Num)

            SettingKind.TEXT -> textOrNull(value)?.takeIf(spec.allowed)?.let(SettingValue::Text)
        }
    }

    private fun localeAllowed(value: String): Boolean {
        return value == "default" || localePattern.matches(value)
    }

    private fun tokenAllowed(value: String): Boolean {
        return tokenPattern.matches(value)
    }

    private fun numberOrNull(value: JsonElement): Double? {
        val primitive = value as? JsonPrimitive ?: return null
        if (primitive.booleanOrNull != null && !primitive.isString) return null

        return primitive.intOrNull?.toDouble() ?: primitive.content.toDoubleOrNull()
    }

    private fun textOrNull(value: JsonElement): String? {
        val primitive = value as? JsonPrimitive ?: return null
        if (!primitive.isString) return null

        return primitive.content
    }

    private fun JsonElement.booleanOrNull(): Boolean? {
        val primitive = this as? JsonPrimitive ?: return null
        if (!primitive.isString) return primitive.booleanOrNull

        return when (primitive.content.lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }
    }

    private fun prefixes(path: String): List<String> {
        val parts = path.split('.')
        return (1 until parts.size).map { index -> parts.take(index).joinToString(".") }
    }

    @Suppress("UNCHECKED_CAST")
    private fun toJsonObject(node: Map<String, Any?>): JsonObject {
        return buildJsonObject {
            for ((key, value) in node) {
                when (value) {
                    is MutableMap<*, *> -> put(key, toJsonObject(value as Map<String, Any?>))
                    is JsonElement -> put(key, value)
                }
            }
        }
    }
}
