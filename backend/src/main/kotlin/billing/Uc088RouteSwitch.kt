package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRoute
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccident
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentTable
import com.sunlightjetrans.kurasecon.medi.karte.PaymentRouteInput
import com.sunlightjetrans.kurasecon.medi.karte.PaymentRoutes
import com.sunlightjetrans.kurasecon.medi.karte.RouteSwitchCheck
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.period
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("支払方法の切り替えで計算し直す、外来の会計")
data class SwitchedAccounting(
    val accounting: SessionAccounting, val date: LocalDate, @GraphQLDescription("患者の領収の合計。まだ確定していなければ 0") val paidAmount: BigDecimal,
    @GraphQLDescription("一括精算したので、自動では変えない。一括精算を取り消してから、計算し直す（BR-172）") val isSettledInBatch: Boolean,
)

@GraphQLDescription("支払方法の切り替えで計算し直す、入院 1 か月分の費用")
data class SwitchedCalendar(
    @GraphQLDescription("ロックしていれば、自動では変えない") val calendar: CostCalendar, @GraphQLDescription("切り替える日から後の、事故の分がある日") val dates: List<LocalDate>, val paidAmount: BigDecimal,
)

@GraphQLDescription("支払方法の切り替えで、作り直すか取り消すことになる明細書")
data class SwitchedStatement(
    val statement: AccidentStatement, @GraphQLDescription("保険会社からの入金の合計") val paidAmount: BigDecimal,
    @GraphQLDescription("切り替える前の日までの分が残るので、新しい版を作れるか。false なら、cancelAccidentStatement で取り消す（A1）") val hasRest: Boolean,
)

@GraphQLDescription("支払方法を切り替える前に示す内容（UC-088 手順 2）")
data class RouteSwitchPreview(
    @GraphQLDescription("切り替える日の、今の支払方法") val current: AccidentPaymentRoute,
    val accountings: List<SwitchedAccounting>, val calendars: List<SwitchedCalendar>, val statements: List<SwitchedStatement>,
    @GraphQLDescription("切り替えられない理由。入力の誤りと、入金のある明細書（A2、BR-357）") val blockers: List<String>,
    val canSwitch: Boolean,
)

object RouteSwitches {
    /** 切り替える日から後の日を含む、[target] の明細書 */
    private fun statementsOf(target: AccidentPaymentRoute, from: LocalDate) = AccidentStatements.live(listOf(target.patientTrafficAccidentId)).filter { it.accidentPaymentRouteId == target.id && it.periodEnd >= from }

    val check = RouteSwitchCheck { target, from ->
        val statements = statementsOf(target, from)
        val collections = StatementCollections.of(statements)
        statements.mapNotNull { statement ->
            val period = "${statement.periodStart}～${statement.periodEnd} の明細書"
            when {
                collections[statement.id]?.paidAmount?.signum()?.let { it != 0 } == true -> "${period}に、もう入金があります。入金のない日を選ぶか、先に入金を取り消してください"
                statement.shortfallInvoiceId != null -> "${period}の差額を、患者に請求しています。先に、差額の扱いを変えてください"
                else -> null
            }
        }
    }

    fun preview(accident: PatientTrafficAccident, start: LocalDate, input: PaymentRouteInput): RouteSwitchPreview {
        val target = PaymentRoutes.requireSwitchable(accident.id, start)
        val wrong = try {
            PaymentRoutes.requireDifferent(target, PaymentRoutes.check(accident, input, start))
            emptyList()
        } catch (e: BusinessException) {
            e.reasons
        }
        val blockers = wrong + check.blockersOf(target, start)
        val statements = statementsOf(target, start)
        val collections = StatementCollections.of(statements)
        val combinations = InsuranceCombinationTable.list { InsuranceCombinationTable.patientTrafficAccidentId eq accident.id }.map { it.id }
        val units = CalculationUnitTable.list { CalculationUnitTable.insuranceCombinationId inList combinations }
        fun isIn(date: LocalDate) = date >= start && date in target.period
        return RouteSwitchPreview(
            target, accountingsOf(units, ::isIn), calendarsOf(units, ::isIn), statements.map { SwitchedStatement(it, collections[it.id]?.paidAmount ?: BigDecimal.ZERO, it.periodStart < start) }, blockers, blockers.isEmpty(),
        )
    }

    private fun accountingsOf(units: List<CalculationUnit>, isIn: (LocalDate) -> Boolean): List<SwitchedAccounting> {
        val all = SessionAccountingTable.listByIds(units.mapNotNull { it.sessionAccountingId }.toSet()).values
        val dates = SessionTable.listByIds(all.map { it.sessionId }.toSet()).mapValues { it.value.scheduledAt.toJstDate() }
        val own = all.filter { isIn(dates.getValue(it.sessionId)) }
        if (own.isEmpty()) return emptyList()
        val invoices = Invoices.view(InvoiceTable.list { InvoiceTable.sessionAccountingId inList own.map { it.id } }.filter { it.status != InvoiceStatus.取消済 }).associateBy { it.invoice.sessionAccountingId }
        val payments = if (invoices.isEmpty()) emptyMap() else PaymentTable.list { PaymentTable.invoiceId inList invoices.values.map { it.invoice.id } }.groupBy { it.invoiceId }
        return own.map { accounting ->
            val invoice = invoices[accounting.id]
            SwitchedAccounting(accounting, dates.getValue(accounting.sessionId), invoice?.paidAmount ?: BigDecimal.ZERO, invoice != null && BatchSettlements.isSettled(payments[invoice.invoice.id].orEmpty()))
        }.sortedWith(compareBy({ it.date }, { it.accounting.id }))
    }

    private fun calendarsOf(units: List<CalculationUnit>, isIn: (LocalDate) -> Boolean): List<SwitchedCalendar> {
        val inpatient = units.filter { it.costCalendarId != null }
        if (inpatient.isEmpty()) return emptyList()
        val counts = InpatientAccountings.countsOf(inpatient.map { it.id })
        val dates = inpatient.groupBy { it.costCalendarId!! }.mapValues { (_, own) -> own.flatMap { counts[it.id].orEmpty() }.filter { it.count > 0 }.map { it.serviceDate }.filter(isIn).distinct().sorted() }.filterValues { it.isNotEmpty() }
        if (dates.isEmpty()) return emptyList()
        val invoices = Invoices.view(InvoiceTable.list { InvoiceTable.costCalendarId inList dates.keys }.filter { it.status != InvoiceStatus.取消済 }).associateBy { it.invoice.costCalendarId }
        return CostCalendarTable.listByIds(dates.keys).values.sortedBy { it.yearMonth }.map { SwitchedCalendar(it, dates.getValue(it.id), invoices[it.id]?.paidAmount ?: BigDecimal.ZERO) }
    }
}

class RouteSwitchQuery : Query {
    @GraphQLDescription("UC-088 手順 2：支払方法を切り替えると計算し直す会計、領収、明細書と、切り替えられない理由。保存はしない")
    fun previewRouteSwitch(accidentId: Long, startDate: LocalDate, input: PaymentRouteInput): RouteSwitchPreview = RouteSwitches.preview(PatientTrafficAccidentTable.get(accidentId), startDate, input)
}

class StatementCancellationMutation : Mutation {
    @GraphQLDescription("UC-088 A1：支払方法を切り替えて、残る日がなくなったか、請求の目的が変わった明細書を取り消す。新しい版を作れるときは断る。文書料の請求も取り消す")
    fun cancelAccidentStatement(id: Long): AccidentStatement = AccidentStatements.cancel(id)
}
