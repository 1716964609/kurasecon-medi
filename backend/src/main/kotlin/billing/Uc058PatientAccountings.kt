package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionHistory
import com.sunlightjetrans.kurasecon.medi.karte.SessionPositionInput
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import java.math.BigDecimal
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("患者 1 人の外来会計の一覧の 1 行。1 回の受診に当たる")
data class PatientAccounting(
    val session: Session,
    @GraphQLDescription("まだ会計を開いていなければ空") val accounting: SessionAccounting?,
    @GraphQLDescription("診察が終わる前で、会計もなければ空。outpatientBillings と同じ状態") val state: OutpatientBillingState?,
    @GraphQLDescription("会計を開いていなければ空") val totalPoints: Int?,
    @GraphQLDescription("保険診療、保険外、特別の料金の合計。sessionAccounting の patientAmount と同じ額。会計を開いていなければ空") val patientAmount: BigDecimal?,
    @GraphQLDescription("赤い問題の数。残っていれば確定できない") val redProblems: Int,
    @GraphQLDescription("まだ確定していなければ空") val invoice: InvoiceView?,
)

data class PatientAccountings(
    @GraphQLDescription("新しい順") val accountings: List<PatientAccounting>,
    @GraphQLDescription("続きがあるか。あれば、最後の受診の日時と番号を after に渡す") val hasMore: Boolean,
)

private object PatientAccountingList {
    fun of(patient: Patient, after: SessionPositionInput?, limit: Int): PatientAccountings {
        val (sessions, hasMore) = SessionHistory.page(patient.id, after, limit)
        val accountings = SessionAccountingTable.list { SessionAccountingTable.sessionId inList sessions.map { it.id } }.associateBy { it.sessionId }
        val ids = accountings.values.map { it.id }
        val units = CalculationUnits.withItems(CalculationUnitTable.list { CalculationUnitTable.sessionAccountingId inList ids })
        val visits = sessions.mapNotNull { session -> accountings[session.id]?.let { it.id to session } }.toMap()
        val amounts = OutpatientAmounts.of(patient, visits, units, ItemMasters.of(units.flatMap { it.items }))
        val invoices = InvoiceLists.invoicesOf(ids)
        val red = InvoiceLists.redProblemsOf(ids)
        val rows = sessions.map { session ->
            val accounting = accountings[session.id]
            val amount = accounting?.let { amounts.getValue(it.id) }
            val invoice = accounting?.let { invoices[it.id] }
            val isBillable = accounting != null || session.status == SessionStatus.会計待 || session.status == SessionStatus.会計済
            PatientAccounting(session, accounting, if (isBillable) InvoiceLists.stateOf(accounting, invoice) else null, amount?.totalPoints, amount?.patientAmount, accounting?.let { red[it.id] } ?: 0, invoice)
        }
        return PatientAccountings(rows, hasMore)
    }
}

class PatientAccountingQuery : Query {
    @GraphQLDescription("UC-058 BR-282：患者 1 人の外来の受診と、その会計の状態、点数、患者の負担額、赤い問題の数、請求。受診の新しい順。limit は 100 件まで")
    fun patientAccountings(patientId: Long, after: SessionPositionInput? = null, limit: Int = 20): PatientAccountings = PatientAccountingList.of(PatientTable.get(patientId), after, limit)
}
