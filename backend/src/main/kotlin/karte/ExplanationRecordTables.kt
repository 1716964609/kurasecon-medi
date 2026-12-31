// 説明の記録の表（docs/kurasecon-medi-gaikokujin-v1.0.md の 6 章）
package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 説明の記録：訳した人（BR-468） */
enum class ExplanationRecordInterpretation { `医療通訳（対面）`, `医療通訳（電話）`, `医療通訳（ビデオ）`, 院内の職員, 家族や知人, 翻訳機器, 通訳なし }

/** 説明の記録：理解の確認 */
enum class ExplanationRecordUnderstanding { 確かめた, 確かめられなかった }

/** 説明の記録：患者の答え */
enum class ExplanationRecordDecision { 同意する, 同意しない, 考えたい }

/** 説明の記録：状態 */
enum class ExplanationRecordStatus { 下書き, 確定, 訂正済 }

@GraphQLDescription("一回の説明の記録。確定した後は変えられない（UC-101）。")
data class ExplanationRecord(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("外来受診") val sessionId: Long? = null,
    @GraphQLDescription("入院") val hospitalizationId: Long? = null,
    @GraphQLDescription("使った説明文書") val explanationFormId: Long,
    @GraphQLDescription("説明した医師") val explainedBy: Long,
    @GraphQLDescription("説明した相手（本人、または関係と氏名）") val listener: String,
    @GraphQLDescription("使った言語") val language: String,
    @GraphQLDescription("訳した人（BR-468）") val interpretation: ExplanationRecordInterpretation,
    @GraphQLDescription("訳した人の氏名か、会社と番号") val interpreterName: String? = null,
    @GraphQLDescription("医療通訳を使わなかった理由") val interpretationReason: String? = null,
    @GraphQLDescription("見せた日本語の文の写し") val shownJapanese: String,
    @GraphQLDescription("見せた、ほかの言語の文の写し") val shownTranslation: String? = null,
    @GraphQLDescription("書き足した内容") val addedText: String? = null,
    @GraphQLDescription("患者の答え（BR-471）") val patientWords: String? = null,
    @GraphQLDescription("理解の確認。下書きの間は空のことがある") val understanding: ExplanationRecordUnderstanding? = null,
    @GraphQLDescription("患者の答え") val decision: ExplanationRecordDecision? = null,
    @GraphQLDescription("同意しない理由、伝えたほかの方法。または、理解を確かめられなかった理由") val decisionReason: String? = null,
    @GraphQLDescription("署名の画像") val signatureFileId: Long? = null,
    @GraphQLDescription("始めた日時") val startedAt: OffsetDateTime,
    @GraphQLDescription("終えた日時") val endedAt: OffsetDateTime? = null,
    @GraphQLDescription("後から記録したか（BR-470）") val isLateEntry: Boolean,
    @GraphQLDescription("状態") val status: ExplanationRecordStatus,
    @GraphQLDescription("直す前の記録") val previousRecordId: Long? = null,
    @GraphQLDescription("直した理由") val correctionReason: String? = null,
    @get:GraphQLIgnore val pdfFileId: Long? = null,
)

object ExplanationRecordTable : RecordTable<ExplanationRecord>("explanation_record", "説明の記録") {
    val patientId = long("patient_id")
    val sessionId = long("session_id").nullable()
    val hospitalizationId = long("hospitalization_id").nullable()
    val explanationFormId = long("explanation_form_id")
    val explainedBy = long("explained_by")
    val listener = varchar("listener", 200)
    val language = varchar("language", 20)
    val interpretation = enumerationByName("interpretation", 20, ExplanationRecordInterpretation::class)
    val interpreterName = varchar("interpreter_name", 200).nullable()
    val interpretationReason = varchar("interpretation_reason", 500).nullable()
    val shownJapanese = text("shown_japanese")
    val shownTranslation = text("shown_translation").nullable()
    val addedText = text("added_text").nullable()
    val patientWords = text("patient_words").nullable()
    val understanding = enumerationByName("understanding", 20, ExplanationRecordUnderstanding::class).nullable()
    val decision = enumerationByName("decision", 20, ExplanationRecordDecision::class).nullable()
    val decisionReason = varchar("decision_reason", 1000).nullable()
    val signatureFileId = long("signature_file_id").nullable()
    val startedAt = timestampWithTimeZone("started_at")
    val endedAt = timestampWithTimeZone("ended_at").nullable()
    val isLateEntry = bool("is_late_entry")
    val status = enumerationByName("status", 20, ExplanationRecordStatus::class)
    val previousRecordId = long("previous_record_id").nullable()
    val correctionReason = varchar("correction_reason", 500).nullable()
    val pdfFileId = long("pdf_file_id").nullable()

    override fun idOf(record: ExplanationRecord) = record.id
    override fun read(row: ResultRow) = ExplanationRecord(
        row[id],
        row[patientId],
        row[sessionId],
        row[hospitalizationId],
        row[explanationFormId],
        row[explainedBy],
        row[listener],
        row[language],
        row[interpretation],
        row[interpreterName],
        row[interpretationReason],
        row[shownJapanese],
        row[shownTranslation],
        row[addedText],
        row[patientWords],
        row[understanding],
        row[decision],
        row[decisionReason],
        row[signatureFileId],
        row[startedAt],
        row[endedAt],
        row[isLateEntry],
        row[status],
        row[previousRecordId],
        row[correctionReason],
        row[pdfFileId],
    )
    override fun write(to: UpdateBuilder<*>, record: ExplanationRecord) {
        to[patientId] = record.patientId
        to[sessionId] = record.sessionId
        to[hospitalizationId] = record.hospitalizationId
        to[explanationFormId] = record.explanationFormId
        to[explainedBy] = record.explainedBy
        to[listener] = record.listener
        to[language] = record.language
        to[interpretation] = record.interpretation
        to[interpreterName] = record.interpreterName
        to[interpretationReason] = record.interpretationReason
        to[shownJapanese] = record.shownJapanese
        to[shownTranslation] = record.shownTranslation
        to[addedText] = record.addedText
        to[patientWords] = record.patientWords
        to[understanding] = record.understanding
        to[decision] = record.decision
        to[decisionReason] = record.decisionReason
        to[signatureFileId] = record.signatureFileId
        to[startedAt] = record.startedAt
        to[endedAt] = record.endedAt
        to[isLateEntry] = record.isLateEntry
        to[status] = record.status
        to[previousRecordId] = record.previousRecordId
        to[correctionReason] = record.correctionReason
        to[pdfFileId] = record.pdfFileId
    }
}
