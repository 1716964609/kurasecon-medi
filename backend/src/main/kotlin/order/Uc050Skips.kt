package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.actor
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.karte.StaffTable
import org.jetbrains.exposed.v1.core.eq

@GraphQLDescription("投与の記録の履歴。取り消したものを含む")
data class AdministrationHistoryEntry(val record: AdministrationRecord, val performerName: String, val cancelerName: String?)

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
        return Tasks.view(TaskTable.save(task.copy(status = TaskStatus.未投与)))
    }

    private fun requireReason(reason: String) {
        if (reason.isBlank()) reject("理由を入力してください", "BR-129")
    }
}

class AdministrationHistoryQuery : Query {
    @GraphQLDescription("UC-050：1 回の投与の、実施、スキップ、取消の履歴。古い順")
    fun administrationHistory(taskId: Long): List<AdministrationHistoryEntry> {
        TaskTable.get(taskId)
        val records = AdministrationRecordTable.list { AdministrationRecordTable.taskId eq taskId }.sortedBy { it.id }
        val staff = StaffTable.listByIds(records.flatMap { listOfNotNull(it.performerId, it.canceledBy) })
        return records.map { AdministrationHistoryEntry(it, staff.getValue(it.performerId).name, it.canceledBy?.let(staff::getValue)?.name) }
    }
}

class SkipMutation : Mutation {
    @GraphQLDescription("UC-050：この回だけ行わない。理由は必須（BR-129）")
    fun skipTask(taskId: Long, reason: String): TaskView = Skips.skip(taskId, reason)

    @GraphQLDescription("UC-050：実施またはスキップの記録を取り消す。理由は必須（BR-129）")
    fun cancelAdministration(taskId: Long, reason: String): TaskView = Skips.cancel(taskId, reason)
}
