package com.alfaazplus.sunnah.db.dao

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteStatement
import com.alfaazplus.sunnah.db.databases.SearchIndexDatabase
import com.alfaazplus.sunnah.ui.search.SearchIndexMatchRow

/**
 * Direct SQLite access for the contentless FTS5 virtual tables (`search_fts` and
 * `explanation_search_fts`) configured with `content=''` and `contentless_delete=1`.
 */
class SearchFtsStore(
    private val database: SearchIndexDatabase,
) {
    suspend fun insertHadithTokens(rowIds: List<Long>, texts: List<String>) {
        if (rowIds.isEmpty()) return

        database.useWriterConnection { transactor ->
            transactor.usePrepared("INSERT INTO search_fts(rowid, text) VALUES(?, ?)") { stmt ->
                for (i in rowIds.indices) {
                    stmt.reset()
                    stmt.clearBindings()
                    stmt.bindLong(1, rowIds[i])
                    stmt.bindText(2, texts[i])
                    stmt.step()
                }
            }
        }
    }

    suspend fun deleteHadithTokens(rowIds: List<Long>) {
        if (rowIds.isEmpty()) return

        database.useWriterConnection { transactor ->
            transactor.usePrepared("DELETE FROM search_fts WHERE rowid = ?") { stmt ->
                for (i in rowIds.indices) {
                    stmt.reset()
                    stmt.clearBindings()
                    stmt.bindLong(1, rowIds[i])
                    stmt.step()
                }
            }
        }
    }

    suspend fun optimizeHadithFts() {
        database.useWriterConnection { transactor ->
            transactor.usePrepared("INSERT INTO search_fts(search_fts) VALUES('optimize')") { it.step() }
        }
    }

    suspend fun insertExplanationTokens(
        rowIds: List<Long>,
        titles: List<String>,
        bodies: List<String>,
    ) {
        if (rowIds.isEmpty()) return

        database.useWriterConnection { transactor ->
            transactor.usePrepared("INSERT INTO explanation_search_fts(rowid, title, body) VALUES(?, ?, ?)") { stmt ->
                for (i in rowIds.indices) {
                    stmt.reset()
                    stmt.clearBindings()
                    stmt.bindLong(1, rowIds[i])
                    stmt.bindText(2, titles[i])
                    stmt.bindText(3, bodies[i])
                    stmt.step()
                }
            }
        }
    }

    suspend fun deleteExplanationTokens(rowIds: List<Long>) {
        if (rowIds.isEmpty()) return

        database.useWriterConnection { transactor ->
            transactor.usePrepared("DELETE FROM explanation_search_fts WHERE rowid = ?") { stmt ->
                for (i in rowIds.indices) {
                    stmt.reset()
                    stmt.clearBindings()
                    stmt.bindLong(1, rowIds[i])
                    stmt.step()
                }
            }
        }
    }

    suspend fun optimizeExplanationFts() {
        database.useWriterConnection { transactor ->
            transactor.usePrepared(
                "INSERT INTO explanation_search_fts(explanation_search_fts) VALUES('optimize')",
            ) { it.step() }
        }
    }

    suspend fun countHadithMatches(
        matchQuery: String,
        collectionIds: List<Int>,
    ): Int {
        val filterSql = if (collectionIds.isEmpty()) {
            ""
        } else {
            val placeholders = collectionIds.joinToString(",") { "?" }
            "AND c.collection_id IN ($placeholders)"
        }

        val sql = """
            SELECT COUNT(*)
            FROM (
                SELECT c.hadith_id
                FROM search_fts
                INNER JOIN search_content AS c ON c.id = search_fts.rowid
                WHERE search_fts MATCH ?
                $filterSql
                GROUP BY c.hadith_id
            )
        """.trimIndent()

        return database.useReaderConnection { transactor ->
            transactor.usePrepared(sql) { stmt ->
                stmt.bindText(1, matchQuery)
                collectionIds.forEachIndexed { idx, colId ->
                    stmt.bindLong(idx + 2, colId.toLong())
                }
                if (stmt.step()) stmt.getInt(0) else 0
            }
        }
    }

    suspend fun searchHadithMatches(
        matchQuery: String,
        collectionIds: List<Int>,
        displayLangCode: String,
        limit: Int,
        offset: Int,
    ): List<SearchIndexMatchRow> {
        val filterSql = if (collectionIds.isEmpty()) {
            ""
        } else {
            val placeholders = collectionIds.joinToString(",") { "?" }
            "AND c.collection_id IN ($placeholders)"
        }

        val sql = """
            SELECT hadith_id, matched_lang
            FROM (
                SELECT
                    c.hadith_id AS hadith_id,
                    c.langCode AS matched_lang,
                    search_fts.rank AS relevance,
                    ROW_NUMBER() OVER (
                        PARTITION BY c.hadith_id
                        ORDER BY search_fts.rank,
                            CASE c.langCode
                                WHEN ? THEN 0
                                WHEN 'en' THEN 1
                                WHEN 'ar' THEN 2
                                ELSE 3
                            END
                    ) AS row_num
                FROM search_fts
                INNER JOIN search_content AS c ON c.id = search_fts.rowid
                WHERE search_fts MATCH ?
                $filterSql
            ) AS ranked
            WHERE row_num = 1
            ORDER BY relevance,
                CASE matched_lang
                    WHEN ? THEN 0
                    WHEN 'en' THEN 1
                    WHEN 'ar' THEN 2
                    ELSE 3
                END,
                hadith_id
            LIMIT ? OFFSET ?
        """.trimIndent()

        return database.useReaderConnection { transactor ->
            transactor.usePrepared(sql) { stmt ->
                var param = 1
                stmt.bindText(param++, displayLangCode)
                stmt.bindText(param++, matchQuery)
                for (colId in collectionIds) {
                    stmt.bindLong(param++, colId.toLong())
                }
                stmt.bindText(param++, displayLangCode)
                stmt.bindLong(param++, limit.toLong())
                stmt.bindLong(param, offset.toLong())

                val out = ArrayList<SearchIndexMatchRow>(limit.coerceAtLeast(0))
                while (stmt.step()) {
                    out.add(
                        SearchIndexMatchRow(
                            hadithId = stmt.getInt(0),
                            matchedLang = stmt.getText(1),
                        ),
                    )
                }

                out
            }
        }
    }

    suspend fun countExplanationMatches(matchQuery: String): Int {
        val sql = """
            SELECT COUNT(*)
            FROM (
                SELECT c.explanation_id
                FROM explanation_search_fts
                INNER JOIN explanation_search_content AS c ON c.id = explanation_search_fts.rowid
                WHERE explanation_search_fts MATCH ?
                GROUP BY c.explanation_id
            )
        """.trimIndent()

        return database.useReaderConnection { transactor ->
            transactor.usePrepared(sql) { stmt ->
                stmt.bindText(1, matchQuery)
                if (stmt.step()) stmt.getInt(0) else 0
            }
        }
    }

    suspend fun searchExplanationMatches(
        matchQuery: String,
        displayLangCode: String,
        limit: Int,
        offset: Int,
        allowedIds: IntArray? = null,
    ): List<ExplanationSearchMatchRow> {
        if (allowedIds != null && allowedIds.isEmpty()) return emptyList()

        val filterSql = buildAllowedIdsClause(allowedIds)
        val sql = """
            SELECT explanation_id, matched_lang
            FROM (
                SELECT
                    explanation_id,
                    matched_lang,
                    relevance,
                    ROW_NUMBER() OVER (
                        PARTITION BY explanation_id
                        ORDER BY relevance,
                            CASE matched_lang
                                WHEN ? THEN 0
                                WHEN 'en' THEN 1
                                WHEN 'ar' THEN 2
                                ELSE 3
                            END
                    ) AS row_num
                FROM (
                    SELECT
                        c.explanation_id AS explanation_id,
                        c.lang AS matched_lang,
                        bm25(explanation_search_fts, 5.0, 1.0) AS relevance
                    FROM explanation_search_fts
                    INNER JOIN explanation_search_content AS c ON c.id = explanation_search_fts.rowid
                    WHERE explanation_search_fts MATCH ?
                    $filterSql
                ) AS raw_matches
            ) AS ranked
            WHERE row_num = 1
            ORDER BY relevance,
                CASE matched_lang
                    WHEN ? THEN 0
                    WHEN 'en' THEN 1
                    WHEN 'ar' THEN 2
                    ELSE 3
                END,
                explanation_id
            LIMIT ? OFFSET ?
        """.trimIndent()

        return database.useReaderConnection { transactor ->
            transactor.usePrepared(sql) { stmt ->
                var param = 1
                stmt.bindText(param++, displayLangCode)
                stmt.bindText(param++, matchQuery)
                param = bindAllowedIds(stmt, startIndex = param, allowedIds = allowedIds)
                stmt.bindText(param++, displayLangCode)
                stmt.bindLong(param++, limit.toLong())
                stmt.bindLong(param, offset.toLong())

                val out = ArrayList<ExplanationSearchMatchRow>(limit.coerceAtLeast(0))
                while (stmt.step()) {
                    out.add(
                        ExplanationSearchMatchRow(
                            explanationId = stmt.getInt(0),
                            matchedLang = stmt.getText(1),
                        ),
                    )
                }

                out
            }
        }
    }

    private fun buildAllowedIdsClause(allowedIds: IntArray?): String {
        if (allowedIds == null || allowedIds.isEmpty()) return ""

        val sb = StringBuilder(24 + allowedIds.size * 2)
        sb.append("AND c.explanation_id IN (")

        for (i in allowedIds.indices) {
            if (i > 0) sb.append(',')
            sb.append('?')
        }

        sb.append(')')
        return sb.toString()
    }

    private fun bindAllowedIds(
        stmt: SQLiteStatement,
        startIndex: Int,
        allowedIds: IntArray?,
    ): Int {
        if (allowedIds == null) return startIndex

        var param = startIndex
        for (id in allowedIds) {
            stmt.bindLong(param++, id.toLong())
        }

        return param
    }
}
