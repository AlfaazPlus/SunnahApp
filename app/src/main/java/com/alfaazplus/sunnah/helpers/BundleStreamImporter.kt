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
import com.alfaazplus.sunnah.db.entities.v2.HadithBlocksCodec
import com.alfaazplus.sunnah.db.entities.v2.HadithContentEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeType
import com.alfaazplus.sunnah.db.entities.v2.HadithNarratorEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithReferenceEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithReferenceType
import com.alfaazplus.sunnah.db.entities.v2.HadithRelatedEntity
import com.alfaazplus.sunnah.db.entities.v2.IdCodes
import com.alfaazplus.sunnah.deliverable.v2.BundleEnvelope
import com.alfaazplus.sunnah.deliverable.v2.BundleHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.InputStream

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
 * Iterates length-delimited [BundleEnvelope] messages from [stream].
 *
 * When [pipelineCapacity] > 0, decodes envelopes on [Dispatchers.Default] into a bounded
 * [Channel] so gzip inflate + protobuf parsing overlap with SQLite writes on the consumer.
 * When [pipelineCapacity] <= 0, parses directly on the caller coroutine with zero extra overhead.
 */
private suspend fun forEachEnvelope(
    stream: InputStream,
    pipelineCapacity: Int,
    onEnvelope: suspend (BundleEnvelope) -> Unit,
) {
    if (pipelineCapacity <= 0) {
        while (true) {
            val envelope = BundleEnvelope.parseDelimitedFrom(stream) ?: break
            onEnvelope(envelope)
        }
        return
    }

    coroutineScope {
        val channel = Channel<BundleEnvelope>(capacity = pipelineCapacity)

        val producer = launch(Dispatchers.Default) {
            try {
                while (true) {
                    val envelope = BundleEnvelope.parseDelimitedFrom(stream) ?: break
                    channel.send(envelope)
                }
                channel.close()
            } catch (t: Throwable) {
                channel.close(t)
                throw t
            }
        }

        try {
            for (envelope in channel) {
                onEnvelope(envelope)
            }
        } finally {
            producer.cancel()
        }
    }
}

/**
 * Maps and inserts [rows] in bounded batches using a single reusable [ArrayList]
 * so peak memory stays capped to [batchSize] without `chunked()` slice copies.
 */
private suspend inline fun <T, E> insertBatched(
    rows: List<T>,
    batchSize: Int,
    insert: suspend (List<E>) -> Unit,
    map: (T) -> E?,
) {
    if (rows.isEmpty()) return

    val batch = ArrayList<E>(minOf(rows.size, batchSize))

    for (row in rows) {
        val entity = map(row) ?: continue
        batch.add(entity)

        if (batch.size >= batchSize) {
            insert(batch)
            batch.clear()
        }
    }

    if (batch.isNotEmpty()) {
        insert(batch)
    }
}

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
    batchConfig: BundleBatchConfig = DeviceProfile.DEFAULT_BATCHES,
    pipelineCapacity: Int = 0,
): BundleStreamMetadata {
    return importEnvelopeStream(
        stream = stream,
        label = "lang=$expectedLang",
        allowBaseTables = false,
        explanationsDatabase = explanationsDatabase,
        explanationsLangToClear = expectedLang,
        batchConfig = batchConfig,
        pipelineCapacity = pipelineCapacity,
        onHeaderValidated = { importDao.deleteTranslationData(IdCodes.langCode(expectedLang)) },
    )
}

/**
 * Imports the bundled base explanations [BundleEnvelope] stream into [ExplanationsDatabase].
 * Emitted rows arrive parent-before-child so SQLite foreign-key constraints hold.
 * Must be called inside a Room write transaction on this database.
 */
suspend fun ExplanationsDatabase.importExplanationsCorpusStream(
    stream: InputStream,
    batchConfig: BundleBatchConfig = DeviceProfile.DEFAULT_BATCHES,
    pipelineCapacity: Int = 0,
): BundleStreamMetadata {
    val startTime = System.currentTimeMillis()
    val dao = explanationsDao
    var header: BundleHeader? = null
    val blocksEncoder = HadithBlocksCodec.Encoder()

    try {
        forEachEnvelope(stream, pipelineCapacity) { envelope ->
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
            return@forEachEnvelope
        }

        when (envelope.chunkCase) {
            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORIES -> {
                insertBatched(
                    rows = envelope.explanationCategories.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertCategories(it) },
                ) { row ->
                    ExplanationCategoryEntity(
                        id = row.id,
                        parentId = if (row.hasParentId()) row.parentId else null,
                        count = row.count,
                    )
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATIONS -> {
                insertBatched(
                    rows = envelope.explanations.rowsList,
                    batchSize = batchConfig.hadith,
                    insert = { dao.insertExplanations(it) },
                ) { row ->
                    ExplanationEntity(
                        id = row.id,
                        gradeId = row.gradeId,
                        referencesRaw = row.referencesRaw,
                    )
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORY_LINKS -> {
                insertBatched(
                    rows = envelope.explanationCategoryLinks.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertCategoryLinks(it) },
                ) { row ->
                    ExplanationCategoryLinkEntity(
                        categoryId = row.categoryId,
                        explanationId = row.explanationId,
                    )
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_HADITH_LINKS -> {
                insertBatched(
                    rows = envelope.explanationHadithLinks.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertHadithLinks(it) },
                ) { row ->
                    ExplanationHadithLinkEntity(
                        explanationId = row.explanationId,
                        hadithId = row.hadithId,
                    )
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORY_TRANSLATIONS -> {
                insertBatched(
                    rows = envelope.explanationCategoryTranslations.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertCategoryTranslations(it) },
                ) { row ->
                    ExplanationCategoryTranslationEntity(
                        categoryId = row.categoryId,
                        lang = IdCodes.langString(row.lang),
                        title = row.title,
                    )
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_TRANSLATIONS -> {
                insertBatched(
                    rows = envelope.explanationTranslations.rowsList,
                    batchSize = batchConfig.content,
                    insert = { dao.insertTranslations(it) },
                ) { row ->
                    ExplanationTranslationEntity(
                        explanationId = row.explanationId,
                        lang = IdCodes.langString(row.lang),
                        title = row.title,
                        blocksBlob = blocksEncoder.encodeBinary(row.blocks.toByteArray()),
                        explanation = row.explanation,
                        hintsJson = row.hintsJson,
                        gradeLabel = row.gradeLabel,
                        attribution = row.attribution,
                    )
                }
            }

            else -> {
                Logger.d("BundleStreamImporter: skipping chunk ${envelope.chunkCase} (corpus=explanations)")
            }
        }
        }
    } finally {
        blocksEncoder.close()
    }

    val validHeader = header ?: throw BundleImportException(
        BundleErrorCode.CORRUPT_BUNDLE,
        "Empty explanations bundle stream",
    )

    Logger.d(
        "BundleStreamImporter: explanations corpus imported in ${System.currentTimeMillis() - startTime} ms " +
            "(pipeline=$pipelineCapacity, batches=${batchConfig.wide}/${batchConfig.hadith}/${batchConfig.content})"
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
    collectionKey: String,
    batchConfig: BundleBatchConfig = DeviceProfile.DEFAULT_BATCHES,
    pipelineCapacity: Int = 0,
): BundleStreamMetadata {
    return importEnvelopeStream(
        stream = stream,
        label = "corpus=$collectionKey",
        allowBaseTables = true,
        batchConfig = batchConfig,
        pipelineCapacity = pipelineCapacity,
        onHeaderValidated = {
            importDao.getCollectionIdByKey(collectionKey)?.let { id ->
                importDao.deleteCollectionData(id)
            }
        },
    )
}

private suspend fun HadithDatabase.importEnvelopeStream(
    stream: InputStream,
    label: String,
    allowBaseTables: Boolean,
    explanationsDatabase: ExplanationsDatabase? = null,
    explanationsLangToClear: String? = null,
    batchConfig: BundleBatchConfig = DeviceProfile.DEFAULT_BATCHES,
    pipelineCapacity: Int = 0,
    onHeaderValidated: suspend (BundleHeader) -> Unit,
): BundleStreamMetadata {
    val startTime = System.currentTimeMillis()
    val dao = importDao
    val expDao = explanationsDatabase?.explanationsDao
    var clearedExplanationsLang = false
    var explanationCategoryIds: IntArray? = null
    var explanationIds: IntArray? = null
    var skippedExplanationCategories = 0
    var skippedExplanations = 0
    var header: BundleHeader? = null
    val hadithIds = if (allowBaseTables) HashSet<Int>() else null
    val blocksEncoder = HadithBlocksCodec.Encoder()

    try {
        forEachEnvelope(stream, pipelineCapacity) { envelope ->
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
            return@forEachEnvelope
        }

        when (envelope.chunkCase) {
            BundleEnvelope.ChunkCase.COLLECTIONS -> if (allowBaseTables) {
                insertBatched(
                    rows = envelope.collections.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertCollections(it) },
                ) { row ->
                    CollectionEntity(
                        id = row.id,
                        key = row.key,
                        type = CollectionType.fromType(row.type),
                        sortOrder = row.sortOrder,
                        hasVolumes = row.hasVolumes,
                        hasBooks = row.hasBooks,
                        hasChapters = row.hasChapters,
                        numberingSource = row.numberingSource.nullIfBlank(),
                    )
                }
            }

            BundleEnvelope.ChunkCase.BOOKS -> if (allowBaseTables) {
                insertBatched(
                    rows = envelope.books.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertBooks(it) },
                ) { row ->
                    BookEntity(
                        id = row.id,
                        collectionId = row.collectionId,
                        number = row.number.nullIfBlank(),
                    )
                }
            }

            BundleEnvelope.ChunkCase.CHAPTERS -> if (allowBaseTables) {
                insertBatched(
                    rows = envelope.chapters.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertChapters(it) },
                ) { row ->
                    ChapterEntity(
                        id = row.id,
                        collectionId = row.collectionId,
                        bookId = row.bookId,
                        number = row.number.nullIfBlank(),
                    )
                }
            }

            BundleEnvelope.ChunkCase.HADITHS -> if (allowBaseTables) {
                insertBatched(
                    rows = envelope.hadiths.rowsList,
                    batchSize = batchConfig.hadith,
                    insert = { dao.insertHadiths(it) },
                ) { row ->
                    hadithIds?.add(row.id)
                    HadithEntity(
                        id = row.id,
                        collectionId = row.collectionId,
                        bookId = row.bookId,
                        chapterId = if (row.hasChapterId()) row.chapterId else null,
                        number = row.number.nullIfBlank(),
                    )
                }
            }

            BundleEnvelope.ChunkCase.COLLECTION_TRANSLATIONS -> {
                insertBatched(
                    rows = envelope.collectionTranslations.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertCollectionTranslations(it) },
                ) { row ->
                    CollectionTranslationEntity(
                        collectionId = row.collectionId,
                        lang = row.lang,
                        title = row.title.nullIfBlank(),
                        intro = row.intro.nullIfBlank(),
                        description = row.description.nullIfBlank(),
                    )
                }
            }

            BundleEnvelope.ChunkCase.BOOK_TRANSLATIONS -> {
                insertBatched(
                    rows = envelope.bookTranslations.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertBookTranslations(it) },
                ) { row ->
                    BookTranslationEntity(
                        bookId = row.bookId,
                        lang = row.lang,
                        title = row.title.nullIfBlank(),
                        intro = row.intro.nullIfBlank(),
                        preamble = row.preamble.nullIfBlank(),
                        notes = row.notes.nullIfBlank(),
                    )
                }
            }

            BundleEnvelope.ChunkCase.CHAPTER_TRANSLATIONS -> {
                insertBatched(
                    rows = envelope.chapterTranslations.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertChapterTranslations(it) },
                ) { row ->
                    ChapterTranslationEntity(
                        chapterId = row.chapterId,
                        lang = row.lang,
                        title = row.title.ifBlank { " " },
                        intro = row.intro.nullIfBlank(),
                    )
                }
            }

            BundleEnvelope.ChunkCase.HADITH_CONTENTS -> {
                insertBatched(
                    rows = envelope.hadithContents.rowsList,
                    batchSize = batchConfig.content,
                    insert = { dao.insertHadithContents(it) },
                ) { row ->
                    HadithContentEntity(
                        hadithId = row.hadithId,
                        lang = row.lang,
                        blocksBlob = blocksEncoder.encodeBinary(row.blocks.toByteArray()),
                    )
                }
            }

            BundleEnvelope.ChunkCase.HADITH_REFERENCES -> if (allowBaseTables) {
                insertBatched(
                    rows = envelope.hadithReferences.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertHadithReferences(it) },
                ) { row ->
                    try {
                        HadithReferenceEntity(
                            hadithId = row.hadithId,
                            type = HadithReferenceType.fromValue(row.type),
                            value = row.value,
                        )
                    } catch (e: Exception) {
                        Logger.d("BundleStreamImporter: skip hadith_reference ${row.hadithId} type=${row.type}: ${e.message}")
                        null
                    }
                }
            }

            BundleEnvelope.ChunkCase.HADITH_RELATED -> if (allowBaseTables && hadithIds != null) {
                insertBatched(
                    rows = envelope.hadithRelated.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertHadithRelated(it) },
                ) { row ->
                    // Drop cross-corpus edges whose target is not yet in this DB to satisfy Room FKs.
                    if (row.hadithId in hadithIds && row.relatedHadithId in hadithIds) {
                        HadithRelatedEntity(
                            hadithId = row.hadithId,
                            relatedHadithId = row.relatedHadithId,
                        )
                    } else {
                        null
                    }
                }
            }

            BundleEnvelope.ChunkCase.HADITH_GRADES -> {
                insertBatched(
                    rows = envelope.hadithGrades.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertHadithGrades(it) },
                ) { row ->
                    HadithGradeEntity(
                        hadithId = row.hadithId,
                        gradeType = HadithGradeType.fromValue(row.gradeId),
                        label = row.label,
                        lang = row.lang,
                    )
                }
            }

            BundleEnvelope.ChunkCase.HADITH_NARRATORS -> if (allowBaseTables) {
                insertBatched(
                    rows = envelope.hadithNarrators.rowsList,
                    batchSize = batchConfig.wide,
                    insert = { dao.insertHadithNarrators(it) },
                ) { row ->
                    HadithNarratorEntity(
                        hadithId = row.hadithId,
                        source = row.sourceValue,
                        narratorId = row.narratorId,
                        position = row.position,
                    )
                }
            }

            BundleEnvelope.ChunkCase.EXPLANATION_CATEGORY_TRANSLATIONS -> if (expDao != null) {
                if (!clearedExplanationsLang && explanationsLangToClear != null) {
                    expDao.deleteTranslationData(explanationsLangToClear)
                    clearedExplanationsLang = true
                }

                val rows = envelope.explanationCategoryTranslations.rowsList

                if (rows.isNotEmpty()) {
                    val validIds = explanationCategoryIds ?: expDao.getAllCategoryIds().also {
                        explanationCategoryIds = it
                    }

                    if (validIds.isEmpty()) {
                        skippedExplanationCategories += rows.size
                    } else {
                        insertBatched(
                            rows = rows,
                            batchSize = batchConfig.wide,
                            insert = { expDao.insertCategoryTranslations(it) },
                        ) { row ->
                            if (validIds.binarySearch(row.categoryId) < 0) {
                                skippedExplanationCategories++
                                null
                            } else {
                                ExplanationCategoryTranslationEntity(
                                    categoryId = row.categoryId,
                                    lang = IdCodes.langString(row.lang),
                                    title = row.title,
                                )
                            }
                        }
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
                    val validIds = explanationIds ?: expDao.getAllExplanationIds().also {
                        explanationIds = it
                    }

                    if (validIds.isEmpty()) {
                        skippedExplanations += rows.size
                    } else {
                        insertBatched(
                            rows = rows,
                            batchSize = batchConfig.content,
                            insert = { expDao.insertTranslations(it) },
                        ) { row ->
                            if (validIds.binarySearch(row.explanationId) < 0) {
                                skippedExplanations++
                                null
                            } else {
                                ExplanationTranslationEntity(
                                    explanationId = row.explanationId,
                                    lang = IdCodes.langString(row.lang),
                                    title = row.title,
                                    blocksBlob = blocksEncoder.encodeBinary(row.blocks.toByteArray()),
                                    explanation = row.explanation,
                                    hintsJson = row.hintsJson,
                                    gradeLabel = row.gradeLabel,
                                    attribution = row.attribution,
                                )
                            }
                        }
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
    } finally {
        blocksEncoder.close()
    }

    if (skippedExplanationCategories > 0 || skippedExplanations > 0) {
        Logger.d(
            "BundleStreamImporter: skipped $skippedExplanationCategories unknown explanation category " +
                "and $skippedExplanations unknown explanation translation row(s) ($label)"
        )
    }

    val validHeader = header ?: throw BundleImportException(
        BundleErrorCode.CORRUPT_BUNDLE,
        "Empty bundle stream ($label)",
    )

    Logger.d(
        "BundleStreamImporter: stream ($label) imported in ${System.currentTimeMillis() - startTime} ms " +
            "(pipeline=$pipelineCapacity, batches=${batchConfig.wide}/${batchConfig.hadith}/${batchConfig.content})"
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
