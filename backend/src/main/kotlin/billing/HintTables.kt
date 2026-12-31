package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

@GraphQLDescription("算定ナビで、記録を書く職種、または知らせる職種")
enum class ResponsibleRole { 医師, 看護師, 療法士 }

/** 算定ルールに必要な記載：役割（BR-421） */
enum class RecordRequirementRole { 必要な記載, 行ったことを示す語句 }

/** 算定ルールに必要な記載：探す記録 */
enum class RecordRequirementRecordKind { 診療録, 看護記録, リハビリ記録, 手術記録, すべて }

@GraphQLDescription("算定ルールごとの、必要な記載と、行ったことを示す語句。")
data class RecordRequirement(
    val id: Long = 0,
    @GraphQLDescription("算定ルール") val calculationRuleId: Long,
    @GraphQLDescription("役割（BR-421）") val role: RecordRequirementRole,
    @GraphQLDescription("画面に示す名前（例：「治療計画の要点」）") val name: String,
    @GraphQLDescription("探す語句。1 行に一つ書き、どれか一つがあれば見つかったとする（BR-422）") val keywords: String,
    @GraphQLDescription("探す記録") val recordKind: RecordRequirementRecordKind,
    @GraphQLDescription("書く職種（BR-413）") val responsibleRole: ResponsibleRole,
    @GraphQLDescription("根拠（通知の項目、疑義解釈の問番号）") val source: String,
)

object RecordRequirementTable : RecordTable<RecordRequirement>("record_requirement", "必要な記載") {
    val calculationRuleId = long("calculation_rule_id")
    val role = enumerationByName("role", 20, RecordRequirementRole::class)
    val name = varchar("name", 200)
    val keywords = varchar("keywords", 1000)
    val recordKind = enumerationByName("record_kind", 20, RecordRequirementRecordKind::class)
    val responsibleRole = enumerationByName("responsible_role", 10, ResponsibleRole::class)
    val sourceColumn = varchar("source", 500)

    override fun idOf(record: RecordRequirement) = record.id
    override fun read(row: ResultRow) = RecordRequirement(
        row[id],
        row[calculationRuleId],
        row[role],
        row[name],
        row[keywords],
        row[recordKind],
        row[responsibleRole],
        row[sourceColumn],
    )
    override fun write(to: UpdateBuilder<*>, record: RecordRequirement) {
        to[calculationRuleId] = record.calculationRuleId
        to[role] = record.role
        to[name] = record.name
        to[keywords] = record.keywords
        to[recordKind] = record.recordKind
        to[responsibleRole] = record.responsibleRole
        to[sourceColumn] = record.source
    }
}

/** 手がかり：種類（BR-402） */
enum class CalculationHintKind { 記録の不足, 請求できないおそれ, 算定漏れのおそれ }

/** 手がかり：状態 */
enum class CalculationHintStatus { 表示中, 解消, 見送り }

/** 手がかり：見送りの答え（BR-408） */
enum class CalculationHintAnswer { 行っていない, 当てはまらない, 書いてある, このまま進める }

@GraphQLDescription("画面に示した手がかりの 1 件と、それへの答え。")
data class CalculationHint(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("外来の受診") val sessionId: Long? = null,
    @GraphQLDescription("入院") val hospitalizationId: Long? = null,
    @GraphQLDescription("診療日。続いているときは、最初の日") val serviceDate: LocalDate,
    @GraphQLDescription("続いているときの、最後の日（UC-091 A3）") val lastServiceDate: LocalDate? = null,
    @GraphQLDescription("同じ手がかりを見分ける文字列（BR-409）。問題の報告の hintKey と同じ") val hintKey: String,
    @GraphQLDescription("種類（BR-402）") val kind: CalculationHintKind,
    @GraphQLDescription("重要度") val severity: AccountingProblemReportSeverity,
    @GraphQLDescription("項目の診療行為のコード。医薬品の自院の手がかりでは空") val procedureCode: String? = null,
    @GraphQLDescription("根拠の算定ルール") val calculationRuleId: Long? = null,
    @GraphQLDescription("足りない記載") val recordRequirementId: Long? = null,
    @GraphQLDescription("示した文。後でルールが変わっても変えない") val message: String,
    @GraphQLDescription("示した根拠") val source: String,
    @GraphQLDescription("振り分けた職種") val responsibleRole: ResponsibleRole,
    @GraphQLDescription("状態") val status: CalculationHintStatus,
    @GraphQLDescription("見送りの答え（BR-408）") val answer: CalculationHintAnswer? = null,
    @GraphQLDescription("答えた職員") val answeredBy: Long? = null,
    @GraphQLDescription("答えた日時") val answeredAt: OffsetDateTime? = null,
    @GraphQLDescription("初めて示した日時") val shownAt: OffsetDateTime,
    @GraphQLDescription("解消した日時") val resolvedAt: OffsetDateTime? = null,
    @GraphQLDescription("根拠の自院の手がかり（UC-094）") val institutionHintRuleId: Long? = null,
)

object CalculationHintTable : RecordTable<CalculationHint>("calculation_hint", "手がかり") {
    val patientId = long("patient_id")
    val sessionId = long("session_id").nullable()
    val hospitalizationId = long("hospitalization_id").nullable()
    val serviceDate = date("service_date")
    val lastServiceDate = date("last_service_date").nullable()
    val hintKey = varchar("hint_key", 300)
    val kind = enumerationByName("kind", 20, CalculationHintKind::class)
    val severity = enumerationByName("severity", 20, AccountingProblemReportSeverity::class)
    val procedureCode = varchar("procedure_code", 9).nullable()
    val calculationRuleId = long("calculation_rule_id").nullable()
    val recordRequirementId = long("record_requirement_id").nullable()
    val message = varchar("message", 500)
    val sourceColumn = varchar("source", 500)
    val responsibleRole = enumerationByName("responsible_role", 10, ResponsibleRole::class)
    val status = enumerationByName("status", 10, CalculationHintStatus::class)
    val answer = enumerationByName("answer", 20, CalculationHintAnswer::class).nullable()
    val answeredBy = long("answered_by").nullable()
    val answeredAt = timestampWithTimeZone("answered_at").nullable()
    val shownAt = timestampWithTimeZone("shown_at")
    val resolvedAt = timestampWithTimeZone("resolved_at").nullable()
    val institutionHintRuleId = long("institution_hint_rule_id").nullable()

    override fun idOf(record: CalculationHint) = record.id
    override fun read(row: ResultRow) = CalculationHint(
        row[id],
        row[patientId],
        row[sessionId],
        row[hospitalizationId],
        row[serviceDate],
        row[lastServiceDate],
        row[hintKey],
        row[kind],
        row[severity],
        row[procedureCode],
        row[calculationRuleId],
        row[recordRequirementId],
        row[message],
        row[sourceColumn],
        row[responsibleRole],
        row[status],
        row[answer],
        row[answeredBy],
        row[answeredAt],
        row[shownAt],
        row[resolvedAt],
        row[institutionHintRuleId],
    )
    override fun write(to: UpdateBuilder<*>, record: CalculationHint) {
        to[patientId] = record.patientId
        to[sessionId] = record.sessionId
        to[hospitalizationId] = record.hospitalizationId
        to[serviceDate] = record.serviceDate
        to[lastServiceDate] = record.lastServiceDate
        to[hintKey] = record.hintKey
        to[kind] = record.kind
        to[severity] = record.severity
        to[procedureCode] = record.procedureCode
        to[calculationRuleId] = record.calculationRuleId
        to[recordRequirementId] = record.recordRequirementId
        to[message] = record.message
        to[sourceColumn] = record.source
        to[responsibleRole] = record.responsibleRole
        to[status] = record.status
        to[answer] = record.answer
        to[answeredBy] = record.answeredBy
        to[answeredAt] = record.answeredAt
        to[shownAt] = record.shownAt
        to[resolvedAt] = record.resolvedAt
        to[institutionHintRuleId] = record.institutionHintRuleId
    }
}
