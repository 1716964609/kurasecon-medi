package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 自賠責の診療報酬明細書：目的 */
enum class AccidentStatementPurpose { 一括対応の請求, 患者に交付, 委任による請求, 一部負担金の請求, 第三者行為の写し }

/** 自賠責の診療報酬明細書：状態 */
enum class AccidentStatementStatus { 作成中, 確定, 送付済, 交付済, 一部入金, 入金済, 取消済 }

/** 自賠責の診療報酬明細書：差額の扱い（BR-341）、または過入の扱い（BR-345） */
enum class AccidentStatementShortfallHandling { 再請求する, 応じる, 患者に請求する, 次の請求に回す, 保険会社に返す }

@GraphQLDescription("自賠責の診療報酬明細書。保険会社への請求と、患者に渡すものの両方に使う。確定したときの値をそのまま残す。")
data class AccidentStatement(
    val id: Long = 0,
    @GraphQLDescription("事故") val patientTrafficAccidentId: Long,
    @GraphQLDescription("支払方法の期間") val accidentPaymentRouteId: Long,
    @GraphQLDescription("目的") val purpose: AccidentStatementPurpose,
    @GraphQLDescription("送り先。患者に交付するときは空") val trafficAccidentInsurerId: Long? = null,
    @GraphQLDescription("版") val version: Int,
    @GraphQLDescription("置き換えた前の版") val replacesId: Long? = null,
    @GraphQLDescription("入外") val scope: ReceiptScope,
    @GraphQLDescription("対象の期間の初日") val periodStart: LocalDate,
    @GraphQLDescription("対象の期間の末日") val periodEnd: LocalDate,
    @GraphQLDescription("診療実日数") val actualDays: Int,
    @GraphQLDescription("一緒に出す診断書") val accidentCertificateId: Long? = null,
    @GraphQLDescription("使った計算基準。健康保険で計算したものは空") val autoLiabilityStandardId: Long? = null,
    @GraphQLDescription("使った技術の単価") val technicalUnitPrice: BigDecimal,
    @GraphQLDescription("使った薬剤等の単価") val medicineUnitPrice: BigDecimal,
    @GraphQLDescription("使った加算率（%）") val technicalRatePercent: Int,
    @GraphQLDescription("技術の点数の合計") val technicalPoints: Int,
    @GraphQLDescription("薬剤等の点数の合計") val medicinePoints: Int,
    @GraphQLDescription("診察の金額の合計。加算率を掛ける前") val examinationAmount: BigDecimal,
    @GraphQLDescription("A。端数を処理する前") val technicalTotal: BigDecimal,
    @GraphQLDescription("B。端数を処理する前") val medicineTotal: BigDecimal,
    @GraphQLDescription("C。端数を処理する前") val examinationTotal: BigDecimal,
    @GraphQLDescription("D。端数を処理する前") val otherTotal: BigDecimal,
    @GraphQLDescription("合計。1 円未満を四捨五入した額") val totalAmount: BigDecimal,
    @GraphQLDescription("相手に請求する額。一部負担金の請求では、一部負担金と文書料だけ") val billedAmount: BigDecimal,
    @GraphQLDescription("状態") val status: AccidentStatementStatus,
    @GraphQLDescription("確定した後に会計が変わったか（請求後変更）") val needsRevision: Boolean,
    @GraphQLDescription("送付日または交付日") val sentOn: LocalDate? = null,
    @GraphQLDescription("入金予定日（BR-337）") val dueOn: LocalDate? = null,
    @GraphQLDescription("差額の扱い（BR-341）、または過入の扱い（BR-345）") val shortfallHandling: AccidentStatementShortfallHandling? = null,
    @GraphQLDescription("差額または過入の理由") val shortfallReason: String? = null,
    @GraphQLDescription("差額を患者に請求したときの請求") val shortfallInvoiceId: Long? = null,
    @GraphQLDescription("確定した職員") val confirmedBy: Long? = null,
    @GraphQLDescription("確定した日時") val confirmedAt: OffsetDateTime? = null,
    @GraphQLDescription("発行した PDF") val patientFileId: Long? = null,
    /** 発行したときの送り先、患者、事故、病院の内容（JSON）。画面には [AccidentStatementHeader] で返す */
    internal val header: String,
    @GraphQLDescription("患者の委任状。委任による請求だけが持つ（UC-086 A3）") val mandateFileId: Long? = null,
)

object AccidentStatementTable : RecordTable<AccidentStatement>("accident_statement", "自賠責の診療報酬明細書") {
    val patientTrafficAccidentId = long("patient_traffic_accident_id")
    val accidentPaymentRouteId = long("accident_payment_route_id")
    val purpose = enumerationByName("purpose", 20, AccidentStatementPurpose::class)
    val trafficAccidentInsurerId = long("traffic_accident_insurer_id").nullable()
    val version = integer("version")
    val replacesId = long("replaces_id").nullable()
    val scope = enumerationByName("scope", 10, ReceiptScope::class)
    val periodStart = date("period_start")
    val periodEnd = date("period_end")
    val actualDays = integer("actual_days")
    val accidentCertificateId = long("accident_certificate_id").nullable()
    val autoLiabilityStandardId = long("auto_liability_standard_id").nullable()
    val technicalUnitPrice = decimal("technical_unit_price", 10, 2)
    val medicineUnitPrice = decimal("medicine_unit_price", 10, 2)
    val technicalRatePercent = integer("technical_rate_percent")
    val technicalPoints = integer("technical_points")
    val medicinePoints = integer("medicine_points")
    val examinationAmount = decimal("examination_amount", 12, 2)
    val technicalTotal = decimal("technical_total", 14, 4)
    val medicineTotal = decimal("medicine_total", 14, 4)
    val examinationTotal = decimal("examination_total", 14, 4)
    val otherTotal = decimal("other_total", 14, 4)
    val totalAmount = decimal("total_amount", 12, 0)
    val billedAmount = decimal("billed_amount", 12, 0)
    val status = enumerationByName("status", 10, AccidentStatementStatus::class)
    val needsRevision = bool("needs_revision")
    val sentOn = date("sent_on").nullable()
    val dueOn = date("due_on").nullable()
    val shortfallHandling = enumerationByName("shortfall_handling", 20, AccidentStatementShortfallHandling::class).nullable()
    val shortfallReason = varchar("shortfall_reason", 1000).nullable()
    val shortfallInvoiceId = long("shortfall_invoice_id").nullable()
    val confirmedBy = long("confirmed_by").nullable()
    val confirmedAt = timestampWithTimeZone("confirmed_at").nullable()
    val patientFileId = long("patient_file_id").nullable()
    val header = text("header")
    val mandateFileId = long("mandate_file_id").nullable()

    override fun idOf(record: AccidentStatement) = record.id
    override fun read(row: ResultRow) = AccidentStatement(
        row[id],
        row[patientTrafficAccidentId],
        row[accidentPaymentRouteId],
        row[purpose],
        row[trafficAccidentInsurerId],
        row[version],
        row[replacesId],
        row[scope],
        row[periodStart],
        row[periodEnd],
        row[actualDays],
        row[accidentCertificateId],
        row[autoLiabilityStandardId],
        row[technicalUnitPrice],
        row[medicineUnitPrice],
        row[technicalRatePercent],
        row[technicalPoints],
        row[medicinePoints],
        row[examinationAmount],
        row[technicalTotal],
        row[medicineTotal],
        row[examinationTotal],
        row[otherTotal],
        row[totalAmount],
        row[billedAmount],
        row[status],
        row[needsRevision],
        row[sentOn],
        row[dueOn],
        row[shortfallHandling],
        row[shortfallReason],
        row[shortfallInvoiceId],
        row[confirmedBy],
        row[confirmedAt],
        row[patientFileId],
        row[header],
        row[mandateFileId],
    )
    override fun write(to: UpdateBuilder<*>, record: AccidentStatement) {
        to[patientTrafficAccidentId] = record.patientTrafficAccidentId
        to[accidentPaymentRouteId] = record.accidentPaymentRouteId
        to[purpose] = record.purpose
        to[trafficAccidentInsurerId] = record.trafficAccidentInsurerId
        to[version] = record.version
        to[replacesId] = record.replacesId
        to[scope] = record.scope
        to[periodStart] = record.periodStart
        to[periodEnd] = record.periodEnd
        to[actualDays] = record.actualDays
        to[accidentCertificateId] = record.accidentCertificateId
        to[autoLiabilityStandardId] = record.autoLiabilityStandardId
        to[technicalUnitPrice] = record.technicalUnitPrice
        to[medicineUnitPrice] = record.medicineUnitPrice
        to[technicalRatePercent] = record.technicalRatePercent
        to[technicalPoints] = record.technicalPoints
        to[medicinePoints] = record.medicinePoints
        to[examinationAmount] = record.examinationAmount
        to[technicalTotal] = record.technicalTotal
        to[medicineTotal] = record.medicineTotal
        to[examinationTotal] = record.examinationTotal
        to[otherTotal] = record.otherTotal
        to[totalAmount] = record.totalAmount
        to[billedAmount] = record.billedAmount
        to[status] = record.status
        to[needsRevision] = record.needsRevision
        to[sentOn] = record.sentOn
        to[dueOn] = record.dueOn
        to[shortfallHandling] = record.shortfallHandling
        to[shortfallReason] = record.shortfallReason
        to[shortfallInvoiceId] = record.shortfallInvoiceId
        to[confirmedBy] = record.confirmedBy
        to[confirmedAt] = record.confirmedAt
        to[patientFileId] = record.patientFileId
        to[header] = record.header
        to[mandateFileId] = record.mandateFileId
    }
}

/** 明細書の 1 行：欄 */
enum class AccidentStatementLineStatementColumn { 技術, 薬剤等, 診察, その他, 食事, 文書料 }

@GraphQLDescription("明細書の 1 行。")
data class AccidentStatementLine(
    val id: Long = 0,
    @GraphQLDescription("明細書") val accidentStatementId: Long,
    @GraphQLDescription("診療識別（11 初診～97 食事）。文書料は空") val categoryCode: String? = null,
    @GraphQLDescription("欄") val statementColumn: AccidentStatementLineStatementColumn,
    @GraphQLDescription("名称") val name: String,
    @GraphQLDescription("1 回の点数。金額の行は空") val points: Int? = null,
    @GraphQLDescription("1 回の金額。加算率を掛けた後の額で、診察だけは掛ける前の額。点数の行は空") val amount: BigDecimal? = null,
    @GraphQLDescription("回数、日数、または枚数") val times: Int,
    @GraphQLDescription("摘要（部位、薬の名前と量、倍率など）") val remark: String? = null,
    @GraphQLDescription("順序") val sortOrder: Int,
)

object AccidentStatementLineTable : RecordTable<AccidentStatementLine>("accident_statement_line", "明細書の 1 行") {
    val accidentStatementId = long("accident_statement_id")
    val categoryCode = varchar("category_code", 3).nullable()
    val statementColumn = enumerationByName("statement_column", 10, AccidentStatementLineStatementColumn::class)
    val name = varchar("name", 300)
    val points = integer("points").nullable()
    val amount = decimal("amount", 12, 2).nullable()
    val times = integer("times")
    val remark = varchar("remark", 1000).nullable()
    val sortOrder = integer("sort_order")

    override fun idOf(record: AccidentStatementLine) = record.id
    override fun read(row: ResultRow) = AccidentStatementLine(
        row[id],
        row[accidentStatementId],
        row[categoryCode],
        row[statementColumn],
        row[name],
        row[points],
        row[amount],
        row[times],
        row[remark],
        row[sortOrder],
    )
    override fun write(to: UpdateBuilder<*>, record: AccidentStatementLine) {
        to[accidentStatementId] = record.accidentStatementId
        to[categoryCode] = record.categoryCode
        to[statementColumn] = record.statementColumn
        to[name] = record.name
        to[points] = record.points
        to[amount] = record.amount
        to[times] = record.times
        to[remark] = record.remark
        to[sortOrder] = record.sortOrder
    }
}
