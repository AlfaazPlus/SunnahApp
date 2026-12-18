package com.alfaazplus.sunnah.repository.topics

import com.alfaazplus.sunnah.db.dao.TopicsDao
import com.alfaazplus.sunnah.db.entities.topics.TopicEntity
import com.alfaazplus.sunnah.db.entities.topics.TopicTranslationEntity
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.utils.reader.TranslationUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class TopicSummary(
    val id: Int,
    val parentId: Int?,
    val name: String,
    val image: String?,
    val directHadithCount: Int,
    val totalHadithCount: Int,
    val visibleChildCount: Int,
)

data class TopicDetail(
    val topic: TopicSummary,
    val breadcrumbs: List<TopicSummary>,
    val siblings: List<TopicSummary>,
    val subtopics: List<TopicSummary>,
    val directHadithUrns: List<Long>,
)

private class CachedTopicTree(
    val langCode: String,
    val byId: Map<Int, TopicSummary>,
    val visibleChildrenByParent: Map<Int?, List<TopicSummary>>,
)

class TopicsRepository(
    private val topicsDao: TopicsDao,
    private val hadithRepository: HadithRepository,
) {
    private val cacheMutex = Mutex()
    private var cachedTree: CachedTopicTree? = null

    suspend fun getRootTopics(langCode: String): List<TopicSummary> = withContext(Dispatchers.IO) {
        loadTree(langCode).visibleChildrenByParent[null].orEmpty()
    }

    suspend fun getTopicDetail(topicId: Int, langCode: String): TopicDetail? = withContext(Dispatchers.IO) {
        val tree = loadTree(langCode)
        val topic = tree.byId[topicId] ?: return@withContext null
        val siblings = if (topic.parentId != null) {
            tree.visibleChildrenByParent[topic.parentId].orEmpty()
        } else {
            emptyList()
        }
        val subtopics = tree.visibleChildrenByParent[topicId].orEmpty()
        val breadcrumbs = buildBreadcrumbs(tree, topic)
        val urns = if (topic.directHadithCount > 0) {
            topicsDao.getHadithUrnsForTopic(topicId)
        } else {
            emptyList()
        }

        TopicDetail(
            topic = topic,
            breadcrumbs = breadcrumbs,
            siblings = siblings,
            subtopics = subtopics,
            directHadithUrns = urns,
        )
    }

    suspend fun getHadithUrnsForTopicPaged(topicId: Int, limit: Int, offset: Int): List<Long> =
        withContext(Dispatchers.IO) {
            topicsDao.getHadithUrnsForTopicPaged(topicId, limit, offset)
        }

    suspend fun getTopicsForHadithUrn(hadithUrn: Long, langCode: String): List<TopicSummary> =
        withContext(Dispatchers.IO) {
            val ids = topicsDao.getTopicIdsForHadithUrn(hadithUrn)
            if (ids.isEmpty()) return@withContext emptyList()
            val tree = loadTree(langCode)
            ids.mapNotNull(tree.byId::get)
        }

    suspend fun searchTopics(query: String, langCode: String): List<TopicSummary> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.isEmpty()) return@withContext emptyList()

        val tree = loadTree(langCode)
        tree.byId.values
            .asSequence()
            .filter { it.totalHadithCount > 0 && it.name.contains(needle, ignoreCase = true) }
            .sortedBy { it.name }
            .toList()
    }

    suspend fun getHadithsForUrns(urns: List<Long>, langCode: String): List<HadithWithContents> =
        withContext(Dispatchers.IO) {
            hadithRepository.getHadithsByUrns(urns, langCode)
        }

    suspend fun resolveHadithIdsForUrns(urns: List<Long>): List<String> = withContext(Dispatchers.IO) {
        if (urns.isEmpty()) return@withContext emptyList()

        val idByUrn = HashMap<Long, String>(urns.size)
        for (chunk in urns.chunked(900)) {
            for (row in hadithRepository.dao.getHadithIdsByUrns(chunk)) {
                idByUrn[row.urn] = row.hadithId
            }
        }

        urns.mapNotNull(idByUrn::get).distinct()
    }

    suspend fun upsertTranslations(lang: String, translations: List<TopicTranslationEntity>) =
        withContext(Dispatchers.IO) {
            topicsDao.deleteTranslationsForLanguage(lang)
            if (translations.isNotEmpty()) {
                topicsDao.upsertTranslations(translations)
            }
            cacheMutex.withLock {
                if (cachedTree?.langCode == lang) {
                    cachedTree = null
                }
            }
        }

    suspend fun invalidateCache() {
        cacheMutex.withLock {
            cachedTree = null
        }
    }

    private suspend fun loadTree(langCode: String): CachedTopicTree = cacheMutex.withLock {
        val existing = cachedTree
        if (existing != null && existing.langCode == langCode) {
            return@withLock existing
        }

        val entities = topicsDao.getAllTopics()
        val langCodes = listOf(TranslationUtils.ENGLISH_LANG, langCode).distinct()
        val translations = topicsDao.getTranslationsForLanguages(langCodes)
        val countRows = topicsDao.getDirectHadithCounts()

        val localizedNameById = HashMap<Int, String>(entities.size)
        val fallbackNameById = HashMap<Int, String>(entities.size)

        for (tr in translations) {
            if (tr.lang == langCode && tr.name.isNotBlank()) {
                localizedNameById[tr.topicId] = tr.name
            } else if (tr.lang == TranslationUtils.ENGLISH_LANG && tr.name.isNotBlank()) {
                fallbackNameById[tr.topicId] = tr.name
            }
        }

        val directCountById = HashMap<Int, Int>(countRows.size)
        for (row in countRows) {
            directCountById[row.topicId] = row.hadithCount
        }

        val rawChildren = HashMap<Int?, MutableList<TopicEntity>>()
        for (entity in entities) {
            rawChildren.getOrPut(entity.parentId) { mutableListOf() }.add(entity)
        }

        val byId = HashMap<Int, TopicSummary>(entities.size)
        val visibleChildrenByParent = HashMap<Int?, List<TopicSummary>>()

        fun buildNode(entity: TopicEntity): TopicSummary {
            byId[entity.id]?.let { return it }

            val children = rawChildren[entity.id].orEmpty()
                .map(::buildNode)
                .filter { it.totalHadithCount > 0 }

            if (children.isNotEmpty()) {
                visibleChildrenByParent[entity.id] = children
            }

            val directCount = directCountById[entity.id] ?: 0
            val totalCount = directCount + children.sumOf { it.totalHadithCount }
            val name = localizedNameById[entity.id]
                ?: fallbackNameById[entity.id]
                ?: ""

            return TopicSummary(
                id = entity.id,
                parentId = entity.parentId,
                name = name,
                image = entity.image,
                directHadithCount = directCount,
                totalHadithCount = totalCount,
                visibleChildCount = children.size,
            ).also { byId[entity.id] = it }
        }

        val visibleRoots = rawChildren[null].orEmpty()
            .map(::buildNode)
            .filter { it.totalHadithCount > 0 }

        visibleChildrenByParent[null] = visibleRoots

        CachedTopicTree(
            langCode = langCode,
            byId = byId,
            visibleChildrenByParent = visibleChildrenByParent,
        ).also { cachedTree = it }
    }

    private fun buildBreadcrumbs(tree: CachedTopicTree, topic: TopicSummary): List<TopicSummary> {
        val chain = mutableListOf<TopicSummary>()
        var parentId = topic.parentId
        val visited = hashSetOf(topic.id)

        while (parentId != null && visited.add(parentId)) {
            val parent = tree.byId[parentId] ?: break
            chain.add(parent)
            parentId = parent.parentId
        }

        return chain.asReversed()
    }
}
