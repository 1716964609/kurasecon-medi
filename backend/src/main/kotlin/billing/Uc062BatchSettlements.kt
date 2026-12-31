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
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less

data class SettlementLine(val sessionId: Long, val visitedOn: LocalDate, val invoice: InvoiceView)

data class SettlementCandidates(val lines: List<SettlementLine>, @GraphQLDescription("精算する額の合計") val totalAmount: BigDecimal)

@GraphQLDescription("まとめた領収書")
data class SettlementReceipt(
    val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String, val patientNumber: String, val patientName: String,
    val settlement: BatchSettlement, val methodName: String,
    @GraphQLDescription("受診日の順") val lines: List<SettlementLine>,
)

object BatchSettlements {
    /** BR-171：期間内の、確定していて、まだ少しも領収していない会計 */
    fun candidates(patientId: Long, from: LocalDate, to: LocalDate): List<SettlementLine> {
        if (to < from || to >= from.plusYears(1)) reject("期間は 1 年までにしてください")
        val sessions = SessionTable.list { (SessionTable.patientId eq patientId) and (SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt less to.plusDays(1).atJst()) }
        val accountings = SessionAccountingTable.list { SessionAccountingTable.sessionId inList sessions.map { it.id } }
        val invoices = InvoiceTable.list { (InvoiceTable.sessionAccountingId inList accountings.map { it.id }) and (InvoiceTable.status eq InvoiceStatus.確定済) }
        return linesOf(invoices).filter { it.invoice.paidAmount.signum() == 0 && it.invoice.balance.signum() > 0 }
    }

    private fun linesOf(invoices: List<Invoice>): List<SettlementLine> {
        val accountings = SessionAccountingTable.listByIds(invoices.mapNotNull { it.sessionAccountingId })
        val sessions = SessionTable.listByIds(accountings.values.map { it.sessionId })
        return Invoices.view(invoices).map { view ->
            val session = sessions.getValue(accountings.getValue(view.invoice.sessionAccountingId!!).sessionId)
            SettlementLine(session.id, session.scheduledAt.toJstDate(), view)
        }.sortedWith(compareBy({ it.visitedOn }, { it.sessionId }))
    }

    fun totalOf(lines: List<SettlementLine>) = lines.fold(BigDecimal.ZERO) { sum, it -> sum + it.invoice.balance }

    fun settle(patientId: Long, from: LocalDate, to: LocalDate, paymentMethodId: Long, confirmedTotal: BigDecimal): SettlementReceipt {
        PatientTable.get(patientId)
        serialize("settlement:$patientId")
        paymentMethodMaster.requireUsable(paymentMethodId, AppClock.today())
        candidates(patientId, from, to).map { it.invoice.invoice.id }.sorted().forEach { InvoiceTable.lock(it) }
        val lines = candidates(patientId, from, to)
        if (lines.isEmpty()) reject("期間内に、全額が未収の会計がありません", "BR-171")
        val total = totalOf(lines)
        if (total.compareTo(confirmedTotal) != 0) reject("会計の内容が変わりました。一覧を確かめてから、もう一度登録してください")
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

class BatchSettlementQuery : Query {
    @GraphQLDescription("UC-062 手順 1・2：期間内の、全額が未収の会計（BR-171）")
    fun settlementCandidates(patientId: Long, from: LocalDate, to: LocalDate): SettlementCandidates {
        PatientTable.get(patientId)
        return BatchSettlements.candidates(patientId, from, to).let { SettlementCandidates(it, BatchSettlements.totalOf(it)) }
    }

    @GraphQLDescription("UC-062：患者の一括精算。新しい順。取り消したものも含む")
    fun batchSettlements(patientId: Long): List<BatchSettlement> {
        PatientTable.get(patientId)
        return BatchSettlementTable.list { BatchSettlementTable.patientId eq patientId }.sortedByDescending { it.id }
    }

    @GraphQLDescription("UC-062 手順 5・6：まとめた領収書の内容")
    fun settlementReceipt(id: Long): SettlementReceipt = BatchSettlements.receipt(BatchSettlementTable.get(id))
}

class BatchSettlementMutation : Mutation {
    @GraphQLDescription("UC-062 手順 3・4：期間内の全額未収の会計を、まとめて領収する。画面で確かめた合計を渡す")
    fun settleInvoices(patientId: Long, from: LocalDate, to: LocalDate, paymentMethodId: Long, confirmedTotal: BigDecimal): SettlementReceipt =
        BatchSettlements.settle(patientId, from, to, paymentMethodId, confirmedTotal)

    @GraphQLDescription("UC-062 A1：一括精算を取り消し、すべて未収に戻す")
    fun cancelBatchSettlement(id: Long): BatchSettlement = BatchSettlements.cancel(id)
}
