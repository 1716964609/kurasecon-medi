package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Csv
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.javatime.JavaLocalDateColumnType
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

enum class CollectionState { 未収, 過入, 全額領収 }

enum class CollectionScope { 外来, 入院 }

@GraphQLDescription("入院の、請求と領収の一覧の 1 行")
data class InpatientCollection(
    val invoice: InvoiceView, val calendar: CostCalendar, val patient: Patient,
    @GraphQLDescription("0 円の請求は、全額領収とする（BR-194）") val state: CollectionState,
)

@GraphQLDescription("入院の領収書")
data class InpatientReceiptDocument(
    @GraphQLDescription("請求の内訳。発行日は、領収書を印刷した日") val invoice: InpatientInvoiceDocument,
    @GraphQLDescription("この領収で受け取った額") val receivedAmount: BigDecimal, val paidAt: OffsetDateTime, @GraphQLDescription("0 円の領収では空") val methodName: String?,
    @GraphQLDescription("この請求の、領収の合計") val paidAmount: BigDecimal, val balance: BigDecimal, val balanceKind: BalanceKind,
)

object InpatientPayments {
    fun list(month: YearMonth, states: List<CollectionState>?): List<InpatientCollection> {
        val calendars = CostCalendarTable.list { CostCalendarTable.yearMonth eq month.toString() }.associateBy { it.id }
        val views = Invoices.view(InvoiceTable.list { (InvoiceTable.costCalendarId inList calendars.keys) and (InvoiceTable.status neq InvoiceStatus.取消済) })
        val patients = PatientTable.listByIds(views.map { it.invoice.patientId })
        return views.map { InpatientCollection(it, calendars.getValue(it.invoice.costCalendarId!!), patients.getValue(it.invoice.patientId), stateOf(it)) }
            .filter { states == null || it.state in states }.sortedWith(compareBy({ it.patient.patientNumber }, { it.calendar.id }))
    }

    fun stateOf(view: InvoiceView) = when (view.balanceKind) {
        BalanceKind.未収 -> CollectionState.未収
        BalanceKind.過入 -> CollectionState.過入
        BalanceKind.なし -> CollectionState.全額領収
    }

    /** A2。過入金が一つでもあれば、始めない（BR-194） */
    fun startBatch(invoiceIds: List<Long>, paymentMethodId: Long?, paidAt: OffsetDateTime?): InvoiceBatch {
        val invoices = InvoiceTable.getAll(invoiceIds.distinct())
        if (invoices.any { it.costCalendarId == null }) reject("入院の請求ではありません")
        val views = Invoices.view(invoices)
        val overpaid = views.filter { it.balanceKind == BalanceKind.過入 }
        if (overpaid.isNotEmpty()) {
            val numbers = PatientTable.listByIds(overpaid.map { it.invoice.patientId }).values.map { it.patientNumber }.sorted()
            reject("過入金を含む請求は、一括では登録できません：患者番号 ${numbers.joinToString("、")}", "BR-194")
        }
        val at = paidAt ?: AppClock.now()
        if (at > AppClock.now()) reject("領収日時が、いまより後です")
        val method = paymentMethodId ?: paymentMethodMaster.list(at.toJstDate(), false).firstOrNull { it.isDefaultInpatient }?.id
        if (method == null && views.any { it.balance.signum() > 0 }) reject("支払方法を選んでください")
        method?.let { paymentMethodMaster.requireUsable(it, at.toJstDate()) }
        return InvoiceBatches.start(InvoiceBatchKind.領収, invoices.map { it.costCalendarId!! }, method, at)
    }

    /** 手順 5・6。領収 1 件ごとに出す */
    fun receipt(paymentId: Long): InpatientReceiptDocument {
        val payment = PaymentTable.get(paymentId)
        val invoice = InvoiceTable.get(payment.invoiceId)
        if (invoice.costCalendarId == null) reject("入院の請求ではありません")
        if (payment.amount.signum() < 0) reject("マイナスの領収書は印刷できません。手書きで作成してください", "BR-196")
        if (PaymentTable.exists { PaymentTable.canceledPaymentId eq paymentId }) reject("取り消した領収の領収書は印刷できません")
        if (invoice.status != InvoiceStatus.確定済) reject("領収した後に、費用が変わっています。領収を削除し、請求を作り直してください")
        val view = InpatientInvoices.view(listOf(invoice))
        val method = payment.paymentMethodId?.let { PaymentMethodTable.get(it).name }
        return with(view.single().invoice) { InpatientReceiptDocument(InpatientInvoices.documentsOf(view).single(), payment.amount, payment.paidAt, method, paidAmount, balance, balanceKind) }
    }

    /** Invoices.view と同じ式で、未収と過入金の請求だけを探す */
    private const val UNBALANCED = """
        SELECT i.id FROM invoice i
        WHERE i.status IN ('確定済', '請求後変更') AND NOT i.excluded_from_collection AND i.issued_on BETWEEN ? AND ?
          AND COALESCE(i.overridden_amount, i.insurance_amount) + COALESCE(i.overridden_meal_amount, i.meal_amount) + i.private_amount - i.discount_amount
            + COALESCE((SELECT SUM(s.amount + s.tax_amount) FROM partial_uninsured_charge s WHERE s.invoice_id = i.id), 0)
            <> COALESCE((SELECT SUM(p.amount) FROM payment p WHERE p.invoice_id = i.id), 0)
          AND """

    fun exportBalances(scope: CollectionScope, from: LocalDate, to: LocalDate): String {
        if (to < from || to >= from.plusYears(1)) reject("期間は 1 年までにしてください")
        // 自賠責の明細書から作った請求は、明細書の入外で分ける（UC-085）
        val owner = "(${if (scope == CollectionScope.外来) "i.session_accounting_id" else "i.cost_calendar_id"} IS NOT NULL OR EXISTS (SELECT 1 FROM accident_statement a WHERE a.id = i.accident_statement_id AND a.scope = '${scope.name}'))"
        val ids = TransactionManager.current().exec("$UNBALANCED $owner ORDER BY i.id", listOf(JavaLocalDateColumnType() to from, JavaLocalDateColumnType() to to)) { rs ->
            generateSequence { if (rs.next()) rs.getLong(1) else null }.toList()
        }.orEmpty()
        // 受け取りを任された請求への入金で、未収がなくなったものを除く（BR-349）
        val views = Invoices.view(InvoiceTable.getAll(ids)).filter { it.balance.signum() != 0 }
        val patients = PatientTable.listByIds(views.map { it.invoice.patientId })
        val calendars = CostCalendarTable.listByIds(views.mapNotNull { it.invoice.costCalendarId })
        val accountings = SessionAccountingTable.listByIds(views.mapNotNull { it.invoice.sessionAccountingId })
        val sessions = SessionTable.listByIds(accountings.values.map { it.sessionId })
        val statements = AccidentStatementTable.listByIds(views.mapNotNull { it.invoice.accidentStatementId })
        val rows = views.map { view ->
            val patient = patients.getValue(view.invoice.patientId)
            val target = view.invoice.accidentStatementId?.let { statements.getValue(it).run { "$periodStart～$periodEnd" } } ?: view.invoice.costCalendarId?.let { calendars.getValue(it).yearMonth } ?: sessions.getValue(accountings.getValue(view.invoice.sessionAccountingId!!).sessionId).scheduledAt.toJstDate()
            listOf(view.balanceKind, patient.patientNumber, patient.name, target, view.invoice.issuedOn, plain(view.amount), plain(view.paidAmount), plain(view.balance.abs()))
        }.sortedWith(compareBy({ it[0] as BalanceKind }, { it[1] as String }))
        return Csv.format(listOf(listOf("区分", "患者番号", "氏名", if (scope == CollectionScope.外来) "受診日" else "診療月", "請求日", "請求額", "領収額", "差額")) + rows)
    }

    private fun plain(amount: BigDecimal) = amount.stripTrailingZeros().toPlainString()
}

class InpatientPaymentQuery : Query {
    @GraphQLDescription("UC-067 手順 1・2：診療月の、入院の請求と領収の一覧。states で絞り込める")
    fun inpatientCollections(yearMonth: String, states: List<CollectionState>? = null): List<InpatientCollection> = InpatientPayments.list(parseYearMonth(yearMonth), states)

    @GraphQLDescription("UC-067 手順 3：一つの請求の、請求と領収の画面")
    fun invoicePayments(invoiceId: Long): PaymentScreen = Payments.screenOf(InvoiceTable.get(invoiceId))

    @GraphQLDescription("UC-067 手順 5・6：入院の領収書の内容")
    fun inpatientReceipt(paymentId: Long): InpatientReceiptDocument = InpatientPayments.receipt(paymentId)

    @GraphQLDescription("UC-067 A1：未収と過入金の一覧（CSV）。請求日の期間で選ぶ。1 年まで。回収対象外の請求は含まない。自賠責の明細書から作った請求では、受診日か診療月の列が、明細書の期間になる")
    fun exportInvoiceBalances(scope: CollectionScope, from: LocalDate, to: LocalDate): String = InpatientPayments.exportBalances(scope, from, to)
}

class InpatientPaymentMutation(private val payments: Payments) : Mutation {
    @GraphQLDescription("UC-067 A2：選んだ請求の、残りの全額を領収する。支払方法を省けば、入院の初期値。進み具合は invoiceBatch で見る")
    fun startInpatientPaymentBatch(invoiceIds: List<Long>, paymentMethodId: Long? = null, paidAt: OffsetDateTime? = null): InvoiceBatchView = InvoiceBatches.view(InpatientPayments.startBatch(invoiceIds, paymentMethodId, paidAt))

    @GraphQLDescription("UC-067 A3：これ以上回収も返金もしない印を付けるか、外す")
    fun setInvoiceExcludedFromCollection(invoiceId: Long, isExcluded: Boolean): PaymentScreen = payments.exclude(invoiceId, isExcluded)
}
