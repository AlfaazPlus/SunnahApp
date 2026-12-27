package com.alfaazplus.sunnah.backup

import com.alfaazplus.sunnah.helpers.BackupProfile
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import kotlin.time.Instant

class BackupContractTest {
    private val schema = File("src/main/assets/$BACKUP_SCHEMA_ASSET").readText()
    private val limits = BackupProfile(
        maxCompressedBytes = 4 * 1024 * 1024,
        maxPlainBytes = 16 * 1024 * 1024,
    )

    @Test
    fun roundTripKeepsBookmarksCollectionsAndSettings() {
        val created = Instant.fromEpochMilliseconds(1_700_000_000_000L)
        val bookmarks = listOf(
            BackupBookmark(
                id = "11111111-1111-4111-8111-111111111111",
                hadithId = 42,
                remark = "note",
                createdAt = created,
                updatedAt = created,
            )
        )
        val collections = listOf(
            BackupCollection(
                id = "22222222-2222-4222-8222-222222222222",
                name = "Duas",
                description = "Daily",
                iconKey = "book",
                color = "#1B5E20",
                createdAt = created,
                updatedAt = created,
                timestampsTrusted = true,
                items = listOf(
                    BackupCollectionItem(
                        hadithId = 42,
                        remark = "item",
                        createdAt = created,
                        updatedAt = created,
                    )
                ),
            )
        )
        val settings = SettingsContract.nest(
            mapOf(
                SettingsContract.THEME to JsonPrimitive("dark"),
                SettingsContract.SHOW_SANAD to JsonPrimitive(true),
                SettingsContract.ARABIC_SCALE to JsonPrimitive(120),
            )
        )

        val text = BackupCodec.write(created, bookmarks, settings, collections, schema)
        val document = BackupCodec.read(text, schema)
        val readBookmarks = requireNotNull(document.bookmarks)
        val readCollections = requireNotNull(document.collections)
        val readSettings = requireNotNull(document.settings)

        assertEquals(42, readBookmarks.single().hadithId)
        assertEquals("note", readBookmarks.single().remark)
        assertEquals("Duas", readCollections.single().name)
        assertEquals(42, readCollections.single().items.single().hadithId)
        assertEquals("dark", SettingsContract.read(readSettings).accepted
            .first { it.path == SettingsContract.THEME }
            .let { (it.value as SettingValue.Text).value })
    }

    @Test
    fun gzipRoundTrip() {
        val text = BackupCodec.write(
            Instant.fromEpochMilliseconds(1_700_000_000_000L),
            emptyList(),
            null,
            null,
            schema,
        )
        val decoded = BackupFiles.decode(BackupFiles.gzip(text, 1024), limits, 1024)
        val document = BackupCodec.read(decoded, schema)

        assertEquals(emptyList<BackupBookmark>(), document.bookmarks)
    }

    @Test
    fun futureVersionIsRejected() {
        val future = """{"formatVersion":9,"exportedAt":"2026-01-01T00:00:00Z","data":{}}"""

        try {
            BackupCodec.read(future, schema)
            fail("expected unsupported version")
        } catch (error: BackupReadException) {
            assertEquals(BackupReadFailure.UNSUPPORTED_VERSION, error.failure)
        }
    }

    @Test
    fun invalidJsonIsRejected() {
        try {
            BackupCodec.read("not-json", schema)
            fail("expected invalid backup")
        } catch (error: BackupReadException) {
            assertEquals(BackupReadFailure.INVALID, error.failure)
        }
    }

    @Test
    fun oversizedPlainBackupIsRejected() {
        val tiny = BackupProfile(maxCompressedBytes = 8, maxPlainBytes = 8)

        try {
            BackupFiles.decode("0123456789".toByteArray(), tiny, 8)
            fail("expected too large")
        } catch (error: BackupReadException) {
            assertEquals(BackupReadFailure.TOO_LARGE, error.failure)
        }
    }

    @Test
    fun longRemarkSurvivesRoundTrip() {
        val remark = "n".repeat(25_000)
        val text = BackupCodec.write(
            Instant.fromEpochMilliseconds(1_700_000_000_000L),
            listOf(
                BackupBookmark(
                    id = "11111111-1111-4111-8111-111111111111",
                    hadithId = 42,
                    remark = remark,
                    createdAt = null,
                    updatedAt = null,
                )
            ),
            null,
            null,
            schema,
        )

        assertEquals(remark, BackupCodec.read(text, schema).bookmarks?.single()?.remark)
    }

    @Test
    fun invalidBookmarkIsSkippedOnRead() {
        val text = """
            {"formatVersion":1,"exportedAt":"2026-01-01T00:00:00Z","data":{"bookmarks":[
              {"hadithId":42,"remark":"keep"},
              {"hadithId":"bad"}
            ]}}
        """.trimIndent()
        val bookmarks = requireNotNull(BackupCodec.read(text, schema).bookmarks)

        assertEquals(1, bookmarks.size)
        assertEquals(42, bookmarks.single().hadithId)
        assertEquals("keep", bookmarks.single().remark)
    }

    @Test
    fun unknownLayoutIsRejected() {
        val settings = buildJsonObject {
            put("reader", buildJsonObject {
                put("layoutId", "hadith_layout_diagonal")
            })
        }
        val read = SettingsContract.read(settings)

        assertTrue(read.accepted.isEmpty())
        assertTrue(read.issues.contains(SettingsContract.LAYOUT))
    }

    @Test
    fun schemaRejectsUnknownRootField() {
        val invalid = """{"formatVersion":1,"exportedAt":"2026-01-01T00:00:00Z","data":{},"extra":true}"""

        try {
            BackupCodec.read(invalid, schema)
            fail("expected invalid backup")
        } catch (error: BackupReadException) {
            assertEquals(BackupReadFailure.INVALID, error.failure)
        }
    }

    @Test
    fun schemaAllowsUnknownAndChangedSettings() {
        val text = BackupCodec.write(
            Instant.fromEpochMilliseconds(1_700_000_000_000L),
            null,
            buildJsonObject {
                put("appearance", buildJsonObject {
                    put("colorId", "teal")
                    put("futureFlag", true)
                })
                put("reader", buildJsonObject {
                    put("arabicScale", "large")
                })
            },
            null,
            schema,
        )
        val settings = requireNotNull(BackupCodec.read(text, schema).settings)
        val read = SettingsContract.read(settings)

        assertEquals("teal", (read.accepted.single { it.path == SettingsContract.THEME_COLOR }.value as SettingValue.Text).value)
        assertTrue(read.issues.contains("appearance.futureFlag"))
        assertTrue(read.issues.contains(SettingsContract.ARABIC_SCALE))
    }

    @Test
    fun unknownSettingsAreReported() {
        val settings = buildJsonObject {
            put("appearance", buildJsonObject {
                put("themeId", "dark")
                put("unknown", true)
            })
        }
        val read = SettingsContract.read(settings)

        assertEquals("dark", (read.accepted.single().value as SettingValue.Text).value)
        assertTrue(read.issues.contains("appearance.unknown"))
    }

    @Test
    fun missingSettingsAreLeftUnchanged() {
        val settings = buildJsonObject {
            put("appearance", buildJsonObject {
                put("themeId", "dark")
            })
        }
        val read = SettingsContract.read(settings)

        assertEquals(1, read.accepted.size)
        assertEquals(SettingsContract.THEME, read.accepted.single().path)
        assertTrue(read.issues.isEmpty())
    }

    @Test
    fun newThemeColorTokenIsAccepted() {
        val settings = buildJsonObject {
            put("appearance", buildJsonObject {
                put("colorId", "teal")
            })
        }
        val read = SettingsContract.read(settings)

        assertEquals("teal", (read.accepted.single().value as SettingValue.Text).value)
        assertTrue(read.issues.isEmpty())
    }

    @Test
    fun invalidThemeColorTokenIsRejected() {
        val settings = buildJsonObject {
            put("appearance", buildJsonObject {
                put("colorId", "not a color")
            })
        }
        val read = SettingsContract.read(settings)

        assertTrue(read.accepted.isEmpty())
        assertTrue(read.issues.contains(SettingsContract.THEME_COLOR))
    }

    @Test
    fun legacyAmoledThemeColorIsAccepted() {
        val settings = buildJsonObject {
            put("appearance", buildJsonObject {
                put("colorId", "amoled")
            })
        }
        val read = SettingsContract.read(settings)

        assertEquals("amoled", (read.accepted.single().value as SettingValue.Text).value)
        assertTrue(read.issues.isEmpty())
    }

    @Test
    fun bookmarkChangeUsesNewestWinsWhenTimesExist() {
        val older = Instant.fromEpochMilliseconds(1000)
        val newer = Instant.fromEpochMilliseconds(2000)

        assertEquals(
            BookmarkChange.UPDATE,
            bookmarkChange(older, newer, sameContent = false),
        )
        assertEquals(
            BookmarkChange.UNCHANGED,
            bookmarkChange(newer, older, sameContent = false),
        )
        assertEquals(
            BookmarkChange.CONFLICT,
            bookmarkChange(older, older, sameContent = false),
        )
        assertEquals(
            BookmarkChange.UNCHANGED,
            bookmarkChange(null, newer, sameContent = true),
        )
        assertEquals(
            BookmarkChange.CONFLICT,
            bookmarkChange(null, newer, sameContent = false),
        )
    }
}
