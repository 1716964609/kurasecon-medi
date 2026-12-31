package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 自院の手がかり：状態 */
enum class InstitutionHintRuleStatus { 下書き, 有効, 停止 }

@GraphQLDescription("減点または返戻から作った、自院だけの手がかり。知らせるだけで、算定には使わない（BR-425）。")
data class InstitutionHintRule(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("元になった減点") val reviewAdjustmentId: Long? = null,
    @GraphQLDescription("元になった返戻の理由") val returnReasonId: Long? = null,
    @GraphQLDescription("対象の診療行為のコード") val procedureCode: String? = null,
    @GraphQLDescription("対象の医薬品のコード") val medicineCode: String? = null,
    @GraphQLDescription("知らせる条件。算定ルールと同じ「名前=値」で書き、すべてを満たすときに知らせる") val requirement: String,
    @GraphQLDescription("知らせる文（BR-426）") val message: String,
    @GraphQLDescription("知らせる職種") val responsibleRole: ResponsibleRole,
    @GraphQLDescription("状態") val status: InstitutionHintRuleStatus,
    @GraphQLDescription("内容を確かめた医師") val checkedBy: Long? = null,
    @GraphQLDescription("知らせ始める日") val validFrom: LocalDate? = null,
    @GraphQLDescription("止めた日。この日までは示す") val stoppedOn: LocalDate? = null,
    @GraphQLDescription("止めた理由") val stopReason: String? = null,
    @GraphQLDescription("登録した職員") val registeredBy: Long,
    @GraphQLDescription("登録した日時") val registeredAt: OffsetDateTime,
)

object InstitutionHintRuleTable : RecordTable<InstitutionHintRule>("institution_hint_rule", "自院の手がかり") {
    val medicalInstitutionId = long("medical_institution_id")
    val reviewAdjustmentId = long("review_adjustment_id").nullable()
    val returnReasonId = long("return_reason_id").nullable()
    val procedureCode = varchar("procedure_code", 9).nullable()
    val medicineCode = varchar("medicine_code", 9).nullable()
    val requirement = varchar("requirement", 1000)
    val message = varchar("message", 300)
    val responsibleRole = enumerationByName("responsible_role", 10, ResponsibleRole::class)
    val status = enumerationByName("status", 10, InstitutionHintRuleStatus::class)
    val checkedBy = long("checked_by").nullable()
    val validFrom = date("valid_from").nullable()
    val stoppedOn = date("stopped_on").nullable()
    val stopReason = varchar("stop_reason", 500).nullable()
    val registeredBy = long("registered_by")
    val registeredAt = timestampWithTimeZone("registered_at")

    override fun idOf(record: InstitutionHintRule) = record.id
    override fun read(row: ResultRow) = InstitutionHintRule(
        row[id],
        row[medicalInstitutionId],
        row[reviewAdjustmentId],
        row[returnReasonId],
        row[procedureCode],
        row[medicineCode],
        row[requirement],
        row[message],
        row[responsibleRole],
        row[status],
        row[checkedBy],
        row[validFrom],
        row[stoppedOn],
        row[stopReason],
        row[registeredBy],
        row[registeredAt],
    )
    override fun write(to: UpdateBuilder<*>, record: InstitutionHintRule) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[reviewAdjustmentId] = record.reviewAdjustmentId
        to[returnReasonId] = record.returnReasonId
        to[procedureCode] = record.procedureCode
        to[medicineCode] = record.medicineCode
        to[requirement] = record.requirement
        to[message] = record.message
        to[responsibleRole] = record.responsibleRole
        to[status] = record.status
        to[checkedBy] = record.checkedBy
        to[validFrom] = record.validFrom
        to[stoppedOn] = record.stoppedOn
        to[stopReason] = record.stopReason
        to[registeredBy] = record.registeredBy
        to[registeredAt] = record.registeredAt
    }
}
