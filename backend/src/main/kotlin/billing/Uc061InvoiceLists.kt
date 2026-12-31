package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.neq

enum class OutpatientBillingState {
    /** 診察が終わり、会計をまだ確定していない */
    未確定,
    /** 確定した後に、内容が変わった（UC-059 A4） */
    要再確定,
    未収, 過入, 全額領収
}

@GraphQLDescription("外来の請求の一覧の 1 行。1 回の受診に当たる")
data class OutpatientBilling(
    val session: Session, val patient: Patient,
    @GraphQLDescription("まだ会計を開いていなければ空") val accounting: SessionAccounting?,
    @GraphQLDescription("確定して請求した後の未収、過入、全額領収は、請求額と領収の合計から決める。0 円の請求は、全額領収とする") val state: OutpatientBillingState,
    @GraphQLDescription("赤い問題の数。残っていれば確定できない") val redProblems: Int,
    @GraphQLDescription("まだ確定していなければ空") val invoice: InvoiceView?,
)

@GraphQLDescription("患者 1 人の、外来または入院の請求")
data class PatientInvoice(
    val scope: CollectionScope, val invoice: InvoiceView,
    @GraphQLDescription("0 円の請求は、全額領収とする（BR-194）") val state: CollectionState,
    @GraphQLDescription("外来の請求の受診。入院の請求では空") val session: Session?,
    @GraphQLDescription("入院の請求の、診療月のコストカレンダー。外来の請求では空") val calendar: CostCalendar?,
    @GraphQLDescription("自賠責の明細書から作った請求のとき、その明細書（UC-085）。受診とコストカレンダーは空になる") val accidentStatement: AccidentStatement?,
)

object InvoiceLists {
    private const val MAX_DAYS = 31L

    fun outpatient(from: LocalDate, to: LocalDate, states: List<OutpatientBillingState>?): List<OutpatientBilling> {
        if (to < from || to >= from.plusDays(MAX_DAYS)) reject("期間は $MAX_DAYS 日までにしてください")
        val sessions = SessionTable.list { (SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt less to.plusDays(1).atJst()) }
        val accountings = SessionAccountingTable.list { SessionAccountingTable.sessionId inList sessions.map { it.id } }.associateBy { it.sessionId }
        val ids = accountings.values.map { it.id }
        val invoices = invoicesOf(ids)
        val red = redProblemsOf(ids)
        val patients = PatientTable.listByIds(sessions.map { it.patientId })
        // 診察が終わっていない受診は、会計があるもの（診察に戻したもの）だけを出す
        return sessions.filter { it.id in accountings || it.status == SessionStatus.会計待 || it.status == SessionStatus.会計済 }.map { session ->
            val accounting = accountings[session.id]
            val invoice = accounting?.let { invoices[it.id] }
            OutpatientBilling(session, patients.getValue(session.patientId), accounting, stateOf(accounting, invoice), accounting?.let { red[it.id] } ?: 0, invoice)
        }.filter { states == null || it.state in states }.sortedWith(compareBy({ it.session.scheduledAt }, { it.session.id }))
    }

    /** 会計の番号ごとの、取り消していない請求 */
    fun invoicesOf(accountingIds: List<Long>): Map<Long?, InvoiceView> =
        Invoices.view(InvoiceTable.list { (InvoiceTable.sessionAccountingId inList accountingIds) and (InvoiceTable.status neq InvoiceStatus.取消済) }).associateBy { it.invoice.sessionAccountingId }

    /** 会計の番号ごとの、赤い問題の数 */
    fun redProblemsOf(accountingIds: List<Long>): Map<Long?, Int> = AccountingProblemReportTable.list {
        (AccountingProblemReportTable.sessionAccountingId inList accountingIds) and (AccountingProblemReportTable.severity eq AccountingProblemReportSeverity.`赤（確定できない）`)
    }.groupingBy { it.sessionAccountingId }.eachCount()

    fun stateOf(accounting: SessionAccounting?, invoice: InvoiceView?) = when {
        accounting?.status == SessionAccountingStatus.要再確定 -> OutpatientBillingState.要再確定
        invoice == null || accounting?.status != SessionAccountingStatus.確定 -> OutpatientBillingState.未確定
        else -> when (InpatientPayments.stateOf(invoice)) {
            CollectionState.未収 -> OutpatientBillingState.未収
            CollectionState.過入 -> OutpatientBillingState.過入
            CollectionState.全額領収 -> OutpatientBillingState.全額領収
        }
    }

    fun ofPatient(patientId: Long, onlyUnsettled: Boolean): List<PatientInvoice> {
        PatientTable.get(patientId)
        val views = Invoices.view(InvoiceTable.list { (InvoiceTable.patientId eq patientId) and (InvoiceTable.status neq InvoiceStatus.取消済) })
            .filter { !onlyUnsettled || (it.balanceKind != BalanceKind.なし && it.invoice.status != InvoiceStatus.`作成済（未確定）` && !it.invoice.excludedFromCollection) }
        val accountings = SessionAccountingTable.listByIds(views.mapNotNull { it.invoice.sessionAccountingId })
        val sessions = SessionTable.listByIds(accountings.values.map { it.sessionId })
        val calendars = CostCalendarTable.listByIds(views.mapNotNull { it.invoice.costCalendarId })
        val statements = AccidentStatementTable.listByIds(views.mapNotNull { it.invoice.accidentStatementId })
        return views.sortedWith(compareByDescending<InvoiceView> { it.invoice.issuedOn }.thenByDescending { it.invoice.id }).map { view ->
            val session = view.invoice.sessionAccountingId?.let { sessions.getValue(accountings.getValue(it).sessionId) }
            val statement = view.invoice.accidentStatementId?.let(statements::getValue)
            val isOutpatient = session != null || statement?.scope == ReceiptScope.外来
            PatientInvoice(if (isOutpatient) CollectionScope.外来 else CollectionScope.入院, view, InpatientPayments.stateOf(view), session, view.invoice.costCalendarId?.let(calendars::getValue), statement)
        }
    }
}

class InvoiceListQuery : Query {
    @GraphQLDescription("UC-061 BR-281：患者を横断した、外来の請求の一覧。受診日の期間（31 日まで）で選び、受診の早い順に返す。まだ確定していない会計も含む。states で絞り込める。入院は inpatientBillings")
    fun outpatientBillings(from: LocalDate, to: LocalDate, states: List<OutpatientBillingState>? = null): List<OutpatientBilling> = InvoiceLists.outpatient(from, to, states)

    @GraphQLDescription("UC-061 UC-067 BR-281：患者 1 人の、外来と入院の請求。請求日の新しい順。取り消した請求は含まない。onlyUnsettled なら、未収と過入の、回収か返金が要る請求だけ")
    fun patientInvoices(patientId: Long, onlyUnsettled: Boolean = false): List<PatientInvoice> = InvoiceLists.ofPatient(patientId, onlyUnsettled)
}
