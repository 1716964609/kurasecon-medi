package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.neq

enum class BalanceKind { なし, 未収, 過入 }

@GraphQLDescription("請求と、受け取った額との差")
data class InvoiceView(
    val invoice: Invoice,
    @GraphQLDescription("薬の特別の料金（UC-060）") val specialCharges: List<PartialUninsuredCharge>,
    @GraphQLDescription("患者に請求する額") val amount: BigDecimal,
    @GraphQLDescription("領収の合計") val paidAmount: BigDecimal,
    @GraphQLDescription("請求 - 領収。マイナスなら過入。受け取りを任された請求への入金があれば、その分も引く（BR-349）") val balance: BigDecimal,
    val balanceKind: BalanceKind,
    @GraphQLDescription("受け取りを任された請求に、保険会社から入金された額のうち、この請求の未収に充てた分（UC-086 A3）。患者の領収ではない") val insurerPaidAmount: BigDecimal,
)

data class AccountingConfirmation(
    val sessionAccounting: SessionAccountingView,
    @GraphQLDescription("前回の請求との差額。初めての確定では空（A4）") val difference: BigDecimal?,
)

@GraphQLDescription("会計の変更履歴の 1 件（BR-158）")
data class AccountingRevisionView(val revision: AccountingRevision, @GraphQLDescription("自動の取り込みでは空") val staffName: String?)

object Invoices {
    /** 取り消していない請求。外来会計に一つだけある */
    fun ofAccounting(accountingId: Long): Invoice? = InvoiceTable.list { (InvoiceTable.sessionAccountingId eq accountingId) and (InvoiceTable.status neq InvoiceStatus.取消済) }.singleOrNull()

    fun ofCalendar(calendarId: Long): Invoice? = InvoiceTable.list { (InvoiceTable.costCalendarId eq calendarId) and (InvoiceTable.status neq InvoiceStatus.取消済) }.singleOrNull()

    /** 保険診療、食事、保険外、特別の料金を足し、割引を引く */
    private fun amountOf(invoice: Invoice, specials: BigDecimal): BigDecimal = (invoice.overriddenAmount ?: invoice.insuranceAmount) + (invoice.overriddenMealAmount ?: invoice.mealAmount) + invoice.privateAmount + specials - invoice.discountAmount

    fun view(invoices: List<Invoice>): List<InvoiceView> {
        val views = withoutMandates(invoices)
        val credits = MandatedPayments.creditsOf(invoices.map { it.patientId }.toSet())
        return if (credits.isEmpty()) views else views.map { view ->
            val credit = credits[view.invoice.id] ?: return@map view
            val balance = view.balance - credit
            view.copy(balance = balance, balanceKind = kindOf(balance), insurerPaidAmount = credit)
        }
    }

    private fun kindOf(balance: BigDecimal) = if (balance.signum() > 0) BalanceKind.未収 else if (balance.signum() < 0) BalanceKind.過入 else BalanceKind.なし

    /** 受け取りを任された請求への入金（BR-349）を引く前 */
    fun withoutMandates(invoices: List<Invoice>): List<InvoiceView> {
        val payments = PaymentTable.list { PaymentTable.invoiceId inList invoices.map { it.id } }.groupBy { it.invoiceId }
        val specials = PartialUninsuredChargeTable.list { PartialUninsuredChargeTable.invoiceId inList invoices.map { it.id } }.sortedBy { it.id }.groupBy { it.invoiceId }
        return invoices.map { invoice ->
            val charges = specials[invoice.id].orEmpty()
            val amount = amountOf(invoice, charges.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount + it.taxAmount })
            val paid = payments[invoice.id].orEmpty().fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }
            val balance = amount - paid
            InvoiceView(invoice, charges, amount, paid, balance, kindOf(balance), BigDecimal.ZERO)
        }
    }

    /** 保険外の費用の合計。税込の単価を 1 円単位にしてから、数量を掛ける（BR-167） */
    fun privateAmountOf(units: List<UnitWithItems>, masters: ItemMasters): BigDecimal = Calculators.roundToYen(
        units.filter { it.unit.claimType != CalculationUnitClaimType.算定しない }
            .flatMap { target -> target.items.mapNotNull { item -> item.nonInsuredServiceId?.let { (item.unitPrice ?: Calculators.roundToYen(masters.services.getValue(it).priceWithTax)) * item.quantity * BigDecimal(target.unit.times) } } }
            .fold(BigDecimal.ZERO, BigDecimal::add),
    )

    /** A4：確定した後に、内容か請求額が変わったか、未処理のオーダーができたら、「要再確定」にする */
    fun markChanged(accountingId: Long, isEdited: Boolean) {
        val accounting = SessionAccountingTable.get(accountingId)
        if (accounting.status != SessionAccountingStatus.確定) return
        val invoice = ofAccounting(accountingId) ?: return
        val view = OutpatientAccountingViews.of(accounting)
        val isChanged = isEdited || !view.canConfirm || view.insuranceAmount.compareTo(invoice.insuranceAmount) != 0 || view.privateAmount.compareTo(invoice.privateAmount) != 0 ||
            InsurerCopayments.differs(invoice, view.charges.mapNotNull { it.accident }) || view.specialCharges.map { it.kind to it.total.toLong() } != view(listOf(invoice)).single().specialCharges.map { it.kind to (it.amount + it.taxAmount).toLong() }
        if (!isChanged) return
        SessionAccountingTable.overwrite(accounting.copy(status = SessionAccountingStatus.要再確定))
        InvoiceTable.overwrite(invoice.copy(status = InvoiceStatus.請求後変更))
    }

    /** BR-159：その日の、確定した会計で算定した項目を、算定履歴に入れ直す */
    fun rewriteHistory(session: Session) {
        val date = session.scheduledAt.toJstDate()
        CalculationHistoryTable.list { (CalculationHistoryTable.patientId eq session.patientId) and (CalculationHistoryTable.calculatedOn eq date) and (CalculationHistoryTable.scope eq CalculationHistoryScope.外来) }
            .forEach { CalculationHistoryTable.remove(it.id) }
        val sessions = SessionTable.list { (SessionTable.patientId eq session.patientId) and (SessionTable.scheduledAt greaterEq date.atJst()) and (SessionTable.scheduledAt less date.plusDays(1).atJst()) }
        val accountings = SessionAccountingTable.list { (SessionAccountingTable.sessionId inList sessions.map { it.id }) and (SessionAccountingTable.status neq SessionAccountingStatus.未確定) }
        val units = CalculationUnits.withItems(CalculationUnitTable.list { CalculationUnitTable.sessionAccountingId inList accountings.map { it.id } })
        val masters = ItemMasters.of(units.flatMap { it.items })
        val calculator = PointCalculator(masters, emptyMap())
        CalculationHistoryTable.addAll(
            units.flatMap { target ->
                // 包括されて 0 点になった項目は、算定していない
                target.items.filter { calculator.isCounted(target.unit, it) }.flatMap { item ->
                    item.medicalProcedureMasterId?.let { id -> List(PastCalculations.countOf(item.quantity, target.unit.times, masters.isStepped(item))) { CalculationHistory(0, session.patientId, id, date, CalculationHistoryScope.外来) } }.orEmpty()
                }
            },
        )
    }

    fun confirm(accountingId: Long, overriddenAmount: BigDecimal?, usesCalculatedAmount: Boolean): AccountingConfirmation {
        OutpatientAccountings.edit(accountingId, AccountingRevisionTrigger.自動取り込み) {}
        val accounting = SessionAccountingTable.lock(accountingId)
        val view = OutpatientAccountingViews.of(accounting)
        requireConfirmable(view)
        val old = ofAccounting(accountingId)
        checkOverride(old, overriddenAmount, usesCalculatedAmount)
        if (accounting.status == SessionAccountingStatus.確定 && isSame(old?.overriddenAmount, overriddenAmount)) reject("この会計は確定済みで、変わったところがありません")
        val session = view.session
        val oldAmount = old?.let { view(listOf(it)).single().amount }
        val base = old ?: Invoice(0, session.patientId, accountingId, null, AppClock.today(), 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, null, InvoiceStatus.確定済, false)
        val invoice = base.copy(totalPoints = view.totalPoints, insuranceAmount = view.insuranceAmount, privateAmount = view.privateAmount, overriddenAmount = overriddenAmount, status = InvoiceStatus.確定済)
        val saved = if (old == null) InvoiceTable.add(invoice) else InvoiceTable.save(invoice)
        InsurerCopayments.save(saved, view.charges.mapNotNull { it.accident })
        InvoiceSelfPayPrices.save(saved, view.charges.mapNotNull { it.selfPay })
        PartialUninsuredChargeTable.list { PartialUninsuredChargeTable.invoiceId eq saved.id }.forEach { PartialUninsuredChargeTable.remove(it.id) }
        PartialUninsuredChargeTable.addAll(view.specialCharges.map { PartialUninsuredCharge(0, saved.id, it.kind, it.rawAmount.setScale(2, RoundingMode.HALF_UP), it.amount, it.taxAmount) })
        val amount = view(listOf(saved)).single().amount
        if (saved.discountAmount > saved.privateAmount) reject("割引が、保険外の費用より大きくなります。領収を削除し、割引を直してから確定してください")
        SessionAccountingTable.overwrite(accounting.copy(status = SessionAccountingStatus.確定, confirmedAt = AppClock.now()))
        if (session.status != SessionStatus.会計済) SessionTable.overwrite(SessionTable.lock(session.id).copy(status = SessionStatus.会計済))
        rewriteHistory(session)
        AccountingSnapshot.of(OutpatientAccountings.unitsOf(accountingId)).let { AccountingRevisions.add(accountingId, AccountingRevisionTrigger.確定して請求, it, it) }
        return AccountingConfirmation(OutpatientAccountingViews.of(SessionAccountingTable.get(accountingId)), oldAmount?.let { amount - it })
    }

    private fun requireConfirmable(view: SessionAccountingView) {
        if (view.unimportedOrders.isNotEmpty()) reject("未取込のオーダーがあるので、確定できません。取り込むか、取り込まないかを選んでください", "BR-148")
        if (view.conflicts.isNotEmpty()) reject("変更されたオーダーがあるので、確定できません。取り込むか、確認済みにしてください", "BR-148")
        val red = view.problems.filter { it.severity == AccountingProblemReportSeverity.`赤（確定できない）` }
        if (red.isNotEmpty()) reject("赤の問題があるので、確定できません：${red.joinToString("、") { it.message }}", "BR-151")
    }

    fun requireWholeYen(amount: BigDecimal?) {
        if (amount != null && (amount.signum() < 0 || amount > BigDecimal(99999999) || amount.stripTrailingZeros().scale() > 0)) reject("負担額は、0 円以上 99,999,999 円以下の整数にしてください")
    }

    /** 書き換えた会計を確定し直すとき、前の書き換えを黙って残したり、消したりしない */
    private fun checkOverride(old: Invoice?, overriddenAmount: BigDecimal?, usesCalculatedAmount: Boolean) {
        if (overriddenAmount != null && usesCalculatedAmount) reject("負担額を書き換えるか、計算した額を使うかの、どちらかを選んでください")
        requireWholeYen(overriddenAmount)
        if (old?.overriddenAmount != null && overriddenAmount == null && !usesCalculatedAmount) {
            reject("前回は、負担額を ${old.overriddenAmount.stripTrailingZeros().toPlainString()} 円に書き換えています。もう一度書き換えるか、計算した額を使うかを選んでください")
        }
    }

    private fun isSame(a: BigDecimal?, b: BigDecimal?) = if (a == null || b == null) a == b else a.compareTo(b) == 0

    /** A5：請求を削除し、会計を「未確定」、受付を「会計待」に戻す */
    fun cancelConfirmation(accountingId: Long): SessionAccountingView {
        val accounting = SessionAccountingTable.lock(accountingId)
        val invoice = ofAccounting(accountingId) ?: reject("この会計には、請求がありません")
        InvoiceTable.lock(invoice.id)
        if (PaymentTable.exists { PaymentTable.invoiceId eq invoice.id }) reject("領収が残っています。先に領収を削除してください")
        InvoiceTable.overwrite(invoice.copy(status = InvoiceStatus.取消済))
        InvoiceSelfPayPrices.remove(invoice.id)
        val saved = SessionAccountingTable.save(accounting.copy(status = SessionAccountingStatus.未確定, confirmedAt = null))
        val session = SessionTable.save(SessionTable.lock(accounting.sessionId).copy(status = SessionStatus.会計待))
        rewriteHistory(session)
        return OutpatientAccountingViews.of(saved)
    }
}

class InvoiceQuery : Query {
    @GraphQLDescription("UC-059 BR-158：外来会計の変更履歴。新しい順")
    fun accountingRevisions(sessionAccountingId: Long): List<AccountingRevisionView> {
        SessionAccountingTable.get(sessionAccountingId)
        return AccountingRevisions.view(AccountingRevisionTable.list { AccountingRevisionTable.sessionAccountingId eq sessionAccountingId })
    }

    @GraphQLDescription("UC-059 BR-159：患者の算定履歴。確定した会計だけ。1 年まで")
    fun calculationHistories(patientId: Long, from: LocalDate, to: LocalDate): List<CalculationHistoryView> {
        PatientTable.get(patientId)
        if (to < from || to > from.plusYears(1)) reject("期間は 1 年までにしてください")
        val histories = CalculationHistoryTable.list { (CalculationHistoryTable.patientId eq patientId) and (CalculationHistoryTable.calculatedOn greaterEq from) and (CalculationHistoryTable.calculatedOn less to.plusDays(1)) and (CalculationHistoryTable.isDpcBundled eq false) }
        val procedures = MedicalProcedureMasterTable.listByIds(histories.map { it.medicalProcedureMasterId })
        return histories.sortedWith(compareByDescending<CalculationHistory> { it.calculatedOn }.thenBy { it.id }).map { CalculationHistoryView(it, procedures.getValue(it.medicalProcedureMasterId).name) }
    }
}

data class CalculationHistoryView(val history: CalculationHistory, val procedureName: String)

class AccountingConfirmationMutation : Mutation {
    @GraphQLDescription("UC-059：会計を確定して請求する。変更した後は、もう一度確定すると、前回との差額を返す（A4）。負担額を書き換えても、レセプトには影響しない（A1）")
    fun confirmSessionAccounting(
        sessionAccountingId: Long,
        @GraphQLDescription("システムが計算できない制度のときの、保険診療の負担額") overriddenAmount: BigDecimal? = null,
        @GraphQLDescription("前回の書き換えをやめ、計算した額を使う") usesCalculatedAmount: Boolean = false,
    ): AccountingConfirmation = Invoices.confirm(sessionAccountingId, overriddenAmount, usesCalculatedAmount)

    @GraphQLDescription("UC-059 A5：確定を取り消し、請求を削除する。先に領収を削除する（UC-061）")
    fun cancelAccountingConfirmation(sessionAccountingId: Long): SessionAccountingView = Invoices.cancelConfirmation(sessionAccountingId)
}
