package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable

class StatementColumnMutation : Mutation {
    @GraphQLDescription("UC-082 A2：自賠責の項目の、明細書の欄を選び直す。計算し直しても、この欄のままになる。column を省くと、初期値に戻す。点数の項目は技術か薬剤等、金額の項目は診察、その他、食事から選ぶ。一つの算定単位の薬は、合わせて点数にするので、一緒に変わる")
    fun changeStatementColumn(calculationItemId: Long, column: StatementColumn? = null): Boolean {
        val item = CalculationItemTable.get(calculationItemId)
        val unit = CalculationUnitTable.get(item.calculationUnitId)
        val masters = ItemMasters.of(listOf(item))
        if (AccidentSystem.of(InsuranceCombinationTable.get(unit.insuranceCombinationId)) != AccidentSystem.自賠責) reject("明細書の欄は、自賠責の分だけで選べます", "BR-308")
        val allowed = StatementColumns.allowedFor(item, masters)
        if (allowed.isEmpty()) reject("コメントと保険外の費用には、明細書の欄がありません", "BR-308")
        if (column != null && column !in allowed) reject("「${masters.nameOf(item)}」の欄は、${allowed.joinToString("か")}から選んでください", "BR-322")
        val calendarId = unit.costCalendarId
        if (calendarId == null) OutpatientAccountings.edit(unit.sessionAccountingId!!) { change(item, column) } else {
            InpatientAccountings.edit(calendarId, AccountingRevisionTrigger.編集) {
                val dates = InpatientAccountings.countsOf(listOf(unit.id))[unit.id].orEmpty().filter { it.count > 0 }.map { it.serviceDate }
                change(item, column)
                dates.forEach { date -> day(date) {} }
            }
        }
        return true
    }

    private fun change(item: CalculationItem, column: StatementColumn?) {
        val same = if (item.medicineMasterId == null) listOf(CalculationItemTable.get(item.id)) else CalculationUnits.withItems(listOf(CalculationUnitTable.get(item.calculationUnitId))).single().items.filter { it.medicineMasterId != null }
        same.forEach { CalculationItemTable.overwrite(it.copy(statementColumn = column ?: it.statementColumn, isColumnManual = true.takeIf { column != null })) }
    }
}
