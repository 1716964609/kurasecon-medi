package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.atJst
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.karte.Patient
import com.sunlightjetrans.henrypoc.karte.PatientAlerts
import com.sunlightjetrans.henrypoc.karte.PatientTable
import com.sunlightjetrans.henrypoc.karte.PatientTimeline
import com.sunlightjetrans.henrypoc.karte.Precautions
import com.sunlightjetrans.henrypoc.karte.StaffTable
import com.sunlightjetrans.henrypoc.karte.TimelineDay
import com.sunlightjetrans.henrypoc.karte.TimelineDocument
import com.sunlightjetrans.henrypoc.karte.TimelineMeasurement
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

@GraphQLDescription("投与の 1 回分。予定した日時の列に置く（BR-228）")
data class CalendarDose(
    val task: Task,
    @GraphQLDescription("いまの状態。予定日を過ぎても行っていなければ「予定日超過」") val status: TaskStatus,
    @GraphQLDescription("取り消していない、実施またはスキップの記録。実際の日時と、理由（comment）を含む") val record: AdministrationRecord?,
    val performerName: String?,
)

@GraphQLDescription("カレンダーの 1 行。処方と注射は Rp ごと、ほかはオーダーごと（BR-226）")
data class CalendarRow(
    @GraphQLDescription("状態（BR-231）を含む") val order: Order,
    val doctorName: String,
    @GraphQLDescription("処方と注射のときだけ") val rp: RpView?,
    @GraphQLDescription("処方と注射のほかの、オーダーの内容") val content: OrderContent?,
    val startDate: LocalDate,
    @GraphQLDescription("最後の日（BR-227）。終わりが決まっていなければ、期間の最後の日") val endDate: LocalDate,
    @GraphQLDescription("終わりが決まっていないので、期間の端まで伸ばしたか") val isOpenEnded: Boolean,
    @GraphQLDescription("注射の、期間の中の投与。予定の順") val doses: List<CalendarDose>,
)

@GraphQLDescription("検査と照射の、部門の受付と実施")
data class CalendarReception(val orderId: Long, val kind: OrderKind, val reception: DepartmentReception, val receivedByName: String, val performedByName: String?)

enum class CalendarSubject { オーダー, 数値と評価, 検体検査の結果, 文書記録 }

@GraphQLDescription("A4：期間より前で、最も新しい日付")
data class CalendarLatest(val subject: CalendarSubject, @GraphQLDescription("オーダーの種類、または分類の名称") val name: String, val date: LocalDate)

@GraphQLDescription("患者のカレンダー")
data class PatientCalendar(
    val patient: Patient,
    val alerts: PatientAlerts,
    val days: List<TimelineDay>,
    @GraphQLDescription("開始日の早い順。同じ日なら、作成の早い順（BR-226）") val rows: List<CalendarRow>,
    @GraphQLDescription("日付未定のオーダーの件数（BR-231）") val undatedOrderCount: Int,
    val receptions: List<CalendarReception>,
    val rehabilitations: List<RehabilitationRecordView>,
    val documents: List<TimelineDocument>,
    @GraphQLDescription("1 回ごとの値と時刻、正常範囲を含む。体温、血圧、脈拍のグラフにも使う（BR-239）") val measurements: List<TimelineMeasurement>,
    @GraphQLDescription("検体検査の結果。検査した日の値（手順 4）") val labTestResults: List<LabTestResultCategory>,
    val latestBefore: List<CalendarLatest>,
)

/** 保存せずに、そのつど組み立てる。種類ごとにまとめて読む（BR-232） */
object PatientCalendars {
    private const val MAX_DAYS = 14

    /** 終了日がなければ、続いているもの */
    private val CONTINUING = listOf(OrderKind.リハビリ, OrderKind.食事)

    fun of(patientId: Long, from: LocalDate, to: LocalDate): PatientCalendar {
        if (to < from) reject("終わりの日が、始まりの日より前です")
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) reject("一度に見られる期間は $MAX_DAYS 日までです", "BR-225")
        val patient = PatientTable.get(patientId)
        return PatientCalendar(
            patient, Precautions.alerts(listOf(patientId)).getValue(patientId), PatientTimeline.days(patientId, from, to), rows(patientId, from, to), undatedCount(patientId),
            receptions(patientId, from, to), rehabilitations(patientId, from, to), PatientTimeline.documents(patientId, from, to), PatientTimeline.measurements(patient, from, to),
            LabTestResults.table(patient, from, to, includesWaiting = false), latestBefore(patientId, from),
        )
    }

    /** 期間の前に始まり、期間の中まで続くものも読む */
    private fun rows(patientId: Long, from: LocalDate, to: LocalDate): List<CalendarRow> {
        val orders = OrderTable.list {
            (OrderTable.patientId eq patientId) and (OrderTable.status notInList Orders.CLOSED) and (OrderTable.startDate lessEq to) and
                ((OrderTable.startDate greaterEq from) or (OrderTable.endDate greaterEq from) or (OrderTable.endDate.isNull() and (OrderTable.kind inList CONTINUING)))
        }
        val doses = doses(orders.filter { it.kind == OrderKind.注射 }.map { it.id }, from, to)
        return OrderViews.of(orders).flatMap { rowsOf(it, to, doses) }.filter { it.endDate >= it.startDate && it.endDate >= from }
            .sortedWith(compareBy({ it.startDate }, { it.order.id }, { it.rp?.rp?.rpNumber }))
    }

    private fun rowsOf(view: OrderView, to: LocalDate, doses: Map<Long?, List<CalendarDose>>): List<CalendarRow> {
        val order = view.order
        val start = order.startDate!!
        fun whole(end: LocalDate?) = listOf(CalendarRow(order, view.doctorName, null, view.content, start, end ?: to, end == null, emptyList()))
        fun byRp(rps: List<RpView>) = rps.map { rp ->
            CalendarRow(
                order, view.doctorName, rp, null, start, endOf(order.kind, rp.rp, start), false,
                doses[rp.rp.id].orEmpty().filter { dose -> rp.rp.discontinuedFrom.let { it == null || dose.task.scheduledDate < it } },
            )
        }
        return when (val content = view.content) {
            is Prescription -> byRp(content.rps)
            is Injection -> byRp(content.rps)
            is RehabilitationContent, is MealContent -> whole(order.endDate)
            is LabTestContent, is PhysiologicalContent, is ImagingContent, is AccountingRequestContent, is TransfusionContent -> whole(start)
        }
    }

    /** BR-227：日数のない外用薬と頓用薬は、処方日だけに示す。中止したものは、中止日の前日で終える */
    private fun endOf(kind: OrderKind, rp: OrderRp, start: LocalDate): LocalDate {
        val end = OrderRps.endOf(kind, rp, start) ?: start
        return if (rp.days == null) minOf(end, start) else end
    }

    private fun doses(orderIds: List<Long>, from: LocalDate, to: LocalDate): Map<Long?, List<CalendarDose>> {
        val tasks = TaskTable.list { (TaskTable.orderId inList orderIds) and (TaskTable.scheduledDate greaterEq from) and (TaskTable.scheduledDate lessEq to) }.sortedWith(Tasks.SCHEDULE)
        val records = Tasks.recordsOf(tasks.map { it.id })
        val performers = StaffTable.listByIds(records.values.map { it.performerId })
        return tasks.groupBy({ it.orderRpId }) { task -> records[task.id].let { CalendarDose(task, Tasks.statusOf(task), it, it?.let { r -> performers.getValue(r.performerId).name }) } }
    }

    private fun undatedCount(patientId: Long): Int {
        val count = OrderTable.id.count()
        return OrderTable.select(count).where { (OrderTable.patientId eq patientId) and OrderTable.startDate.isNull() and (OrderTable.status notInList Orders.CLOSED) }.single()[count].toInt()
    }

    /** オーダーの日と違う日に行ったものも、行った日で読む */
    private fun receptions(patientId: Long, from: LocalDate, to: LocalDate): List<CalendarReception> {
        val end = to.plusDays(1).atJst()
        val found = DepartmentReceptionTable.join(OrderTable, JoinType.INNER, DepartmentReceptionTable.orderId, OrderTable.id).select(DepartmentReceptionTable.columns + OrderTable.kind)
            .where {
                (OrderTable.patientId eq patientId) and (OrderTable.status notInList Orders.CLOSED) and (DepartmentReceptionTable.status neq DepartmentReceptionStatus.取消) and
                    (((OrderTable.startDate greaterEq from) and (OrderTable.startDate lessEq to)) or
                        ((DepartmentReceptionTable.receivedAt greaterEq from.atJst()) and (DepartmentReceptionTable.receivedAt less end)) or
                        ((DepartmentReceptionTable.performedAt greaterEq from.atJst()) and (DepartmentReceptionTable.performedAt less end)))
            }.map { DepartmentReceptionTable.read(it) to it[OrderTable.kind] }.sortedWith(compareBy({ it.first.receivedAt }, { it.first.id }))
        val staff = StaffTable.listByIds(found.flatMap { (it, _) -> listOfNotNull(it.receivedBy, it.performedBy) })
        return found.map { (it, kind) -> CalendarReception(it.orderId, kind, it, staff.getValue(it.receivedBy).name, it.performedBy?.let(staff::getValue)?.name) }
    }

    private fun rehabilitations(patientId: Long, from: LocalDate, to: LocalDate): List<RehabilitationRecordView> = RehabilitationRecords.view(
        RehabilitationRecordTable.list {
            (RehabilitationRecordTable.patientId eq patientId) and (RehabilitationRecordTable.isDeleted eq false) and
                (RehabilitationRecordTable.startedAt greaterEq from.atJst()) and (RehabilitationRecordTable.startedAt less to.plusDays(1).atJst())
        }.sortedWith(compareBy({ it.startedAt }, { it.id })),
    )

    private fun latestBefore(patientId: Long, from: LocalDate): List<CalendarLatest> {
        fun listed(subject: CalendarSubject, dates: Map<String, LocalDate>) = dates.map { CalendarLatest(subject, it.key, it.value) }
        return listed(CalendarSubject.オーダー, latestOrders(patientId, from)) + listed(CalendarSubject.数値と評価, PatientTimeline.latestMeasurements(patientId, from)) +
            listOfNotNull(LabTestResults.latestDate(patientId, from)?.let { CalendarLatest(CalendarSubject.検体検査の結果, CalendarSubject.検体検査の結果.name, it) }) +
            listed(CalendarSubject.文書記録, PatientTimeline.latestDocuments(patientId, from))
    }

    /** 期間の前に終わったオーダーの、最後の日 */
    private fun latestOrders(patientId: Long, from: LocalDate): Map<String, LocalDate> {
        val start = OrderTable.startDate.max()
        val end = OrderTable.endDate.max()
        return OrderTable.select(OrderTable.kind, start, end).where {
            (OrderTable.patientId eq patientId) and (OrderTable.status notInList Orders.CLOSED) and (OrderTable.startDate less from) and
                ((OrderTable.endDate less from) or (OrderTable.endDate.isNull() and (OrderTable.kind notInList CONTINUING)))
        }.groupBy(OrderTable.kind).sortedBy { it[OrderTable.kind] }.associate { it[OrderTable.kind].name to listOfNotNull(it[start], it[end]).max() }
    }
}

class PatientCalendarQuery : Query {
    @GraphQLDescription("UC-075：患者のカレンダー。期間は 14 日まで（BR-225）。投与の記録は、administer、skipTask、cancelAdministration を使う（A6）")
    fun patientCalendar(patientId: Long, from: LocalDate, to: LocalDate): PatientCalendar = PatientCalendars.of(patientId, from, to)
}
