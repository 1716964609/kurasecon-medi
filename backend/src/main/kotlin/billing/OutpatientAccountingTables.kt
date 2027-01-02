// 外来会計の表（docs/entity-model.md）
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

@GraphQLDescription("保険外費用の説明と同意。")
data class UninsuredConsent(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("費用") val nonInsuredServiceId: Long,
    @GraphQLDescription("入院") val hospitalizationId: Long? = null,
    @GraphQLDescription("差額ベッドの病室") val roomId: Long? = null,
    @GraphQLDescription("説明した金額（税込）。変わると、同意は無効になる") val amount: BigDecimal,
    @GraphQLDescription("説明した日時") val explainedAt: OffsetDateTime,
    @GraphQLDescription("説明した人") val explainedBy: Long,
    @GraphQLDescription("同意日") val consentedOn: LocalDate? = null,
    @GraphQLDescription("同意書") val consentFileId: Long? = null,
    @GraphQLDescription("徴収しない理由") val notCollectedReason: String? = null,
    @GraphQLDescription("取消日") val revokedOn: LocalDate? = null,
)

object UninsuredConsentTable : RecordTable<UninsuredConsent>("uninsured_consent", "保険外費用の説明と同意") {
    val patientId = long("patient_id")
    val nonInsuredServiceId = long("non_insured_service_id")
    val hospitalizationId = long("hospitalization_id").nullable()
    val roomId = long("room_id").nullable()
    val amount = decimal("amount", 10, 2)
    val explainedAt = timestampWithTimeZone("explained_at")
    val explainedBy = long("explained_by")
    val consentedOn = date("consented_on").nullable()
    val consentFileId = long("consent_file_id").nullable()
    val notCollectedReason = varchar("not_collected_reason", 500).nullable()
    val revokedOn = date("revoked_on").nullable()

    override fun idOf(record: UninsuredConsent) = record.id
    override fun read(row: ResultRow) = UninsuredConsent(
        row[id],
        row[patientId],
        row[nonInsuredServiceId],
        row[hospitalizationId],
        row[roomId],
        row[amount],
        row[explainedAt],
        row[explainedBy],
        row[consentedOn],
        row[consentFileId],
        row[notCollectedReason],
        row[revokedOn],
    )
    override fun write(to: UpdateBuilder<*>, record: UninsuredConsent) {
        to[patientId] = record.patientId
        to[nonInsuredServiceId] = record.nonInsuredServiceId
        to[hospitalizationId] = record.hospitalizationId
        to[roomId] = record.roomId
        to[amount] = record.amount
        to[explainedAt] = record.explainedAt
        to[explainedBy] = record.explainedBy
        to[consentedOn] = record.consentedOn
        to[consentFileId] = record.consentFileId
        to[notCollectedReason] = record.notCollectedReason
        to[revokedOn] = record.revokedOn
    }
}

/** 臨床の記録を費用に変える 1 回の依頼。ドメイン図の CostSyncRequest：きっかけ */
enum class CostSyncRequestTrigger { 毎日未明, 手動, 診察終了 }

@GraphQLDescription("臨床の記録を費用に変える 1 回の依頼。ドメイン図の CostSyncRequest。")
data class CostSyncRequest(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("対象の開始日") val targetFrom: LocalDate,
    @GraphQLDescription("対象の終了日") val targetTo: LocalDate,
    @GraphQLDescription("きっかけ") val trigger: CostSyncRequestTrigger,
    @GraphQLDescription("日時") val requestedAt: OffsetDateTime,
)

object CostSyncRequestTable : RecordTable<CostSyncRequest>("cost_sync_request", "臨床の記録を費用に変える 1 回の依頼") {
    val patientId = long("patient_id")
    val targetFrom = date("target_from")
    val targetTo = date("target_to")
    val trigger = enumerationByName("trigger", 20, CostSyncRequestTrigger::class)
    val requestedAt = timestampWithTimeZone("requested_at")

    override fun idOf(record: CostSyncRequest) = record.id
    override fun read(row: ResultRow) = CostSyncRequest(
        row[id],
        row[patientId],
        row[targetFrom],
        row[targetTo],
        row[trigger],
        row[requestedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: CostSyncRequest) {
        to[patientId] = record.patientId
        to[targetFrom] = record.targetFrom
        to[targetTo] = record.targetTo
        to[trigger] = record.trigger
        to[requestedAt] = record.requestedAt
    }
}

/** オーダーや記録から求めた「計上すべき費用」の中間データ。ドメイン図の CostInvocation：根拠 */
enum class CostInvocationSourceKind { オーダー, 実施記録, 文書記録物, 数値記録物, 病棟の設定 }

@GraphQLDescription("オーダーや記録から求めた「計上すべき費用」の中間データ。ドメイン図の CostInvocation。")
data class CostInvocation(
    val id: Long = 0,
    @GraphQLDescription("請求") val costSyncRequestId: Long,
    @GraphQLDescription("根拠") val sourceKind: CostInvocationSourceKind,
    @GraphQLDescription("元データの ID") val sourceId: Long,
    @GraphQLDescription("実施日") val serviceDate: LocalDate,
    @GraphQLDescription("他の診療科のオーダーを、会計に取り込まないと決めた受付（UC-027 A5）。取り込んだときは空") val declinedSessionId: Long? = null,
)

object CostInvocationTable : RecordTable<CostInvocation>("cost_invocation", "オーダーや記録から求めた「計上すべき費用」の中間データ") {
    val costSyncRequestId = long("cost_sync_request_id")
    val sourceKind = enumerationByName("source_kind", 20, CostInvocationSourceKind::class)
    val sourceId = long("source_id")
    val serviceDate = date("service_date")
    val declinedSessionId = long("declined_session_id").nullable()

    override fun idOf(record: CostInvocation) = record.id
    override fun read(row: ResultRow) = CostInvocation(
        row[id],
        row[costSyncRequestId],
        row[sourceKind],
        row[sourceId],
        row[serviceDate],
        row[declinedSessionId],
    )
    override fun write(to: UpdateBuilder<*>, record: CostInvocation) {
        to[costSyncRequestId] = record.costSyncRequestId
        to[sourceKind] = record.sourceKind
        to[sourceId] = record.sourceId
        to[serviceDate] = record.serviceDate
        to[declinedSessionId] = record.declinedSessionId
    }
}

/** 自動で決められない競合。ドメイン図の CostSyncConflict：理由 */
enum class CostSyncConflictReason { 入院の重複, 手動入力との重複, 取り込み後のオーダー変更 }

/** 自動で決められない競合。ドメイン図の CostSyncConflict：対応の方法 */
enum class CostSyncConflictResolution { 会計に取り込む, 初期化して取り込み直す, 取り込まない, 変更を確認済み }

@GraphQLDescription("自動で決められない競合。ドメイン図の CostSyncConflict。")
data class CostSyncConflict(
    val id: Long = 0,
    @GraphQLDescription("中間データ") val costInvocationId: Long,
    @GraphQLDescription("理由") val reason: CostSyncConflictReason,
    @GraphQLDescription("対応の方法") val resolution: CostSyncConflictResolution? = null,
    @GraphQLDescription("解決したか") val isResolved: Boolean,
)

object CostSyncConflictTable : RecordTable<CostSyncConflict>("cost_sync_conflict", "自動で決められない競合") {
    val costInvocationId = long("cost_invocation_id")
    val reason = enumerationByName("reason", 200, CostSyncConflictReason::class)
    val resolution = enumerationByName("resolution", 30, CostSyncConflictResolution::class).nullable()
    val isResolved = bool("is_resolved")

    override fun idOf(record: CostSyncConflict) = record.id
    override fun read(row: ResultRow) = CostSyncConflict(
        row[id],
        row[costInvocationId],
        row[reason],
        row[resolution],
        row[isResolved],
    )
    override fun write(to: UpdateBuilder<*>, record: CostSyncConflict) {
        to[costInvocationId] = record.costInvocationId
        to[reason] = record.reason
        to[resolution] = record.resolution
        to[isResolved] = record.isResolved
    }
}

/** 1 回の外来受診の会計：状態 */
enum class SessionAccountingStatus { 未確定, 確定, 要再確定 }

/** 1 回の外来受診の会計：診察の区分。基本診療料の自動算定に使う */
enum class SessionAccountingVisitKind { 初診, 再診, なし }

@GraphQLDescription("1 回の外来受診の会計。")
data class SessionAccounting(
    val id: Long = 0,
    @GraphQLDescription("受診") val sessionId: Long,
    @GraphQLDescription("状態") val status: SessionAccountingStatus,
    @GraphQLDescription("確定日時") val confirmedAt: OffsetDateTime? = null,
    @GraphQLDescription("診察の区分。基本診療料の自動算定に使う") val visitKind: SessionAccountingVisitKind,
    /** 職員が区分を選んだか。選んだ後は、来院目的との違いを知らせない（BR-486） */
    @get:GraphQLIgnore val isVisitKindChosen: Boolean = false,
)

object SessionAccountingTable : RecordTable<SessionAccounting>("session_accounting", "1 回の外来受診の会計") {
    val sessionId = long("session_id")
    val status = enumerationByName("status", 20, SessionAccountingStatus::class)
    val confirmedAt = timestampWithTimeZone("confirmed_at").nullable()
    val visitKind = enumerationByName("visit_kind", 10, SessionAccountingVisitKind::class)
    val isVisitKindChosen = bool("is_visit_kind_chosen")

    override fun idOf(record: SessionAccounting) = record.id
    override fun read(row: ResultRow) = SessionAccounting(
        row[id],
        row[sessionId],
        row[status],
        row[confirmedAt],
        row[visitKind],
        row[isVisitKindChosen],
    )
    override fun write(to: UpdateBuilder<*>, record: SessionAccounting) {
        to[sessionId] = record.sessionId
        to[status] = record.status
        to[confirmedAt] = record.confirmedAt
        to[visitKind] = record.visitKind
        to[isVisitKindChosen] = record.isVisitKindChosen
    }
}

/** 算定単位。一緒に計算し、一緒にレセプトに載せる組：包括の有無 */
enum class CalculationUnitClaimType { 自動, 常に出来高, 入院料に包括, 算定しない }

/** 算定単位。一緒に計算し、一緒にレセプトに載せる組：労災の処置、手術、リハビリに倍率を掛ける部位（BR-214）。対象でなければ空 */
enum class CalculationUnitAccidentSite { 四肢, 手 }

@GraphQLDescription("算定単位。一緒に計算し、一緒にレセプトに載せる組。")
data class CalculationUnit(
    val id: Long = 0,
    @GraphQLDescription("外来会計") val sessionAccountingId: Long? = null,
    @GraphQLDescription("コストカレンダー") val costCalendarId: Long? = null,
    @GraphQLDescription("適用する保険") val insuranceCombinationId: Long,
    @GraphQLDescription("診療科") val departmentId: Long? = null,
    @GraphQLDescription("診療識別（11 初診～92 特定入院料）") val categoryCode: String,
    @GraphQLDescription("包括の有無") val claimType: CalculationUnitClaimType,
    @GraphQLDescription("自動で算定したか（★）") val isAutoCalculated: Boolean,
    @GraphQLDescription("根拠") val costInvocationId: Long? = null,
    @GraphQLDescription("回数。内服薬では日数") val times: Int,
    @GraphQLDescription("1 回の点数。減算ではマイナスになる") val points: Int,
    @GraphQLDescription("労災の処置、手術、リハビリに倍率を掛ける部位（BR-214）。対象でなければ空") val accidentSite: CalculationUnitAccidentSite? = null,
    @GraphQLDescription("労災と自賠責の、金額の項目の 1 回の額。点数には含まない（BR-301）") val feeAmount: BigDecimal = BigDecimal.ZERO,
    @GraphQLDescription("自賠責の、薬剤等の欄に入る 1 回の点数。points に含む（BR-322）") val medicinePoints: Int = 0,
)

object CalculationUnitTable : RecordTable<CalculationUnit>("calculation_unit", "算定単位") {
    val sessionAccountingId = long("session_accounting_id").nullable()
    val costCalendarId = long("cost_calendar_id").nullable()
    val insuranceCombinationId = long("insurance_combination_id")
    val departmentId = long("department_id").nullable()
    val categoryCode = varchar("category_code", 3)
    val claimType = enumerationByName("claim_type", 30, CalculationUnitClaimType::class)
    val isAutoCalculated = bool("is_auto_calculated")
    val costInvocationId = long("cost_invocation_id").nullable()
    val times = integer("times")
    val points = integer("points")
    val accidentSite = enumerationByName("accident_site", 10, CalculationUnitAccidentSite::class).nullable()
    val feeAmount = decimal("fee_amount", 12, 2)
    val medicinePoints = integer("medicine_points")

    override fun idOf(record: CalculationUnit) = record.id
    override fun read(row: ResultRow) = CalculationUnit(
        row[id],
        row[sessionAccountingId],
        row[costCalendarId],
        row[insuranceCombinationId],
        row[departmentId],
        row[categoryCode],
        row[claimType],
        row[isAutoCalculated],
        row[costInvocationId],
        row[times],
        row[points],
        row[accidentSite],
        row[feeAmount],
        row[medicinePoints],
    )
    override fun write(to: UpdateBuilder<*>, record: CalculationUnit) {
        to[sessionAccountingId] = record.sessionAccountingId
        to[costCalendarId] = record.costCalendarId
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[departmentId] = record.departmentId
        to[categoryCode] = record.categoryCode
        to[claimType] = record.claimType
        to[isAutoCalculated] = record.isAutoCalculated
        to[costInvocationId] = record.costInvocationId
        to[times] = record.times
        to[points] = record.points
        to[accidentSite] = record.accidentSite
        to[feeAmount] = record.feeAmount
        to[medicinePoints] = record.medicinePoints
    }
}

/** 算定単位の中の 1 項目：何に包括されているか */
enum class CalculationItemBundledBy { 入院料, DPC, 管理料, 手術, なし, まとめ, 回数の上限 }

/** 算定単位の中の 1 項目：どのように入ったか。取り込み直しても「手動」は残る */
enum class CalculationItemOrigin { 取り込み, 自動, 手動 }

/** 算定単位の中の 1 項目：特別の料金の種類。あれば、保険の点数は残りの価格で計算する */
enum class CalculationItemSpecialCharge { 一部保険外療養, 長期収載品 }

@GraphQLDescription("算定単位の中の 1 項目。")
data class CalculationItem(
    val id: Long = 0,
    @GraphQLDescription("算定単位") val calculationUnitId: Long,
    @GraphQLDescription("診療行為") val medicalProcedureMasterId: Long? = null,
    @GraphQLDescription("医薬品") val medicineMasterId: Long? = null,
    @GraphQLDescription("特定器材") val equipmentMasterId: Long? = null,
    @GraphQLDescription("コメント") val commentMasterId: Long? = null,
    @GraphQLDescription("保険外診療") val nonInsuredServiceId: Long? = null,
    @GraphQLDescription("食事と生活療養の費用") val mealFeeId: Long? = null,
    @GraphQLDescription("取り込んだときの単価（税込）。室料差額、食事、労災と自賠責の金額の項目に使い、後で単価が変わっても変えない（BR-187）") val unitPrice: BigDecimal? = null,
    @GraphQLDescription("数量") val quantity: BigDecimal,
    @GraphQLDescription("コメントに記入した値") val commentValue: String? = null,
    @GraphQLDescription("何に包括されているか") val bundledBy: CalculationItemBundledBy? = null,
    @GraphQLDescription("持参薬かどうか") val isBroughtIn: Boolean,
    @GraphQLDescription("どのように入ったか。取り込み直しても「手動」は残る") val origin: CalculationItemOrigin,
    @GraphQLDescription("特別の料金の種類。あれば、保険の点数は残りの価格で計算する") val specialCharge: CalculationItemSpecialCharge? = null,
    @GraphQLDescription("点数に掛ける割合（80 は 100 分の 80）。同じ部位の 2 種類目の写真診断などに入り、職員が外せる（BR-266、BR-267）") val ratePercent: Int? = null,
    @GraphQLDescription("労災と自賠責だけの項目。健康保険の項目の代わりに算定するときは、元の項目への参照も残す（BR-302）") val accidentFeeItemId: Long? = null,
    @GraphQLDescription("自賠責の明細書の欄。自賠責の分だけが持つ（BR-308）") val statementColumn: StatementColumn? = null,
    @GraphQLDescription("職員が欄を選び直したか。選び直した欄は、計算し直しても変えない") val isColumnManual: Boolean? = null,
)

object CalculationItemTable : RecordTable<CalculationItem>("calculation_item", "算定単位の中の 1 項目") {
    val calculationUnitId = long("calculation_unit_id")
    val medicalProcedureMasterId = long("medical_procedure_master_id").nullable()
    val medicineMasterId = long("medicine_master_id").nullable()
    val equipmentMasterId = long("equipment_master_id").nullable()
    val commentMasterId = long("comment_master_id").nullable()
    val nonInsuredServiceId = long("non_insured_service_id").nullable()
    val mealFeeId = long("meal_fee_id").nullable()
    val unitPrice = decimal("unit_price", 10, 2).nullable()
    val quantity = decimal("quantity", 10, 5)
    val commentValue = varchar("comment_value", 500).nullable()
    val bundledBy = enumerationByName("bundled_by", 20, CalculationItemBundledBy::class).nullable()
    val isBroughtIn = bool("is_brought_in")
    val origin = enumerationByName("origin", 10, CalculationItemOrigin::class)
    val specialCharge = enumerationByName("special_charge", 20, CalculationItemSpecialCharge::class).nullable()
    val ratePercent = integer("rate_percent").nullable()
    val accidentFeeItemId = long("accident_fee_item_id").nullable()
    val statementColumn = enumerationByName("statement_column", 10, StatementColumn::class).nullable()
    val isColumnManual = bool("is_column_manual").nullable()

    override fun idOf(record: CalculationItem) = record.id
    override fun read(row: ResultRow) = CalculationItem(
        row[id],
        row[calculationUnitId],
        row[medicalProcedureMasterId],
        row[medicineMasterId],
        row[equipmentMasterId],
        row[commentMasterId],
        row[nonInsuredServiceId],
        row[mealFeeId],
        row[unitPrice],
        row[quantity],
        row[commentValue],
        row[bundledBy],
        row[isBroughtIn],
        row[origin],
        row[specialCharge],
        row[ratePercent],
        row[accidentFeeItemId],
        row[statementColumn],
        row[isColumnManual],
    )
    override fun write(to: UpdateBuilder<*>, record: CalculationItem) {
        to[calculationUnitId] = record.calculationUnitId
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[medicineMasterId] = record.medicineMasterId
        to[equipmentMasterId] = record.equipmentMasterId
        to[commentMasterId] = record.commentMasterId
        to[nonInsuredServiceId] = record.nonInsuredServiceId
        to[mealFeeId] = record.mealFeeId
        to[unitPrice] = record.unitPrice
        to[quantity] = record.quantity
        to[commentValue] = record.commentValue
        to[bundledBy] = record.bundledBy
        to[isBroughtIn] = record.isBroughtIn
        to[origin] = record.origin
        to[specialCharge] = record.specialCharge
        to[ratePercent] = record.ratePercent
        to[accidentFeeItemId] = record.accidentFeeItemId
        to[statementColumn] = record.statementColumn
        to[isColumnManual] = record.isColumnManual
    }
}

/** 会計の問題の報告。ドメイン図の CostCalendarProblemReport：重要度 */
enum class AccountingProblemReportSeverity { `赤（確定できない）`, `黄（請求に問題のおそれ）`, `青（要確認）` }

@GraphQLDescription("会計の問題の報告。ドメイン図の CostCalendarProblemReport。")
data class AccountingProblemReport(
    val id: Long = 0,
    @GraphQLDescription("外来会計") val sessionAccountingId: Long? = null,
    @GraphQLDescription("コストカレンダー") val costCalendarId: Long? = null,
    @GraphQLDescription("重要度") val severity: AccountingProblemReportSeverity,
    @GraphQLDescription("内容") val message: String,
    @GraphQLDescription("日付") val serviceDate: LocalDate? = null,
    @GraphQLDescription("解決済みの印があるか") val isDismissed: Boolean,
    @GraphQLDescription("同じ内容の手がかりと、確認の依頼を並べるための文字列。CALCULATION_HINT の hintKey と同じ（UC-090）") val hintKey: String? = null,
)

object AccountingProblemReportTable : RecordTable<AccountingProblemReport>("accounting_problem_report", "会計の問題の報告") {
    val sessionAccountingId = long("session_accounting_id").nullable()
    val costCalendarId = long("cost_calendar_id").nullable()
    val severity = enumerationByName("severity", 20, AccountingProblemReportSeverity::class)
    val message = varchar("message", 500)
    val serviceDate = date("service_date").nullable()
    val isDismissed = bool("is_dismissed")
    val hintKey = varchar("hint_key", 300).nullable()

    override fun idOf(record: AccountingProblemReport) = record.id
    override fun read(row: ResultRow) = AccountingProblemReport(
        row[id],
        row[sessionAccountingId],
        row[costCalendarId],
        row[severity],
        row[message],
        row[serviceDate],
        row[isDismissed],
        row[hintKey],
    )
    override fun write(to: UpdateBuilder<*>, record: AccountingProblemReport) {
        to[sessionAccountingId] = record.sessionAccountingId
        to[costCalendarId] = record.costCalendarId
        to[severity] = record.severity
        to[message] = record.message
        to[serviceDate] = record.serviceDate
        to[isDismissed] = record.isDismissed
        to[hintKey] = record.hintKey
    }
}

/** 会計の変更履歴：きっかけ */
enum class AccountingRevisionTrigger { 確定して請求, 自動取り込み, 編集, 自動算定, 手動取り込み, 初期化して取り込み直し }

@GraphQLDescription("会計の変更履歴。")
data class AccountingRevision(
    val id: Long = 0,
    @GraphQLDescription("外来会計") val sessionAccountingId: Long? = null,
    @GraphQLDescription("コストカレンダー") val costCalendarId: Long? = null,
    @GraphQLDescription("操作者") val editedBy: Long? = null,
    @GraphQLDescription("日時") val editedAt: OffsetDateTime,
    @GraphQLDescription("きっかけ") val trigger: AccountingRevisionTrigger,
    @GraphQLDescription("前回との点数の差") val pointDifference: Int,
    @GraphQLDescription("当時の内容") val snapshot: String,
)

object AccountingRevisionTable : RecordTable<AccountingRevision>("accounting_revision", "会計の変更履歴") {
    val sessionAccountingId = long("session_accounting_id").nullable()
    val costCalendarId = long("cost_calendar_id").nullable()
    val editedBy = long("edited_by").nullable()
    val editedAt = timestampWithTimeZone("edited_at")
    val trigger = enumerationByName("trigger", 30, AccountingRevisionTrigger::class)
    val pointDifference = integer("point_difference")
    val snapshot = text("snapshot")

    override fun idOf(record: AccountingRevision) = record.id
    override fun read(row: ResultRow) = AccountingRevision(
        row[id],
        row[sessionAccountingId],
        row[costCalendarId],
        row[editedBy],
        row[editedAt],
        row[trigger],
        row[pointDifference],
        row[snapshot],
    )
    override fun write(to: UpdateBuilder<*>, record: AccountingRevision) {
        to[sessionAccountingId] = record.sessionAccountingId
        to[costCalendarId] = record.costCalendarId
        to[editedBy] = record.editedBy
        to[editedAt] = record.editedAt
        to[trigger] = record.trigger
        to[pointDifference] = record.pointDifference
        to[snapshot] = record.snapshot
    }
}

/** 過去にいつ何を算定したか。回数制限の判定に使う。ドメイン図の CalculationHistory：入外 */
enum class CalculationHistoryScope { 外来, 入院 }

@GraphQLDescription("過去にいつ何を算定したか。回数制限の判定に使う。ドメイン図の CalculationHistory。")
data class CalculationHistory(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("診療行為") val medicalProcedureMasterId: Long,
    @GraphQLDescription("算定日") val calculatedOn: LocalDate,
    @GraphQLDescription("入外") val scope: CalculationHistoryScope,
    /** DPC の点数に含めたか。点数には入っていない（BR-531） */
    @get:GraphQLIgnore val isDpcBundled: Boolean = false,
)

object CalculationHistoryTable : RecordTable<CalculationHistory>("calculation_history", "過去にいつ何を算定したか") {
    val patientId = long("patient_id")
    val medicalProcedureMasterId = long("medical_procedure_master_id")
    val calculatedOn = date("calculated_on")
    val scope = enumerationByName("scope", 10, CalculationHistoryScope::class)
    val isDpcBundled = bool("is_dpc_bundled")

    override fun idOf(record: CalculationHistory) = record.id
    override fun read(row: ResultRow) = CalculationHistory(
        row[id],
        row[patientId],
        row[medicalProcedureMasterId],
        row[calculatedOn],
        row[scope],
        row[isDpcBundled],
    )
    override fun write(to: UpdateBuilder<*>, record: CalculationHistory) {
        to[patientId] = record.patientId
        to[medicalProcedureMasterId] = record.medicalProcedureMasterId
        to[calculatedOn] = record.calculatedOn
        to[scope] = record.scope
        to[isDpcBundled] = record.isDpcBundled
    }
}

/** 患者への請求。ドメイン図の SessionInvoice と HospitalizationInvoice に当たる：状態 */
enum class InvoiceStatus { `作成済（未確定）`, 確定済, 請求後変更, 取消済 }

@GraphQLDescription("患者への請求。ドメイン図の SessionInvoice と HospitalizationInvoice に当たる。")
data class Invoice(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("外来会計") val sessionAccountingId: Long? = null,
    @GraphQLDescription("コストカレンダー") val costCalendarId: Long? = null,
    @GraphQLDescription("請求日") val issuedOn: LocalDate,
    @GraphQLDescription("合計点数") val totalPoints: Int,
    @GraphQLDescription("保険診療の請求額") val insuranceAmount: BigDecimal,
    @GraphQLDescription("食事と生活療養の標準負担額。外来では 0") val mealAmount: BigDecimal,
    @GraphQLDescription("保険外の請求額") val privateAmount: BigDecimal,
    @GraphQLDescription("割引") val discountAmount: BigDecimal,
    @GraphQLDescription("手動で書き換えた負担額。レセプトには影響しない") val overriddenAmount: BigDecimal? = null,
    @GraphQLDescription("手動で書き換えた食事の標準負担額") val overriddenMealAmount: BigDecimal? = null,
    @GraphQLDescription("状態") val status: InvoiceStatus,
    @GraphQLDescription("以後の回収・返金をしないか") val excludedFromCollection: Boolean,
    @GraphQLDescription("自賠責の明細書から作った請求（差額、文書料）のとき、その明細書。受診にも入院にもひも付かない") val accidentStatementId: Long? = null,
)

object InvoiceTable : RecordTable<Invoice>("invoice", "患者への請求") {
    val patientId = long("patient_id")
    val sessionAccountingId = long("session_accounting_id").nullable()
    val costCalendarId = long("cost_calendar_id").nullable()
    val issuedOn = date("issued_on")
    val totalPoints = integer("total_points")
    val insuranceAmount = decimal("insurance_amount", 10, 2)
    val mealAmount = decimal("meal_amount", 10, 2)
    val privateAmount = decimal("private_amount", 10, 2)
    val discountAmount = decimal("discount_amount", 10, 2)
    val overriddenAmount = decimal("overridden_amount", 10, 2).nullable()
    val overriddenMealAmount = decimal("overridden_meal_amount", 10, 2).nullable()
    val status = enumerationByName("status", 20, InvoiceStatus::class)
    val excludedFromCollection = bool("excluded_from_collection")
    val accidentStatementId = long("accident_statement_id").nullable()

    override fun idOf(record: Invoice) = record.id
    override fun read(row: ResultRow) = Invoice(
        row[id],
        row[patientId],
        row[sessionAccountingId],
        row[costCalendarId],
        row[issuedOn],
        row[totalPoints],
        row[insuranceAmount],
        row[mealAmount],
        row[privateAmount],
        row[discountAmount],
        row[overriddenAmount],
        row[overriddenMealAmount],
        row[status],
        row[excludedFromCollection],
        row[accidentStatementId],
    )
    override fun write(to: UpdateBuilder<*>, record: Invoice) {
        to[patientId] = record.patientId
        to[sessionAccountingId] = record.sessionAccountingId
        to[costCalendarId] = record.costCalendarId
        to[issuedOn] = record.issuedOn
        to[totalPoints] = record.totalPoints
        to[insuranceAmount] = record.insuranceAmount
        to[mealAmount] = record.mealAmount
        to[privateAmount] = record.privateAmount
        to[discountAmount] = record.discountAmount
        to[overriddenAmount] = record.overriddenAmount
        to[overriddenMealAmount] = record.overriddenMealAmount
        to[status] = record.status
        to[excludedFromCollection] = record.excludedFromCollection
        to[accidentStatementId] = record.accidentStatementId
    }
}

/** 処方ごとの特別の料金：種類 */
enum class PartialUninsuredChargeKind { 一部保険外療養, 長期収載品 }

@GraphQLDescription("処方ごとの特別の料金。")
data class PartialUninsuredCharge(
    val id: Long = 0,
    @GraphQLDescription("請求") val invoiceId: Long,
    @GraphQLDescription("種類") val kind: PartialUninsuredChargeKind,
    @GraphQLDescription("端数処理前の合計") val rawAmount: BigDecimal,
    @GraphQLDescription("端数処理後の金額") val amount: BigDecimal,
    @GraphQLDescription("消費税。一部保険外療養は 0") val taxAmount: BigDecimal,
)

object PartialUninsuredChargeTable : RecordTable<PartialUninsuredCharge>("partial_uninsured_charge", "処方ごとの特別の料金") {
    val invoiceId = long("invoice_id")
    val kind = enumerationByName("kind", 20, PartialUninsuredChargeKind::class)
    val rawAmount = decimal("raw_amount", 10, 2)
    val amount = decimal("amount", 10, 2)
    val taxAmount = decimal("tax_amount", 10, 2)

    override fun idOf(record: PartialUninsuredCharge) = record.id
    override fun read(row: ResultRow) = PartialUninsuredCharge(
        row[id],
        row[invoiceId],
        row[kind],
        row[rawAmount],
        row[amount],
        row[taxAmount],
    )
    override fun write(to: UpdateBuilder<*>, record: PartialUninsuredCharge) {
        to[invoiceId] = record.invoiceId
        to[kind] = record.kind
        to[rawAmount] = record.rawAmount
        to[amount] = record.amount
        to[taxAmount] = record.taxAmount
    }
}

@GraphQLDescription("外来の一括精算。一人の患者の一定期間の未収をまとめる。")
data class BatchSettlement(
    val id: Long = 0,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("開始日") val periodFrom: LocalDate,
    @GraphQLDescription("終了日") val periodTo: LocalDate,
    @GraphQLDescription("合計") val totalAmount: BigDecimal,
    @GraphQLDescription("精算日時") val settledAt: OffsetDateTime,
    @GraphQLDescription("取消日時") val canceledAt: OffsetDateTime? = null,
)

object BatchSettlementTable : RecordTable<BatchSettlement>("batch_settlement", "外来の一括精算") {
    val patientId = long("patient_id")
    val periodFrom = date("period_from")
    val periodTo = date("period_to")
    val totalAmount = decimal("total_amount", 10, 2)
    val settledAt = timestampWithTimeZone("settled_at")
    val canceledAt = timestampWithTimeZone("canceled_at").nullable()

    override fun idOf(record: BatchSettlement) = record.id
    override fun read(row: ResultRow) = BatchSettlement(
        row[id],
        row[patientId],
        row[periodFrom],
        row[periodTo],
        row[totalAmount],
        row[settledAt],
        row[canceledAt],
    )
    override fun write(to: UpdateBuilder<*>, record: BatchSettlement) {
        to[patientId] = record.patientId
        to[periodFrom] = record.periodFrom
        to[periodTo] = record.periodTo
        to[totalAmount] = record.totalAmount
        to[settledAt] = record.settledAt
        to[canceledAt] = record.canceledAt
    }
}

@GraphQLDescription("領収。ドメイン図の HospitalizationPayment に当たる。")
data class Payment(
    val id: Long = 0,
    @GraphQLDescription("請求") val invoiceId: Long,
    @GraphQLDescription("支払方法") val paymentMethodId: Long? = null,
    @GraphQLDescription("一括精算") val batchSettlementId: Long? = null,
    @GraphQLDescription("金額。取消のときはマイナス") val amount: BigDecimal,
    @GraphQLDescription("領収日時") val paidAt: OffsetDateTime,
    @GraphQLDescription("登録者") val receivedBy: Long? = null,
    @GraphQLDescription("取り消した領収。取消のマイナスの領収だけが持つ") val canceledPaymentId: Long? = null,
)

object PaymentTable : RecordTable<Payment>("payment", "領収") {
    val invoiceId = long("invoice_id")
    val paymentMethodId = long("payment_method_id").nullable()
    val batchSettlementId = long("batch_settlement_id").nullable()
    val amount = decimal("amount", 10, 2)
    val paidAt = timestampWithTimeZone("paid_at")
    val receivedBy = long("received_by").nullable()
    val canceledPaymentId = long("canceled_payment_id").nullable()

    override fun idOf(record: Payment) = record.id
    override fun read(row: ResultRow) = Payment(
        row[id],
        row[invoiceId],
        row[paymentMethodId],
        row[batchSettlementId],
        row[amount],
        row[paidAt],
        row[receivedBy],
        row[canceledPaymentId],
    )
    override fun write(to: UpdateBuilder<*>, record: Payment) {
        to[invoiceId] = record.invoiceId
        to[paymentMethodId] = record.paymentMethodId
        to[batchSettlementId] = record.batchSettlementId
        to[amount] = record.amount
        to[paidAt] = record.paidAt
        to[receivedBy] = record.receivedBy
        to[canceledPaymentId] = record.canceledPaymentId
    }
}
