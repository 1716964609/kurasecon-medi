// 入院会計の表（docs/entity-model.md）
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

/** 1 回の入院の分類の決定：状態 */
enum class DpcCodingStatus { 暫定, 確定 }

@GraphQLDescription("1 回の入院の分類の決定。")
data class DpcCoding(
    val id: Long = 0,
    @GraphQLDescription("入院") val hospitalizationId: Long,
    @GraphQLDescription("分類") val dpcClassificationId: Long? = null,
    @GraphQLDescription("決定した医師") val decidedBy: Long,
    @GraphQLDescription("状態") val status: DpcCodingStatus,
    @GraphQLDescription("包括の計算の起算日") val periodStart: LocalDate,
    @GraphQLDescription("7 日以内の前回の入院と合わせて 1 回とみなすか") val isSameSeries: Boolean,
    @GraphQLDescription("出来高に切り替える理由のコード（01～11）") val feeForServiceReason: String? = null,
    @GraphQLDescription("決定日時") val decidedAt: OffsetDateTime,
)

object DpcCodingTable : RecordTable<DpcCoding>("dpc_coding", "1 回の入院の分類の決定") {
    val hospitalizationId = long("hospitalization_id")
    val dpcClassificationId = long("dpc_classification_id").nullable()
    val decidedBy = long("decided_by")
    val status = enumerationByName("status", 10, DpcCodingStatus::class)
    val periodStart = date("period_start")
    val isSameSeries = bool("is_same_series")
    val feeForServiceReason = varchar("fee_for_service_reason", 2).nullable()
    val decidedAt = timestampWithTimeZone("decided_at")

    override fun idOf(record: DpcCoding) = record.id
    override fun read(row: ResultRow) = DpcCoding(
        row[id],
        row[hospitalizationId],
        row[dpcClassificationId],
        row[decidedBy],
        row[status],
        row[periodStart],
        row[isSameSeries],
        row[feeForServiceReason],
        row[decidedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: DpcCoding) {
        to[hospitalizationId] = record.hospitalizationId
        to[dpcClassificationId] = record.dpcClassificationId
        to[decidedBy] = record.decidedBy
        to[status] = record.status
        to[periodStart] = record.periodStart
        to[isSameSeries] = record.isSameSeries
        to[feeForServiceReason] = record.feeForServiceReason
        to[decidedAt] = record.decidedAt
    }
}

@GraphQLDescription("1 か月分の包括部分と、退院月の調整。")
data class DpcMonthlyAmount(
    val id: Long = 0,
    @GraphQLDescription("分類の決定") val dpcCodingId: Long,
    @GraphQLDescription("診療月") val yearMonth: String,
    @GraphQLDescription("入院期間Ⅰの日数") val days1: Int,
    @GraphQLDescription("入院期間Ⅱの日数") val days2: Int,
    @GraphQLDescription("入院期間Ⅲの日数") val days3: Int,
    @GraphQLDescription("係数を掛けた後の点数") val points: Int,
    @GraphQLDescription("分類が変わったときのこの月への調整") val adjustmentPoints: Int? = null,
)

object DpcMonthlyAmountTable : RecordTable<DpcMonthlyAmount>("dpc_monthly_amount", "1 か月分の包括部分と、退院月の調整") {
    val dpcCodingId = long("dpc_coding_id")
    val yearMonth = varchar("year_month", 7)
    val days1 = integer("days_1")
    val days2 = integer("days_2")
    val days3 = integer("days_3")
    val points = integer("points")
    val adjustmentPoints = integer("adjustment_points").nullable()

    override fun idOf(record: DpcMonthlyAmount) = record.id
    override fun read(row: ResultRow) = DpcMonthlyAmount(
        row[id],
        row[dpcCodingId],
        row[yearMonth],
        row[days1],
        row[days2],
        row[days3],
        row[points],
        row[adjustmentPoints],
    )
    override fun write(to: UpdateBuilder<*>, record: DpcMonthlyAmount) {
        to[dpcCodingId] = record.dpcCodingId
        to[yearMonth] = record.yearMonth
        to[days1] = record.days1
        to[days2] = record.days2
        to[days3] = record.days3
        to[points] = record.points
        to[adjustmentPoints] = record.adjustmentPoints
    }
}

@GraphQLDescription("入院 1 か月分の会計（コストカレンダー）。ドメイン図の CostCalendar。")
data class CostCalendar(
    val id: Long = 0,
    @GraphQLDescription("入院") val hospitalizationId: Long,
    @GraphQLDescription("診療月") val yearMonth: String,
    @GraphQLDescription("ロックしているか") val isLocked: Boolean,
)

object CostCalendarTable : RecordTable<CostCalendar>("cost_calendar", "入院 1 か月分の会計") {
    val hospitalizationId = long("hospitalization_id")
    val yearMonth = varchar("year_month", 7)
    val isLocked = bool("is_locked")

    override fun idOf(record: CostCalendar) = record.id
    override fun read(row: ResultRow) = CostCalendar(
        row[id],
        row[hospitalizationId],
        row[yearMonth],
        row[isLocked],
    )
    override fun write(to: UpdateBuilder<*>, record: CostCalendar) {
        to[hospitalizationId] = record.hospitalizationId
        to[yearMonth] = record.yearMonth
        to[isLocked] = record.isLocked
    }
}

/** 処理の進み具合。ドメイン図の CostSyncJobEntry：状態 */
enum class CostSyncJobEntryStatus { 待機, 処理中, 完了, 失敗 }

@GraphQLDescription("処理の進み具合。ドメイン図の CostSyncJobEntry。")
data class CostSyncJobEntry(
    val id: Long = 0,
    @GraphQLDescription("請求") val costSyncRequestId: Long,
    @GraphQLDescription("状態") val status: CostSyncJobEntryStatus,
    @GraphQLDescription("完了日時") val finishedAt: OffsetDateTime? = null,
)

object CostSyncJobEntryTable : RecordTable<CostSyncJobEntry>("cost_sync_job_entry", "処理の進み具合") {
    val costSyncRequestId = long("cost_sync_request_id")
    val status = enumerationByName("status", 20, CostSyncJobEntryStatus::class)
    val finishedAt = timestampWithTimeZone("finished_at").nullable()

    override fun idOf(record: CostSyncJobEntry) = record.id
    override fun read(row: ResultRow) = CostSyncJobEntry(
        row[id],
        row[costSyncRequestId],
        row[status],
        row[finishedAt],
    )
    override fun write(to: UpdateBuilder<*>, record: CostSyncJobEntry) {
        to[costSyncRequestId] = record.costSyncRequestId
        to[status] = record.status
        to[finishedAt] = record.finishedAt
    }
}

@GraphQLDescription("カレンダーのある日の回数。")
data class CalculationDailyCount(
    val id: Long = 0,
    @GraphQLDescription("算定単位") val calculationUnitId: Long,
    @GraphQLDescription("日付") val serviceDate: LocalDate,
    @GraphQLDescription("回数") val count: Int,
)

object CalculationDailyCountTable : RecordTable<CalculationDailyCount>("calculation_daily_count", "カレンダーのある日の回数") {
    val calculationUnitId = long("calculation_unit_id")
    val serviceDate = date("service_date")
    val count = integer("count")

    override fun idOf(record: CalculationDailyCount) = record.id
    override fun read(row: ResultRow) = CalculationDailyCount(
        row[id],
        row[calculationUnitId],
        row[serviceDate],
        row[count],
    )
    override fun write(to: UpdateBuilder<*>, record: CalculationDailyCount) {
        to[calculationUnitId] = record.calculationUnitId
        to[serviceDate] = record.serviceDate
        to[count] = record.count
    }
}

@GraphQLDescription("入院 1 か月分の患者負担額。ドメイン図の MonthlyHospitalizationPatientBurdenAmount。")
data class MonthlyBurdenAmount(
    val id: Long = 0,
    @GraphQLDescription("コストカレンダー") val costCalendarId: Long,
    @GraphQLDescription("保険組合せ") val insuranceCombinationId: Long,
    @GraphQLDescription("合計点数") val totalPoints: Int,
    @GraphQLDescription("保険診療の自己負担") val insuranceBurden: BigDecimal,
    @GraphQLDescription("食事・生活療養の自己負担") val mealBurden: BigDecimal,
    @GraphQLDescription("自費の金額") val privateBurden: BigDecimal,
)

object MonthlyBurdenAmountTable : RecordTable<MonthlyBurdenAmount>("monthly_burden_amount", "入院 1 か月分の患者負担額") {
    val costCalendarId = long("cost_calendar_id")
    val insuranceCombinationId = long("insurance_combination_id")
    val totalPoints = integer("total_points")
    val insuranceBurden = decimal("insurance_burden", 10, 2)
    val mealBurden = decimal("meal_burden", 10, 2)
    val privateBurden = decimal("private_burden", 10, 2)

    override fun idOf(record: MonthlyBurdenAmount) = record.id
    override fun read(row: ResultRow) = MonthlyBurdenAmount(
        row[id],
        row[costCalendarId],
        row[insuranceCombinationId],
        row[totalPoints],
        row[insuranceBurden],
        row[mealBurden],
        row[privateBurden],
    )
    override fun write(to: UpdateBuilder<*>, record: MonthlyBurdenAmount) {
        to[costCalendarId] = record.costCalendarId
        to[insuranceCombinationId] = record.insuranceCombinationId
        to[totalPoints] = record.totalPoints
        to[insuranceBurden] = record.insuranceBurden
        to[mealBurden] = record.mealBurden
        to[privateBurden] = record.privateBurden
    }
}

/** 入院の請求、領収、印刷の一括処理：種類 */
enum class InvoiceBatchKind { 請求, 領収, 印刷 }

/** 入院の請求、領収、印刷の一括処理：状態 */
enum class InvoiceBatchStatus { 処理中, 完了, 中断 }

@GraphQLDescription("入院の請求、領収、印刷の一括処理。")
data class InvoiceBatch(
    val id: Long = 0,
    @GraphQLDescription("医療機関") val medicalInstitutionId: Long,
    @GraphQLDescription("操作者") val requestedBy: Long,
    @GraphQLDescription("種類") val kind: InvoiceBatchKind,
    @GraphQLDescription("状態") val status: InvoiceBatchStatus,
    @GraphQLDescription("開始日時") val startedAt: OffsetDateTime,
    @GraphQLDescription("終了日時") val finishedAt: OffsetDateTime? = null,
    @GraphQLDescription("一括領収の支払方法。0 円だけの領収ではなくてもよい") val paymentMethodId: Long? = null,
    @GraphQLDescription("一括領収の領収日時") val paidAt: OffsetDateTime? = null,
)

object InvoiceBatchTable : RecordTable<InvoiceBatch>("invoice_batch", "入院の請求、領収、印刷の一括処理") {
    val medicalInstitutionId = long("medical_institution_id")
    val requestedBy = long("requested_by")
    val kind = enumerationByName("kind", 10, InvoiceBatchKind::class)
    val status = enumerationByName("status", 20, InvoiceBatchStatus::class)
    val startedAt = timestampWithTimeZone("started_at")
    val finishedAt = timestampWithTimeZone("finished_at").nullable()
    val paymentMethodId = long("payment_method_id").nullable()
    val paidAt = timestampWithTimeZone("paid_at").nullable()

    override fun idOf(record: InvoiceBatch) = record.id
    override fun read(row: ResultRow) = InvoiceBatch(
        row[id],
        row[medicalInstitutionId],
        row[requestedBy],
        row[kind],
        row[status],
        row[startedAt],
        row[finishedAt],
        row[paymentMethodId],
        row[paidAt],
    )
    override fun write(to: UpdateBuilder<*>, record: InvoiceBatch) {
        to[medicalInstitutionId] = record.medicalInstitutionId
        to[requestedBy] = record.requestedBy
        to[kind] = record.kind
        to[status] = record.status
        to[startedAt] = record.startedAt
        to[finishedAt] = record.finishedAt
        to[paymentMethodId] = record.paymentMethodId
        to[paidAt] = record.paidAt
    }
}

/** 一括処理の中の 1 件：結果 */
enum class InvoiceBatchItemResult { 成功, 失敗, 未処理 }

@GraphQLDescription("一括処理の中の 1 件。")
data class InvoiceBatchItem(
    val id: Long = 0,
    @GraphQLDescription("一括処理") val invoiceBatchId: Long,
    @GraphQLDescription("コストカレンダー") val costCalendarId: Long,
    @GraphQLDescription("結果") val result: InvoiceBatchItemResult,
    @GraphQLDescription("失敗の原因") val errorMessage: String? = null,
)

object InvoiceBatchItemTable : RecordTable<InvoiceBatchItem>("invoice_batch_item", "一括処理の中の 1 件") {
    val invoiceBatchId = long("invoice_batch_id")
    val costCalendarId = long("cost_calendar_id")
    val result = enumerationByName("result", 10, InvoiceBatchItemResult::class)
    val errorMessage = varchar("error_message", 500).nullable()

    override fun idOf(record: InvoiceBatchItem) = record.id
    override fun read(row: ResultRow) = InvoiceBatchItem(
        row[id],
        row[invoiceBatchId],
        row[costCalendarId],
        row[result],
        row[errorMessage],
    )
    override fun write(to: UpdateBuilder<*>, record: InvoiceBatchItem) {
        to[invoiceBatchId] = record.invoiceBatchId
        to[costCalendarId] = record.costCalendarId
        to[result] = record.result
        to[errorMessage] = record.errorMessage
    }
}
