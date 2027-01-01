// 費用の見込みの表（docs/kurasecon-medi-gaikokujin-v1.0.md の 6 章）
package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 費用の見込み：患者の答え */
enum class CostEstimateAnswer { 進める, 医師と相談する, 考えたい }

@GraphQLDescription("日本の公的な保険がない患者の、1 点の単価（BR-479）。")
data class SelfPayStandard(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("1 点の単価（円）") val yenPerPoint: BigDecimal,
    @GraphQLDescription("開始日") val validFrom: LocalDate,
    @GraphQLDescription("終了日") val validTo: LocalDate? = null,
)

object SelfPayStandardTable : RecordTable<SelfPayStandard>("self_pay_standard", "保険のない患者の単価") {
    val medicalInstitutionId = long("medical_institution_id")
    val yenPerPoint = decimal("yen_per_point", 10, 2)
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()

    override fun idOf(record: SelfPayStandard) = record.id
    override fun read(row: ResultRow) = SelfPayStandard(
        row[id],
        row[medicalInstitutionId],
        row[yenPerPoint],
        row[validFrom],
        row[validTo],
    )
    override fun write(to: UpdateBuilder<*>, record: SelfPayStandard) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[yenPerPoint] = record.yenPerPoint
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
    }
}

/** 請求の計算に使った、自院の単価。確定した請求の額を、後から登録した単価で変えないために残す（BR-479） */
data class InvoiceSelfPayStandard(val id: Long = 0, val invoiceId: Long, val selfPayStandardId: Long, val lastUsedOn: LocalDate)

object InvoiceSelfPayStandardTable : RecordTable<InvoiceSelfPayStandard>("invoice_self_pay_standard", "請求の計算に使った単価") {
    val invoiceId = long("invoice_id")
    val selfPayStandardId = long("self_pay_standard_id")
    val lastUsedOn = date("last_used_on")

    override fun idOf(record: InvoiceSelfPayStandard) = record.id
    override fun read(row: ResultRow) = InvoiceSelfPayStandard(row[id], row[invoiceId], row[selfPayStandardId], row[lastUsedOn])
    override fun write(to: UpdateBuilder<*>, record: InvoiceSelfPayStandard) {
        to[invoiceId] = record.invoiceId
        to[selfPayStandardId] = record.selfPayStandardId
        to[lastUsedOn] = record.lastUsedOn
    }
}

@GraphQLDescription("患者に伝えた費用の見込み（UC-103）。")
data class CostEstimate(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("外来受診") val sessionId: Long? = null,
    @GraphQLDescription("入院") val hospitalizationId: Long? = null,
    @GraphQLDescription("試算した額（円）") val calculatedAmount: BigDecimal,
    @GraphQLDescription("伝えた幅の下（円）") val lowAmount: BigDecimal,
    @GraphQLDescription("伝えた幅の上（円）") val highAmount: BigDecimal,
    @GraphQLDescription("含まれるもの") val contents: String,
    @GraphQLDescription("使った言語") val language: String,
    @GraphQLDescription("伝えた職員") val presentedBy: Long,
    @GraphQLDescription("伝えた日時") val presentedAt: OffsetDateTime,
    @GraphQLDescription("患者の答え") val answer: CostEstimateAnswer,
    /** 使った単価。日本の公的な保険がない患者だけ */
    @get:GraphQLIgnore val selfPayStandardId: Long? = null,
)

object CostEstimateTable : RecordTable<CostEstimate>("cost_estimate", "費用の見込み") {
    val patientId = long("patient_id")
    val sessionId = long("session_id").nullable()
    val hospitalizationId = long("hospitalization_id").nullable()
    val calculatedAmount = decimal("calculated_amount", 10, 2)
    val lowAmount = decimal("low_amount", 10, 2)
    val highAmount = decimal("high_amount", 10, 2)
    val contents = varchar("contents", 1000)
    val language = varchar("language", 20)
    val presentedBy = long("presented_by")
    val presentedAt = timestampWithTimeZone("presented_at")
    val answer = enumerationByName("answer", 20, CostEstimateAnswer::class)
    val selfPayStandardId = long("self_pay_standard_id").nullable()

    override fun idOf(record: CostEstimate) = record.id
    override fun read(row: ResultRow) = CostEstimate(
        row[id],
        row[patientId],
        row[sessionId],
        row[hospitalizationId],
        row[calculatedAmount],
        row[lowAmount],
        row[highAmount],
        row[contents],
        row[language],
        row[presentedBy],
        row[presentedAt],
        row[answer],
        row[selfPayStandardId],
    )
    override fun write(to: UpdateBuilder<*>, record: CostEstimate) {
        to[patientId] = record.patientId
        to[sessionId] = record.sessionId
        to[hospitalizationId] = record.hospitalizationId
        to[calculatedAmount] = record.calculatedAmount
        to[lowAmount] = record.lowAmount
        to[highAmount] = record.highAmount
        to[contents] = record.contents
        to[language] = record.language
        to[presentedBy] = record.presentedBy
        to[presentedAt] = record.presentedAt
        to[answer] = record.answer
        to[selfPayStandardId] = record.selfPayStandardId
    }
}
