package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Sessions
import com.sunlightjetrans.kurasecon.medi.order.AdministrationRecordTable
import com.sunlightjetrans.kurasecon.medi.order.OrderScope
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.TaskTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.lessEq

/**
 * BR-125：実施の記録を、計上すべき費用にする。
 * その日の取り込みの依頼がまだなければ、何もしない。後の取り込みが、実施の記録を読む（UC-058、UC-064）
 */
val recordAdministrationCost = JobHandler { recordId ->
    val record = AdministrationRecordTable.find(recordId) ?: return@JobHandler
    val order = OrderTable.get(TaskTable.get(record.taskId).orderId)
    val date = record.performedAt.toJstDate()
    if (order.scope == OrderScope.外来) return@JobHandler reviewOutpatientAdministration(order.patientId, date)
    InpatientCostSyncs.reviewAdministration(record, order)
}

private fun requestsOn(patientId: Long, date: LocalDate) = CostSyncRequestTable.list {
    (CostSyncRequestTable.patientId eq patientId) and (CostSyncRequestTable.targetFrom lessEq date) and (CostSyncRequestTable.targetTo greaterEq date)
}

/** 外来会計を開いた後の実施と、実施の取消を、会計に示す */
private fun reviewOutpatientAdministration(patientId: Long, date: LocalDate) {
    val request = requestsOn(patientId, date).maxByOrNull { it.id } ?: return
    for (session in Sessions.on(date, patientId = patientId)) {
        val accounting = OutpatientAccountings.ofSession(session.id) ?: continue
        // 一括精算を取り消して会計を開くと、そのときに示す（BR-172）
        if (BatchSettlements.isSettled(accounting.id)) continue
        OutpatientAccountings.edit(accounting.id, AccountingRevisionTrigger.自動取り込み) {
            importNewAdministrations(request)
            refreshAutomatic()
        }
    }
}
