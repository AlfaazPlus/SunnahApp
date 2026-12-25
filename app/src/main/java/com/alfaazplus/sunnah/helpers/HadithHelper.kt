package com.alfaazplus.sunnah.helpers

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.stringPreferencesKey
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.dao.ExplanationHotdRow
import com.alfaazplus.sunnah.db.entities.v2.IdCodes
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithGradeType
import com.alfaazplus.sunnah.db.relations.HadithWithContents
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.models.HadithOfTheDay
import com.alfaazplus.sunnah.ui.models.HadithOfTheDayHolder
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class HadithGradeText(
    val type: HadithGradeType,
    val colors: Pair<Color, Color>,
    val label: String,
    val descriptions: List<String>,
)

object HadithHelper {
    const val PREBUILT_HADITHS_VERSION = 2
    const val PREBUILT_EXPLANATIONS_VERSION = 2

    private val hotdMutex = Mutex()

    val INCLUDED_COLLECTIONS: Set<String> = setOf(
        "bukhari",
        "muslim",
        "nasai",
        "abudawud",
        "tirmidhi",
        "ibnmajah",
        "malik",
        "riyadussalihin",
        "forty",
    )

    fun isIncludedCollection(id: String): Boolean {
        return INCLUDED_COLLECTIONS.contains(id)
    }

    fun getHadithGradeText(ctx: Context, grade: HadithGradeEntity): HadithGradeText? {
        val gradeType = grade.gradeType

        val [labelRes, descRes] = when (gradeType) {
            HadithGradeType.SAHIH -> R.string.hadith_grade_sahih to R.string.hadith_grade_sahih_desc
            HadithGradeType.SAHIH_MAQTU -> R.string.hadith_grade_sahih_maqtu to R.string.hadith_grade_sahih_maqtu_desc
            HadithGradeType.SAHIH_MARFU -> R.string.hadith_grade_sahih_marfu to R.string.hadith_grade_sahih_marfu_desc
            HadithGradeType.SAHIH_MAUQUF -> R.string.hadith_grade_sahih_mauquf to R.string.hadith_grade_sahih_mauquf_desc
            HadithGradeType.SAHIH_MAUQUF_MARFU -> R.string.hadith_grade_sahih_mauquf_marfu to R.string.hadith_grade_sahih_mauquf_marfu_desc
            HadithGradeType.SAHIH_MUTAWATIR -> R.string.hadith_grade_sahih_mutawatir to R.string.hadith_grade_sahih_mutawatir_desc
            HadithGradeType.HASAN -> R.string.hadith_grade_hasan to R.string.hadith_grade_hasan_desc
            HadithGradeType.HASAN_SAHIH -> R.string.hadith_grade_hasan_sahih to R.string.hadith_grade_hasan_sahih_desc
            HadithGradeType.HASAN_MAQTU -> R.string.hadith_grade_hasan_maqtu to R.string.hadith_grade_hasan_maqtu_desc
            HadithGradeType.HASAN_MAUQUF -> R.string.hadith_grade_hasan_mauquf to R.string.hadith_grade_hasan_mauquf_desc
            HadithGradeType.HASAN_LI_GHAIRIH -> R.string.hadith_grade_hasan_li_ghairih to R.string.hadith_grade_hasan_li_ghairih_desc
            HadithGradeType.DAIF -> R.string.hadith_grade_daif to R.string.hadith_grade_daif_desc
            HadithGradeType.DAIF_JIDDAN -> R.string.hadith_grade_daif_jiddan to R.string.hadith_grade_daif_jiddan_desc
            HadithGradeType.DAIF_MAQTU -> R.string.hadith_grade_daif_maqtu to R.string.hadith_grade_daif_maqtu_desc
            HadithGradeType.DAIF_MAQTU_MUNKAR -> R.string.hadith_grade_daif_maqtu_munkar to R.string.hadith_grade_daif_maqtu_munkar_desc
            HadithGradeType.DAIF_MARFU -> R.string.hadith_grade_daif_marfu to R.string.hadith_grade_daif_marfu_desc
            HadithGradeType.DAIF_MAUQUF -> R.string.hadith_grade_daif_mauquf to R.string.hadith_grade_daif_mauquf_desc
            HadithGradeType.DAIF_MUNKAR -> R.string.hadith_grade_daif_munkar to R.string.hadith_grade_daif_munkar_desc
            HadithGradeType.DAIF_MURSAL -> R.string.hadith_grade_daif_mursal to R.string.hadith_grade_daif_mursal_desc
            HadithGradeType.MAQTU -> R.string.hadith_grade_maqtu to R.string.hadith_grade_maqtu_desc
            HadithGradeType.MAUQUF -> R.string.hadith_grade_mauquf to R.string.hadith_grade_mauquf_desc
            HadithGradeType.MUNKAR -> R.string.hadith_grade_munkar to R.string.hadith_grade_munkar_desc
            HadithGradeType.MAWDU -> R.string.hadith_grade_mawdu to R.string.hadith_grade_mawdu_desc
            HadithGradeType.SHADH -> R.string.hadith_grade_shadh to R.string.hadith_grade_shadh_desc
            HadithGradeType.SHADH_ANHA -> R.string.hadith_grade_shadh_anha to R.string.hadith_grade_shadh_anha_desc
            HadithGradeType.SHADH_MAQTU -> R.string.hadith_grade_shadh_maqtu to R.string.hadith_grade_shadh_maqtu_desc
            HadithGradeType.OTHER -> return null
        }

        val texts = Pair(
            ctx.getString(labelRes),
            ctx.getString(descRes),
        )

        val colors = when {
            gradeType.type.startsWith("sahih") -> Color(76, 175, 80) to Color.White
            gradeType.type.startsWith("hasan") -> Color(157, 145, 43) to Color.Black
            gradeType.type.startsWith("daif") -> Color(244, 67, 54) to Color.White
            else -> Color(158, 11, 0) to Color.White
        }

        return HadithGradeText(
            type = gradeType,
            colors = colors,
            label = ctx.getString(R.string.hadith_grade_label_format, texts.first),
            descriptions = listOf(
                grade.label,
                texts.second,
            ).filter { it.isNotEmpty() },
        )
    }

    suspend fun getHadithOfTheDay(
        repo: ExplanationsRepository,
        hadithRepo: HadithRepository? = null,
        preferredLang: String? = null,
    ): HadithOfTheDay? = hotdMutex.withLock {
        try {
            val hotd = resolveHadithOfTheDayLocked(repo, preferredLang) ?: return@withLock null
            if (hadithRepo == null) return@withLock hotd

            val refLabel = runCatching {
                val linkedHadithId = repo.getFirstHadithLinkId(hotd.explanationId) ?: return@runCatching null
                hadithRepo.getHadithReferenceLabel(linkedHadithId, hotd.lang)
            }.getOrNull()

            if (refLabel.isNullOrBlank()) hotd else hotd.copy(referenceLabel = refLabel)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun resolveHadithOfTheDayLocked(
        repo: ExplanationsRepository,
        preferredLang: String?,
    ): HadithOfTheDay? {
        val hotdKey = stringPreferencesKey(Keys.HADITH_OF_THE_DAY)
        val recentKey = stringPreferencesKey(Keys.HADITH_OF_THE_DAY_RECENT)
        val raw = DataStoreManager.readFirst(hotdKey, "")
        val recentRaw = DataStoreManager.readFirst(recentKey, "")
        var holder = HadithOfTheDayHolder.parse(raw)
        val recentIds = HadithOfTheDayHolder.parseRecentIds(recentRaw)
        var dirty = false

        val requestedLang = preferredLang ?: ReaderPreferences.getHadithTranslation()
        val langChain = buildList(3) {
            add(requestedLang)
            if (requestedLang != "en") add("en")
            if (requestedLang != "ar") add("ar")
        }

        for (lang in langChain) {
            val cachedId = holder.idByLang[lang]
            if (cachedId != null) {
                val cachedRow = repo.getHotdByIdAndLang(cachedId, lang)
                if (cachedRow != null && repo.measureMainHadithLengthSafe(cachedRow) > 0) {
                    if (dirty) {
                        DataStoreManager.write(hotdKey, holder.toString())
                    }

                    return cachedRow.toHotd()
                }

                // Translation pack was likely deleted or row is unusable; drop only this lang.
                holder = holder.withoutLang(lang)
                dirty = true
            }

            // Prefer reusing an already-picked explanation ID for today if translated and usable.
            val reusedRow = findTranslatedCandidate(repo, holder, lang)
            if (reusedRow != null) {
                holder = holder.withEntry(lang, reusedRow.id)
                DataStoreManager.write(hotdKey, holder.toString())

                return reusedRow.toHotd()
            }

            // Otherwise pick a new optimal explanation avoiding recently shown IDs.
            val pickedRow = repo.pickOptimalHotdCandidate(
                lang = lang,
                excludeIds = recentIds,
            )
            if (pickedRow != null) {
                holder = holder.withEntry(lang, pickedRow.id)
                DataStoreManager.write(hotdKey, holder.toString())
                DataStoreManager.write(
                    recentKey,
                    HadithOfTheDayHolder.formatRecentWithPrepended(recentIds, pickedRow.id),
                )

                return pickedRow.toHotd()
            }
        }

        if (dirty) {
            DataStoreManager.write(hotdKey, holder.toString())
        }

        return null
    }

    private suspend fun findTranslatedCandidate(
        repo: ExplanationsRepository,
        holder: HadithOfTheDayHolder,
        lang: String,
    ): ExplanationHotdRow? {
        if (holder.idByLang.isEmpty()) return null

        val checked = IntArray(holder.idByLang.size)
        var checkedCount = 0

        for (candidateId in holder.idByLang.values) {
            if (HadithOfTheDayHolder.containsInt(checked, checkedCount, candidateId)) continue
            checked[checkedCount++] = candidateId

            val match = repo.getHotdByIdAndLang(candidateId, lang)
            if (match != null && repo.measureMainHadithLengthSafe(match) > 0) {
                return match
            }
        }

        return null
    }

    private fun ExplanationHotdRow.toHotd(): HadithOfTheDay = HadithOfTheDay(
        explanationId = id,
        lang = lang,
        gradeId = gradeId,
        blocks = blocks,
    )

    fun shareHadith(
        context: Context,
        hwc: HadithWithContents,
        collectionName: String?,
        bookName: String?,
        translationLangCode: String,
    ) {
        val langId = IdCodes.langCode(translationLangCode)
        val content = hwc.contents.firstOrNull { it.lang == langId } ?: return

        val textToShare = buildString {
            content.blocks.forEach {
                appendLine(it.text)
                appendLine()
            }

            appendLine("Reference:")
            appendLine("Hadith Number: ${hwc.hadith.number ?: ""}")

            if (!collectionName.isNullOrEmpty()) {
                appendLine(collectionName)
            }

            if (!bookName.isNullOrEmpty()) {
                appendLine("Book: $bookName")
            }
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, textToShare)
        }

        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.share_via))
        )
    }
}
