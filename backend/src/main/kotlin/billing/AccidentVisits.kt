package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentVisitDates
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.select

/** BR-331：会計に事故の分がある受診の日。電話での再診も数える */
val visitDatesOfAccident = AccidentVisitDates { accidentId, from, to ->
    CalculationUnitTable.innerJoin(SessionAccountingTable, { sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id })
        .innerJoin(InsuranceCombinationTable, { CalculationUnitTable.insuranceCombinationId }, { id }).select(SessionTable.scheduledAt).where {
            (InsuranceCombinationTable.patientTrafficAccidentId eq accidentId) and (CalculationUnitTable.categoryCode neq Categories.NON_INSURED) and
                (SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt less to.plusDays(1).atJst())
        }.map { it[SessionTable.scheduledAt].toJstDate() }.toSet()
}
