package com.sunlightjetrans.henrypoc.billing

import com.sunlightjetrans.henrypoc.common.JobHandler
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.order.AdministrationRecordTable
import com.sunlightjetrans.henrypoc.order.OrderTable
import com.sunlightjetrans.henrypoc.order.TaskTable
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq

/**
 * BR-125：実施の記録を、計上すべき費用にする。
 * その日の取り込みの依頼がまだなければ、何もしない。後の取り込みが、実施の記録を読む（UC-058、UC-064）
 */
val recordAdministrationCost = JobHandler { recordId ->
    val record = AdministrationRecordTable.find(recordId)?.takeIf { it.canceledAt == null } ?: return@JobHandler
    val patientId = OrderTable.get(TaskTable.get(record.taskId).orderId).patientId
    val date = record.performedAt.toJstDate()
    val requests = CostSyncRequestTable.list {
        (CostSyncRequestTable.patientId eq patientId) and (CostSyncRequestTable.targetFrom lessEq date) and (CostSyncRequestTable.targetTo greaterEq date)
    }
    val request = requests.maxByOrNull { it.id } ?: return@JobHandler
    val isRecorded = CostInvocationTable.exists {
        (CostInvocationTable.costSyncRequestId inList requests.map { it.id }) and (CostInvocationTable.sourceKind eq CostInvocationSourceKind.実施記録) and (CostInvocationTable.sourceId eq recordId)
    }
    if (!isRecorded) CostInvocationTable.add(CostInvocation(0, request.id, CostInvocationSourceKind.実施記録, recordId, date))
}
