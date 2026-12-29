package com.sunlightjetrans.henrypoc.billing

import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.JobHandler
import com.sunlightjetrans.henrypoc.order.OrderKind
import com.sunlightjetrans.henrypoc.order.OrderRps
import com.sunlightjetrans.henrypoc.order.OrderTable
import com.sunlightjetrans.henrypoc.order.Orders
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.eq

/** UC-034 A4、UC-035：後発品に変更できない理由と、一部保険外療養の費用を支払わない理由を、レセプトの摘要に写す。処方が変わるたびに作り直す */
val writePrescriptionRemarks = JobHandler { id ->
    val order = OrderTable.find(id)?.takeIf { it.kind == OrderKind.処方 } ?: return@JobHandler
    ReceiptRemarksColumnTable.list { ReceiptRemarksColumnTable.orderId eq id }.forEach { ReceiptRemarksColumnTable.remove(it.id) }
    if (order.status in Orders.CLOSED) return@JobHandler
    val month = YearMonth.from(order.startDate ?: AppClock.today()).toString()
    val remarks = OrderRps.of(listOf(id)).getValue(id).flatMap { it.items }.flatMap { view ->
        listOfNotNull(
            view.item.noSubstitutionReason?.let { "後発品への変更不可　${view.name}　理由：$it" },
            view.otcSimilarJudgement?.exemptReason?.let { "一部保険外療養の費用の徴収なし　${view.name}　理由：$it" },
        )
    }.map { ReceiptRemarksColumn(0, order.patientId, null, null, it, ReceiptRemarksColumnScope.valueOf(order.scope.name), month, month, orderId = id) }
    ReceiptRemarksColumnTable.addAll(remarks)
}
