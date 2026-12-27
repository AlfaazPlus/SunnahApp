package com.alfaazplus.sunnah.backup

import io.github.optimumcode.json.schema.FormatBehavior
import io.github.optimumcode.json.schema.JsonSchemaLoader
import io.github.optimumcode.json.schema.SchemaOption
import io.github.optimumcode.json.schema.ValidationError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Instant
import kotlin.uuid.Uuid

private val json = Json { prettyPrint = false }

object BackupCodec {
    fun read(text: String, schema: String): BackupDocument {
        val root = try {
            json.parseToJsonElement(text).jsonObject
        } catch (_: Exception) {
            throw BackupReadException(BackupReadFailure.INVALID)
        }

        val version = versionOf(root)
        if (version > BACKUP_FORMAT_VERSION) {
            throw BackupReadException(BackupReadFailure.UNSUPPORTED_VERSION)
        }
        if (version != BACKUP_FORMAT_VERSION) {
            throw BackupReadException(BackupReadFailure.INVALID)
        }

        try {
            BackupSchema.assertValid(schema, root)
        } catch (_: BackupReadException) {
            assertReadableEnvelope(root)
        }

        val data = root["data"] as? JsonObject ?: throw BackupReadException(BackupReadFailure.INVALID)

        return BackupDocument(
            bookmarks = parseItems(data["bookmarks"], ::parseBookmark),
            settings = data["settings"] as? JsonObject,
            collections = parseItems(data["collections"], ::parseCollection),
        )
    }

    fun write(
        exportedAt: Instant,
        bookmarks: List<BackupBookmark>?,
        settings: JsonObject?,
        collections: List<BackupCollection>?,
        schema: String,
    ): String {
        val document = buildJsonObject {
            put("\$schema", BACKUP_SCHEMA)
            put("formatVersion", BACKUP_FORMAT_VERSION)
            put("exportedAt", formatInstant(exportedAt))
            put("data", buildJsonObject {
                if (bookmarks != null) put("bookmarks", bookmarks.toBookmarkArray())
                if (settings != null) put("settings", settings)
                if (collections != null) put("collections", collections.toCollectionArray())
            })
        }

        BackupSchema.assertValid(schema, document)

        return json.encodeToString(JsonObject.serializer(), document)
    }

    private fun versionOf(root: JsonObject): Int {
        val formatVersion = root["formatVersion"]?.intOrNull()
            ?: root["formatVersion"]?.contentOrNull()?.toIntOrNull()

        if (formatVersion != null) return formatVersion
        if (root["data"] is JsonObject) return BACKUP_FORMAT_VERSION

        throw BackupReadException(BackupReadFailure.INVALID)
    }
}

private val rootKeys = setOf("\$schema", "formatVersion", "exportedAt", "data")
private val dataKeys = setOf("bookmarks", "settings", "collections")

private fun assertReadableEnvelope(root: JsonObject) {
    if (root.keys.any { it !in rootKeys }) {
        throw BackupReadException(BackupReadFailure.INVALID)
    }
    if (root["exportedAt"] == null || root["data"] !is JsonObject) {
        throw BackupReadException(BackupReadFailure.INVALID)
    }

    val schema = root["\$schema"]
    if (schema != null && schema.contentOrNull() != BACKUP_SCHEMA) {
        throw BackupReadException(BackupReadFailure.INVALID)
    }

    val data = root["data"] as JsonObject
    if (data.keys.any { it !in dataKeys }) {
        throw BackupReadException(BackupReadFailure.INVALID)
    }
    if (data["settings"] != null && data["settings"] !is JsonObject) {
        throw BackupReadException(BackupReadFailure.INVALID)
    }
}

private object BackupSchema {
    fun assertValid(schema: String, document: JsonElement) {
        val validator = JsonSchemaLoader.create()
            .withSchemaOption(
                SchemaOption.FORMAT_BEHAVIOR_OPTION,
                FormatBehavior.ANNOTATION_AND_ASSERTION,
            )
            .fromDefinition(schema)

        val errors = mutableListOf<ValidationError>()
        if (!validator.validate(document, errors::add)) {
            val detail = errors.take(5).joinToString("; ")
            throw BackupReadException(BackupReadFailure.INVALID, detail.ifEmpty { null })
        }
    }
}

private fun <T> parseItems(element: JsonElement?, parse: (JsonObject) -> T?): List<T>? {
    val array = element as? JsonArray ?: return null

    return array.mapNotNull { item ->
        val node = item as? JsonObject ?: return@mapNotNull null
        parse(node)
    }
}

private fun parseBookmark(node: JsonObject): BackupBookmark? {
    val hadithId = node.hadithIdOrNull() ?: return null

    return BackupBookmark(
        id = node.optionalUuid("id"),
        hadithId = hadithId,
        remark = node.optionalString("remark").orEmpty(),
        createdAt = node.optionalInstant("createdAt"),
        updatedAt = node.optionalInstant("updatedAt"),
    )
}

private fun parseCollection(node: JsonObject): BackupCollection? {
    val name = node.optionalString("name")?.trim().orEmpty()
    if (name.isEmpty()) return null

    val items = parseItems(node["items"], ::parseCollectionItem).orEmpty()

    val updatedAt = node.optionalInstant("updatedAt")

    return BackupCollection(
        id = node.optionalUuid("id"),
        name = name,
        description = node.optionalString("description"),
        iconKey = node.optionalString("iconKey"),
        color = node.optionalString("color"),
        createdAt = node.optionalInstant("createdAt"),
        updatedAt = updatedAt,
        timestampsTrusted = updatedAt != null,
        items = items,
    )
}

private fun parseCollectionItem(node: JsonObject): BackupCollectionItem? {
    val hadithId = node.hadithIdOrNull() ?: return null

    return BackupCollectionItem(
        hadithId = hadithId,
        remark = node.optionalString("remark").orEmpty(),
        createdAt = node.optionalInstant("createdAt"),
        updatedAt = node.optionalInstant("updatedAt"),
    )
}

private fun List<BackupBookmark>.toBookmarkArray() = buildJsonArray {
    for (bookmark in this@toBookmarkArray) {
        add(buildJsonObject {
            put("id", requireNotNull(bookmark.id))
            putHadithNote(bookmark.hadithId, bookmark.remark, bookmark.createdAt, bookmark.updatedAt)
        })
    }
}

private fun List<BackupCollection>.toCollectionArray() = buildJsonArray {
    for (collection in this@toCollectionArray) {
        add(buildJsonObject {
            put("id", requireNotNull(collection.id))
            put("name", collection.name)
            collection.description?.let { put("description", it) }
            collection.iconKey?.let { put("iconKey", it) }
            collection.color?.let { put("color", it) }
            collection.createdAt?.let { put("createdAt", formatInstant(it)) }
            collection.updatedAt?.let { put("updatedAt", formatInstant(it)) }
            put("items", buildJsonArray {
                for (item in collection.items) {
                    add(buildJsonObject {
                        putHadithNote(item.hadithId, item.remark, item.createdAt, item.updatedAt)
                    })
                }
            })
        })
    }
}

internal fun formatInstant(instant: Instant): String =
    Instant.fromEpochSeconds(instant.epochSeconds).toString()

internal fun parseInstantOrNull(value: String): Instant? = try {
    Instant.parse(if (value.endsWith('z')) value.dropLast(1) + 'Z' else value)
} catch (_: Exception) {
    null
}

private fun JsonObject.optionalString(key: String): String? = this[key]?.contentOrNull()

private fun JsonObject.optionalUuid(key: String): String? {
    val value = optionalString(key)?.takeIf { it.isNotBlank() } ?: return null

    return try {
        Uuid.parse(value).toString()
    } catch (_: Exception) {
        null
    }
}

private fun JsonObject.hadithIdOrNull(): Int? {
    return optionalInt("hadithId")?.takeIf { it >= 1 }
}

private fun JsonObject.optionalInt(key: String): Int? {
    val element = this[key] ?: return null
    element.intOrNull()?.let { return it }
    return element.contentOrNull()?.toIntOrNull()
}

private fun JsonObjectBuilder.putHadithNote(
    hadithId: Int,
    remark: String,
    createdAt: Instant?,
    updatedAt: Instant?,
) {
    put("hadithId", hadithId)
    if (remark.isNotEmpty()) put("remark", remark)
    createdAt?.let { put("createdAt", formatInstant(it)) }
    updatedAt?.let { put("updatedAt", formatInstant(it)) }
}

private fun JsonObject.optionalInstant(key: String): Instant? {
    return optionalString(key)?.let(::parseInstantOrNull)
}

private fun JsonElement.intOrNull(): Int? = try {
    val primitive = jsonPrimitive
    primitive.intOrNull ?: primitive.content.toDoubleOrNull()
        ?.takeIf { it % 1.0 == 0.0 }
        ?.toInt()
} catch (_: Exception) {
    null
}

private fun JsonElement.contentOrNull(): String? = try {
    val primitive = jsonPrimitive
    if (primitive.isString) primitive.content else null
} catch (_: Exception) {
    null
}
