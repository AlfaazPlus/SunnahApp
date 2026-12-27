package com.alfaazplus.sunnah.db.migrations

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL


val USER_DB_MIGRATION_2_TO_3 = object : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `user_collection_items_new` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `collection_id` INTEGER NOT NULL,
                `hadith_id` INTEGER NOT NULL,
                `remark` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                FOREIGN KEY(`collection_id`) REFERENCES `user_collections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        connection.execSQL(
            """
            INSERT INTO `user_collection_items_new` (`id`, `collection_id`, `hadith_id`, `remark`, `created_at`, `updated_at`)
            SELECT
                `id`,
                `collection_id`,
                CASE
                    WHEN INSTR(`hadith_id`, '_urn_') > 0 THEN CAST(SUBSTR(`hadith_id`, INSTR(`hadith_id`, '_urn_') + 5) AS INTEGER)
                    ELSE CAST(`hadith_id` AS INTEGER)
                END,
                `remark`,
                `created_at`,
                `updated_at`
            FROM `user_collection_items`
            WHERE CASE
                WHEN INSTR(`hadith_id`, '_urn_') > 0 THEN CAST(SUBSTR(`hadith_id`, INSTR(`hadith_id`, '_urn_') + 5) AS INTEGER)
                ELSE CAST(`hadith_id` AS INTEGER)
            END > 0
            """.trimIndent(),
        )
        connection.execSQL("DROP TABLE `user_collection_items`")
        connection.execSQL("ALTER TABLE `user_collection_items_new` RENAME TO `user_collection_items`")
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_user_collection_items_collection_id` ON `user_collection_items` (`collection_id`)",
        )

        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `user_bookmarks_new` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `hadith_id` INTEGER NOT NULL,
                `remark` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        connection.execSQL(
            """
            INSERT INTO `user_bookmarks_new` (`id`, `hadith_id`, `remark`, `created_at`, `updated_at`)
            SELECT
                `id`,
                CASE
                    WHEN INSTR(`hadith_id`, '_urn_') > 0 THEN CAST(SUBSTR(`hadith_id`, INSTR(`hadith_id`, '_urn_') + 5) AS INTEGER)
                    ELSE CAST(`hadith_id` AS INTEGER)
                END,
                `remark`,
                `created_at`,
                `updated_at`
            FROM `user_bookmarks`
            WHERE CASE
                WHEN INSTR(`hadith_id`, '_urn_') > 0 THEN CAST(SUBSTR(`hadith_id`, INSTR(`hadith_id`, '_urn_') + 5) AS INTEGER)
                ELSE CAST(`hadith_id` AS INTEGER)
            END > 0
            """.trimIndent(),
        )
        connection.execSQL("DROP TABLE `user_bookmarks`")
        connection.execSQL("ALTER TABLE `user_bookmarks_new` RENAME TO `user_bookmarks`")

        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `read_history_new` (
                `hadith_id` INTEGER NOT NULL,
                `created_at` INTEGER NOT NULL,
                PRIMARY KEY(`hadith_id`)
            )
            """.trimIndent(),
        )
        connection.execSQL(
            """
            INSERT INTO `read_history_new` (`hadith_id`, `created_at`)
            SELECT
                converted_id,
                MAX(`created_at`)
            FROM (
                SELECT
                    CASE
                        WHEN INSTR(`hadith_id`, '_urn_') > 0 THEN CAST(SUBSTR(`hadith_id`, INSTR(`hadith_id`, '_urn_') + 5) AS INTEGER)
                        ELSE CAST(`hadith_id` AS INTEGER)
                    END AS converted_id,
                    `created_at`
                FROM `read_history`
            )
            WHERE converted_id > 0
            GROUP BY converted_id
            """.trimIndent(),
        )
        connection.execSQL("DROP TABLE `read_history`")
        connection.execSQL("ALTER TABLE `read_history_new` RENAME TO `read_history`")
    }
}

val USER_DB_MIGRATION_3_TO_4 = object : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `search_history` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `query` TEXT NOT NULL,
                `query_key` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_search_history_query_key` ON `search_history` (`query_key`)",
        )
    }
}

val USER_DB_MIGRATION_4_TO_5 = object : Migration(4, 5) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE `user_bookmarks` ADD COLUMN `stable_id` TEXT NOT NULL DEFAULT ''",
        )
        connection.execSQL(
            """
            UPDATE `user_bookmarks` SET `stable_id` = lower(
                hex(randomblob(4)) || '-' ||
                hex(randomblob(2)) || '-' ||
                '4' || substr(hex(randomblob(2)), 2, 3) || '-' ||
                substr('89ab', (abs(random()) % 4) + 1, 1) || substr(hex(randomblob(2)), 2, 3) || '-' ||
                hex(randomblob(6))
            ) WHERE `stable_id` = ''
            """.trimIndent(),
        )
        connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_user_bookmarks_stable_id` ON `user_bookmarks` (`stable_id`)",
        )

        connection.execSQL(
            "ALTER TABLE `user_collections` ADD COLUMN `stable_id` TEXT NOT NULL DEFAULT ''",
        )
        connection.execSQL(
            """
            UPDATE `user_collections` SET `stable_id` = lower(
                hex(randomblob(4)) || '-' ||
                hex(randomblob(2)) || '-' ||
                '4' || substr(hex(randomblob(2)), 2, 3) || '-' ||
                substr('89ab', (abs(random()) % 4) + 1, 1) || substr(hex(randomblob(2)), 2, 3) || '-' ||
                hex(randomblob(6))
            ) WHERE `stable_id` = ''
            """.trimIndent(),
        )
        connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_user_collections_stable_id` ON `user_collections` (`stable_id`)",
        )
    }
}
