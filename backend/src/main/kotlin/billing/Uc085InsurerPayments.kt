package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.AutoInsurer
import com.sunlightjetrans.kurasecon.medi.karte.AutoInsurerTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidentInsurerTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq

data class InsurerPaymentAllocationInput(val statementId: Long, @GraphQLDescription("この明細書に割り当てる額") val amount: BigDecimal)

data class InsurerPaymentInput(
    val autoInsurerId: Long, val paidOn: LocalDate, @GraphQLDescription("振込の額") val amount: BigDecimal, @GraphQLDescription("振込の名義") val transferName: String? = null,
    @GraphQLDescription("明細書ごとの割り当て。合計を、振込の額と同じにする（UC-085 A1）") val allocations: List<InsurerPaymentAllocationInput>,
)

data class InsurerPaymentAllocationView(val statement: AccidentStatement, val patient: Patient, val amount: BigDecimal)

data class InsurerPaymentView(
    @GraphQLDescription("取消のときは、マイナスの額になる") val payment: InsurerPayment, val insurer: AutoInsurer, val staffName: String,
    @GraphQLDescription("後で取り消したか") val isCanceled: Boolean, val allocations: List<InsurerPaymentAllocationView>,
)

@GraphQLDescription("明細書に割り当てた 1 回の入金")
data class StatementPayment(val payment: InsurerPayment, @GraphQLDescription("この明細書の分") val amount: BigDecimal, @GraphQLDescription("後で取り消したか") val isCanceled: Boolean)

@GraphQLDescription("入金の遅れ（UC-085 A3）。予定日を過ぎると黄、2 か月を過ぎると赤")
enum class StatementDelay { 黄, 赤 }

@GraphQLDescription("明細書の入金と差額（UC-085 手順 2）")
data class StatementCollection(
    @GraphQLDescription("入金の合計。取消を引いた額") val paidAmount: BigDecimal,
    @GraphQLDescription("まだ入っていない額。「応じる」「患者に請求する」を選んだら 0 円（BR-341）") val remainingAmount: BigDecimal,
    @GraphQLDescription("過入。請求額より多く入った額（BR-345）") val overpaidAmount: BigDecimal,
    @GraphQLDescription("入金予定日の翌日を 1 日目とする、遅れた日数。遅れていなければ 0（BR-343）") val lateDays: Int, val delay: StatementDelay?,
    @GraphQLDescription("差額か過入の扱いと理由を、まだ選んでいないか") val needsHandling: Boolean,
    @GraphQLDescription("登録した順") val payments: List<StatementPayment>,
)

object StatementCollections {
    /** 残りを 0 円として閉じる扱い（BR-341） */
    val CLOSING = listOf(AccidentStatementShortfallHandling.応じる, AccidentStatementShortfallHandling.患者に請求する)
    val SHORTFALL = CLOSING + AccidentStatementShortfallHandling.再請求する
    private const val RED_AFTER_MONTHS = 2L

    /** 明細書の番号ごとの入金。患者に渡すものは含まない */
    fun of(statements: Collection<AccidentStatement>): Map<Long, StatementCollection> {
        val claimed = statements.filter { it.trafficAccidentInsurerId != null }
        if (claimed.isEmpty()) return emptyMap()
        val allocations = InsurerPaymentAllocationTable.list { InsurerPaymentAllocationTable.accidentStatementId inList claimed.map { it.id } }
        val payments = InsurerPaymentTable.listByIds(allocations.map { it.insurerPaymentId }.toSet())
        val canceled = payments.values.mapNotNull { it.canceledPaymentId }.toSet()
        val byStatement = allocations.sortedBy { it.id }.groupBy { it.accidentStatementId }
        val today = AppClock.today()
        return claimed.associate { statement ->
            val own = byStatement[statement.id].orEmpty()
            val paid = own.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }
            val difference = statement.billedAmount - paid
            val remaining = if (statement.shortfallHandling in CLOSING) BigDecimal.ZERO else difference.max(BigDecimal.ZERO)
            val overpaid = difference.negate().max(BigDecimal.ZERO)
            val due = statement.dueOn.takeIf { remaining.signum() > 0 && statement.sentOn != null }
            val lateDays = due?.let { ChronoUnit.DAYS.between(it, today).toInt().coerceAtLeast(0) } ?: 0
            val delay = if (lateDays == 0) null else if (today > due!!.plusMonths(RED_AFTER_MONTHS)) StatementDelay.赤 else StatementDelay.黄
            val needsHandling = (paid.signum() > 0 && remaining.signum() > 0 && statement.shortfallHandling == null) || (overpaid.signum() > 0 && statement.shortfallHandling.let { it == null || it in SHORTFALL })
            statement.id to StatementCollection(paid, remaining, overpaid, lateDays, delay, needsHandling, own.map { StatementPayment(payments.getValue(it.insurerPaymentId), it.amount, it.insurerPaymentId in canceled) })
        }
    }

    fun of(statement: AccidentStatement): StatementCollection = of(listOf(statement))[statement.id] ?: reject("患者に渡した明細書には、保険会社からの入金を登録できません", "BR-344")

    /** 入金の合計から、状態を決める */
    fun statusOf(statement: AccidentStatement): AccidentStatementStatus {
        val paid = of(statement).paidAmount
        return if (paid.signum() == 0) AccidentStatementStatus.送付済 else if (paid < statement.billedAmount) AccidentStatementStatus.一部入金 else AccidentStatementStatus.入金済
    }
}

/** 保険会社からの入金。患者の領収（PAYMENT）とは分ける（BR-344） */
object InsurerPayments {
    private const val MAX = 999_999_999

    fun register(input: InsurerPaymentInput): InsurerPaymentView {
        AutoInsurerTable.get(input.autoInsurerId)
        fun isYen(amount: BigDecimal) = amount.signum() > 0 && amount <= BigDecimal(MAX) && amount.stripTrailingZeros().scale() <= 0
        validate {
            check(isYen(input.amount)) { "入金の額は、1 円以上の整数にしてください" }
            check(input.paidOn <= AppClock.today()) { "入金日が未来です" }
            check((input.transferName?.length ?: 0) <= 200) { "振込の名義は 200 文字までにしてください" }
            check(input.allocations.isNotEmpty()) { "対応する明細書を選んでください" }
            check(input.allocations.distinctBy { it.statementId }.size == input.allocations.size) { "同じ明細書が二つあります" }
            check(input.allocations.all { isYen(it.amount) }) { "明細書ごとの額は、1 円以上の整数にしてください" }
        }
        val total = input.allocations.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }
        if (total.compareTo(input.amount) != 0) reject("割り当てた額の合計（${yen(total)} 円）が、振込の額（${yen(input.amount)} 円）と違います")
        val statements = input.allocations.map { it.statementId }.sorted().map(AccidentStatementTable::lock)
        val insurers = TrafficAccidentInsurerTable.listByIds(statements.mapNotNull { it.trafficAccidentInsurerId }.toSet())
        for (statement in statements) {
            val period = "${statement.periodStart}～${statement.periodEnd} の明細書"
            if (statement.trafficAccidentInsurerId?.let(insurers::getValue)?.autoInsurerId != input.autoInsurerId) reject("${period}の送り先は、この保険会社ではありません")
            if (statement.status != AccidentStatementStatus.送付済 && statement.status != AccidentStatementStatus.一部入金) reject("「${statement.status}」の明細書には、入金を登録できません（$period）")
            if (statement.shortfallHandling in StatementCollections.CLOSING) reject("差額の扱いを「${statement.shortfallHandling}」に決めた明細書です。扱いを「再請求する」に変えてから登録してください（$period）", "BR-341")
        }
        val payment = InsurerPaymentTable.add(InsurerPayment(0, input.autoInsurerId, input.paidOn, input.amount, input.transferName?.trim()?.ifEmpty { null }, null, actor().staffId, AppClock.now()))
        InsurerPaymentAllocationTable.addAll(input.allocations.map { InsurerPaymentAllocation(0, payment.id, it.statementId, it.amount) })
        statements.forEach { AccidentStatementTable.save(it.copy(status = StatementCollections.statusOf(it))) }
        return view(listOf(payment)).single()
    }

    /** A4：マイナスの入金を 1 件登録し、明細書の状態を元に戻す */
    fun cancel(id: Long): InsurerPaymentView {
        val payment = InsurerPaymentTable.lock(id)
        if (payment.canceledPaymentId != null || InsurerPaymentTable.exists { InsurerPaymentTable.canceledPaymentId eq id }) reject("すでに取り消した入金です")
        val allocations = InsurerPaymentAllocationTable.list { InsurerPaymentAllocationTable.insurerPaymentId eq id }
        val statements = allocations.map { it.accidentStatementId }.sorted().map(AccidentStatementTable::lock)
        if (statements.any { it.shortfallHandling == AccidentStatementShortfallHandling.患者に請求する }) reject("差額を患者に請求した明細書があります。先に、差額の扱いを「再請求する」に変えてください", "BR-341")
        val canceled = InsurerPaymentTable.add(payment.copy(id = 0, amount = payment.amount.negate(), paidOn = AppClock.today(), canceledPaymentId = id, registeredBy = actor().staffId, registeredAt = AppClock.now()))
        InsurerPaymentAllocationTable.addAll(allocations.map { it.copy(id = 0, insurerPaymentId = canceled.id, amount = it.amount.negate()) })
        // 差額の扱いは、取り消した入金をもとに決めたものなので、選び直す
        statements.forEach { AccidentStatementTable.save(it.copy(status = StatementCollections.statusOf(it), shortfallHandling = null, shortfallReason = null)) }
        return view(listOf(canceled)).single()
    }

    /** 手順 5、BR-341、BR-345 */
    fun settle(statementId: Long, handling: AccidentStatementShortfallHandling, reason: String): AccidentStatement {
        val statement = AccidentStatementTable.lock(statementId)
        if (reason.isBlank() || reason.length > 1000) reject("理由を、1,000 文字までで書いてください", "BR-341")
        if (statement.sentOn == null || statement.status == AccidentStatementStatus.取消済) reject("保険会社に送った明細書だけ、差額の扱いを選べます")
        val collection = StatementCollections.of(statement)
        val shortfall = statement.billedAmount - collection.paidAmount
        if (shortfall.signum() == 0) reject("請求額と同じ額が入金されているので、差額はありません")
        if ((handling in StatementCollections.SHORTFALL) != (shortfall.signum() > 0)) {
            reject(if (shortfall.signum() > 0) "足りない差額には、「再請求する」「応じる」「患者に請求する」のどれかを選んでください" else "過入には、「次の請求に回す」か「保険会社に返す」を選んでください", if (shortfall.signum() > 0) "BR-341" else "BR-345")
        }
        if (handling == AccidentStatementShortfallHandling.患者に請求する && statement.shortfallHandling == handling) return AccidentStatementTable.save(statement.copy(shortfallReason = reason.trim()))
        if (handling == AccidentStatementShortfallHandling.患者に請求する && statement.purpose == AccidentStatementPurpose.委任による請求) reject("足りない分は、もとの会計の患者の未収として残っています。「再請求する」か「応じる」を選んでください", "BR-349")
        withdrawInvoice(statement)
        val invoice = if (handling != AccidentStatementShortfallHandling.患者に請求する) null else InvoiceTable.add(
            Invoice(0, patientIdOf(statement), null, null, AppClock.today(), 0, shortfall, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, status = InvoiceStatus.確定済, excludedFromCollection = false, accidentStatementId = statement.id),
        )
        return AccidentStatementTable.save(statement.copy(shortfallHandling = handling, shortfallReason = reason.trim(), shortfallInvoiceId = invoice?.id))
    }

    /** 扱いを選び直したら、患者への請求を取り消す */
    private fun withdrawInvoice(statement: AccidentStatement) {
        val invoice = InvoiceTable.lock(statement.shortfallInvoiceId ?: return)
        if (Invoices.view(listOf(invoice)).single().paidAmount.signum() != 0) reject("患者から領収した差額です。領収を取り消してから、扱いを選び直してください", "BR-341")
        InvoiceTable.save(invoice.copy(status = InvoiceStatus.取消済))
    }

    private fun patientIdOf(statement: AccidentStatement) = PatientTrafficAccidentTable.get(statement.patientTrafficAccidentId).patientId

    fun view(payments: List<InsurerPayment>): List<InsurerPaymentView> {
        if (payments.isEmpty()) return emptyList()
        val insurers = AutoInsurerTable.listByIds(payments.map { it.autoInsurerId }.toSet())
        val staff = StaffTable.listByIds(payments.map { it.registeredBy }.toSet())
        val canceled = InsurerPaymentTable.list { InsurerPaymentTable.canceledPaymentId inList payments.map { it.id } }.map { it.canceledPaymentId }.toSet()
        val allocations = InsurerPaymentAllocationTable.list { InsurerPaymentAllocationTable.insurerPaymentId inList payments.map { it.id } }.sortedBy { it.id }
        val statements = AccidentStatementTable.listByIds(allocations.map { it.accidentStatementId }.toSet())
        val accidents = PatientTrafficAccidentTable.listByIds(statements.values.map { it.patientTrafficAccidentId }.toSet())
        val patients = PatientTable.listByIds(accidents.values.map { it.patientId }.toSet())
        val rows = allocations.groupBy({ it.insurerPaymentId }) {
            val statement = statements.getValue(it.accidentStatementId)
            InsurerPaymentAllocationView(statement, patients.getValue(accidents.getValue(statement.patientTrafficAccidentId).patientId), it.amount)
        }
        return payments.map { InsurerPaymentView(it, insurers.getValue(it.autoInsurerId), staff.getValue(it.registeredBy).name, it.id in canceled, rows[it.id].orEmpty()) }
    }

    fun list(from: LocalDate, to: LocalDate, autoInsurerId: Long?): List<InsurerPaymentView> {
        if (to < from || to >= from.plusYears(1)) reject("期間は 1 年までにしてください")
        val payments = InsurerPaymentTable.list {
            val isInPeriod = (InsurerPaymentTable.paidOn greaterEq from) and (InsurerPaymentTable.paidOn lessEq to)
            if (autoInsurerId == null) isInPeriod else isInPeriod and (InsurerPaymentTable.autoInsurerId eq autoInsurerId)
        }
        return view(payments.sortedWith(compareByDescending<InsurerPayment> { it.paidOn }.thenByDescending { it.id }))
    }

    private fun yen(amount: BigDecimal) = "%,d".format(amount.toLong())
}

class InsurerPaymentQuery : Query {
    @GraphQLDescription("UC-085：保険会社からの入金の記録。入金日の期間（1 年まで）で選び、新しい順に返す。取消のマイナスの入金を含む")
    fun insurerPayments(from: LocalDate, to: LocalDate, autoInsurerId: Long? = null): List<InsurerPaymentView> = InsurerPayments.list(from, to, autoInsurerId)
}

class InsurerPaymentMutation : Mutation {
    @GraphQLDescription("UC-085 手順 3・4、A1：保険会社からの 1 回の振込を登録し、明細書ごとに割り当てる。明細書の状態は「入金済」か「一部入金」になる")
    fun registerInsurerPayment(input: InsurerPaymentInput): InsurerPaymentView = InsurerPayments.register(input)

    @GraphQLDescription("UC-085 A4：入金を取り消す。マイナスの入金を登録し、明細書の状態を戻す。差額の扱いは、選び直しになる")
    fun cancelInsurerPayment(id: Long): InsurerPaymentView = InsurerPayments.cancel(id)

    @GraphQLDescription("UC-085 手順 5：差額（再請求する、応じる、患者に請求する）と、過入（次の請求に回す、保険会社に返す）の扱いを、理由と一緒に決める。「患者に請求する」では、患者への請求を作る")
    fun settleStatementDifference(id: Long, handling: AccidentStatementShortfallHandling, reason: String): AccidentStatement = InsurerPayments.settle(id, handling, reason)
}
