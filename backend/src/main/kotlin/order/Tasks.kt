package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.karte.HospitalizationTable
import com.sunlightjetrans.henrypoc.karte.Hospitalizations
import com.sunlightjetrans.henrypoc.karte.Patient
import com.sunlightjetrans.henrypoc.karte.PatientAlerts
import com.sunlightjetrans.henrypoc.karte.PatientTable
import com.sunlightjetrans.henrypoc.karte.Precautions
import java.time.LocalDate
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
)

object Tasks {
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
        return view(tasks).filter { wardId == null || it.second == wardId }.map { it.first }
            .filter { view -> view.rp?.rp?.discontinuedFrom.let { it == null || view.task.scheduledDate < it } }
            .sortedWith(compareBy({ it.task.scheduledDate }, { it.task.scheduledTime ?: "99" }, { it.task.timing?.let { t -> OrderRpTimingTiming.valueOf(t).ordinal } }, { it.task.id }))
    }

    /** いまの病棟の番号を添えて返す */
    private fun view(tasks: List<Task>): List<Pair<TaskView, Long?>> {
        val orders = OrderTable.listByIds(tasks.map { it.orderId })
        val rps = OrderRps.of(tasks.filter { it.orderRpId != null }.map { it.orderId }.distinct()).values.flatten().associateBy { it.rp.id }
        val patients = PatientTable.listByIds(orders.values.map { it.patientId })
        val alerts = Precautions.alerts(patients.keys)
        val stays = Hospitalizations.view(HospitalizationTable.listByIds(orders.values.mapNotNull { it.hospitalizationId }).values.toList()).associateBy { it.hospitalization.id }
        val records = recordsOf(tasks.map { it.id })
        return tasks.map { task ->
            val order = orders.getValue(task.orderId)
            val stay = order.hospitalizationId?.let(stays::get)
            TaskView(task, order, task.orderRpId?.let(rps::get), patients.getValue(order.patientId), alerts.getValue(order.patientId), stay?.ward?.name, stay?.room?.name, records[task.id]) to stay?.ward?.id
        }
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
