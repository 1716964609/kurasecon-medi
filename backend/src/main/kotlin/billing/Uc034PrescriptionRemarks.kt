package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDispensing
import com.sunlightjetrans.kurasecon.medi.order.OrderRps
import com.sunlightjetrans.kurasecon.medi.order.OrderScope
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.Orders
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.eq

private fun specialRemark(kind: CalculationItemSpecialCharge, name: String) = when (kind) {
    CalculationItemSpecialCharge.一部保険外療養 -> "一部保険外療養　${kind.markOn(name)}"
    CalculationItemSpecialCharge.長期収載品 -> "長期収載品の選定療養　${kind.markOn(name)}　理由：患者の希望"
}

/** UC-034 A4、UC-035、UC-060：後発品に変更できない理由、特別の料金がかかる薬と理由、一部保険外療養の費用を支払わない理由を、レセプトの摘要に写す。処方が変わるたびに作り直す */
val writePrescriptionRemarks = JobHandler { id ->
    val order = OrderTable.find(id)?.takeIf { it.kind == OrderKind.処方 } ?: return@JobHandler
    ReceiptRemarksColumnTable.list { ReceiptRemarksColumnTable.orderId eq id }.forEach { ReceiptRemarksColumnTable.remove(it.id) }
    if (order.status in Orders.CLOSED) return@JobHandler
    val month = YearMonth.from(order.startDate ?: AppClock.today()).toString()
    val rps = OrderRps.of(listOf(id)).getValue(id)
    val inHouse = rps.filter { it.rp.dispensing == OrderRpDispensing.院内 }.flatMap { it.items }.filter { it.item.facilityMedicineId != null }
    val specials = SpecialPrices.on(inHouse.map { it.code }.toSet(), order.startDate ?: AppClock.today())
    val remarks = rps.flatMap { it.items }.flatMap { view ->
        listOfNotNull(
            if (view in inHouse && order.scope == OrderScope.外来) specials.kindOf(view, view.code)?.let { specialRemark(it, view.name) } else null,
            view.item.selectedTreatmentReason?.ifBlank { null }?.let { "先発品を使う医療上の理由　${view.name}　理由：$it" },
            view.item.noSubstitutionReason?.let { "後発品への変更不可　${view.name}　理由：$it" },
            view.otcSimilarJudgement?.exemptReason?.let { "一部保険外療養の費用の徴収なし　${view.name}　理由：$it" },
        )
    }.map { ReceiptRemarksColumn(0, order.patientId, null, null, it, ReceiptRemarksColumnScope.valueOf(order.scope.name), month, month, orderId = id) }
    ReceiptRemarksColumnTable.addAll(remarks)
}
