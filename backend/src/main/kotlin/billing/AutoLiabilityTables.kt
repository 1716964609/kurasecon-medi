package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date

/** 自院の自賠責の計算基準：計算の方法 */
enum class AutoLiabilityStandardMethod { 自賠責の基準, 自院の単価 }

@GraphQLDescription("自院の自賠責の計算基準。適用期間ごとに 1 件を持つ。")
data class AutoLiabilityStandard(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("計算の方法") val method: AutoLiabilityStandardMethod,
    @GraphQLDescription("技術の 1 点の単価") val technicalUnitPrice: BigDecimal,
    @GraphQLDescription("薬剤等の 1 点の単価") val medicineUnitPrice: BigDecimal,
    @GraphQLDescription("技術と診察の加算率（%）。自院の単価では 0") val technicalRatePercent: Int,
    @GraphQLDescription("診断書料") val certificateServiceId: Long,
    @GraphQLDescription("明細書料") val statementServiceId: Long? = null,
    @GraphQLDescription("後遺障害診断書料") val residualCertificateServiceId: Long? = null,
    @GraphQLDescription("適用開始日") val validFrom: LocalDate,
    @GraphQLDescription("適用終了日") val validTo: LocalDate? = null,
    @GraphQLDescription("登録した職員") val registeredBy: Long,
)

object AutoLiabilityStandardTable : RecordTable<AutoLiabilityStandard>("auto_liability_standard", "自院の自賠責の計算基準") {
    val medicalInstitutionId = long("medical_institution_id")
    val method = enumerationByName("method", 20, AutoLiabilityStandardMethod::class)
    val technicalUnitPrice = decimal("technical_unit_price", 10, 2)
    val medicineUnitPrice = decimal("medicine_unit_price", 10, 2)
    val technicalRatePercent = integer("technical_rate_percent")
    val certificateServiceId = long("certificate_service_id")
    val statementServiceId = long("statement_service_id").nullable()
    val residualCertificateServiceId = long("residual_certificate_service_id").nullable()
    val validFrom = date("valid_from")
    val validTo = date("valid_to").nullable()
    val registeredBy = long("registered_by")

    override fun idOf(record: AutoLiabilityStandard) = record.id
    override fun read(row: ResultRow) = AutoLiabilityStandard(
        row[id],
        row[medicalInstitutionId],
        row[method],
        row[technicalUnitPrice],
        row[medicineUnitPrice],
        row[technicalRatePercent],
        row[certificateServiceId],
        row[statementServiceId],
        row[residualCertificateServiceId],
        row[validFrom],
        row[validTo],
        row[registeredBy],
    )
    override fun write(to: UpdateBuilder<*>, record: AutoLiabilityStandard) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[method] = record.method
        to[technicalUnitPrice] = record.technicalUnitPrice
        to[medicineUnitPrice] = record.medicineUnitPrice
        to[technicalRatePercent] = record.technicalRatePercent
        to[certificateServiceId] = record.certificateServiceId
        to[statementServiceId] = record.statementServiceId
        to[residualCertificateServiceId] = record.residualCertificateServiceId
        to[validFrom] = record.validFrom
        to[validTo] = record.validTo
        to[registeredBy] = record.registeredBy
    }
}

@GraphQLDescription("明細書の欄の例外。都道府県医師会の取り決めが、初期値（BR-308）と違う項目だけを持つ。")
data class AutoLiabilityItemClass(
    val id: Long = 0,
    @GraphQLDescription("計算基準") val autoLiabilityStandardId: Long,
    @GraphQLDescription("診療行為") val medicalProcedureMasterId: Long? = null,
    @GraphQLDescription("特定器材") val equipmentMasterId: Long? = null,
    @GraphQLDescription("区分番号。その区分のすべての診療行為に当てはまる") val sectionCode: String? = null,
    @GraphQLDescription("欄") val statementColumn: StatementColumn,
    @GraphQLDescription("根拠となる取り決め") val note: String? = null,
)

object AutoLiabilityItemClassTable : RecordTable<AutoLiabilityItemClass>("auto_liability_item_class", "明細書の欄の例外") {
    val autoLiabilityStandardId = long("auto_liability_standard_id")
    val medicalProcedureMasterId = long("medical_procedure_master_id").nullable()
    val equipmentMasterId = long("equipment_master_id").nullable()
    val sectionCode = varchar("section_code", 20).nullable()
    val statementColumn = enumerationByName("statement_column", 10, StatementColumn::class)
    val note = varchar("note", 300).nullable()

    override fun idOf(record: AutoLiabilityItemClass) = record.id
    override fun read(row: ResultRow) = AutoLiabilityItemClass(
        row[id],
        row[autoLiabilityStandardId],
        row[medicalProcedureMasterId],
        row[equipmentMasterId],
        row[sectionCode],
        row[statementColumn],
        row[note],
    )
    override fun write(to: UpdateBuilder<*>, record: AutoLiabilityItemClass) {
        to[autoLiabilityStandardId] = record.autoLiabilityStandardId
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[equipmentMasterId] = record.equipmentMasterId
        to[sectionCode] = record.sectionCode
        to[statementColumn] = record.statementColumn
        to[note] = record.note
    }
}
