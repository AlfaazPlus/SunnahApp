package com.alfaazplus.sunnah.db.dao

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.Query
import com.alfaazplus.sunnah.db.entities.v2.IdCodes
import com.alfaazplus.sunnah.ui.search.BookSearchQuickResult
import com.alfaazplus.sunnah.ui.search.BooksSearchResult
import com.alfaazplus.sunnah.ui.search.HadithSearchQuickResult
import com.alfaazplus.sunnah.ui.search.HadithSearchRow

@Dao
interface HadithSearchDao {
    @Query(
        """
        SELECT
            h.id AS hadith_id,
            h.book_id AS book_id,
            h.collection_id AS collection_id,
            c.`key` AS collection_key,
            h.number AS hadith_number,
            ct.title AS collection_name,
            '' AS blocks_json,
            :matchedLangCode AS matched_lang
        FROM hadiths AS h
        INNER JOIN collections AS c ON h.collection_id = c.id
        INNER JOIN collection_translations AS ct
            ON h.collection_id = ct.collection_id AND ct.lang = :displayLangId
        WHERE h.id IN (:hadithIds)
        """
    )
    suspend fun getHadithSearchRowsByIds(
        hadithIds: List<Int>,
        matchedLangCode: String,
        displayLangId: Int,
    ): List<HadithSearchRow>

    @Query(
        """
        SELECT
            b.id AS id,
            b.collection_id AS collection_id,
            b.number AS number,
            c.`key` AS collection_key,
            ct.title AS collection_name,
            (
                SELECT bt.lang
                FROM book_translations AS bt
                WHERE bt.book_id = b.id
                ORDER BY CASE bt.lang
                    WHEN :displayLangId THEN 0
                    WHEN ${IdCodes.LANG_EN} THEN 1
                    WHEN ${IdCodes.LANG_AR} THEN 2
                    ELSE 3
                END
                LIMIT 1
            ) AS lang_code,
            (
                SELECT bt.title
                FROM book_translations AS bt
                WHERE bt.book_id = b.id
                ORDER BY CASE bt.lang
                    WHEN :displayLangId THEN 0
                    WHEN ${IdCodes.LANG_EN} THEN 1
                    WHEN ${IdCodes.LANG_AR} THEN 2
                    ELSE 3
                END
                LIMIT 1
            ) AS title,
            (
                SELECT bt.title
                FROM book_translations AS bt
                WHERE bt.book_id = b.id AND bt.lang = ${IdCodes.LANG_AR}
            ) AS title_ar,
            (
                SELECT COUNT(*)
                FROM hadiths AS h
                WHERE h.book_id = b.id
            ) AS hadith_count
        FROM books AS b
        INNER JOIN collections AS c ON b.collection_id = c.id
        INNER JOIN collection_translations AS ct
            ON b.collection_id = ct.collection_id AND ct.lang = :displayLangId
        WHERE EXISTS (
            SELECT 1
            FROM book_translations AS bt
            WHERE bt.book_id = b.id
                AND (
                    bt.title LIKE '%' || :query || '%' COLLATE NOCASE
                    OR bt.intro LIKE '%' || :query || '%' COLLATE NOCASE
                    OR bt.notes LIKE '%' || :query || '%' COLLATE NOCASE
                    OR bt.preamble LIKE '%' || :query || '%' COLLATE NOCASE
                )
        )
        AND (
            :collectionCount = 0
            OR b.collection_id IN (:collectionIds)
        )
        ORDER BY ct.title, b.number + 0
        """
    )
    fun searchBooks(
        query: String,
        collectionIds: List<Int>,
        collectionCount: Int,
        displayLangId: Int,
    ): PagingSource<Int, BooksSearchResult>

    @Query(
        """
        SELECT
            h.id AS hadith_id,
            h.book_id AS book_id,
            h.collection_id AS collection_id,
            c.`key` AS collection_key,
            h.number AS hadith_number,
            ct.title AS collection_name,
            b.number AS book_number,
            bt.title AS book_title,
            (
                SELECT COUNT(*)
                FROM hadiths AS counted
                WHERE counted.book_id = h.book_id
                    AND counted.id <= h.id
            ) AS hadith_order
        FROM hadiths AS h
        INNER JOIN collections AS c ON h.collection_id = c.id
        INNER JOIN books AS b ON h.book_id = b.id
        INNER JOIN book_translations AS bt
            ON b.id = bt.book_id AND bt.lang = :displayLangId
        INNER JOIN collection_translations AS ct
            ON h.collection_id = ct.collection_id AND ct.lang = :displayLangId
        WHERE (
            h.number = :hadithNumber COLLATE NOCASE
            OR (',' || REPLACE(h.number, ' ', '') || ',') LIKE '%,' || :hadithNumber || ',%' COLLATE NOCASE
        )
            AND (
                :collectionCount = 0
                OR h.collection_id IN (:collectionIds)
            )
        ORDER BY h.id
        """
    )
    suspend fun searchQuickHadithsByHadithNumber(
        hadithNumber: String,
        collectionIds: List<Int>,
        collectionCount: Int,
        displayLangId: Int,
    ): List<HadithSearchQuickResult>

    @Query(
        """
        SELECT
            h.id AS hadith_id,
            h.book_id AS book_id,
            h.collection_id AS collection_id,
            c.`key` AS collection_key,
            h.number AS hadith_number,
            ct.title AS collection_name,
            b.number AS book_number,
            bt.title AS book_title,
            (
                SELECT COUNT(*)
                FROM hadiths AS counted
                WHERE counted.book_id = h.book_id
                    AND counted.id <= h.id
            ) AS hadith_order
        FROM hadiths AS h
        INNER JOIN collections AS c ON h.collection_id = c.id
        INNER JOIN books AS b ON h.book_id = b.id
        INNER JOIN book_translations AS bt
            ON b.id = bt.book_id AND bt.lang = :displayLangId
        INNER JOIN collection_translations AS ct
            ON h.collection_id = ct.collection_id AND ct.lang = :displayLangId
        WHERE b.number = :bookNumber
            AND (
                :collectionCount = 0
                OR h.collection_id IN (:collectionIds)
            )
        ORDER BY h.id
        LIMIT 1 OFFSET :offset
        """
    )
    suspend fun searchQuickHadithByBookOrder(
        bookNumber: String,
        offset: Int,
        collectionIds: List<Int>,
        collectionCount: Int,
        displayLangId: Int,
    ): List<HadithSearchQuickResult>

    @Query(
        """
        SELECT
            b.id AS book_id,
            b.collection_id AS collection_id,
            c.`key` AS collection_key,
            b.number AS book_number,
            ct.title AS collection_name,
            bt.title AS book_title
        FROM books AS b
        INNER JOIN collections AS c ON b.collection_id = c.id
        INNER JOIN book_translations AS bt
            ON b.id = bt.book_id AND bt.lang = :displayLangId
        INNER JOIN collection_translations AS ct
            ON b.collection_id = ct.collection_id AND ct.lang = :displayLangId
        WHERE b.number = :bookNumber
            AND (
                :collectionCount = 0
                OR b.collection_id IN (:collectionIds)
            )
        ORDER BY b.number + 0
        """
    )
    suspend fun searchQuickBooks(
        bookNumber: String,
        collectionIds: List<Int>,
        collectionCount: Int,
        displayLangId: Int,
    ): List<BookSearchQuickResult>
}
