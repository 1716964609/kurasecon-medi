package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.select

@GraphQLDescription("明細書の期間の会計の、患者への請求と領収（UC-086 手順 2）。同じ会計に事故のほかの分があれば、それも含む")
data class AccidentPatientPayment(
    val billedAmount: BigDecimal, @GraphQLDescription("患者から領収した額") val paidAmount: BigDecimal,
    @GraphQLDescription("受け取りを任された請求への入金から、未収に充てた額（BR-349）") val insurerPaidAmount: BigDecimal, @GraphQLDescription("残りの未収。マイナスなら過入") val balance: BigDecimal,
)

data class AccidentReceiptLine(val name: String, val amount: BigDecimal)

@GraphQLDescription("自賠責の明細書から作った請求（文書料、差額）の領収書")
data class AccidentInvoiceReceipt(
    val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String, val patientNumber: String, val patientName: String, val issuedOn: LocalDate,
    @GraphQLDescription("明細書の対象の期間") val periodStart: LocalDate, val periodEnd: LocalDate, val lines: List<AccidentReceiptLine>, val discountAmount: BigDecimal, val totalAmount: BigDecimal,
    @GraphQLDescription("この領収で受け取った額") val receivedAmount: BigDecimal, val paidAt: OffsetDateTime, @GraphQLDescription("0 円の領収では空") val methodName: String?, val balance: BigDecimal, val balanceKind: BalanceKind,
)

/** 患者に交付する明細書の文書料。患者への請求にする（UC-086 手順 4） */
object StatementFees {
    fun ofStatements(statementIds: Collection<Long>): List<Invoice> = InvoiceTable.list { (InvoiceTable.accidentStatementId inList statementIds) and (InvoiceTable.status neq InvoiceStatus.取消済) }

    /** 新しい版にしても、文書料は二度請求しない。前の版の請求を引き継ぐ（BR-338） */
    fun follow(patientId: Long, replaced: AccidentStatement?, saved: AccidentStatement, lines: List<AccidentStatementLine>) {
        val before = replaced?.takeIf { it.purpose == AccidentStatementPurpose.患者に交付 }?.let { ofStatements(listOf(it.id)).singleOrNull() }
        val fee = if (saved.purpose != AccidentStatementPurpose.患者に交付) BigDecimal.ZERO else AccidentStatements.feesOf(lines)
        if (before != null && fee.signum() == 0) {
            if (Invoices.view(listOf(before)).single().paidAmount.signum() != 0) reject("文書料を患者から領収しています。領収を取り消してから、作り直してください", "BR-338")
            InvoiceTable.save(before.copy(status = InvoiceStatus.取消済))
        } else if (before != null) {
            InvoiceTable.save(before.copy(privateAmount = fee, accidentStatementId = saved.id))
        } else if (fee.signum() > 0) {
            InvoiceTable.add(Invoice(0, patientId, null, null, AppClock.today(), 0, BigDecimal.ZERO, BigDecimal.ZERO, fee, BigDecimal.ZERO, status = InvoiceStatus.確定済, excludedFromCollection = false, accidentStatementId = saved.id))
        }
    }

    /** 明細書を取り消したら、文書料の請求も取り消す */
    fun cancel(statement: AccidentStatement) {
        val invoice = ofStatements(listOf(statement.id)).singleOrNull() ?: return
        if (Invoices.view(listOf(invoice)).single().paidAmount.signum() != 0) reject("文書料を患者から領収しています。領収を取り消してから、明細書を取り消してください", "BR-338")
        InvoiceTable.save(invoice.copy(status = InvoiceStatus.取消済))
    }

    private fun feeLinesOf(lines: List<AccidentStatementLine>) = lines.filter { it.statementColumn == AccidentStatementLineStatementColumn.文書料 }

    fun receipt(paymentId: Long): AccidentInvoiceReceipt {
        val payment = PaymentTable.get(paymentId)
        val invoice = InvoiceTable.get(payment.invoiceId)
        val statement = AccidentStatementTable.get(invoice.accidentStatementId ?: reject("自賠責の明細書から作った請求の領収ではありません"))
        if (payment.amount.signum() < 0) reject("マイナスの領収書は印刷できません。手書きで作成してください", "BR-196")
        if (PaymentTable.exists { PaymentTable.canceledPaymentId eq paymentId }) reject("取り消した領収の領収書は印刷できません")
        val lines = if (statement.purpose != AccidentStatementPurpose.患者に交付) listOf(AccidentReceiptLine("交通事故の診療費の差額", invoice.insuranceAmount))
        else feeLinesOf(AccidentStatementLineTable.list { AccidentStatementLineTable.accidentStatementId eq statement.id }).sortedBy { it.sortOrder }.map { AccidentReceiptLine(it.name, it.amount!! * BigDecimal(it.times)) }
        val view = Invoices.view(listOf(invoice)).single()
        val patient = PatientTable.get(invoice.patientId)
        val institution = MedicalInstitutionTable.get(institutionId())
        return AccidentInvoiceReceipt(
            institution.name, institution.address, institution.phoneNumber, patient.patientNumber, patient.name, AppClock.today(), statement.periodStart, statement.periodEnd, lines, invoice.discountAmount, view.amount,
            payment.amount, payment.paidAt, payment.paymentMethodId?.let { PaymentMethodTable.get(it).name }, view.balance, view.balanceKind,
        )
    }
}

/** 受け取りを任された請求に入金があったら、同じ期間の患者の未収を、古い会計から順に減らす（BR-349、Q-319）。保存せずに、割り当てから計算する */
object MandatedPayments {
    private class Target(val invoice: Invoice, val patientId: Long, val scope: ReceiptScope, val first: LocalDate, val last: LocalDate, val combinationId: Long)

    /** 請求の番号ごとの、減らす額 */
    fun creditsOf(patientIds: Set<Long>): Map<Long, BigDecimal> {
        if (patientIds.isEmpty()) return emptyMap()
        val paid = AccidentStatementTable.innerJoin(PatientTrafficAccidentTable, { patientTrafficAccidentId }, { id }).select(AccidentStatementTable.columns + PatientTrafficAccidentTable.patientId).where {
            (PatientTrafficAccidentTable.patientId inList patientIds) and (AccidentStatementTable.purpose eq AccidentStatementPurpose.委任による請求) and
                (AccidentStatementTable.status inList listOf(AccidentStatementStatus.一部入金, AccidentStatementStatus.入金済))
        }.map { AccidentStatementTable.read(it) to it[PatientTrafficAccidentTable.patientId] }.sortedWith(compareBy({ it.first.periodStart }, { it.first.id }))
        if (paid.isEmpty()) return emptyMap()
        val amounts = StatementCollections.of(paid.map { it.first })
        val combinations = AccidentPaymentRouteTable.listByIds(paid.map { it.first.accidentPaymentRouteId }.toSet()).mapValues { it.value.insuranceCombinationId }
        val from = paid.minOf { it.first.periodStart }
        val to = paid.maxOf { it.first.periodEnd }
        val patients = paid.map { it.second }.toSet()
        val targets = outpatient(patients, combinations.values.toSet(), from, to) + inpatient(patients, combinations.values.toSet(), from, to)
        val unpaid = Invoices.withoutMandates(targets.map { it.invoice }.distinctBy { it.id }).associate { it.invoice.id to it.balance.max(BigDecimal.ZERO) }.toMutableMap()
        val credits = mutableMapOf<Long, BigDecimal>()
        for ((statement, patientId) in paid) {
            var rest = amounts.getValue(statement.id).paidAmount
            val own = targets.filter {
                it.patientId == patientId && it.scope == statement.scope && it.combinationId == combinations.getValue(statement.accidentPaymentRouteId) && it.first <= statement.periodEnd && it.last >= statement.periodStart
            }.sortedWith(compareBy({ it.first }, { it.invoice.id }))
            for (target in own) {
                val credit = rest.min(unpaid.getValue(target.invoice.id))
                if (credit.signum() <= 0) continue
                rest -= credit
                unpaid[target.invoice.id] = unpaid.getValue(target.invoice.id) - credit
                credits.merge(target.invoice.id, credit, BigDecimal::add)
            }
        }
        return credits
    }

    private fun outpatient(patients: Set<Long>, combinations: Set<Long>, from: LocalDate, to: LocalDate) =
        InvoiceTable.innerJoin(SessionAccountingTable, { sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id }).innerJoin(CalculationUnitTable, { SessionAccountingTable.id }, { sessionAccountingId })
            .select(InvoiceTable.columns + SessionTable.scheduledAt + CalculationUnitTable.insuranceCombinationId).where {
                (InvoiceTable.patientId inList patients) and (InvoiceTable.status neq InvoiceStatus.取消済) and (CalculationUnitTable.insuranceCombinationId inList combinations) and
                    (SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt less to.plusDays(1).atJst())
            }.withDistinct().map { row -> row[SessionTable.scheduledAt].toJstDate().let { Target(InvoiceTable.read(row), row[InvoiceTable.patientId], ReceiptScope.外来, it, it, row[CalculationUnitTable.insuranceCombinationId]) } }

    private fun inpatient(patients: Set<Long>, combinations: Set<Long>, from: LocalDate, to: LocalDate) =
        InvoiceTable.innerJoin(CostCalendarTable, { costCalendarId }, { id }).innerJoin(CalculationUnitTable, { CostCalendarTable.id }, { costCalendarId })
            .select(InvoiceTable.columns + CostCalendarTable.yearMonth + CalculationUnitTable.insuranceCombinationId).where {
                (InvoiceTable.patientId inList patients) and InvoiceTable.costCalendarId.isNotNull() and (InvoiceTable.status neq InvoiceStatus.取消済) and (CalculationUnitTable.insuranceCombinationId inList combinations) and
                    (CostCalendarTable.yearMonth greaterEq "${YearMonth.from(from)}") and (CostCalendarTable.yearMonth lessEq "${YearMonth.from(to)}")
            }.withDistinct().map { row -> YearMonth.parse(row[CostCalendarTable.yearMonth]).let { Target(InvoiceTable.read(row), row[InvoiceTable.patientId], ReceiptScope.入院, it.atDay(1), it.atEndOfMonth(), row[CalculationUnitTable.insuranceCombinationId]) } }
}

class PatientClaimQuery : Query {
    @GraphQLDescription("UC-086 手順 5：自賠責の明細書から作った請求（文書料、UC-085 の差額）の領収書")
    fun accidentInvoiceReceipt(paymentId: Long): AccidentInvoiceReceipt = StatementFees.receipt(paymentId)
}
