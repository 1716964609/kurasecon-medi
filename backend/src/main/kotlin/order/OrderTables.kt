// オーダーの表（docs/entity-model.md）
package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** 医師の指示。ドメイン図の Order。各種オーダーに共通する部分：種類 */
enum class OrderKind { 処方, 注射, 検体検査, 生体検査, 照射, リハビリ, 食事, 会計依頼, 輸血 }

/** 医師の指示。ドメイン図の Order。各種オーダーに共通する部分：入外区分 */
enum class OrderScope { 外来, 入院 }

/** 医師の指示。ドメイン図の Order。各種オーダーに共通する部分：状態 */
enum class OrderStatus { 未承認, 未受諾, 準備中, 有効, 取消未承認, 取消済, 取消確認済 }

@GraphQLDescription("医師の指示。ドメイン図の Order。各種オーダーに共通する部分。")
data class Order(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("種類") val kind: OrderKind,
    @GraphQLDescription("入外区分") val scope: OrderScope,
    @GraphQLDescription("外来受診") val sessionId: Long? = null,
    @GraphQLDescription("入院") val hospitalizationId: Long? = null,
    @GraphQLDescription("担当医") val doctorId: Long,
    @GraphQLDescription("入力者") val createdBy: Long,
    @GraphQLDescription("主保険") val insuranceCombinationId: Long? = null,
    @GraphQLDescription("状態") val status: OrderStatus,
    @GraphQLDescription("開始日。未定のときは空とし、会計に入れない") val startDate: LocalDate? = null,
    @GraphQLDescription("終了日") val endDate: LocalDate? = null,
    @GraphQLDescription("備考") val note: String? = null,
    @GraphQLDescription("変更前のオーダー") val previousOrderId: Long? = null,
    @GraphQLDescription("処方箋をリフィルで使える回数") val refillCount: Int? = null,
)

object OrderTable : RecordTable<Order>("orders", "医師の指示") {
    val patientId = long("patient_id")
    val kind = enumerationByName("kind", 20, OrderKind::class)
    val scope = enumerationByName("scope", 10, OrderScope::class)
    val sessionId = long("session_id").nullable()
    val hospitalizationId = long("hospitalization_id").nullable()
    val doctorId = long("doctor_id")
    val createdBy = long("created_by")
    val insuranceCombinationId = long("insurance_combination_id").nullable()
    val status = enumerationByName("status", 20, OrderStatus::class)
    val startDate = date("start_date").nullable()
    val endDate = date("end_date").nullable()
    val note = varchar("note", 1000).nullable()
    val previousOrderId = long("previous_order_id").nullable()
    val refillCount = integer("refill_count").nullable()

    override fun idOf(record: Order) = record.id
    override fun read(row: ResultRow) = Order(
        row[id],
        row[patientId],
        row[kind],
        row[scope],
        row[sessionId],
        row[hospitalizationId],
        row[doctorId],
        row[createdBy],
        row[insuranceCombinationId],
        row[status],
        row[startDate],
        row[endDate],
        row[note],
        row[previousOrderId],
        row[refillCount],
    )
    override fun write(to: UpdateBuilder<*>, record: Order) {
        to[patientId] = record.patientId
        to[kind] = record.kind
        to[scope] = record.scope
        to[sessionId] = record.sessionId
        to[hospitalizationId] = record.hospitalizationId
        to[doctorId] = record.doctorId
        to[createdBy] = record.createdBy
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[status] = record.status
        to[startDate] = record.startDate
        to[endDate] = record.endDate
        to[note] = record.note
        to[previousOrderId] = record.previousOrderId
        to[refillCount] = record.refillCount
    }
}

@GraphQLDescription("承認、受諾、変更、取消の履歴。")
data class OrderStatusHistory(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("変更後の状態") val status: String,
    @GraphQLDescription("操作者") val changedBy: Long,
    @GraphQLDescription("日時") val changedAt: OffsetDateTime,
    @GraphQLDescription("理由") val reason: String? = null,
    @GraphQLDescription("編集したときの、前後の差分") val changes: String? = null,
)

object OrderStatusHistoryTable : RecordTable<OrderStatusHistory>("order_status_history", "承認、受諾、変更、取消の履歴") {
    val orderId = long("order_id")
    val status = varchar("status", 20)
    val changedBy = long("changed_by")
    val changedAt = timestampWithTimeZone("changed_at")
    val reason = varchar("reason", 500).nullable()
    val changes = text("changes").nullable()

    override fun idOf(record: OrderStatusHistory) = record.id
    override fun read(row: ResultRow) = OrderStatusHistory(
        row[id],
        row[orderId],
        row[status],
        row[changedBy],
        row[changedAt],
        row[reason],
        row[changes],
    )
    override fun write(to: UpdateBuilder<*>, record: OrderStatusHistory) {
        to[orderId] = record.orderId
        to[status] = record.status
        to[changedBy] = record.changedBy
        to[changedAt] = record.changedAt
        to[reason] = record.reason
        to[changes] = record.changes
    }
}

/** 処方と注射の一つの Rp。剤形、用法、日数が同じものの組：区分 */
enum class OrderRpPrescriptionType { 定期, 臨時, 退院時, 外来 }

/** 処方と注射の一つの Rp。剤形、用法、日数が同じものの組：院内か院外か */
enum class OrderRpDispensing { 院内, 院外 }

/** 処方と注射の一つの Rp。剤形、用法、日数が同じものの組：剤形 */
enum class OrderRpDosageForm { 内用, 外用, 注射 }

/** 処方と注射の一つの Rp。剤形、用法、日数が同じものの組：調剤の指示（標準仕様 別紙4） */
enum class OrderRpDispensingInstruction { 粉砕, 混合, 溶解, 別包 }

@GraphQLDescription("処方と注射の一つの Rp。剤形、用法、日数が同じものの組。")
data class OrderRp(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("Rp 番号") val rpNumber: Int,
    @GraphQLDescription("区分") val prescriptionType: OrderRpPrescriptionType? = null,
    @GraphQLDescription("院内か院外か") val dispensing: OrderRpDispensing? = null,
    @GraphQLDescription("剤形") val dosageForm: OrderRpDosageForm,
    @GraphQLDescription("頓用かどうか") val isAsNeeded: Boolean,
    @GraphQLDescription("用法") val dosageUsageId: Long? = null,
    @GraphQLDescription("用法の補足、または自由記載の投与方法") val usageNote: String? = null,
    @GraphQLDescription("多剤投与に数えないか（14 日以内の臨時の投薬）") val isExcludedFromPolypharmacy: Boolean,
    @GraphQLDescription("日数（頓用でない内用薬）") val days: Int? = null,
    @GraphQLDescription("隔日投与のとき、間に空ける日数（標準仕様 別紙4）") val intervalDays: Int? = null,
    @GraphQLDescription("調剤の指示（標準仕様 別紙4）") val dispensingInstruction: OrderRpDispensingInstruction? = null,
    @GraphQLDescription("外用薬の部位（標準仕様 別紙4）") val bodySite: String? = null,
    @GraphQLDescription("一包化するか（Henry では現在、自由コメントに書く）") val isOneDosePackage: Boolean? = null,
    @GraphQLDescription("回数（頓用の内用薬）") val repeatCount: Int? = null,
    @GraphQLDescription("注射の手技") val injectionTechnique: String? = null,
    @GraphQLDescription("速度") val infusionRate: String? = null,
    @GraphQLDescription("スケールによる指示かどうか") val isSlidingScale: Boolean,
    @GraphQLDescription("この日から中止") val discontinuedFrom: LocalDate? = null,
    @GraphQLDescription("貼付剤の枚数または日数が、上限を超える理由") val excessReason: String? = null,
)

object OrderRpTable : RecordTable<OrderRp>("order_rp", "処方と注射の一つの Rp") {
    val orderId = long("order_id")
    val rpNumber = integer("rp_number")
    val prescriptionType = enumerationByName("prescription_type", 10, OrderRpPrescriptionType::class).nullable()
    val dispensing = enumerationByName("dispensing", 10, OrderRpDispensing::class).nullable()
    val dosageForm = enumerationByName("dosage_form", 10, OrderRpDosageForm::class)
    val isAsNeeded = bool("is_as_needed")
    val dosageUsageId = long("dosage_usage_id").nullable()
    val usageNote = varchar("usage_note", 500).nullable()
    val isExcludedFromPolypharmacy = bool("is_excluded_from_polypharmacy")
    val days = integer("days").nullable()
    val intervalDays = integer("interval_days").nullable()
    val dispensingInstruction = enumerationByName("dispensing_instruction", 20, OrderRpDispensingInstruction::class).nullable()
    val bodySite = varchar("body_site", 200).nullable()
    val isOneDosePackage = bool("is_one_dose_package").nullable()
    val repeatCount = integer("repeat_count").nullable()
    val injectionTechnique = varchar("injection_technique", 50).nullable()
    val infusionRate = varchar("infusion_rate", 50).nullable()
    val isSlidingScale = bool("is_sliding_scale")
    val discontinuedFrom = date("discontinued_from").nullable()
    val excessReason = varchar("excess_reason", 500).nullable()

    override fun idOf(record: OrderRp) = record.id
    override fun read(row: ResultRow) = OrderRp(
        row[id],
        row[orderId],
        row[rpNumber],
        row[prescriptionType],
        row[dispensing],
        row[dosageForm],
        row[isAsNeeded],
        row[dosageUsageId],
        row[usageNote],
        row[isExcludedFromPolypharmacy],
        row[days],
        row[intervalDays],
        row[dispensingInstruction],
        row[bodySite],
        row[isOneDosePackage],
        row[repeatCount],
        row[injectionTechnique],
        row[infusionRate],
        row[isSlidingScale],
        row[discontinuedFrom],
        row[excessReason],
    )
    override fun write(to: UpdateBuilder<*>, record: OrderRp) {
        to[orderId] = record.orderId
        to[rpNumber] = record.rpNumber
        to[prescriptionType] = record.prescriptionType
        to[dispensing] = record.dispensing
        to[dosageForm] = record.dosageForm
        to[isAsNeeded] = record.isAsNeeded
        to[dosageUsageId] = record.dosageUsageId
        to[usageNote] = record.usageNote
        to[isExcludedFromPolypharmacy] = record.isExcludedFromPolypharmacy
        to[days] = record.days
        to[intervalDays] = record.intervalDays
        to[dispensingInstruction] = record.dispensingInstruction
        to[bodySite] = record.bodySite
        to[isOneDosePackage] = record.isOneDosePackage
        to[repeatCount] = record.repeatCount
        to[injectionTechnique] = record.injectionTechnique
        to[infusionRate] = record.infusionRate
        to[isSlidingScale] = record.isSlidingScale
        to[discontinuedFrom] = record.discontinuedFrom
        to[excessReason] = record.excessReason
    }
}

/** 一つの Rp の 1 日の中での各回の投与。標準仕様 別紙4 では、内服は最大 10 回、注射は最大 3 回：時点 */
enum class OrderRpTimingTiming { 起床時, 朝, 昼, 夕, 眠前 }

@GraphQLDescription("一つの Rp の 1 日の中での各回の投与。標準仕様 別紙4 では、内服は最大 10 回、注射は最大 3 回。")
data class OrderRpTiming(
    val id: Long = 0,
    @GraphQLDescription("Rp") val orderRpId: Long,
    @GraphQLDescription("何回目か") val timingNumber: Int,
    @GraphQLDescription("時刻") val scheduledTime: String? = null,
    @GraphQLDescription("時点") val timing: OrderRpTimingTiming? = null,
)

object OrderRpTimingTable : RecordTable<OrderRpTiming>("order_rp_timing", "一つの Rp の 1 日の中での各回の投与") {
    val orderRpId = long("order_rp_id")
    val timingNumber = integer("timing_number")
    val scheduledTime = varchar("scheduled_time", 5).nullable()
    val timing = enumerationByName("timing", 10, OrderRpTimingTiming::class).nullable()

    override fun idOf(record: OrderRpTiming) = record.id
    override fun read(row: ResultRow) = OrderRpTiming(
        row[id],
        row[orderRpId],
        row[timingNumber],
        row[scheduledTime],
        row[timing],
    )
    override fun write(to: UpdateBuilder<*>, record: OrderRpTiming) {
        to[orderRpId] = record.orderRpId
        to[timingNumber] = record.timingNumber
        to[scheduledTime] = record.scheduledTime
        to[timing] = record.timing
    }
}

/** Rp の中の薬品または器材：後発品の指定 */
enum class OrderRpItemGenericSubstitution { 変更不可, 患者希望 }

/** Rp の中の薬品または器材：後発品に変更できない理由（標準仕様 別紙4） */
enum class OrderRpItemNoSubstitutionReason { 効能効果, `副作用・相互作用`, ガイドライン, 剤形, 在庫状況等 }

@GraphQLDescription("Rp の中の薬品または器材。")
data class OrderRpItem(
    val id: Long = 0,
    @GraphQLDescription("Rp") val orderRpId: Long,
    @GraphQLDescription("医薬品") val facilityMedicineId: Long? = null,
    @GraphQLDescription("特定器材") val equipmentMasterId: Long? = null,
    @GraphQLDescription("用量") val dose: BigDecimal,
    @GraphQLDescription("単位") val unit: String,
    @GraphQLDescription("医事計算用の数量（標準仕様 別紙4）") val billingQuantity: BigDecimal? = null,
    @GraphQLDescription("持参薬かどうか") val isBroughtIn: Boolean,
    @GraphQLDescription("病棟の配置薬かどうか") val isWardStock: Boolean,
    @GraphQLDescription("後発品の指定") val genericSubstitution: OrderRpItemGenericSubstitution? = null,
    @GraphQLDescription("後発品に変更できない理由（標準仕様 別紙4）") val noSubstitutionReason: OrderRpItemNoSubstitutionReason? = null,
    @GraphQLDescription("医療上必要な理由") val selectedTreatmentReason: String? = null,
    @GraphQLDescription("自由コメント。一包化などを書く") val comment: String? = null,
    @GraphQLDescription("自由コメントを処方箋の備考欄に印字するか") val isCommentPrinted: Boolean,
)

object OrderRpItemTable : RecordTable<OrderRpItem>("order_rp_item", "Rp の中の薬品または器材") {
    val orderRpId = long("order_rp_id")
    val facilityMedicineId = long("facility_medicine_id").nullable()
    val equipmentMasterId = long("equipment_master_id").nullable()
    val dose = decimal("dose", 10, 5)
    val unit = varchar("unit", 20)
    val billingQuantity = decimal("billing_quantity", 10, 5).nullable()
    val isBroughtIn = bool("is_brought_in")
    val isWardStock = bool("is_ward_stock")
    val genericSubstitution = enumerationByName("generic_substitution", 20, OrderRpItemGenericSubstitution::class).nullable()
    val noSubstitutionReason = enumerationByName("no_substitution_reason", 20, OrderRpItemNoSubstitutionReason::class).nullable()
    val selectedTreatmentReason = varchar("selected_treatment_reason", 500).nullable()
    val comment = varchar("comment", 500).nullable()
    val isCommentPrinted = bool("is_comment_printed")

    override fun idOf(record: OrderRpItem) = record.id
    override fun read(row: ResultRow) = OrderRpItem(
        row[id],
        row[orderRpId],
        row[facilityMedicineId],
        row[equipmentMasterId],
        row[dose],
        row[unit],
        row[billingQuantity],
        row[isBroughtIn],
        row[isWardStock],
        row[genericSubstitution],
        row[noSubstitutionReason],
        row[selectedTreatmentReason],
        row[comment],
        row[isCommentPrinted],
    )
    override fun write(to: UpdateBuilder<*>, record: OrderRpItem) {
        to[orderRpId] = record.orderRpId
        to[facilityMedicineId] = record.facilityMedicineId
        to[equipmentMasterId] = record.equipmentMasterId
        to[dose] = record.dose
        to[unit] = record.unit
        to[billingQuantity] = record.billingQuantity
        to[isBroughtIn] = record.isBroughtIn
        to[isWardStock] = record.isWardStock
        to[genericSubstitution] = record.genericSubstitution
        to[noSubstitutionReason] = record.noSubstitutionReason
        to[selectedTreatmentReason] = record.selectedTreatmentReason
        to[comment] = record.comment
        to[isCommentPrinted] = record.isCommentPrinted
    }
}

/** 処方の対象薬について、特別の料金を支払うかどうかの判断：判断 */
enum class OtcSimilarJudgementResult { `○`, `―` }

/** 処方の対象薬について、特別の料金を支払うかどうかの判断：支払わない理由 */
enum class OtcSimilarJudgementExemptReason { `18歳年度末まで`, がん, `指定難病・小児慢性`, 国の公費, 入院時, `検査・処置・手術`, 長期使用, OTCにない効能, `妊婦・授乳婦` }

@GraphQLDescription("処方の対象薬について、特別の料金を支払うかどうかの判断。")
data class OtcSimilarJudgement(
    val id: Long = 0,
    @GraphQLDescription("医薬品") val orderRpItemId: Long,
    @GraphQLDescription("判断") val result: OtcSimilarJudgementResult,
    @GraphQLDescription("支払わない理由") val exemptReason: OtcSimilarJudgementExemptReason? = null,
    @GraphQLDescription("確認に使ったもの（受給者証、お薬手帳など）") val evidence: String? = null,
    @GraphQLDescription("長期使用のとき、確認できた最も古い使用日") val useStartedOn: LocalDate? = null,
    @GraphQLDescription("判断した医師") val judgedBy: Long,
    @GraphQLDescription("日時") val judgedAt: OffsetDateTime,
)

object OtcSimilarJudgementTable : RecordTable<OtcSimilarJudgement>("otc_similar_judgement", "処方の対象薬について、特別の料金を支払うかどうかの判断") {
    val orderRpItemId = long("order_rp_item_id")
    val result = enumerationByName("result", 5, OtcSimilarJudgementResult::class)
    val exemptReason = enumerationByName("exempt_reason", 30, OtcSimilarJudgementExemptReason::class).nullable()
    val evidence = varchar("evidence", 500).nullable()
    val useStartedOn = date("use_started_on").nullable()
    val judgedBy = long("judged_by")
    val judgedAt = timestampWithTimeZone("judged_at")

    override fun idOf(record: OtcSimilarJudgement) = record.id
    override fun read(row: ResultRow) = OtcSimilarJudgement(
        row[id],
        row[orderRpItemId],
        row[result],
        row[exemptReason],
        row[evidence],
        row[useStartedOn],
        row[judgedBy],
        row[judgedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: OtcSimilarJudgement) {
        to[orderRpItemId] = record.orderRpItemId
        to[result] = record.result
        to[exemptReason] = record.exemptReason
        to[evidence] = record.evidence
        to[useStartedOn] = record.useStartedOn
        to[judgedBy] = record.judgedBy
        to[judgedAt] = record.judgedAt
    }
}

/** 妊娠と授乳についての回答：妊娠 */
enum class PatientPregnancyAnswerPregnancy { していない, 妊娠中, 可能性がある }

/** 妊娠と授乳についての回答：確かめた方法 */
enum class PatientPregnancyAnswerMethod { 問診票, 口頭, 母子健康手帳, 診療録 }

@GraphQLDescription("妊娠と授乳についての回答。確かめるたびに 1 件ずつ足し、変えない（BR-256）。")
data class PatientPregnancyAnswer(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("回答した日") val answeredOn: LocalDate,
    @GraphQLDescription("妊娠") val pregnancy: PatientPregnancyAnswerPregnancy,
    @GraphQLDescription("授乳中か") val isLactating: Boolean,
    @GraphQLDescription("確かめた方法") val method: PatientPregnancyAnswerMethod,
    @GraphQLDescription("入力した職員") val recordedBy: Long,
    @GraphQLDescription("日時") val recordedAt: OffsetDateTime,
)

object PatientPregnancyAnswerTable : RecordTable<PatientPregnancyAnswer>("patient_pregnancy_answer", "妊娠と授乳についての回答") {
    val patientId = long("patient_id")
    val answeredOn = date("answered_on")
    val pregnancy = enumerationByName("pregnancy", 20, PatientPregnancyAnswerPregnancy::class)
    val isLactating = bool("is_lactating")
    val method = enumerationByName("method", 20, PatientPregnancyAnswerMethod::class)
    val recordedBy = long("recorded_by")
    val recordedAt = timestampWithTimeZone("recorded_at")

    override fun idOf(record: PatientPregnancyAnswer) = record.id
    override fun read(row: ResultRow) = PatientPregnancyAnswer(
        row[id],
        row[patientId],
        row[answeredOn],
        row[pregnancy],
        row[isLactating],
        row[method],
        row[recordedBy],
        row[recordedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: PatientPregnancyAnswer) {
        to[patientId] = record.patientId
        to[answeredOn] = record.answeredOn
        to[pregnancy] = record.pregnancy
        to[isLactating] = record.isLactating
        to[method] = record.method
        to[recordedBy] = record.recordedBy
        to[recordedAt] = record.recordedAt
    }
}

/** 電子処方箋管理サービスに登録する処方情報：発行形態 */
enum class ElectronicPrescriptionIssueType { 電子, `紙（引換番号あり）`, `紙（引換番号なし）` }

/** 電子処方箋管理サービスに登録する処方情報：状態 */
enum class ElectronicPrescriptionStatus { 登録済, 失敗, 取消済, 再登録により無効 }

@GraphQLDescription("電子処方箋管理サービスに登録する処方情報。")
data class ElectronicPrescription(
    val id: Long = 0,
    @GraphQLDescription("処方オーダー") val orderId: Long,
    @GraphQLDescription("発行形態") val issueType: ElectronicPrescriptionIssueType,
    @GraphQLDescription("引換番号") val exchangeNumber: String? = null,
    @GraphQLDescription("HPKI 認証をした医師") val signedBy: Long? = null,
    @GraphQLDescription("登録日時") val registeredAt: OffsetDateTime? = null,
    @GraphQLDescription("状態") val status: ElectronicPrescriptionStatus,
)

object ElectronicPrescriptionTable : RecordTable<ElectronicPrescription>("electronic_prescription", "電子処方箋管理サービスに登録する処方情報") {
    val orderId = long("order_id")
    val issueType = enumerationByName("issue_type", 20, ElectronicPrescriptionIssueType::class)
    val exchangeNumber = varchar("exchange_number", 20).nullable()
    val signedBy = long("signed_by").nullable()
    val registeredAt = timestampWithTimeZone("registered_at").nullable()
    val status = enumerationByName("status", 20, ElectronicPrescriptionStatus::class)

    override fun idOf(record: ElectronicPrescription) = record.id
    override fun read(row: ResultRow) = ElectronicPrescription(
        row[id],
        row[orderId],
        row[issueType],
        row[exchangeNumber],
        row[signedBy],
        row[registeredAt],
        row[status],
    )
    override fun write(to: UpdateBuilder<*>, record: ElectronicPrescription) {
        to[orderId] = record.orderId
        to[issueType] = record.issueType
        to[exchangeNumber] = record.exchangeNumber
        to[signedBy] = record.signedBy
        to[registeredAt] = record.registeredAt
        to[status] = record.status
    }
}

@GraphQLDescription("検体検査オーダーの中の 1 項目。")
data class LabTestOrderItem(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("検査項目") val labTestMasterId: Long,
    @GraphQLDescription("至急かどうか") val isUrgent: Boolean,
)

object LabTestOrderItemTable : RecordTable<LabTestOrderItem>("lab_test_order_item", "検体検査オーダーの中の 1 項目") {
    val orderId = long("order_id")
    val labTestMasterId = long("lab_test_master_id")
    val isUrgent = bool("is_urgent")

    override fun idOf(record: LabTestOrderItem) = record.id
    override fun read(row: ResultRow) = LabTestOrderItem(
        row[id],
        row[orderId],
        row[labTestMasterId],
        row[isUrgent],
    )
    override fun write(to: UpdateBuilder<*>, record: LabTestOrderItem) {
        to[orderId] = record.orderId
        to[labTestMasterId] = record.labTestMasterId
        to[isUrgent] = record.isUrgent
    }
}

@GraphQLDescription("生体検査オーダーの項目。")
data class PhysiologicalOrderItem(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("診療行為") val medicalProcedureMasterId: Long,
    @GraphQLDescription("備考") val comment: String? = null,
)

object PhysiologicalOrderItemTable : RecordTable<PhysiologicalOrderItem>("physiological_order_item", "生体検査オーダーの項目") {
    val orderId = long("order_id")
    val medicalProcedureMasterId = long("medical_procedure_master_id")
    val comment = varchar("comment", 500).nullable()

    override fun idOf(record: PhysiologicalOrderItem) = record.id
    override fun read(row: ResultRow) = PhysiologicalOrderItem(
        row[id],
        row[orderId],
        row[medicalProcedureMasterId],
        row[comment],
    )
    override fun write(to: UpdateBuilder<*>, record: PhysiologicalOrderItem) {
        to[orderId] = record.orderId
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[comment] = record.comment
    }
}

/** 照射オーダーの内容：左右 */
enum class ImagingOrderDetailLaterality { 右, 左, 両側 }

@GraphQLDescription("照射オーダーの内容。")
data class ImagingOrderDetail(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("装置。選んだときの名称を残す") val modality: String,
    @GraphQLDescription("部位。選んだときの名称を残す") val bodyPart: String,
    @GraphQLDescription("左右") val laterality: ImagingOrderDetailLaterality? = null,
    @GraphQLDescription("撮影条件") val condition: String? = null,
    @GraphQLDescription("補足") val supplement: String? = null,
    @GraphQLDescription("選んだ装置。古いオーダーは空") val imagingDeviceId: Long? = null,
    @GraphQLDescription("選んだ部位。古いオーダーは空") val bodyPartOptionId: Long? = null,
    @GraphQLDescription("方向。複数のときは「、」でつなぐ") val directions: String? = null,
    @GraphQLDescription("枚数。エックス線だけに入る（BR-257）") val imageCount: Int? = null,
    @GraphQLDescription("造影の方法（BR-258）") val contrastMethod: ImagingOrderDetailContrastMethod? = null,
    @GraphQLDescription("造影剤。CT と MRI では、入っていれば造影ありとみなす") val contrastMedicineId: Long? = null,
    @GraphQLDescription("造影剤の量（院内の単位）") val contrastQuantity: BigDecimal? = null,
)

object ImagingOrderDetailTable : RecordTable<ImagingOrderDetail>("imaging_order_detail", "照射オーダーの内容") {
    val orderId = long("order_id")
    val modality = varchar("modality", 50)
    val bodyPart = varchar("body_part", 100)
    val laterality = enumerationByName("laterality", 10, ImagingOrderDetailLaterality::class).nullable()
    val condition = varchar("condition", 200).nullable()
    val supplement = varchar("supplement", 500).nullable()
    val imagingDeviceId = long("imaging_device_id").nullable()
    val bodyPartOptionId = long("body_part_option_id").nullable()
    val directions = varchar("directions", 200).nullable()
    val imageCount = integer("image_count").nullable()
    val contrastMethod = enumerationByName("contrast_method", 20, ImagingOrderDetailContrastMethod::class).nullable()
    val contrastMedicineId = long("contrast_medicine_id").nullable()
    val contrastQuantity = decimal("contrast_quantity", 10, 3).nullable()

    override fun idOf(record: ImagingOrderDetail) = record.id
    override fun read(row: ResultRow) = ImagingOrderDetail(
        row[id],
        row[orderId],
        row[modality],
        row[bodyPart],
        row[laterality],
        row[condition],
        row[supplement],
        row[imagingDeviceId],
        row[bodyPartOptionId],
        row[directions],
        row[imageCount],
        row[contrastMethod],
        row[contrastMedicineId],
        row[contrastQuantity],
    )
    override fun write(to: UpdateBuilder<*>, record: ImagingOrderDetail) {
        to[orderId] = record.orderId
        to[modality] = record.modality
        to[bodyPart] = record.bodyPart
        to[laterality] = record.laterality
        to[condition] = record.condition
        to[supplement] = record.supplement
        to[imagingDeviceId] = record.imagingDeviceId
        to[bodyPartOptionId] = record.bodyPartOptionId
        to[directions] = record.directions
        to[imageCount] = record.imageCount
        to[contrastMethod] = record.contrastMethod
        to[contrastMedicineId] = record.contrastMedicineId
        to[contrastQuantity] = record.contrastQuantity
    }
}

/** リハビリオーダーの内容：疾患別の区分 */
enum class RehabilitationOrderDetailDiseaseCategory { 心大血管, 脳血管, 廃用症候群, 運動器, 呼吸器 }

/** リハビリオーダーの内容：起算日の種別 */
enum class RehabilitationOrderDetailStartReason { 発症日, 手術日, 急性増悪日, 治療開始日 }

/** リハビリオーダーの内容：早期、初期、急性期、休日の加算の対象か */
enum class RehabilitationOrderDetailAdditionTarget { 対象, 対象外 }

/** リハビリオーダーの内容：加算の起算日の種別 */
enum class RehabilitationOrderDetailAdditionStartReason { 発症日, 手術日, 急性増悪日 }

@GraphQLDescription("リハビリオーダーの内容。")
data class RehabilitationOrderDetail(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("疾患別の区分") val diseaseCategory: RehabilitationOrderDetailDiseaseCategory,
    @GraphQLDescription("診断名") val patientDiseaseId: Long,
    @GraphQLDescription("起算日の種別") val startReason: RehabilitationOrderDetailStartReason,
    @GraphQLDescription("起算日") val startDateForLimit: LocalDate,
    @GraphQLDescription("理学療法") val hasPt: Boolean,
    @GraphQLDescription("作業療法") val hasOt: Boolean,
    @GraphQLDescription("言語聴覚療法") val hasSt: Boolean,
    @GraphQLDescription("理学療法の内容と備考") val ptContent: String? = null,
    @GraphQLDescription("作業療法の内容と備考") val otContent: String? = null,
    @GraphQLDescription("言語聴覚療法の内容と備考") val stContent: String? = null,
    @GraphQLDescription("合併症") val complication: String? = null,
    @GraphQLDescription("禁忌・注意事項") val contraindication: String? = null,
    @GraphQLDescription("治療方針・ゴール") val goal: String? = null,
    @GraphQLDescription("実施場所") val location: String? = null,
    @GraphQLDescription("計画評価の実施日") val planEvaluatedOn: LocalDate? = null,
    @GraphQLDescription("早期、初期、急性期、休日の加算の対象か。外来では空") val additionTarget: RehabilitationOrderDetailAdditionTarget? = null,
    @GraphQLDescription("前に文字で入力した急性期の状態のうち、記号に分けられなかったもの。新しいオーダーでは空") val acuteState: String? = null,
    @GraphQLDescription("加算の起算日。心大血管と呼吸器では、7 日目を数えるもとの日（BR-259）") val additionStartDate: LocalDate? = null,
    @GraphQLDescription("早期加算に使う入院日。加算の起算日が 2026-06-01 以降のときは必須") val earlyAdditionAdmissionDate: LocalDate? = null,
    @GraphQLDescription("転院前の入院日") val previousAdmissionDate: LocalDate? = null,
    @GraphQLDescription("転院前のリハビリを引き継ぐか") val isTransferredIn: Boolean,
    @GraphQLDescription("加算の起算日の種別") val additionStartReason: RehabilitationOrderDetailAdditionStartReason? = null,
)

object RehabilitationOrderDetailTable : RecordTable<RehabilitationOrderDetail>("rehabilitation_order_detail", "リハビリオーダーの内容") {
    val orderId = long("order_id")
    val diseaseCategory = enumerationByName("disease_category", 20, RehabilitationOrderDetailDiseaseCategory::class)
    val patientDiseaseId = long("patient_disease_id")
    val startReason = enumerationByName("start_reason", 20, RehabilitationOrderDetailStartReason::class)
    val startDateForLimit = date("start_date_for_limit")
    val hasPt = bool("has_pt")
    val hasOt = bool("has_ot")
    val hasSt = bool("has_st")
    val ptContent = varchar("pt_content", 500).nullable()
    val otContent = varchar("ot_content", 500).nullable()
    val stContent = varchar("st_content", 500).nullable()
    val complication = varchar("complication", 500).nullable()
    val contraindication = varchar("contraindication", 500).nullable()
    val goal = varchar("goal", 1000).nullable()
    val location = varchar("location", 100).nullable()
    val planEvaluatedOn = date("plan_evaluated_on").nullable()
    val additionTarget = enumerationByName("addition_target", 50, RehabilitationOrderDetailAdditionTarget::class).nullable()
    val acuteState = varchar("acute_state", 100).nullable()
    val additionStartDate = date("addition_start_date").nullable()
    val earlyAdditionAdmissionDate = date("early_addition_admission_date").nullable()
    val previousAdmissionDate = date("previous_admission_date").nullable()
    val isTransferredIn = bool("is_transferred_in")
    val additionStartReason = enumerationByName("addition_start_reason", 20, RehabilitationOrderDetailAdditionStartReason::class).nullable()

    override fun idOf(record: RehabilitationOrderDetail) = record.id
    override fun read(row: ResultRow) = RehabilitationOrderDetail(
        row[id],
        row[orderId],
        row[diseaseCategory],
        row[patientDiseaseId],
        row[startReason],
        row[startDateForLimit],
        row[hasPt],
        row[hasOt],
        row[hasSt],
        row[ptContent],
        row[otContent],
        row[stContent],
        row[complication],
        row[contraindication],
        row[goal],
        row[location],
        row[planEvaluatedOn],
        row[additionTarget],
        row[acuteState],
        row[additionStartDate],
        row[earlyAdditionAdmissionDate],
        row[previousAdmissionDate],
        row[isTransferredIn],
        row[additionStartReason],
    )
    override fun write(to: UpdateBuilder<*>, record: RehabilitationOrderDetail) {
        to[orderId] = record.orderId
        to[diseaseCategory] = record.diseaseCategory
        to[patientDiseaseId] = record.patientDiseaseId
        to[startReason] = record.startReason
        to[startDateForLimit] = record.startDateForLimit
        to[hasPt] = record.hasPt
        to[hasOt] = record.hasOt
        to[hasSt] = record.hasSt
        to[ptContent] = record.ptContent
        to[otContent] = record.otContent
        to[stContent] = record.stContent
        to[complication] = record.complication
        to[contraindication] = record.contraindication
        to[goal] = record.goal
        to[location] = record.location
        to[planEvaluatedOn] = record.planEvaluatedOn
        to[additionTarget] = record.additionTarget
        to[acuteState] = record.acuteState
        to[additionStartDate] = record.additionStartDate
        to[earlyAdditionAdmissionDate] = record.earlyAdditionAdmissionDate
        to[previousAdmissionDate] = record.previousAdmissionDate
        to[isTransferredIn] = record.isTransferredIn
        to[additionStartReason] = record.additionStartReason
    }
}

/** 急性期リハビリテーション加算の対象の状態と、その期間：状態の記号（BR-261） */
enum class RehabilitationAcutePeriodState { ア, イ, ウ, エ }

@GraphQLDescription("急性期リハビリテーション加算の対象の状態と、その期間。")
data class RehabilitationAcutePeriod(
    val id: Long = 0,
    @GraphQLDescription("リハビリオーダー") val orderId: Long,
    @GraphQLDescription("状態の記号。ア：日常生活の能力が相当に低下。イ：重度の認知症。ウ：特別な管理が必要な処置。エ：感染症") val state: RehabilitationAcutePeriodState,
    @GraphQLDescription("感染症の疑いか。開始日だけを対象にする") val isSuspected: Boolean,
    @GraphQLDescription("開始日") val startedOn: LocalDate,
    @GraphQLDescription("終了日") val endedOn: LocalDate? = null,
)

object RehabilitationAcutePeriodTable : RecordTable<RehabilitationAcutePeriod>("rehabilitation_acute_period", "急性期の対象の状態と期間") {
    val orderId = long("order_id")
    val state = enumerationByName("state", 5, RehabilitationAcutePeriodState::class)
    val isSuspected = bool("is_suspected")
    val startedOn = date("started_on")
    val endedOn = date("ended_on").nullable()

    override fun idOf(record: RehabilitationAcutePeriod) = record.id
    override fun read(row: ResultRow) = RehabilitationAcutePeriod(
        row[id],
        row[orderId],
        row[state],
        row[isSuspected],
        row[startedOn],
        row[endedOn],
    )
    override fun write(to: UpdateBuilder<*>, record: RehabilitationAcutePeriod) {
        to[orderId] = record.orderId
        to[state] = record.state
        to[isSuspected] = record.isSuspected
        to[startedOn] = record.startedOn
        to[endedOn] = record.endedOn
    }
}

/** 食事オーダーの内容：どの食事から始めるか */
enum class MealOrderDetailStartTiming { 朝, 昼, 夕 }

/** 食事オーダーの内容：どの食事まで続けるか */
enum class MealOrderDetailEndTiming { 朝, 昼, 夕 }

/** 食事オーダーの内容：特別食加算の種類 */
enum class MealOrderDetailSpecialDietKind { 治療食, 要嚥下調整食 }

@GraphQLDescription("食事オーダーの内容。")
data class MealOrderDetail(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("どの食事から始めるか") val startTiming: MealOrderDetailStartTiming,
    @GraphQLDescription("どの食事まで続けるか") val endTiming: MealOrderDetailEndTiming? = null,
    @GraphQLDescription("治療食（食事の項目）") val dietItemId: Long? = null,
    @GraphQLDescription("特別食加算の種類") val specialDietKind: MealOrderDetailSpecialDietKind? = null,
    @GraphQLDescription("特別食の根拠となる疾病") val specialDietDisease: String? = null,
    @GraphQLDescription("市販の流動食だけを使うか（1 食の金額が異なる）") val isOnlyTubeProduct: Boolean,
    @GraphQLDescription("主食（食事の項目）") val stapleItemId: Long? = null,
    @GraphQLDescription("副食（食事の項目）") val sideItemId: Long? = null,
    @GraphQLDescription("経管食（食事の項目）") val tubeItemId: Long? = null,
    @GraphQLDescription("飲料（食事の項目）") val drinkItemId: Long? = null,
    @GraphQLDescription("注意事項") val caution: String? = null,
    @GraphQLDescription("退院によって終了日を入れたか。退院を取り消すと、終了日を空に戻す") val isEndedByDischarge: Boolean,
)

object MealOrderDetailTable : RecordTable<MealOrderDetail>("meal_order_detail", "食事オーダーの内容") {
    val orderId = long("order_id")
    val startTiming = enumerationByName("start_timing", 5, MealOrderDetailStartTiming::class)
    val endTiming = enumerationByName("end_timing", 5, MealOrderDetailEndTiming::class).nullable()
    val dietItemId = long("diet_item_id").nullable()
    val specialDietKind = enumerationByName("special_diet_kind", 30, MealOrderDetailSpecialDietKind::class).nullable()
    val specialDietDisease = varchar("special_diet_disease", 100).nullable()
    val isOnlyTubeProduct = bool("is_only_tube_product")
    val stapleItemId = long("staple_item_id").nullable()
    val sideItemId = long("side_item_id").nullable()
    val tubeItemId = long("tube_item_id").nullable()
    val drinkItemId = long("drink_item_id").nullable()
    val caution = varchar("caution", 500).nullable()
    val isEndedByDischarge = bool("is_ended_by_discharge")

    override fun idOf(record: MealOrderDetail) = record.id
    override fun read(row: ResultRow) = MealOrderDetail(
        row[id],
        row[orderId],
        row[startTiming],
        row[endTiming],
        row[dietItemId],
        row[specialDietKind],
        row[specialDietDisease],
        row[isOnlyTubeProduct],
        row[stapleItemId],
        row[sideItemId],
        row[tubeItemId],
        row[drinkItemId],
        row[caution],
        row[isEndedByDischarge],
    )
    override fun write(to: UpdateBuilder<*>, record: MealOrderDetail) {
        to[orderId] = record.orderId
        to[startTiming] = record.startTiming
        to[endTiming] = record.endTiming
        to[dietItemId] = record.dietItemId
        to[specialDietKind] = record.specialDietKind
        to[specialDietDisease] = record.specialDietDisease
        to[isOnlyTubeProduct] = record.isOnlyTubeProduct
        to[stapleItemId] = record.stapleItemId
        to[sideItemId] = record.sideItemId
        to[tubeItemId] = record.tubeItemId
        to[drinkItemId] = record.drinkItemId
        to[caution] = record.caution
        to[isEndedByDischarge] = record.isEndedByDischarge
    }
}

@GraphQLDescription("会計依頼の中の実施済みの項目。")
data class AccountingRequestItem(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("診療行為") val medicalProcedureMasterId: Long? = null,
    @GraphQLDescription("医薬品") val facilityMedicineId: Long? = null,
    @GraphQLDescription("特定器材") val equipmentMasterId: Long? = null,
    @GraphQLDescription("保険外診療") val nonInsuredServiceId: Long? = null,
    @GraphQLDescription("数量") val quantity: BigDecimal,
    @GraphQLDescription("補足") val note: String? = null,
    @GraphQLDescription("実施した時間（分）。麻酔などの、時間で増える加算を計算する（BR-528）") val minutes: Int? = null,
)

object AccountingRequestItemTable : RecordTable<AccountingRequestItem>("accounting_request_item", "会計依頼の中の実施済みの項目") {
    val orderId = long("order_id")
    val medicalProcedureMasterId = long("medical_procedure_master_id").nullable()
    val facilityMedicineId = long("facility_medicine_id").nullable()
    val equipmentMasterId = long("equipment_master_id").nullable()
    val nonInsuredServiceId = long("non_insured_service_id").nullable()
    val quantity = decimal("quantity", 10, 2)
    val note = varchar("note", 500).nullable()
    val minutes = integer("minutes").nullable()

    override fun idOf(record: AccountingRequestItem) = record.id
    override fun read(row: ResultRow) = AccountingRequestItem(
        row[id],
        row[orderId],
        row[medicalProcedureMasterId],
        row[facilityMedicineId],
        row[equipmentMasterId],
        row[nonInsuredServiceId],
        row[quantity],
        row[note],
        row[minutes],
    )
    override fun write(to: UpdateBuilder<*>, record: AccountingRequestItem) {
        to[orderId] = record.orderId
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[facilityMedicineId] = record.facilityMedicineId
        to[equipmentMasterId] = record.equipmentMasterId
        to[nonInsuredServiceId] = record.nonInsuredServiceId
        to[quantity] = record.quantity
        to[note] = record.note
        to[minutes] = record.minutes
    }
}

@GraphQLDescription("値が足りず、診療行為が一つに決まらなかった、会計依頼の項目。")
data class AccountingRequestChoice(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("区分番号") val sectionCode: String,
    @GraphQLDescription("区分の名前") val name: String,
    @GraphQLDescription("書いた値。「名前=値」を 1 行に一つ") val choiceValues: String? = null,
    @GraphQLDescription("数量") val quantity: BigDecimal,
    @GraphQLDescription("補足") val note: String? = null,
)

object AccountingRequestChoiceTable : RecordTable<AccountingRequestChoice>("accounting_request_choice", "項目の決まっていない会計依頼") {
    val orderId = long("order_id")
    val sectionCode = varchar("section_code", 20)
    val name = varchar("name", 300)
    val choiceValues = varchar("choice_values", 1000).nullable()
    val quantity = decimal("quantity", 10, 2)
    val note = varchar("note", 500).nullable()

    override fun idOf(record: AccountingRequestChoice) = record.id
    override fun read(row: ResultRow) = AccountingRequestChoice(row[id], row[orderId], row[sectionCode], row[name], row[choiceValues], row[quantity], row[note])
    override fun write(to: UpdateBuilder<*>, record: AccountingRequestChoice) {
        to[orderId] = record.orderId
        to[sectionCode] = record.sectionCode
        to[name] = record.name
        to[choiceValues] = record.choiceValues
        to[quantity] = record.quantity
        to[note] = record.note
    }
}

@GraphQLDescription("輸血オーダーの内容（Henry では試作のみ）。")
data class TransfusionOrderDetail(
    val id: Long = 0,
    @GraphQLDescription("オーダー") val orderId: Long,
    @GraphQLDescription("選んだ血液製剤。一覧から選ぶ前のオーダーは空") val facilityMedicineId: Long? = null,
    @GraphQLDescription("血液製剤。選んだときの名称") val product: String,
    @GraphQLDescription("単位数") val units: Int,
    @GraphQLDescription("血液型が確定しているか") val bloodTypeConfirmed: Boolean,
    @GraphQLDescription("緊急かどうか") val isEmergency: Boolean,
    @GraphQLDescription("同意書") val consentFileId: Long? = null,
    @GraphQLDescription("予定時刻") val scheduledTime: String? = null,
    @GraphQLDescription("緊急の理由") val emergencyReason: String? = null,
)

object TransfusionOrderDetailTable : RecordTable<TransfusionOrderDetail>("transfusion_order_detail", "輸血オーダーの内容") {
    val orderId = long("order_id")
    val facilityMedicineId = long("facility_medicine_id").nullable()
    val product = varchar("product", 100)
    val units = integer("units")
    val bloodTypeConfirmed = bool("blood_type_confirmed")
    val isEmergency = bool("is_emergency")
    val consentFileId = long("consent_file_id").nullable()
    val scheduledTime = varchar("scheduled_time", 5).nullable()
    val emergencyReason = varchar("emergency_reason", 500).nullable()

    override fun idOf(record: TransfusionOrderDetail) = record.id
    override fun read(row: ResultRow) = TransfusionOrderDetail(
        row[id],
        row[orderId],
        row[facilityMedicineId],
        row[product],
        row[units],
        row[bloodTypeConfirmed],
        row[isEmergency],
        row[consentFileId],
        row[scheduledTime],
        row[emergencyReason],
    )
    override fun write(to: UpdateBuilder<*>, record: TransfusionOrderDetail) {
        to[orderId] = record.orderId
        to[facilityMedicineId] = record.facilityMedicineId
        to[product] = record.product
        to[units] = record.units
        to[bloodTypeConfirmed] = record.bloodTypeConfirmed
        to[isEmergency] = record.isEmergency
        to[consentFileId] = record.consentFileId
        to[scheduledTime] = record.scheduledTime
        to[emergencyReason] = record.emergencyReason
    }
}
