package com.alfaazplus.sunnah.db.entities.explanations

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Ignore
import androidx.room3.Index
import com.alfaazplus.sunnah.db.entities.v2.HadithBlock
import com.alfaazplus.sunnah.db.entities.v2.HadithBlocksCodec

@Entity(
    tableName = "explanation_translations",
    primaryKeys = ["explanation_id", "lang"],
    foreignKeys = [
        ForeignKey(
            entity = ExplanationEntity::class,
            parentColumns = ["id"],
            childColumns = ["explanation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["lang"], name = "idx_exp_tr_lang"),
    ],
)
data class ExplanationTranslationEntity(
    @ColumnInfo(name = "explanation_id")
    val explanationId: Int,
    @ColumnInfo(name = "lang")
    val lang: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "blocks")
    val blocksBlob: ByteArray,
    @ColumnInfo(name = "explanation")
    val explanation: String,
    @ColumnInfo(name = "hints_json")
    val hintsJson: String,
    @ColumnInfo(name = "grade_label")
    val gradeLabel: String,
    @ColumnInfo(name = "attribution")
    val attribution: String,
) {
    @get:Ignore
    val blocks: List<HadithBlock> by lazy {
        HadithBlocksCodec.decode(blocksBlob)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExplanationTranslationEntity) return false

        return explanationId == other.explanationId &&
            lang == other.lang &&
            title == other.title &&
            blocksBlob.contentEquals(other.blocksBlob) &&
            explanation == other.explanation &&
            hintsJson == other.hintsJson &&
            gradeLabel == other.gradeLabel &&
            attribution == other.attribution
    }

    override fun hashCode(): Int {
        var result = explanationId
        result = 31 * result + lang.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + blocksBlob.contentHashCode()
        result = 31 * result + explanation.hashCode()
        result = 31 * result + hintsJson.hashCode()
        result = 31 * result + gradeLabel.hashCode()
        result = 31 * result + attribution.hashCode()

        return result
    }
}
