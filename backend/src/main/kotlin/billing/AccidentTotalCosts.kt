package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentTotals
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.selectAll

/** BR-328：事故を含むすべての保険組合せの、受診と入院の月ごとの診療費を足す。文書料と、ほかの医療機関の分は含まない */
val totalCostsOfAccidents = AccidentTotals { accidentIds ->
    val combinations = InsuranceCombinationTable.list { InsuranceCombinationTable.patientTrafficAccidentId inList accidentIds }.associateBy { it.id }
    fun isOwn() = (CalculationUnitTable.insuranceCombinationId inList combinations.keys) and (CalculationUnitTable.categoryCode neq Categories.NON_INSURED)
    val outpatient = CalculationUnitTable.innerJoin(SessionAccountingTable, { sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id }).selectAll().where { isOwn() }
        .map { CalculationUnitTable.read(it) to it[SessionTable.scheduledAt].toJstDate() }
    val inpatient = CalculationUnitTable.list { isOwn() }.filter { it.costCalendarId != null }
    val lastDates = InpatientAccountings.countsOf(inpatient.map { it.id }).mapValues { (_, counts) -> counts.maxOf { it.serviceDate } }
    val dated = outpatient + inpatient.mapNotNull { unit -> lastDates[unit.id]?.let { unit to it } }
    if (dated.isEmpty()) return@AccidentTotals accidentIds.associateWith { BigDecimal.ZERO }
    val items = CalculationUnits.withItems(dated.map { it.first }).associateBy { it.unit.id }
    val dates: Map<Long, LocalDate> = dated.associate { it.first.id to it.second }
    val costs = LiabilityCosts(combinations.values, items.values, dates.values.min(), dates.values.max())
    val institution = MedicalInstitutionTable.get(institutionId())
    val sums = items.values.groupBy { Triple(it.unit.insuranceCombinationId, it.unit.sessionAccountingId, it.unit.costCalendarId) }.map { (key, units) ->
        val combination = combinations.getValue(key.first)
        val date = units.maxOf { dates.getValue(it.unit.id) }
        val cost = if (costs.isLiability(combination)) costs.totalsOf(units, date)?.total ?: BigDecimal.ZERO else AccidentPrice.costOf(
            combination, BigDecimal(units.sumOf { it.unit.points * it.unit.times }), units.fold(BigDecimal.ZERO) { sum, it -> sum + it.unit.feeAmount * BigDecimal(it.unit.times) }, institution, date,
        ) + CostCalendarViews.mealAmountOf(units)
        combination.patientTrafficAccidentId!! to cost
    }.groupBy({ it.first }, { it.second })
    accidentIds.associateWith { id -> sums[id].orEmpty().fold(BigDecimal.ZERO, BigDecimal::add) }
}
