package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.JobHandler
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.karte.Hospitalization
import com.sunlightjetrans.henrypoc.karte.HospitalizationStatus
import com.sunlightjetrans.henrypoc.karte.HospitalizationTable
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.eq

object CostCalendars {
    fun of(hospitalizationId: Long): List<CostCalendar> =
        CostCalendarTable.list { CostCalendarTable.hospitalizationId eq hospitalizationId }.sortedBy { it.yearMonth }

    /** 入院した月から当月（退院していれば退院の月）まで、足りない月を作る */
    fun prepare(hospitalization: Hospitalization) {
        if (hospitalization.status == HospitalizationStatus.入院予定) return
        val existing = of(hospitalization.id).map { it.yearMonth }.toSet()
        val last = YearMonth.from(if (hospitalization.status == HospitalizationStatus.退院済) hospitalization.dischargedOn else AppClock.today())
        generateSequence(YearMonth.from(hospitalization.admittedOn)) { it.plusMonths(1) }.takeWhile { it <= last }
            .map { it.toString() }.filter { it !in existing }
            .forEach { CostCalendarTable.add(CostCalendar(0, hospitalization.id, it, false)) }
    }
}

/** UC-023：入院の内容が変わったら、コストカレンダーを用意する。取り消された入院は見つからないので何もしない */
val prepareCostCalendar = JobHandler { id -> HospitalizationTable.find(id)?.let(CostCalendars::prepare) }

class CostCalendarQuery : Query {
    @GraphQLDescription("UC-023：入院のコストカレンダー")
    fun costCalendars(hospitalizationId: Long): List<CostCalendar> {
        HospitalizationTable.get(hospitalizationId)
        return CostCalendars.of(hospitalizationId)
    }
}

class CostCalendarMutation : Mutation {
    @GraphQLDescription("UC-023 A3：入院を取り消す前に、医事課がコストカレンダーを削除する")
    fun deleteCostCalendar(id: Long): Boolean {
        if (CostCalendarTable.lock(id).isLocked) reject("ロックしたコストカレンダーは削除できません")
        if (InvoiceTable.exists { InvoiceTable.costCalendarId eq id }) reject("請求を作成したコストカレンダーは削除できません")
        InpatientAccountings.removeUnits(CalculationUnitTable.list { CalculationUnitTable.costCalendarId eq id }.map { it.id })
        AccountingProblemReportTable.list { AccountingProblemReportTable.costCalendarId eq id }.forEach { AccountingProblemReportTable.remove(it.id) }
        AccountingRevisionTable.list { AccountingRevisionTable.costCalendarId eq id }.forEach { AccountingRevisionTable.remove(it.id) }
        CostCalendarTable.remove(id)
        return true
    }
}
