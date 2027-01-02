package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecord
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordResult
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordTable
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionStatus
import com.sunlightjetrans.kurasecon.medi.order.DepartmentReceptionTable
import com.sunlightjetrans.kurasecon.medi.order.Injection
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.Order
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderRpPrescriptionType
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.OrderView
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDispensing
import com.sunlightjetrans.kurasecon.medi.order.OrderViews
import com.sunlightjetrans.kurasecon.medi.order.Orders
import com.sunlightjetrans.kurasecon.medi.order.Prescription
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationContent
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationRecord
import com.sunlightjetrans.kurasecon.medi.order.RehabilitationRecordTable
import com.sunlightjetrans.kurasecon.medi.order.RpView
import com.sunlightjetrans.kurasecon.medi.order.Task
import com.sunlightjetrans.kurasecon.medi.order.TaskStatus
import com.sunlightjetrans.kurasecon.medi.order.TaskTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.jdbc.selectAll

/** 計上すべき費用の根拠。種類と番号で見分ける */
data class SourceKey(val kind: CostInvocationSourceKind, val id: Long)

/** 根拠を、最後に取り込んだときの記録 */
class SyncedSource(val key: SourceKey, val invocation: CostInvocation, val request: CostSyncRequest, val conflicts: List<CostSyncConflict>) {
    val openConflict get() = conflicts.firstOrNull { !it.isResolved }

    /** 医事課が決めた、最後の対応 */
    val resolution get() = conflicts.filter { it.isResolved }.maxByOrNull { it.id }?.resolution
}

/** これから取り込む費用 */
class InpatientSource(val key: SourceKey, val order: Order, val drafts: List<UnitDraft>, val missing: List<String> = emptyList())

/**
 * 一つの入院の、ある日の費用の根拠（BR-179）。
 * 処方と会計依頼は開始日、検査と照射は部門で実施した日、注射とリハビリは実施の記録の日に計上する。
 */
class InpatientSources(private val stay: Hospitalization, private val date: LocalDate, private val catalog: MasterCatalog, patient: Patient, notations: Set<String>) {
    private val rehabilitationCosts = RehabilitationCosts(catalog, date, notations)
    private val costs = OrderCosts(catalog, date, patient) { notations }
    private val from = date.atJst()
    private val until = date.plusDays(1).atJst()

    /** この日に始まる、取り消していないオーダー */
    private val starting: List<Order> = OrderTable.list { (OrderTable.hospitalizationId eq stay.id) and (OrderTable.startDate eq date) and (OrderTable.kind inList ONE_DAY + BY_DEPARTMENT) and (OrderTable.status notInList Orders.CLOSED) }

    /** この日に部門で実施した、検査と照射 */
    private val performed: List<Order> = DepartmentReceptionTable.innerJoin(OrderTable, { orderId }, { id }).selectAll()
        .where { (OrderTable.hospitalizationId eq stay.id) and (DepartmentReceptionTable.status eq DepartmentReceptionStatus.実施済) and (DepartmentReceptionTable.performedAt greaterEq from) and (DepartmentReceptionTable.performedAt less until) }
        .map(OrderTable::read).filter { it.status in APPROVED }.distinctBy { it.id }

    /** 開始日を過ぎても、部門で実施していない検査と照射 */
    val unperformed: List<Order> = starting.filter { it.kind in BY_DEPARTMENT }.let { orders ->
        val done = DepartmentReceptionTable.list { (DepartmentReceptionTable.orderId inList orders.map { it.id }) and (DepartmentReceptionTable.status eq DepartmentReceptionStatus.実施済) }.map { it.orderId }.toSet()
        orders.filter { it.id !in done }
    }

    val unapproved: List<Order> = starting.filter { it.kind in ONE_DAY && it.status !in APPROVED }

    private class Administration(val record: AdministrationRecord, val task: Task, val order: Order)

    /** BR-125：注射は、実施の記録があるときだけ費用にする */
    private val administrations: List<Administration> = AdministrationRecordTable.innerJoin(TaskTable, { taskId }, { id }).innerJoin(OrderTable, { TaskTable.orderId }, { id }).selectAll()
        .where {
            (OrderTable.hospitalizationId eq stay.id) and (OrderTable.kind eq OrderKind.注射) and AdministrationRecordTable.canceledAt.isNull() and (AdministrationRecordTable.result eq AdministrationRecordResult.実施) and
                (AdministrationRecordTable.performedAt greaterEq from) and (AdministrationRecordTable.performedAt less until)
        }.map { Administration(AdministrationRecordTable.read(it), TaskTable.read(it), OrderTable.read(it)) }.filter { it.order.status in APPROVED }.sortedBy { it.record.id }

    /** 予定した日に実施の記録がない注射 */
    val waitingInjections: List<Order> = TaskTable.innerJoin(OrderTable, { orderId }, { id }).selectAll()
        .where { (OrderTable.hospitalizationId eq stay.id) and (OrderTable.kind eq OrderKind.注射) and (OrderTable.status inList APPROVED) and (TaskTable.scheduledDate eq date) and (TaskTable.status inList listOf(TaskStatus.未投与, TaskStatus.予定日超過)) }
        .map(OrderTable::read).distinctBy { it.id }

    private val rehabilitations: Map<Order, List<RehabilitationRecord>> = RehabilitationRecordTable.innerJoin(OrderTable, { orderId }, { id }).selectAll()
        .where {
            (OrderTable.hospitalizationId eq stay.id) and (RehabilitationRecordTable.isDeleted eq false) and (RehabilitationRecordTable.startedAt greaterEq from) and (RehabilitationRecordTable.startedAt less until)
        }.map { OrderTable.read(it) to RehabilitationRecordTable.read(it) }.filter { it.first.status in APPROVED }.groupBy({ it.first }, { it.second })

    private val oneDay = (starting.filter { it.kind in ONE_DAY && it.status in APPROVED } + performed).distinctBy { it.id }

    val views: List<OrderView> = OrderViews.of((oneDay + administrations.map { it.order } + rehabilitations.keys).distinctBy { it.id })

    /** この日に実施した注射の Rp と、そのオーダー。実施の記録 1 件に一つ */
    val injections: List<Pair<SourceKey, RpView>> = run {
        val rps = views.flatMap { (it.content as? Injection)?.rps.orEmpty() }.associateBy { it.rp.id }
        administrations.mapNotNull { given -> rps[given.task.orderRpId]?.let { SourceKey(CostInvocationSourceKind.実施記録, given.record.id) to it } }
    }
    private val costOf: Map<Long, OrderCost> = costs.of(views)

    /** 薬の単位の違いなど、職員が確かめること */
    val notes: List<String> get() = (costOf.values.flatMap { it.notes } + rehabilitationCosts.notes).distinct()
    /** 項目の決まっていない会計依頼 */
    val choices: List<UndecidedProcedure> get() = costOf.values.flatMap { it.choices }
    val infos: List<String> get() = (costOf.values.flatMap { it.infos } + rehabilitationCosts.infos).distinct()

    /** リハビリの加算の行為。単位数を比べるときに除く */
    val rehabilitationAdditions: Set<Long> get() = rehabilitationCosts.additionIds

    val sources: List<InpatientSource> = run {
        val contents = views.mapNotNull { view -> (view.content as? RehabilitationContent)?.let { view.order.id to it } }.toMap()
        val injections = costs.ofAdministrations(views.filter { it.order.kind == OrderKind.注射 })
        oneDay.map { InpatientSource(SourceKey(CostInvocationSourceKind.オーダー, it.id), it, costOf.getValue(it.id).units, costOf.getValue(it.id).missing) } +
            administrations.mapNotNull { given -> given.task.orderRpId?.let { InpatientSource(SourceKey(CostInvocationSourceKind.実施記録, given.record.id), given.order, listOf(injections.getValue(it))) } } +
            rehabilitations.map { (order, records) -> InpatientSource(SourceKey(CostInvocationSourceKind.オーダー, order.id), order, rehabilitationDrafts(contents.getValue(order.id), records), costOf.getValue(order.id).missing) }
    }.map { source -> InpatientSource(source.key, source.order, source.drafts.map { draft -> draft.copy(items = draft.items.map { it.copy(specialCharge = null) }) }, source.missing) }

    /** 費用ごとに、その日の単位数を合計し、加算とコメントを同じ算定単位に付ける（BR-269） */
    private fun rehabilitationDrafts(content: RehabilitationContent, records: List<RehabilitationRecord>): List<UnitDraft> {
        val masters = MedicalProcedureMasterTable.listByIds(records.mapNotNull { it.medicalProcedureMasterId })
        val current = catalog.proceduresOn(masters.values.map { it.code }, date)
        return records.filter { it.medicalProcedureMasterId != null }.groupBy { masters.getValue(it.medicalProcedureMasterId!!).code }.map { (code, all) ->
            val procedure = current[code] ?: masters.values.first { it.code == code }
            val item = CalculationItem(calculationUnitId = 0, medicalProcedureMasterId = procedure.id, quantity = BigDecimal(all.sumOf { it.units }), isBroughtIn = false, origin = CalculationItemOrigin.取り込み)
            UnitDraft(Categories.of(procedure.categoryCode), 1, listOf(item) + rehabilitationCosts.additionsTo(procedure, item.quantity, content))
        }
    }

    /** 退院時処方は、DPC の点数に含めない（保医発0318第4号 第3の1(11)） */
    val dischargeOrders: Set<Long> = views.filter { view -> (view.content as? Prescription)?.rps.orEmpty().any { it.rp.prescriptionType == OrderRpPrescriptionType.退院時 } }.map { it.order.id }.toSet()

    /**
     * この日に使う、院内で出した薬の Rp（F000 の 2 は「1 日につき」）。日数のない頓用と外用は、出した日だけとする。
     * 持参薬だけの Rp は、調剤していないので除く
     */
    val dispensedRps: List<RpView> by lazy {
        val orders = OrderTable.list {
            (OrderTable.hospitalizationId eq stay.id) and (OrderTable.kind eq OrderKind.処方) and (OrderTable.startDate lessEq date) and (OrderTable.startDate greaterEq date.minusDays(LONGEST_DAYS)) and (OrderTable.status inList APPROVED)
        }
        OrderViews.of(orders).flatMap { view -> (view.content as? Prescription)?.rps.orEmpty().filter { isUsedOn(it, view.order.startDate!!) } }
    }

    private fun isUsedOn(rp: RpView, start: LocalDate): Boolean {
        val isDispensed = rp.rp.dispensing == OrderRpDispensing.院内 && rp.items.any { !it.item.isBroughtIn } && rp.rp.discontinuedFrom?.let { date < it } != false
        val (passed, every) = ChronoUnit.DAYS.between(start, date) to (rp.rp.intervalDays ?: 0) + 1L
        return isDispensed && passed % every == 0L && passed / every < (rp.rp.days ?: 1)
    }

    companion object {
        /** さかのぼって探す日数。これより長い処方は、ほとんどない */
        private const val LONGEST_DAYS = 100L

        /** 医師の承認が済んでいる状態 */
        val APPROVED = setOf(OrderStatus.未受諾, OrderStatus.有効, OrderStatus.取消未承認)
        private val ONE_DAY = listOf(OrderKind.処方, OrderKind.会計依頼, OrderKind.輸血)
        val BY_DEPARTMENT = listOf(OrderKind.検体検査, OrderKind.生体検査, OrderKind.照射)

        /** この入院の、ある日の費用を最後に取り込んだときの記録 */
        fun syncedOn(stay: Hospitalization, date: LocalDate): Map<SourceKey, SyncedSource> {
            val rows = CostInvocationTable.innerJoin(CostSyncRequestTable, { costSyncRequestId }, { id }).selectAll()
                .where { (CostSyncRequestTable.patientId eq stay.patientId) and (CostInvocationTable.serviceDate eq date) }.map { CostInvocationTable.read(it) to CostSyncRequestTable.read(it) }
            val latest = rows.groupBy { SourceKey(it.first.sourceKind, it.first.sourceId) }.mapValues { (_, all) -> all.maxBy { it.first.id } }
            val records = latest.keys.filter { it.kind == CostInvocationSourceKind.実施記録 }.map { it.id }
            val ownOrders = OrderTable.list { (OrderTable.hospitalizationId eq stay.id) and (OrderTable.id inList latest.keys.filter { it.kind == CostInvocationSourceKind.オーダー }.map { it.id }) }.map { it.id }.toSet()
            val ownRecords = AdministrationRecordTable.innerJoin(TaskTable, { taskId }, { id }).innerJoin(OrderTable, { TaskTable.orderId }, { id }).selectAll()
                .where { (OrderTable.hospitalizationId eq stay.id) and (AdministrationRecordTable.id inList records) }.map { it[AdministrationRecordTable.id] }.toSet()
            val conflicts = CostSyncConflictTable.list { CostSyncConflictTable.costInvocationId inList latest.values.map { it.first.id } }.groupBy { it.costInvocationId }
            return latest.filterKeys {
                when (it.kind) {
                    CostInvocationSourceKind.オーダー -> it.id in ownOrders
                    CostInvocationSourceKind.実施記録 -> it.id in ownRecords
                    CostInvocationSourceKind.病棟の設定 -> it.id == stay.id
                    CostInvocationSourceKind.文書記録物, CostInvocationSourceKind.数値記録物 -> false
                }
            }.mapValues { (key, row) -> SyncedSource(key, row.first, row.second, conflicts[row.first.id].orEmpty()) }
        }

    }
}
