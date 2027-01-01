package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.afterCommit
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.math.BigDecimal
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.neq

data class PaymentInput(
    @GraphQLDescription("受け取った額。未収のまま登録するときは 0") val amount: BigDecimal,
    @GraphQLDescription("支払方法。0 円の領収では空") val paymentMethodId: Long? = null,
    @GraphQLDescription("領収日時。省けば今") val paidAt: OffsetDateTime? = null,
)

data class PaymentView(
    val payment: Payment,
    @GraphQLDescription("0 円の領収と、自動精算機の領収では空") val methodName: String?,
    @GraphQLDescription("自動精算機の領収では空") val receiverName: String?,
    @GraphQLDescription("後で取り消したか") val isCanceled: Boolean,
)

@GraphQLDescription("受け取った額を、保険診療の分から充てた結果（BR-168）。入院の保険診療の分には、食事の標準負担額を含む")
data class PaymentAllocation(val insurancePaid: BigDecimal, val insuranceUnpaid: BigDecimal, val privatePaid: BigDecimal, val privateUnpaid: BigDecimal)

@GraphQLDescription("請求と領収の画面")
data class PaymentScreen(
    val patient: Patient,
    val invoice: InvoiceView,
    @GraphQLDescription("保険診療の負担額。書き換えていれば、その額") val insuranceAmount: BigDecimal,
    @GraphQLDescription("食事と生活療養の標準負担額。外来では 0") val mealAmount: BigDecimal,
    @GraphQLDescription("保険外の費用") val privateAmount: BigDecimal,
    val allocation: PaymentAllocation,
    @GraphQLDescription("古い順。取消はマイナスの領収になる") val payments: List<PaymentView>,
    @GraphQLDescription("ほかの請求の、未収の合計") val pastUnpaid: BigDecimal,
    @GraphQLDescription("ほかの請求の、過入の合計") val pastOverpaid: BigDecimal,
    @GraphQLDescription("最初に選ばれる支払方法") val defaultPaymentMethodId: Long?,
)

class Payments(private val machine: PaymentMachine) {
    fun register(invoiceId: Long, input: PaymentInput): PaymentScreen {
        val invoice = lockInvoice(invoiceId)
        requireNotSettled(paymentsOf(invoiceId))
        check(input)
        PaymentTable.add(Payment(0, invoice.id, input.paymentMethodId, null, input.amount, input.paidAt ?: AppClock.now(), actor().staffId))
        withdrawIfSettled(invoice)
        return screenOf(invoice)
    }

    /** 窓口で全額を受け取ったら、精算機では支払えないようにする */
    private fun withdrawIfSettled(invoice: Invoice) {
        if (Invoices.view(listOf(invoice)).single().balance.signum() <= 0) machine.withdraw(invoice.id)
    }

    private fun check(input: PaymentInput) {
        val paidAt = input.paidAt ?: AppClock.now()
        validate {
            check(input.amount.signum() >= 0 && input.amount <= MAX && input.amount.stripTrailingZeros().scale() <= 0) { "領収の額は、0 円以上の整数にしてください" }
            check(input.amount.signum() == 0 || input.paymentMethodId != null) { "支払方法を選んでください" }
            check(input.amount.signum() != 0 || input.paymentMethodId == null) { "0 円の領収には、支払方法を付けられません" }
            check(paidAt <= AppClock.now()) { "領収日時が、いまより後です" }
        }
        input.paymentMethodId?.let { paymentMethodMaster.requireUsable(it, paidAt.toJstDate()) }
    }

    /** A4：税込の割引額。領収の前だけに変えられる */
    fun discount(invoiceId: Long, amount: BigDecimal): PaymentScreen {
        val invoice = lockInvoice(invoiceId)
        if (paymentsOf(invoiceId).isNotEmpty()) reject("割引は、領収の前に入力してください。領収を削除すると直せます")
        if (amount.signum() < 0 || amount.stripTrailingZeros().scale() > 0) reject("割引の額は、0 円以上の整数にしてください")
        if (amount > invoice.privateAmount) reject("割引できるのは、保険外の費用（${invoice.privateAmount.stripTrailingZeros().toPlainString()} 円）までです")
        return screenOf(InvoiceTable.save(invoice.copy(discountAmount = amount)))
    }

    /** A5：マイナスの領収を 1 件登録する */
    fun cancel(paymentId: Long): PaymentScreen = change(paymentId) { payment ->
        if (payment.amount.signum() <= 0) reject("0 円の領収は、取り消さずに削除してください")
        PaymentTable.add(payment.copy(id = 0, amount = payment.amount.negate(), paidAt = AppClock.now(), receivedBy = actor().staffId, canceledPaymentId = payment.id))
    }

    /** A6：間違えた領収を直す */
    fun update(paymentId: Long, input: PaymentInput): PaymentScreen = change(paymentId) { payment ->
        if (payment.receivedBy == null) reject("自動精算機の領収は直せません。取り消してください")
        if (InvoiceTable.get(payment.invoiceId).costCalendarId != null && input.paymentMethodId != payment.paymentMethodId) reject("入院の領収の支払方法は変えられません。領収を削除してから、登録し直してください", "BR-195")
        check(input)
        PaymentTable.overwrite(payment.copy(amount = input.amount, paymentMethodId = input.paymentMethodId, paidAt = input.paidAt ?: payment.paidAt))
        withdrawIfSettled(InvoiceTable.get(payment.invoiceId))
    }

    /** A6：削除すると元に戻せず、履歴も残らない。取り消した領収を消すと、取消のマイナスの領収も消す */
    fun remove(paymentId: Long): PaymentScreen {
        val payment = PaymentTable.get(paymentId)
        val invoice = InvoiceTable.lock(payment.invoiceId)
        val all = paymentsOf(invoice.id)
        requireNotSettled(all)
        val originalId = payment.canceledPaymentId ?: paymentId
        all.filter { it.canceledPaymentId == originalId }.forEach { PaymentTable.remove(it.id) }
        PaymentTable.remove(originalId)
        return screenOf(invoice)
    }

    private fun change(paymentId: Long, action: (Payment) -> Unit): PaymentScreen {
        val invoice = InvoiceTable.lock(PaymentTable.get(paymentId).invoiceId)
        val payment = PaymentTable.lock(paymentId)
        val all = paymentsOf(invoice.id)
        requireNotSettled(all)
        if (payment.canceledPaymentId != null || all.any { it.canceledPaymentId == paymentId }) reject("取り消した領収は、変えられません。間違えて登録したときは、削除してください")
        action(payment)
        return screenOf(invoice)
    }

    /** UC-067 A3：以後の回収と返金をしない印。未収と過入金の一覧に出さない */
    fun exclude(invoiceId: Long, isExcluded: Boolean): PaymentScreen {
        val invoice = InvoiceTable.lock(invoiceId)
        if (invoice.status == InvoiceStatus.取消済) reject("取り消した請求です")
        return screenOf(InvoiceTable.save(invoice.copy(excludedFromCollection = isExcluded)))
    }

    private fun requireNotSettled(payments: List<Payment>) {
        if (BatchSettlements.isSettled(payments)) reject("一括精算した領収は変えられません。一括精算を取り消してください", "BR-172")
    }

    /** A2：患者と、残りの金額を自動精算機に送る */
    fun sendToMachine(invoiceId: Long): PaymentScreen {
        val invoice = lockInvoice(invoiceId)
        requireNotSettled(paymentsOf(invoiceId))
        val view = Invoices.view(listOf(invoice)).single()
        if (view.balance.signum() <= 0) reject("支払う額がありません")
        val patient = PatientTable.get(invoice.patientId)
        if (!machine.send(PaymentMachineRequest(invoiceId, patient.patientNumber, patient.name, view.balance))) reject("自動精算機から応答がありません。窓口で受け取ってください")
        return screenOf(invoice)
    }

    fun receiveFromMachine(invoiceId: Long): PaymentScreen {
        val invoice = InvoiceTable.lock(invoiceId)
        if (invoice.status == InvoiceStatus.取消済) reject("この請求は取り消されています。精算機で受け取った額を、患者に返してください")
        when (val result = machine.resultOf(invoiceId)) {
            is PaymentMachineResult.Paid -> {
                // 支払方法も登録者もない領収になる
                PaymentTable.add(Payment(0, invoiceId, null, null, result.amount, result.paidAt, null))
                afterCommit { machine.acknowledge(invoiceId) }
            }
            PaymentMachineResult.Waiting -> reject("患者がまだ支払っていません")
            PaymentMachineResult.NotRequested -> reject("この請求は、自動精算機に送っていません")
        }
        return screenOf(invoice)
    }

    companion object {
        private val MAX = BigDecimal(99999999)

        /** 領収は、請求ごとに順番に行う */
        private fun lockInvoice(invoiceId: Long): Invoice {
            val invoice = InvoiceTable.lock(invoiceId)
            when (invoice.status) {
                InvoiceStatus.確定済 -> Unit
                InvoiceStatus.請求後変更 -> reject(if (invoice.costCalendarId == null) "会計が変わっています。もう一度確定してから領収してください" else "費用が変わっています。請求を取り消して作り直してから領収してください")
                else -> reject("確定した請求だけを領収できます")
            }
            if (invoice.excludedFromCollection) reject("回収対象外の請求です。印を外してから領収してください")
            return invoice
        }

        /** UC-067 A2：残りの全額を領収する。0 円の請求には、0 円の領収を付ける（BR-194） */
        fun payInFull(machine: PaymentMachine, calendarId: Long, methodId: Long?, paidAt: OffsetDateTime, staffId: Long) {
            val invoice = lockInvoice(Invoices.ofCalendar(calendarId)?.id ?: reject("請求が取り消されています"))
            val view = Invoices.view(listOf(invoice)).single()
            if (view.balance.signum() < 0) reject("過入金があるので、一括では登録できません", "BR-194")
            if (view.balance.signum() == 0 && PaymentTable.exists { PaymentTable.invoiceId eq invoice.id }) reject("すでに全額を領収しています")
            machine.withdraw(invoice.id)
            PaymentTable.add(Payment(0, invoice.id, methodId.takeIf { view.balance.signum() > 0 }, null, view.balance, paidAt, staffId))
        }

        fun paymentsOf(invoiceId: Long): List<Payment> = PaymentTable.list { PaymentTable.invoiceId eq invoiceId }.sortedBy { it.id }

        fun screenOf(invoice: Invoice): PaymentScreen {
            val views = Invoices.view(InvoiceTable.list { (InvoiceTable.patientId eq invoice.patientId) and (InvoiceTable.status neq InvoiceStatus.取消済) })
            val view = views.first { it.invoice.id == invoice.id }
            val others = views.filter { it.invoice.id != invoice.id && !it.invoice.excludedFromCollection }.map { it.balance }
            val payments = paymentsOf(invoice.id)
            val methods = PaymentMethodTable.listByIds(payments.mapNotNull { it.paymentMethodId })
            val receivers = StaffTable.listByIds(payments.mapNotNull { it.receivedBy })
            val canceled = payments.mapNotNull { it.canceledPaymentId }.toSet()
            val insured = invoice.overriddenAmount ?: invoice.insuranceAmount
            val meal = invoice.overriddenMealAmount ?: invoice.mealAmount
            return PaymentScreen(
                PatientTable.get(invoice.patientId), view, insured, meal, invoice.privateAmount, allocationOf(insured + meal, view),
                payments.map { PaymentView(it, it.paymentMethodId?.let(methods::getValue)?.name, it.receivedBy?.let(receivers::getValue)?.name, it.id in canceled) },
                others.filter { it.signum() > 0 }.fold(BigDecimal.ZERO, BigDecimal::add), others.filter { it.signum() < 0 }.fold(BigDecimal.ZERO, BigDecimal::add).negate(),
                paymentMethodMaster.list(AppClock.today(), false).firstOrNull { if (invoice.costCalendarId == null) it.isDefaultOutpatient else it.isDefaultInpatient }?.id,
            )
        }

        private fun allocationOf(insured: BigDecimal, view: InvoiceView): PaymentAllocation {
            val private = view.amount - insured
            val insurancePaid = view.paidAmount.min(insured).max(BigDecimal.ZERO)
            val privatePaid = (view.paidAmount - insurancePaid).min(private).max(BigDecimal.ZERO)
            // 受け取りを任された請求への入金は、領収ではないが、未収を減らす（BR-349）
            val insuredCredit = view.insurerPaidAmount.min(insured - insurancePaid)
            return PaymentAllocation(insurancePaid, insured - insurancePaid - insuredCredit, privatePaid, private - privatePaid - (view.insurerPaidAmount - insuredCredit))
        }
    }
}

@GraphQLDescription("自動精算機に送って、まだ領収を登録していない請求")
data class PendingMachinePayment(
    val patient: Patient, val invoice: InvoiceView,
    @GraphQLDescription("精算機に送った額") val sentAmount: BigDecimal, val sentAt: OffsetDateTime,
    @GraphQLDescription("患者が支払った額。空なら、支払いを待っている。値があれば、receivePaymentMachineResult で領収にする") val paidAmount: BigDecimal?,
    val paidAt: OffsetDateTime?,
)

class PaymentQuery(private val machine: PaymentMachine) : Query {
    @GraphQLDescription("UC-061 A2：自動精算機に送って、まだ領収を登録していない請求。送った順")
    fun pendingMachinePayments(): List<PendingMachinePayment> {
        val pending = machine.pending().sortedWith(compareBy({ it.sentAt }, { it.request.invoiceId }))
        val invoices = Invoices.view(InvoiceTable.listByIds(pending.map { it.request.invoiceId }).values.toList()).associateBy { it.invoice.id }
        val patients = PatientTable.listByIds(invoices.values.map { it.invoice.patientId }.toSet())
        return pending.mapNotNull { sent -> invoices[sent.request.invoiceId]?.let { PendingMachinePayment(patients.getValue(it.invoice.patientId), it, sent.request.amount, sent.sentAt, sent.paid?.amount, sent.paid?.paidAt) } }
    }

    @GraphQLDescription("UC-061 手順 1・2：受診の、請求と領収の画面。確定していなければ空")
    fun sessionPayments(sessionId: Long): PaymentScreen? {
        SessionTable.get(sessionId)
        return OutpatientAccountings.ofSession(sessionId)?.let { Invoices.ofAccounting(it.id) }?.let(Payments::screenOf)
    }
}

class PaymentMutation(private val payments: Payments) : Mutation {
    @GraphQLDescription("UC-061 手順 3・4、A3、UC-067 手順 3・4：領収を登録し、未収または過入金を求める")
    fun registerPayment(invoiceId: Long, input: PaymentInput): PaymentScreen = payments.register(invoiceId, input)

    @GraphQLDescription("UC-061 A4：領収の前に、税込の割引額を入力する")
    fun setInvoiceDiscount(invoiceId: Long, amount: BigDecimal): PaymentScreen = payments.discount(invoiceId, amount)

    @GraphQLDescription("UC-061 A5：領収を取り消す。マイナスの領収を 1 件登録する")
    fun cancelPayment(paymentId: Long): PaymentScreen = payments.cancel(paymentId)

    @GraphQLDescription("UC-061 A6：間違えて登録した領収を直す")
    fun updatePayment(paymentId: Long, input: PaymentInput): PaymentScreen = payments.update(paymentId, input)

    @GraphQLDescription("UC-061 A6：間違えて登録した領収を削除する。元に戻せない")
    fun deletePayment(paymentId: Long): PaymentScreen = payments.remove(paymentId)

    @GraphQLDescription("UC-061 A2：患者と金額を自動精算機に送る")
    fun sendToPaymentMachine(invoiceId: Long): PaymentScreen = payments.sendToMachine(invoiceId)

    @GraphQLDescription("UC-061 A2：自動精算機の支払結果を受け取り、領収を登録する")
    fun receivePaymentMachineResult(invoiceId: Long): PaymentScreen = payments.receiveFromMachine(invoiceId)
}
