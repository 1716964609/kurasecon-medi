package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actorOrNull
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import tools.jackson.module.kotlin.jacksonObjectMapper

/** 会計のある時点の内容。前後を比べ、変更履歴に残す（BR-158） */
data class AccountingSnapshot(val totalPoints: Int, val units: List<UnitLine>) {
    data class UnitLine(val insurance: String, val category: String, val claimType: CalculationUnitClaimType, val points: Int, val times: Int, val items: List<ItemLine>, /** 入院の、日ごとの回数 */ val days: Map<String, Int>? = null, /** 金額の項目の、1 回の額 */ val feeAmount: String? = null)
    data class ItemLine(val name: String, val code: String?, val quantity: String, val comment: String?, val bundledBy: CalculationItemBundledBy?, val origin: CalculationItemOrigin, val ratePercent: Int? = null, /** 職員が選び直した、自賠責の明細書の欄 */ val statementColumn: StatementColumn? = null)

    companion object {
        /** 同じ内容なら、入れ直しても等しくなるように並べる */
        fun of(units: List<UnitWithItems>, days: Map<Long, Map<String, Int>>? = null): AccountingSnapshot {
            val masters = ItemMasters.of(units.flatMap { it.items })
            val insurances = InsuranceCombinationTable.listByIds(units.map { it.unit.insuranceCombinationId })
            val lines = units.map { (unit, items) ->
                UnitLine(
                    insurances.getValue(unit.insuranceCombinationId).name, unit.categoryCode, unit.claimType, unit.points, unit.times,
                    items.map { ItemLine(masters.nameOf(it), masters.codeOf(it), it.quantity.stripTrailingZeros().toPlainString(), it.commentValue, it.bundledBy, it.origin, it.ratePercent, it.statementColumn.takeIf { _ -> it.isColumnManual == true }) }.sortedBy { it.toString() }, days?.get(unit.id), unit.feeAmount.takeIf { it.signum() != 0 }?.toPlainString(),
                )
            }
            return AccountingSnapshot(units.filter { it.unit.categoryCode != Categories.NON_INSURED }.sumOf { it.unit.points * it.unit.times }, lines.sortedWith(compareBy({ it.category }, { it.toString() })))
        }
    }
}

object AccountingRevisions {
    private val json = jacksonObjectMapper()

    /** 操作者は、裏側の自動の取り込みでは空 */
    fun add(accountingId: Long?, trigger: AccountingRevisionTrigger, before: AccountingSnapshot, after: AccountingSnapshot, calendarId: Long? = null) {
        AccountingRevisionTable.add(AccountingRevision(0, accountingId, calendarId, actorOrNull()?.staffId, AppClock.now(), trigger, after.totalPoints - before.totalPoints, json.writeValueAsString(after)))
    }

    /** 新しい順 */
    fun view(revisions: List<AccountingRevision>): List<AccountingRevisionView> {
        val staff = StaffTable.listByIds(revisions.mapNotNull { it.editedBy })
        return revisions.sortedByDescending { it.id }.map { AccountingRevisionView(it, it.editedBy?.let(staff::getValue)?.name) }
    }
}
