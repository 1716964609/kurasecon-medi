package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationUsage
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
        if (CalculationInquiryTable.exists { CalculationInquiryTable.costCalendarId eq id }) reject("医師への確認の記録があるコストカレンダーは削除できません")
        InpatientAccountings.removeUnits(CalculationUnitTable.list { CalculationUnitTable.costCalendarId eq id }.map { it.id })
        AccountingProblemReportTable.list { AccountingProblemReportTable.costCalendarId eq id }.forEach { AccountingProblemReportTable.remove(it.id) }
        AccountingRevisionTable.list { AccountingRevisionTable.costCalendarId eq id }.forEach { AccountingRevisionTable.remove(it.id) }
        CostCalendarTable.remove(id)
        return true
    }
}

/** 会計と施設基準の、入院ごとの記録 */
val costsOfHospitalization = HospitalizationUsage { id ->
    val months = CostCalendars.of(id).map { it.yearMonth }.sorted()
    listOfNotNull(
        "算定の手がかりの記録があります。その記録のある入院は取り消せません".takeIf { CalculationHintTable.exists { CalculationHintTable.hospitalizationId eq id } },
        "コストカレンダー（${months.joinToString("、")}）が残っています。先に、医事課がコストカレンダーを削除してください".takeIf { months.isNotEmpty() },
        "DPC の分類を決めています。DPC の分類のある入院は取り消せません".takeIf { DpcCodingTable.exists { DpcCodingTable.hospitalizationId eq id } },
        "看護必要度の記録があります。看護必要度の記録のある入院は取り消せません".takeIf { NursingNeedAssessmentTable.exists { NursingNeedAssessmentTable.hospitalizationId eq id } },
        "費用の見込みを患者に伝えた記録があります。その記録のある入院は取り消せません".takeIf { CostEstimateTable.exists { CostEstimateTable.hospitalizationId eq id } },
        "保険外の費用の説明と同意の記録があります。その記録のある入院は取り消せません".takeIf { UninsuredConsentTable.exists { UninsuredConsentTable.hospitalizationId eq id } },
    )
}
