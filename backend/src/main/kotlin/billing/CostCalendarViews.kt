package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.karte.DepartmentTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordTable
import com.sunlightjetrans.kurasecon.medi.order.Order
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.TaskTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.jdbc.selectAll

@GraphQLDescription("医事課の処理を待つ競合")
data class InpatientCostConflict(
    val conflict: CostSyncConflict, val patient: Patient, val hospitalizationId: Long, val serviceDate: LocalDate,
    @GraphQLDescription("オーダーの種類。入院の重複では空") val orderKind: OrderKind?,
)

object InpatientCostConflicts {
    /** 取り込みの記録から、入院のオーダーへ */
    private fun ordersOf(invocations: List<CostInvocation>, includesOutpatient: Boolean = false): Map<Long, Order> {
        val records = invocations.filter { it.sourceKind == CostInvocationSourceKind.実施記録 }
        val orderOfRecord = AdministrationRecordTable.innerJoin(TaskTable, { taskId }, { id }).selectAll().where { AdministrationRecordTable.id inList records.map { it.sourceId } }
            .associate { it[AdministrationRecordTable.id] to it[TaskTable.orderId] }
        val ids = invocations.mapNotNull { invocation ->
            when (invocation.sourceKind) {
                CostInvocationSourceKind.オーダー -> invocation.sourceId
                CostInvocationSourceKind.実施記録 -> orderOfRecord[invocation.sourceId]
                else -> null
            }?.let { invocation.id to it }
        }.toMap()
        val orders = OrderTable.listByIds(ids.values)
        return ids.mapValues { orders.getValue(it.value) }.filterValues { includesOutpatient || it.hospitalizationId != null }
    }

    /** 取り込みの記録のうち、オーダーで保険組合せを選んでいるもの */
    fun combinationsOf(invocationIds: Collection<Long>): Set<Long> =
        ordersOf(CostInvocationTable.listByIds(invocationIds.toSet()).values.toList(), includesOutpatient = true).filterValues { it.insuranceCombinationId != null }.keys

    fun orderIdsOf(invocations: List<CostInvocation>): Map<Long, Long> = ordersOf(invocations).mapValues { it.value.id }

    /** 取り込みの記録から、入院へ。外来のものは入らない */
    fun stayOf(invocations: List<CostInvocation>): Map<Long, Hospitalization> {
        val stays = ordersOf(invocations).mapValues { it.value.hospitalizationId!! } + invocations.filter { it.sourceKind == CostInvocationSourceKind.病棟の設定 }.associate { it.id to it.sourceId }
        val found = HospitalizationTable.listByIds(stays.values)
        return stays.mapNotNull { (id, stayId) -> found[stayId]?.let { id to it } }.toMap()
    }

    fun open(): List<InpatientCostConflict> = view(CostSyncConflictTable.list { CostSyncConflictTable.isResolved eq false })

    fun view(conflicts: List<CostSyncConflict>): List<InpatientCostConflict> {
        val invocations = CostInvocationTable.listByIds(conflicts.map { it.costInvocationId })
        val all = invocations.values.toList()
        val stays = stayOf(all)
        val orders = ordersOf(all)
        val patients = PatientTable.listByIds(stays.values.map { it.patientId })
        return conflicts.mapNotNull { conflict ->
            val stay = stays[conflict.costInvocationId] ?: return@mapNotNull null
            InpatientCostConflict(conflict, patients.getValue(stay.patientId), stay.id, invocations.getValue(conflict.costInvocationId).serviceDate, orders[conflict.costInvocationId]?.kind)
        }.sortedBy { it.serviceDate }
    }
}

data class DailyCount(val date: LocalDate, val count: Int)

@GraphQLDescription("カレンダーの 1 行。一つの算定単位と、日ごとの回数")
data class CostCalendarRow(
    val unit: CalculationUnit,
    val insuranceName: String,
    @GraphQLDescription("取り込んだときの診療科（BR-186）") val departmentName: String?,
    val items: List<CalculationItemView>,
    val days: List<DailyCount>,
    @GraphQLDescription("1 回の点数 × 1 か月の回数") val totalPoints: Int,
    @GraphQLDescription("根拠のオーダー") val orderId: Long?,
    val isCommentOnly: Boolean,
)

data class CostCalendarView(
    val calendar: CostCalendar,
    val hospitalization: Hospitalization,
    val patient: Patient,
    val rows: List<CostCalendarRow>,
    val conflicts: List<InpatientCostConflict>,
    @GraphQLDescription("重要度の順") val problems: List<AccountingProblemReport>,
    @GraphQLDescription("昨日までの入院の日のうち、費用を取り込んでいない日") val missingDates: List<LocalDate>,
    @GraphQLDescription("出来高の点数。DPC の包括の点数は含まない") val totalPoints: Int,
    @GraphQLDescription("食事と生活療養の費用") val mealAmount: BigDecimal,
    @GraphQLDescription("保険外の金額（税込）") val privateAmount: BigDecimal,
    @GraphQLDescription("UC-065 手順 6：保険組合せごとの、自己負担額の概算") val charges: List<InpatientCharge>,
    @GraphQLDescription("DPC の包括の点数") val dpcPoints: Int,
    @GraphQLDescription("患者が払う額の概算。保険診療、食事、保険外の合計") val patientAmount: BigDecimal,
    @GraphQLDescription("上限額や標準負担額が登録されていないなど、負担額を計算できない理由") val burdenProblems: List<String>,
)

object CostCalendarViews {
    fun of(calendar: CostCalendar): CostCalendarView {
        val stay = HospitalizationTable.get(calendar.hospitalizationId)
        val units = InpatientAccountings.unitsOf(calendar.id)
        val counts = InpatientAccountings.countsOf(units.map { it.unit.id })
        val masters = ItemMasters.of(units.flatMap { it.items })
        val calculator = PointCalculator(masters, emptyMap())
        val insurances = InsuranceCombinationTable.listByIds(units.map { it.unit.insuranceCombinationId })
        val departments = DepartmentTable.listByIds(units.mapNotNull { it.unit.departmentId })
        val invocations = CostInvocationTable.listByIds(units.mapNotNull { it.unit.costInvocationId }).values.toList()
        val orders = InpatientCostConflicts.orderIdsOf(invocations)
        val month = YearMonth.parse(calendar.yearMonth)
        val rows = units.sortedWith(compareBy({ it.unit.categoryCode }, { it.unit.id })).map { target ->
            CostCalendarRow(
                target.unit, insurances.getValue(target.unit.insuranceCombinationId).name, target.unit.departmentId?.let { departments.getValue(it).name },
                CalculationItemView.of(target, masters, calculator),
                counts[target.unit.id].orEmpty().map { DailyCount(it.serviceDate, it.count) }, target.unit.points * target.unit.times, target.unit.costInvocationId?.let(orders::get), target.isCommentOnly,
            )
        }
        val open = CostSyncConflictTable.innerJoin(CostInvocationTable, { costInvocationId }, { id }).innerJoin(CostSyncRequestTable, { CostInvocationTable.costSyncRequestId }, { id }).selectAll()
            .where { CostSyncRequestTable.patientId eq stay.patientId }.map { CostSyncConflictTable.read(it) }.filter { !it.isResolved }
        val yesterday = AppClock.today().minusDays(1)
        val expected = InpatientAccountings.stayingDates(stay, month.atDay(1), minOf(month.atEndOfMonth(), yesterday))
        val problems = AccountingProblemReportTable.list { AccountingProblemReportTable.costCalendarId eq calendar.id }
        val patient = PatientTable.get(stay.patientId)
        val burden = InpatientBurdens.of(patient, calendar)
        return CostCalendarView(
            calendar, stay, patient, rows, InpatientCostConflicts.view(open).filter { it.hospitalizationId == stay.id && YearMonth.from(it.serviceDate) == month },
            problems.sortedWith(compareBy({ it.isDismissed }, { it.severity }, { it.serviceDate }, { it.id })), expected - InpatientAccountings.importedDates(stay.patientId, month.atDay(1), month.atEndOfMonth()),
            rows.sumOf { it.totalPoints }, mealAmountOf(units), burden.privateAmount, burden.charges, burden.dpcPoints, burden.total, burden.problems,
        )
    }

    fun mealAmountOf(units: List<UnitWithItems>): BigDecimal = units.filter { it.unit.claimType != CalculationUnitClaimType.算定しない }
        .flatMap { target -> target.items.filter { it.mealFeeId != null }.map { it.unitPrice!! * it.quantity * BigDecimal(target.unit.times) } }.fold(BigDecimal.ZERO, BigDecimal::add).let(Calculators::roundToYen)
}
