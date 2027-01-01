package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less

data class SettlementLine(
    val sessionId: Long, val visitedOn: LocalDate, val scheduledAt: OffsetDateTime,
    @GraphQLDescription("初診か再診か。同じ日に 2 回あるとき、領収書で見分ける") val visitKind: SessionAccountingVisitKind,
    val invoice: InvoiceView,
)

@GraphQLDescription("一括精算に入らない理由（BR-487）")
enum class SettlementExclusionReason { 未確定, 要再確定, 一部を領収済み, 回収対象外, 精算機で支払い済み }

data class ExcludedSettlementLine(
    val sessionId: Long, val visitedOn: LocalDate, val scheduledAt: OffsetDateTime,
    @GraphQLDescription("まだ領収していない額。未確定で、請求がなければ空") val amount: BigDecimal?,
    val reason: SettlementExclusionReason,
)

data class SettlementCandidates(
    val lines: List<SettlementLine>, @GraphQLDescription("精算する額の合計") val totalAmount: BigDecimal,
    @GraphQLDescription("期間の中で、まだ領収が終わっていないのに、精算に入らないもの。受診日の順") val excluded: List<ExcludedSettlementLine>,
)

@GraphQLDescription("まとめた領収書")
data class SettlementReceipt(
    val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String, val patientNumber: String, val patientName: String,
    val settlement: BatchSettlement, val methodName: String,
    @GraphQLDescription("受診日の順") val lines: List<SettlementLine>,
)

object BatchSettlements {
    /** BR-171：期間内の、確定していて、まだ少しも領収していない会計と、入らないもの（BR-487） */
    fun candidates(machine: PaymentMachine, patientId: Long, from: LocalDate, to: LocalDate): SettlementCandidates {
        if (to < from || to >= from.plusYears(1)) reject("期間は 1 年までにしてください")
        val sessions = SessionTable.list { (SessionTable.patientId eq patientId) and (SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt less to.plusDays(1).atJst()) }
        val accountings = SessionAccountingTable.list { SessionAccountingTable.sessionId inList sessions.map { it.id } }.associateBy { it.sessionId }
        val invoices = InvoiceLists.invoicesOf(accountings.values.map { it.id })
        val paidAtMachine = machine.pending().filter { it.paid != null }.map { it.request.invoiceId }.toSet()
        val lines = mutableListOf<SettlementLine>()
        val excluded = mutableListOf<ExcludedSettlementLine>()
        for (session in sessions.sortedWith(compareBy({ it.scheduledAt }, { it.id }))) {
            val accounting = accountings[session.id]
            // 診察が終わっていない受診は、会計があるもの（診察に戻したもの）だけを見る
            if (accounting == null && session.status != SessionStatus.会計待 && session.status != SessionStatus.会計済) continue
            val invoice = accounting?.let { invoices[it.id] }
            val reason = reasonOf(accounting, invoice, paidAtMachine)
            if (invoice != null && invoice.balance.signum() <= 0) continue
            if (reason != null) {
                excluded += ExcludedSettlementLine(session.id, session.scheduledAt.toJstDate(), session.scheduledAt, invoice?.balance, reason)
            } else {
                lines += lineOf(session, accounting!!, invoice!!)
            }
        }
        return SettlementCandidates(lines, totalOf(lines), excluded)
    }

    /** 一括精算に入らない理由。入るなら null */
    private fun reasonOf(accounting: SessionAccounting?, invoice: InvoiceView?, paidAtMachine: Set<Long>): SettlementExclusionReason? = when {
        accounting == null || invoice == null -> SettlementExclusionReason.未確定
        invoice.invoice.excludedFromCollection -> SettlementExclusionReason.回収対象外
        invoice.invoice.id in paidAtMachine -> SettlementExclusionReason.精算機で支払い済み
        invoice.invoice.status != InvoiceStatus.確定済 -> SettlementExclusionReason.要再確定
        invoice.paidAmount.signum() != 0 -> SettlementExclusionReason.一部を領収済み
        else -> null
    }

    private fun lineOf(session: Session, accounting: SessionAccounting, invoice: InvoiceView) = SettlementLine(session.id, session.scheduledAt.toJstDate(), session.scheduledAt, accounting.visitKind, invoice)

    private fun linesOf(invoices: List<Invoice>): List<SettlementLine> {
        val accountings = SessionAccountingTable.listByIds(invoices.mapNotNull { it.sessionAccountingId })
        val sessions = SessionTable.listByIds(accountings.values.map { it.sessionId })
        return Invoices.view(invoices).map { view ->
            val accounting = accountings.getValue(view.invoice.sessionAccountingId!!)
            lineOf(sessions.getValue(accounting.sessionId), accounting, view)
        }.sortedWith(compareBy({ it.scheduledAt }, { it.sessionId }))
    }

    private fun totalOf(lines: List<SettlementLine>) = lines.fold(BigDecimal.ZERO) { sum, it -> sum + it.invoice.balance }

    fun settle(machine: PaymentMachine, patientId: Long, from: LocalDate, to: LocalDate, paymentMethodId: Long, confirmedTotal: BigDecimal): SettlementReceipt {
        PatientTable.get(patientId)
        serialize("settlement:$patientId")
        paymentMethodMaster.requireUsable(paymentMethodId, AppClock.today())
        candidates(machine, patientId, from, to).lines.map { it.invoice.invoice.id }.sorted().forEach { InvoiceTable.lock(it) }
        val (lines, total) = candidates(machine, patientId, from, to)
        if (lines.isEmpty()) reject("期間内に、全額が未収の会計がありません", "BR-171")
        if (total.compareTo(confirmedTotal) != 0) reject("会計の内容が変わりました。一覧を確かめてから、もう一度登録してください")
        lines.forEach { machine.withdraw(it.invoice.invoice.id) }
        val now = AppClock.now()
        val settlement = BatchSettlementTable.add(BatchSettlement(0, patientId, from, to, total, now, null))
        PaymentTable.addAll(lines.map { Payment(0, it.invoice.invoice.id, paymentMethodId, settlement.id, it.invoice.balance, now, actor().staffId) })
        return receipt(settlement)
    }

    /** A1：一括した分を、すべて未収に戻す */
    fun cancel(id: Long): BatchSettlement {
        val settlement = BatchSettlementTable.lock(id)
        if (settlement.canceledAt != null) reject("この一括精算は、すでに取り消しています")
        val now = AppClock.now()
        val payments = PaymentTable.list { PaymentTable.batchSettlementId eq id }
        PaymentTable.addAll(payments.map { it.copy(id = 0, amount = it.amount.negate(), paidAt = now, receivedBy = actor().staffId, canceledPaymentId = it.id) })
        return BatchSettlementTable.save(settlement.copy(canceledAt = now))
    }

    fun receipt(settlement: BatchSettlement): SettlementReceipt {
        if (settlement.canceledAt != null) reject("取り消した一括精算の領収書は印刷できません")
        val institution = MedicalInstitutionTable.get(actor().medicalInstitutionId)
        val patient = PatientTable.get(settlement.patientId)
        val payments = PaymentTable.list { PaymentTable.batchSettlementId eq settlement.id }
        return SettlementReceipt(
            institution.name, institution.address, institution.phoneNumber, patient.patientNumber, patient.name, settlement,
            PaymentMethodTable.get(payments.first().paymentMethodId!!).name, linesOf(InvoiceTable.getAll(payments.map { it.invoiceId })),
        )
    }

    /** 取り消していない一括精算の領収があるか（BR-172） */
    fun isSettled(payments: List<Payment>): Boolean {
        val canceled = payments.mapNotNull { it.canceledPaymentId }.toSet()
        return payments.any { it.batchSettlementId != null && it.canceledPaymentId == null && it.id !in canceled }
    }

    fun isSettled(accountingId: Long): Boolean = Invoices.ofAccounting(accountingId)?.let { isSettled(Payments.paymentsOf(it.id)) } ?: false

    fun requireNotSettled(accountingId: Long) {
        if (isSettled(accountingId)) reject("一括精算した会計は変えられません。一括精算を取り消してください", "BR-172")
    }
}

class BatchSettlementQuery(private val machine: PaymentMachine) : Query {
    @GraphQLDescription("UC-062 手順 1・2：期間内の、全額が未収の会計（BR-171）と、精算に入らないもの（BR-487）")
    fun settlementCandidates(patientId: Long, from: LocalDate, to: LocalDate): SettlementCandidates {
        PatientTable.get(patientId)
        return BatchSettlements.candidates(machine, patientId, from, to)
    }

    @GraphQLDescription("UC-062：患者の一括精算。新しい順。取り消したものも含む")
    fun batchSettlements(patientId: Long): List<BatchSettlement> {
        PatientTable.get(patientId)
        return BatchSettlementTable.list { BatchSettlementTable.patientId eq patientId }.sortedByDescending { it.id }
    }

    @GraphQLDescription("UC-062 手順 5・6：まとめた領収書の内容")
    fun settlementReceipt(id: Long): SettlementReceipt = BatchSettlements.receipt(BatchSettlementTable.get(id))
}

class BatchSettlementMutation(private val machine: PaymentMachine) : Mutation {
    @GraphQLDescription("UC-062 手順 3・4：期間内の全額未収の会計を、まとめて領収する。画面で確かめた合計を渡す")
    fun settleInvoices(patientId: Long, from: LocalDate, to: LocalDate, paymentMethodId: Long, confirmedTotal: BigDecimal): SettlementReceipt =
        BatchSettlements.settle(machine, patientId, from, to, paymentMethodId, confirmedTotal)

    @GraphQLDescription("UC-062 A1：一括精算を取り消し、すべて未収に戻す")
    fun cancelBatchSettlement(id: Long): BatchSettlement = BatchSettlements.cancel(id)
}
