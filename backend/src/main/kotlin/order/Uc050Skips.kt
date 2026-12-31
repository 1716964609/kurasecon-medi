package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

enum class AdministrationEvent { 実施, スキップ, 取消 }

@GraphQLDescription("実施履歴の 1 件。取り消した記録は、実施またはスキップの 1 件と、取消の 1 件になる（BR-238）")
data class AdministrationHistoryEntry(
    val event: AdministrationEvent,
    @GraphQLDescription("どの回か。予定の日と時刻を含む") val task: Task,
    val rpNumber: Int?,
    val staffName: String,
    val occurredAt: OffsetDateTime,
    @GraphQLDescription("備考、スキップの理由、または取消の理由") val note: String?,
    @GraphQLDescription("三点認証を経たか。取消では空") val verifiedByBarcode: Boolean?,
)

object Skips {
    /** 今回だけ行わない（BR-117）。予定日を過ぎた投与にも使う（A1） */
    fun skip(taskId: Long, reason: String): TaskView {
        val task = Administrations.lock(taskId)
        requireReason(reason)
        val view = Tasks.view(task)
        if (view.order.status in Orders.CLOSED) reject("オーダーが「${view.order.status}」なので、スキップできません")
        if (view.rp?.rp?.discontinuedFrom?.let { task.scheduledDate >= it } == true) reject("この投与は中止されています")
        if (task.status != TaskStatus.未投与) reject("この投与は、すでに「${task.status}」です")
        AdministrationRecordTable.add(AdministrationRecord(0, taskId, AdministrationRecordResult.スキップ, actor().staffId, AppClock.now(), verifiedByBarcode = false, comment = reason))
        return Tasks.view(TaskTable.save(task.copy(status = TaskStatus.スキップ)))
    }

    /** 実施またはスキップの記録を取り消し、未投与に戻す。記録は、理由を添えて残す */
    fun cancel(taskId: Long, reason: String): TaskView {
        val task = Administrations.lock(taskId)
        requireReason(reason)
        val record = Tasks.recordsOf(listOf(taskId))[taskId] ?: reject("取り消す記録がありません")
        AdministrationRecordTable.overwrite(record.copy(canceledAt = AppClock.now(), cancelReason = reason, canceledBy = actor().staffId))
        // 会計に取り込んだ後なら、会計で項目を削除する（BR-150）
        if (record.result == AdministrationRecordResult.実施) enqueue(Topic.投与の実施, record.id)
        return Tasks.view(TaskTable.save(task.copy(status = TaskStatus.未投与)))
    }

    private fun requireReason(reason: String) {
        if (reason.isBlank()) reject("理由を入力してください", "BR-129")
    }
}

class AdministrationHistoryQuery : Query {
    @GraphQLDescription("UC-050 A2：注射オーダーの、実施、スキップ、取消の履歴。新しい順（BR-238）")
    fun administrationHistory(orderId: Long): List<AdministrationHistoryEntry> {
        if (OrderTable.get(orderId).kind != OrderKind.注射) reject("注射のオーダーを選んでください")
        val tasks = TaskTable.list { TaskTable.orderId eq orderId }.associateBy { it.id }
        val records = AdministrationRecordTable.list { AdministrationRecordTable.taskId inList tasks.keys }
        val staff = StaffTable.listByIds(records.flatMap { listOfNotNull(it.performerId, it.canceledBy) })
        val rpNumbers = OrderRpTable.list { OrderRpTable.orderId eq orderId }.associate { it.id to it.rpNumber }
        return records.flatMap { record ->
            val task = tasks.getValue(record.taskId)
            fun entry(event: AdministrationEvent, by: Long, at: OffsetDateTime, note: String?, verified: Boolean?) =
                AdministrationHistoryEntry(event, task, task.orderRpId?.let(rpNumbers::get), staff.getValue(by).name, at, note, verified)
            val done = entry(AdministrationEvent.valueOf(record.result.name), record.performerId, record.performedAt, record.comment, record.verifiedByBarcode)
            listOfNotNull(record.id to done, record.canceledAt?.let { record.id to entry(AdministrationEvent.取消, record.canceledBy ?: record.performerId, it, record.cancelReason, null) })
        }.sortedWith(compareByDescending<Pair<Long, AdministrationHistoryEntry>> { it.second.occurredAt }.thenByDescending { it.first }.thenByDescending { it.second.event }).map { it.second }
    }
}

class SkipMutation : Mutation {
    @GraphQLDescription("UC-050：この回だけ行わない。理由は必須（BR-129）")
    fun skipTask(taskId: Long, reason: String): TaskView = Skips.skip(taskId, reason)

    @GraphQLDescription("UC-050：実施またはスキップの記録を取り消す。理由は必須（BR-129）")
    fun cancelAdministration(taskId: Long, reason: String): TaskView = Skips.cancel(taskId, reason)
}
