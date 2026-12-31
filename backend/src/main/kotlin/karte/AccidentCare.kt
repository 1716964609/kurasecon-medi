package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.inList

/** 事故の分がある受診の日。会計はレセコンが持つので、ここには口だけを置く（C-002） */
fun interface AccidentVisitDates {
    fun of(accidentId: Long, from: LocalDate, to: LocalDate): Set<LocalDate>
}

@GraphQLDescription("診療の記録から数えた、事故の分の日数（BR-331）")
data class AccidentCareDays(
    val inpatientFrom: LocalDate?, val inpatientTo: LocalDate?,
    @GraphQLDescription("入院した日と退院した日も、それぞれ 1 日と数える") val inpatientDays: Int,
    val outpatientFrom: LocalDate?, val outpatientTo: LocalDate?,
    @GraphQLDescription("同じ日に二度受診しても 1 日と数える") val outpatientActualDays: Int,
    @GraphQLDescription("通院した日") val outpatientDates: List<LocalDate>,
)

/** 事故の分の、入院と通院の日 */
class AccidentCare(private val visits: AccidentVisitDates) {
    fun daysOf(accident: PatientTrafficAccident, from: LocalDate, to: LocalDate): AccidentCareDays {
        val outpatient = visits.of(accident.id, from, to).sorted()
        val inpatient = inpatientDates(accident, from, to).sorted()
        return AccidentCareDays(inpatient.firstOrNull(), inpatient.lastOrNull(), inpatient.size, outpatient.firstOrNull(), outpatient.lastOrNull(), outpatient.size, outpatient)
    }

    companion object {
        private val STAYED = setOf(HospitalizationStatus.入院中, HospitalizationStatus.退院予定, HospitalizationStatus.退院済)

        private fun inpatientDates(accident: PatientTrafficAccident, from: LocalDate, to: LocalDate) = inpatientDatesOf(listOf(accident), from, to).getValue(accident.id)

        /** 事故の保険組合せで入院していた日。事故ごとに返す */
        fun inpatientDatesOf(accidents: Collection<PatientTrafficAccident>, from: LocalDate, to: LocalDate): Map<Long, Set<LocalDate>> {
            val stays = HospitalizationTable.list { HospitalizationTable.patientId inList accidents.map { it.patientId }.toSet() }.filter { it.status in STAYED && it.admittedOn != null }
            if (stays.isEmpty()) return accidents.associate { it.id to emptySet() }
            val combinations = InsuranceCombinationTable.list { InsuranceCombinationTable.patientTrafficAccidentId inList accidents.map { it.id } }.groupBy({ it.patientTrafficAccidentId!! }, { it.id })
            val insurances = Hospitalizations.insurancesOf(stays.map { it.id })
            return accidents.associate { accident ->
                val own = combinations[accident.id].orEmpty().toSet()
                accident.id to stays.filter { it.patientId == accident.patientId }.flatMap { stay ->
                    // 退院予定の日は、まだ来ていないことがある
                    val last = listOfNotNull(stay.dischargedOn, AppClock.today(), to).min()
                    val rows = insurances[stay.id].orEmpty()
                    generateSequence(maxOf(stay.admittedOn!!, from)) { it.plusDays(1) }.takeWhile { it <= last }.filter { date -> with(Hospitalizations) { rows.currentOn(date) }?.insuranceCombinationId in own }.toList()
                }.toSet()
            }
        }
    }
}
