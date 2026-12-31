package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccident
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import com.sunlightjetrans.kurasecon.medi.karte.period
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull

/** 会計の中の、事故の分。支払方法の変更を追いかける */
object AccidentAccountings {
    /** 患者の、事故を含む保険組合せから、その日の支払方法の組合せへ。支払方法が決まる前の日は、そのままにする */
    fun currentCombinations(patientId: Long, date: LocalDate): Map<Long, Long> {
        val combinations = InsuranceCombinationTable.list { (InsuranceCombinationTable.patientId eq patientId) and InsuranceCombinationTable.patientTrafficAccidentId.isNotNull() }
        if (combinations.isEmpty()) return emptyMap()
        val routes = TrafficAccidents.routesOf(combinations.map { it.patientTrafficAccidentId!! }.toSet()).mapValues { (_, all) -> all.firstOrNull { date in it.period } }
        return combinations.mapNotNull { combination -> routes[combination.patientTrafficAccidentId!!]?.let { combination.id to it.insuranceCombinationId } }.toMap()
    }

    /** 自賠責の基準で計算する組合せ。医療保険と労災を含むものは入らない */
    fun liabilityOf(combinationIds: Collection<Long>): Set<Long> =
        InsuranceCombinationTable.listByIds(combinationIds.toSet()).values.filter { AccidentSystem.of(it) == AccidentSystem.自賠責 }.map { it.id }.toSet()

    /** まだ確定していない、初診日から後の外来会計。事故の分がなくても、「事故の分かを確かめる」の問題が、治療の終わりと再開で変わる（BR-151） */
    private fun undecidedOf(accident: PatientTrafficAccident): List<Long> {
        val sessions = SessionTable.list { (SessionTable.patientId eq accident.patientId) and (SessionTable.scheduledAt greaterEq accident.firstVisitOn.atJst()) }.map { it.id }
        return SessionAccountingTable.list { (SessionAccountingTable.sessionId inList sessions) and (SessionAccountingTable.status eq SessionAccountingStatus.未確定) }.map { it.id }
    }

    /**
     * 事故の分がある会計を、その日の支払方法の組合せに移して計算し直す。
     * 一括精算した会計と、ロックしたカレンダーは変えない。先に、職員が外す
     */
    fun follow(accidentId: Long) {
        val accident = PatientTrafficAccidentTable.find(accidentId) ?: return
        val combinations = InsuranceCombinationTable.list { InsuranceCombinationTable.patientTrafficAccidentId eq accidentId }.map { it.id }
        val units = CalculationUnitTable.list { CalculationUnitTable.insuranceCombinationId inList combinations }
        (units.mapNotNull { it.sessionAccountingId } + undecidedOf(accident)).distinct().sorted().filterNot(BatchSettlements::isSettled).forEach { id ->
            OutpatientAccountings.edit(id, AccountingRevisionTrigger.自動算定) { followPaymentRoute() }
        }
        val dates = InpatientAccountings.countsOf(units.filter { it.costCalendarId != null }.map { it.id })
        val calendars = CostCalendarTable.listByIds(units.mapNotNull { it.costCalendarId }.toSet())
        for ((calendarId, own) in units.filter { it.costCalendarId != null }.groupBy { it.costCalendarId!! }.toSortedMap()) {
            if (calendars.getValue(calendarId).isLocked) continue
            InpatientAccountings.edit(calendarId, AccountingRevisionTrigger.自動算定) {
                own.flatMap { dates[it.id].orEmpty() }.filter { it.count > 0 }.map { it.serviceDate }.distinct().sorted().forEach { date -> day(date) { followPaymentRoute() } }
            }
        }
        // 自賠責だけの日は包括にしないので、DPC の日数が変わることがある（BR-329）
        HospitalizationTable.listByIds(calendars.values.map { it.hospitalizationId }.toSet()).values.sortedBy { it.id }.forEach(DpcCodings::review)
        SpecialNotes.followRoutes(accident)
        // 期間が変わると、会計が同じでも、明細書の期間と合わなくなる
        AccidentStatements.review(accident.patientId)
    }
}

val followPaymentRoute = JobHandler { id -> AccidentAccountings.follow(id) }
