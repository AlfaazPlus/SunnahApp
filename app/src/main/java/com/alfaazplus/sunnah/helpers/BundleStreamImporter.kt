package com.alfaazplus.sunnah.helpers

import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.api.models.ResourceFormats
import com.alfaazplus.sunnah.db.databases.ExplanationsDatabase
import com.alfaazplus.sunnah.db.databases.HadithDatabase
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryLinkEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationCategoryTranslationEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationHadithLinkEntity
import com.alfaazplus.sunnah.db.entities.explanations.ExplanationTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.BookEntity
import com.alfaazplus.sunnah.db.entities.v2.BookTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.ChapterEntity
import com.alfaazplus.sunnah.db.entities.v2.ChapterTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.CollectionEntity
import com.alfaazplus.sunnah.db.entities.v2.CollectionTranslationEntity
import com.alfaazplus.sunnah.db.entities.v2.CollectionType
import com.alfaazplus.sunnah.db.entities.v2.HadithContentEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeType
import com.alfaazplus.sunnah.db.entities.v2.HadithNarratorEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithReferenceEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithReferenceType
import com.alfaazplus.sunnah.db.entities.v2.HadithRelatedEntity
import com.alfaazplus.sunnah.deliverable.v2.BundleEnvelope
import com.alfaazplus.sunnah.deliverable.v2.BundleHeader
import java.io.InputStream

private const val STREAM_BATCH_WIDE = 400
private const val STREAM_BATCH_HADITH = 150
private const val STREAM_BATCH_CONTENT = 50

enum class BundleErrorCode(val key: String) {
    APP_UPDATE_REQUIRED("app_update_required"),
    UNSUPPORTED_FORMAT("unsupported_format"),
    UNSUPPORTED_SCHEMA("unsupported_schema"),
    CHECKSUM_MISMATCH("checksum_mismatch"),
    INSUFFICIENT_STORAGE("insufficient_storage"),
    CORRUPT_BUNDLE("corrupt_bundle"),
    NETWORK_ERROR("network_error"),
    UNKNOWN("unknown"),
    ;

    companion object {
        fun fromKey(key: String?): BundleErrorCode {
            return entries.firstOrNull { it.key == key } ?: UNKNOWN
        }
    }
}

class BundleImportException(
    val code: BundleErrorCode,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

data class BundleStreamMetadata(
    val schemaVersion: Int,
    val contentVersion: Int,
    val blocksVersion: Int,
    val sections: Map<String, Int>,
)

private fun String?.nullIfBlank(): String? = this?.takeIf { it.isNotBlank() }

/**
 * Imports a length-delimited translation [BundleEnvelope] stream directly into [database]
 * one batch at a time so peak memory stays flat regardless of total bundle size.
 *
 * Stream contract:
 * - The first envelope must be [BundleEnvelope.ChunkCase.HEADER]; it is validated before any
 *   existing rows for [expectedLang] are deleted.
 * - Unknown future `oneof` chunk tags decode as `CHUNK_NOT_SET` and are skipped safely.
 * - Must be called inside a Room write transaction so partial or failed imports roll back cleanly.
 */
suspend fun HadithDatabase.importBundleStream(
    stream: InputStream,
    expectedLang: String,
    explanationsDatabase: ExplanationsDatabase? = null,
): BundleStreamMetadata {
    return importEnvelopeStream(
        stream = stream,
        label = "lang=$expectedLang",
        allowBaseTables = false,
        explanationsDatabase = explanationsDatabase,
        explanationsLangToClear = expectedLang,
        onHeaderValidated = { importDao.deleteTranslationData(expectedLang) },
    )
}

/**
 * Imports the bundled base explanations [BundleEnvelope] stream into [ExplanationsDatabase].
 * Emitted rows arrive parent-before-child so SQLite foreign-key constraints hold.
 * Must be called inside a Room write transaction on this database.
 */
suspend fun ExplanationsDatabase.importExplanationsCorpusStream(
    stream: InputStream,
): BundleStreamMetadata {
    val dao = explanationsDao
    var header: BundleHeader? = null

    while (true) {
        val envelope = BundleEnvelope.parseDelimitedFrom(stream) ?: break

        if (header == null) {
            if (envelope.chunkCase != BundleEnvelope.ChunkCase.HEADER) {
                throw BundleImportException(
                    BundleErrorCode.CORRUPT_BUNDLE,
                    "Explanations stream did not begin with BundleHeader",
                )
            }

            val parsedHeader = envelope.header
            validateHeader(parsedHeader)
            header = parsedHeader
            dao.deleteAllBaseData()
            continue
        }

        when (envelope.chunkCase) {
            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORIES -> {
                val rows = envelope.explanationCategories.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ExplanationCategoryEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ExplanationCategoryEntity(
                                id = row.id,
                                parentId = if (row.hasParentId()) row.parentId else null,
                                count = row.count,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertCategories(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATIONS -> {
                val rows = envelope.explanations.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ExplanationEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ExplanationEntity(
                                id = row.id,
                                gradeId = row.gradeId,
                                referencesRaw = row.referencesRaw,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_HADITH)) {
                        dao.insertExplanations(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORY_LINKS -> {
                val rows = envelope.explanationCategoryLinks.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ExplanationCategoryLinkEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ExplanationCategoryLinkEntity(
                                categoryId = row.categoryId,
                                explanationId = row.explanationId,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertCategoryLinks(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_HADITH_LINKS -> {
                val rows = envelope.explanationHadithLinks.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ExplanationHadithLinkEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ExplanationHadithLinkEntity(
                                explanationId = row.explanationId,
                                hadithId = row.hadithId,
                                urn = if (row.hasUrn()) row.urn else null,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertHadithLinks(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORY_TRANSLATIONS -> {
                val rows = envelope.explanationCategoryTranslations.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ExplanationCategoryTranslationEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ExplanationCategoryTranslationEntity(
                                categoryId = row.categoryId,
                                lang = row.lang,
                                title = row.title,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertCategoryTranslations(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_TRANSLATIONS -> {
                val rows = envelope.explanationTranslations.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ExplanationTranslationEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ExplanationTranslationEntity(
                                explanationId = row.explanationId,
                                lang = row.lang,
                                title = row.title,
                                blocksJson = row.blocksJson,
                                explanation = row.explanation,
                                hintsJson = row.hintsJson,
                                gradeLabel = row.gradeLabel,
                                attribution = row.attribution,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_CONTENT)) {
                        dao.insertTranslations(chunk)
                    }
                }
            }

            else -> {
                Logger.d("BundleStreamImporter: skipping chunk ${envelope.chunkCase} (corpus=explanations)")
            }
        }
    }

    val validHeader = header ?: throw BundleImportException(
        BundleErrorCode.CORRUPT_BUNDLE,
        "Empty explanations bundle stream",
    )

    return BundleStreamMetadata(
        schemaVersion = validHeader.schemaVersion,
        contentVersion = validHeader.contentVersion,
        blocksVersion = validHeader.blocksVersion,
        sections = validHeader.sectionsMap,
    )
}

/**
 * Imports a length-delimited base corpus [BundleEnvelope] stream (used for prebuilt assets).
 *
 * Emitted parent tables must arrive before child tables (collections -> books -> chapters ->
 * hadiths -> dependents) so SQLite foreign-key constraints hold.
 * Must be called inside a Room write transaction.
 */
suspend fun HadithDatabase.importCorpusStream(
    stream: InputStream,
    collectionId: String,
): BundleStreamMetadata {
    return importEnvelopeStream(
        stream = stream,
        label = "corpus=$collectionId",
        allowBaseTables = true,
        onHeaderValidated = { importDao.deleteCollectionData(collectionId) },
    )
}

private suspend fun HadithDatabase.importEnvelopeStream(
    stream: InputStream,
    label: String,
    allowBaseTables: Boolean,
    explanationsDatabase: ExplanationsDatabase? = null,
    explanationsLangToClear: String? = null,
    onHeaderValidated: suspend (BundleHeader) -> Unit,
): BundleStreamMetadata {
    val dao = importDao
    val expDao = explanationsDatabase?.explanationsDao
    var clearedExplanationsLang = false
    var header: BundleHeader? = null
    val hadithIds = if (allowBaseTables) HashSet<String>() else null

    while (true) {
        val envelope = BundleEnvelope.parseDelimitedFrom(stream) ?: break

        if (header == null) {
            if (envelope.chunkCase != BundleEnvelope.ChunkCase.HEADER) {
                throw BundleImportException(
                    BundleErrorCode.CORRUPT_BUNDLE,
                    "Stream ($label) did not begin with BundleHeader",
                )
            }

            val parsedHeader = envelope.header
            validateHeader(parsedHeader)
            header = parsedHeader
            onHeaderValidated(parsedHeader)
            continue
        }

        when (envelope.chunkCase) {
            BundleEnvelope.ChunkCase.COLLECTIONS -> if (allowBaseTables) {
                val rows = envelope.collections.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<CollectionEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            CollectionEntity(
                                id = row.id,
                                type = CollectionType.fromType(row.type),
                                sortOrder = row.sortOrder,
                                hasVolumes = row.hasVolumes,
                                hasBooks = row.hasBooks,
                                hasChapters = row.hasChapters,
                                numberingSource = row.numberingSource.nullIfBlank(),
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertCollections(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.BOOKS -> if (allowBaseTables) {
                val rows = envelope.books.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<BookEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            BookEntity(
                                id = row.id,
                                collectionId = row.collectionId,
                                number = row.number.nullIfBlank(),
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertBooks(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.CHAPTERS -> if (allowBaseTables) {
                val rows = envelope.chapters.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ChapterEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ChapterEntity(
                                id = row.id,
                                collectionId = row.collectionId,
                                bookId = row.bookId,
                                number = row.number.nullIfBlank(),
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertChapters(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.HADITHS -> if (allowBaseTables) {
                val rows = envelope.hadiths.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<HadithEntity>(rows.size)
                    for (row in rows) {
                        hadithIds?.add(row.id)
                        entities.add(
                            HadithEntity(
                                id = row.id,
                                urn = if (row.hasUrn()) row.urn else null,
                                collectionId = row.collectionId,
                                bookId = row.bookId,
                                chapterId = if (row.hasChapterId()) row.chapterId.nullIfBlank() else null,
                                number = row.number.nullIfBlank(),
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_HADITH)) {
                        dao.insertHadiths(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.COLLECTION_TRANSLATIONS -> {
                val rows = envelope.collectionTranslations.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<CollectionTranslationEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            CollectionTranslationEntity(
                                collectionId = row.collectionId,
                                lang = row.lang,
                                title = row.title.nullIfBlank(),
                                intro = row.intro.nullIfBlank(),
                                description = row.description.nullIfBlank(),
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertCollectionTranslations(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.BOOK_TRANSLATIONS -> {
                val rows = envelope.bookTranslations.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<BookTranslationEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            BookTranslationEntity(
                                bookId = row.bookId,
                                lang = row.lang,
                                title = row.title.nullIfBlank(),
                                intro = row.intro.nullIfBlank(),
                                preamble = row.preamble.nullIfBlank(),
                                notes = row.notes.nullIfBlank(),
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertBookTranslations(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.CHAPTER_TRANSLATIONS -> {
                val rows = envelope.chapterTranslations.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ChapterTranslationEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ChapterTranslationEntity(
                                chapterId = row.chapterId,
                                lang = row.lang,
                                title = row.title.ifBlank { " " },
                                intro = row.intro.nullIfBlank(),
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertChapterTranslations(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.HADITH_CONTENTS -> {
                val rows = envelope.hadithContents.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<HadithContentEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            HadithContentEntity(
                                hadithId = row.hadithId,
                                lang = row.lang,
                                blocksJson = row.blocksJson,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_CONTENT)) {
                        dao.insertHadithContents(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.HADITH_REFERENCES -> if (allowBaseTables) {
                val rows = envelope.hadithReferences.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<HadithReferenceEntity>(rows.size)
                    for (row in rows) {
                        try {
                            entities.add(
                                HadithReferenceEntity(
                                    hadithId = row.hadithId,
                                    type = HadithReferenceType.fromValue(row.type),
                                    value = row.value,
                                )
                            )
                        } catch (e: Exception) {
                            Logger.d("BundleStreamImporter: skip hadith_reference ${row.hadithId} type=${row.type}: ${e.message}")
                        }
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertHadithReferences(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.HADITH_RELATED -> if (allowBaseTables && hadithIds != null) {
                val rows = envelope.hadithRelated.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<HadithRelatedEntity>(rows.size)
                    for (row in rows) {
                        // Drop cross-corpus edges whose target is not yet in this DB to satisfy Room FKs.
                        if (row.hadithId in hadithIds && row.relatedHadithId in hadithIds) {
                            entities.add(
                                HadithRelatedEntity(
                                    hadithId = row.hadithId,
                                    relatedHadithId = row.relatedHadithId,
                                )
                            )
                        }
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertHadithRelated(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.HADITH_GRADES -> {
                val rows = envelope.hadithGrades.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<HadithGradeEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            HadithGradeEntity(
                                hadithId = row.hadithId,
                                gradeType = HadithGradeType.fromValue(row.gradeId),
                                label = row.label,
                                lang = row.lang,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertHadithGrades(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.HADITH_NARRATORS -> if (allowBaseTables) {
                val rows = envelope.hadithNarrators.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<HadithNarratorEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            HadithNarratorEntity(
                                hadithId = row.hadithId,
                                source = row.source,
                                narratorId = row.narratorId,
                                position = row.position,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        dao.insertHadithNarrators(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORY_TRANSLATIONS -> if (expDao != null) {
                if (!clearedExplanationsLang && explanationsLangToClear != null) {
                    expDao.deleteTranslationData(explanationsLangToClear)
                    clearedExplanationsLang = true
                }
                val rows = envelope.explanationCategoryTranslations.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ExplanationCategoryTranslationEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ExplanationCategoryTranslationEntity(
                                categoryId = row.categoryId,
                                lang = row.lang,
                                title = row.title,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_WIDE)) {
                        expDao.insertCategoryTranslations(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_TRANSLATIONS -> if (expDao != null) {
                if (!clearedExplanationsLang && explanationsLangToClear != null) {
                    expDao.deleteTranslationData(explanationsLangToClear)
                    clearedExplanationsLang = true
                }
                val rows = envelope.explanationTranslations.rowsList
                if (rows.isNotEmpty()) {
                    val entities = ArrayList<ExplanationTranslationEntity>(rows.size)
                    for (row in rows) {
                        entities.add(
                            ExplanationTranslationEntity(
                                explanationId = row.explanationId,
                                lang = row.lang,
                                title = row.title,
                                blocksJson = row.blocksJson,
                                explanation = row.explanation,
                                hintsJson = row.hintsJson,
                                gradeLabel = row.gradeLabel,
                                attribution = row.attribution,
                            )
                        )
                    }
                    for (chunk in entities.chunked(STREAM_BATCH_CONTENT)) {
                        expDao.insertTranslations(chunk)
                    }
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORIES,
            BundleEnvelope.ChunkCase.EXPLANATIONS,
            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORY_LINKS,
            BundleEnvelope.ChunkCase.EXPLANATION_HADITH_LINKS,
            -> {
                Logger.d("BundleStreamImporter: skipping base explanation chunk ${envelope.chunkCase} ($label)")
            }

            BundleEnvelope.ChunkCase.HEADER -> {
                Logger.d("BundleStreamImporter: ignoring duplicate header chunk ($label)")
            }

            BundleEnvelope.ChunkCase.CHUNK_NOT_SET, null -> {
                // Unknown future chunk types decode as CHUNK_NOT_SET; skip safely.
                Logger.d("BundleStreamImporter: skipping unknown chunk ($label)")
            }
        }
    }

    val validHeader = header ?: throw BundleImportException(
        BundleErrorCode.CORRUPT_BUNDLE,
        "Empty bundle stream ($label)",
    )

    return BundleStreamMetadata(
        schemaVersion = validHeader.schemaVersion,
        contentVersion = validHeader.contentVersion,
        blocksVersion = validHeader.blocksVersion,
        sections = validHeader.sectionsMap,
    )
}

/**
 * Validates stream-level compatibility before deleting or inserting any database rows.
 * Rejects incompatible `blocks_version` so older builds never import JSON shapes they cannot render.
 */
private fun validateHeader(header: BundleHeader) {
    if (header.schemaVersion !in ResourceFormats.SUPPORTED_SCHEMA_VERSIONS) {
        throw BundleImportException(
            BundleErrorCode.UNSUPPORTED_SCHEMA,
            "Unsupported stream schema_version=${header.schemaVersion} (supported ${ResourceFormats.SUPPORTED_SCHEMA_VERSIONS})",
        )
    }

    if (header.blocksVersion > ResourceFormats.SUPPORTED_BLOCKS_VERSION) {
        throw BundleImportException(
            BundleErrorCode.APP_UPDATE_REQUIRED,
            "Bundle requires newer blocks_version=${header.blocksVersion} (supported ${ResourceFormats.SUPPORTED_BLOCKS_VERSION})",
        )
    }
}
