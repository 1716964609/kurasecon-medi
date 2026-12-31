package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientAlerts
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Precautions
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.WardCatalog
import java.time.LocalDate
import java.time.LocalTime
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.compoundAnd
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.select

@GraphQLDescription("予定された投与。薬剤師と看護師に示す")
data class TaskView(
    val task: Task,
    val order: Order,
    val rp: RpView?,
    val patient: Patient,
    val alerts: PatientAlerts,
    val wardName: String?,
    val roomName: String?,
    @GraphQLDescription("取り消していない、実施またはスキップの記録") val record: AdministrationRecord?,
    val performerName: String?,
    @GraphQLDescription("いまの状態。予定日を過ぎても行っていなければ「予定日超過」（UC-050 A1）") val status: TaskStatus,
    @GraphQLDescription("予定超過の印。予定日か、予定時刻から病院の決めた時間を過ぎた（BR-126）") val isOverdue: Boolean,
)

object Tasks {
    /** 予定の早い順。時刻のないものは、その日の最後 */
    val SCHEDULE: Comparator<Task> = compareBy({ it.scheduledDate }, { it.scheduledTime ?: "99" }, { it.timing?.let { t -> OrderRpTimingTiming.valueOf(t).ordinal } }, { it.id })

    /** 期間の中の投与を展開する。隔日投与では、該当する日だけにする（UC-037 A1） */
    fun expand(rp: OrderRp, timings: List<OrderRpTiming>, start: LocalDate): List<Task> =
        (0 until rp.days!! step (rp.intervalDays ?: 0) + 1).flatMap { offset ->
            timings.sortedBy { it.timingNumber }.map { Task(0, rp.orderId, rp.id, start.plusDays(offset.toLong()), it.scheduledTime, it.timing?.name, TaskStatus.未投与) }
        }

    /** 1 日分か、一つの入院または患者の期間だけを読む */
    fun list(from: LocalDate, to: LocalDate, hospitalizationId: Long? = null, wardId: Long? = null, patientId: Long? = null): List<TaskView> {
        val columns = TaskTable.columns
        val tasks = TaskTable.join(OrderTable, JoinType.INNER, TaskTable.orderId, OrderTable.id).select(columns)
            .where { (TaskTable.scheduledDate greaterEq from) and (TaskTable.scheduledDate lessEq to) and (OrderTable.status notInList Orders.CLOSED) }
            .apply { if (hospitalizationId != null) andWhere { OrderTable.hospitalizationId eq hospitalizationId } }
            .apply { if (patientId != null) andWhere { OrderTable.patientId eq patientId } }
            .map { row: ResultRow -> TaskTable.read(row) }
        val wards = wardId?.let(WardCatalog::sameWardIds)
        return viewWithWard(tasks).filter { wards == null || it.second in wards }.map { it.first }
            .filter { view -> view.rp?.rp?.discontinuedFrom.let { it == null || view.task.scheduledDate < it } }
            .sortedWith(compareBy(SCHEDULE) { it.task })
    }

    fun view(task: Task): TaskView = viewWithWard(listOf(task)).single().first

    /** いまの病棟の番号を添えて返す */
    private fun viewWithWard(tasks: List<Task>): List<Pair<TaskView, Long?>> {
        val orders = OrderTable.listByIds(tasks.map { it.orderId })
        val rps = OrderRps.of(tasks.filter { it.orderRpId != null }.map { it.orderId }.distinct()).values.flatten().associateBy { it.rp.id }
        val patients = PatientTable.listByIds(orders.values.map { it.patientId })
        val alerts = Precautions.alerts(patients.keys)
        val stays = Hospitalizations.view(HospitalizationTable.listByIds(orders.values.mapNotNull { it.hospitalizationId }).values.toList()).associateBy { it.hospitalization.id }
        val records = recordsOf(tasks.map { it.id })
        val performers = StaffTable.listByIds(records.values.map { it.performerId })
        val limit = MedicalInstitutionTable.get(institutionId()).overdueAfterMinutes
        return tasks.map { task ->
            val order = orders.getValue(task.orderId)
            val stay = order.hospitalizationId?.let(stays::get)
            val record = records[task.id]
            TaskView(
                task, order, task.orderRpId?.let(rps::get), patients.getValue(order.patientId), alerts.getValue(order.patientId), stay?.ward?.name, stay?.room?.name,
                record, record?.let { performers.getValue(it.performerId).name }, statusOf(task), isOverdue(task, limit),
            ) to stay?.ward?.id
        }
    }

    private fun isPastDay(task: Task) = task.status == TaskStatus.未投与 && task.scheduledDate < AppClock.today()

    fun statusOf(task: Task): TaskStatus = if (isPastDay(task)) TaskStatus.予定日超過 else task.status

    private fun isOverdue(task: Task, limitMinutes: Int?): Boolean {
        if (task.status != TaskStatus.未投与 || limitMinutes == null || task.scheduledTime == null) return isPastDay(task)
        return isPastDay(task) || AppClock.now() > task.scheduledDate.atTime(LocalTime.parse(task.scheduledTime)).atZone(JST).toOffsetDateTime().plusMinutes(limitMinutes.toLong())
    }

    /** 取り消していない記録 */
    fun recordsOf(taskIds: List<Long>): Map<Long, AdministrationRecord> = AdministrationRecordTable.list {
        listOf(AdministrationRecordTable.taskId inList taskIds, AdministrationRecordTable.canceledAt.isNull()).compoundAnd()
    }.associateBy { it.taskId }
}

class TaskQuery : Query {
    @GraphQLDescription("UC-037、UC-049：予定された投与の一覧。1 日分か、一つの入院の期間を選ぶ")
    fun scheduledTasks(from: LocalDate, to: LocalDate? = null, hospitalizationId: Long? = null, wardId: Long? = null): List<TaskView> {
        val last = to ?: from
        if (last < from) reject("終わりの日が、始まりの日より前です")
        if (hospitalizationId == null && last != from) reject("複数の日を見るときは、入院を選んでください")
        return Tasks.list(from, last, hospitalizationId, wardId)
    }
}
