package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.rehearse
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.DepartmentTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.neq

enum class InpatientBillingState {
    /** 月の途中で、まだ請求できない */
    未作成,
    退院請求の対象, 定期請求の対象, 作成済み, 作成後に変更あり
}

@GraphQLDescription("入院計算一覧の 1 行")
data class InpatientBilling(
    val calendar: CostCalendar, val hospitalization: Hospitalization, val patient: Patient, val state: InpatientBillingState,
    @GraphQLDescription("赤い問題の数。残っていれば請求できない") val redProblems: Int,
    val invoice: InvoiceView?,
)

data class InpatientInvoiceView(val invoice: InvoiceView, val calendar: CostCalendar, val patient: Patient, @GraphQLDescription("保険組合せごとの負担額") val burdens: List<MonthlyBurdenAmount>)

@GraphQLDescription("入院の請求書")
data class InpatientInvoiceDocument(
    val invoiceId: Long, val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String, val patientNumber: String, val patientName: String,
    val yearMonth: String, val from: LocalDate, val to: LocalDate,
    @GraphQLDescription("その月の最後の診療科（BR-186）") val departmentName: String?,
    @GraphQLDescription("印刷した日") val issuedOn: LocalDate,
    val sections: List<SectionPoints>, val totalPoints: Int, val charges: List<InpatientCharge>,
    val insuranceAmount: BigDecimal, @GraphQLDescription("食事と生活療養の標準負担額") val mealAmount: BigDecimal, val privateLines: List<PrivateLine>, val discountAmount: BigDecimal, val totalAmount: BigDecimal,
)

data class PrintedInvoices(val documents: List<InpatientInvoiceDocument>, @GraphQLDescription("0 円なので印刷しなかった請求（BR-191）") val skippedInvoiceIds: List<Long>)

data class MonthlyEstimate(val yearMonth: String, val points: Int, val charges: List<InpatientCharge>, val amount: BigDecimal, @GraphQLDescription("負担額を計算できない理由") val problems: List<String>)

@GraphQLDescription("退院日までの概算。注射、検査、リハビリなど、実施の記録から計上する費用は、まだ行っていない分を含まない")
data class InpatientEstimate(val through: LocalDate, val months: List<MonthlyEstimate>, val totalAmount: BigDecimal)

object InpatientInvoices {
    private const val MAX_ESTIMATE_DAYS = 100L

    private fun endOf(stay: Hospitalization, month: YearMonth): LocalDate =
        if (stay.status == HospitalizationStatus.退院済) minOf(stay.dischargedOn!!, month.atEndOfMonth()) else month.atEndOfMonth()

    /** 退院した月は退院請求、続けて入院している月は、月が終わってから定期請求にする */
    private fun stateOf(stay: Hospitalization, month: YearMonth, invoice: Invoice?): InpatientBillingState = when {
        invoice != null -> if (invoice.status == InvoiceStatus.請求後変更) InpatientBillingState.作成後に変更あり else InpatientBillingState.作成済み
        stay.status == HospitalizationStatus.退院済 && YearMonth.from(stay.dischargedOn) == month -> InpatientBillingState.退院請求の対象
        month < YearMonth.from(AppClock.today()) -> InpatientBillingState.定期請求の対象
        else -> InpatientBillingState.未作成
    }

    fun list(month: YearMonth, states: List<InpatientBillingState>?): List<InpatientBilling> {
        val calendars = CostCalendarTable.list { CostCalendarTable.yearMonth eq month.toString() }
        val stays = HospitalizationTable.listByIds(calendars.map { it.hospitalizationId })
        val patients = PatientTable.listByIds(stays.values.map { it.patientId })
        val invoices = InvoiceTable.list { (InvoiceTable.costCalendarId inList calendars.map { it.id }) and (InvoiceTable.status neq InvoiceStatus.取消済) }
        val views = Invoices.view(invoices).associateBy { it.invoice.costCalendarId }
        val red = AccountingProblemReportTable.list {
            (AccountingProblemReportTable.costCalendarId inList calendars.map { it.id }) and (AccountingProblemReportTable.severity eq AccountingProblemReportSeverity.`赤（確定できない）`)
        }.groupingBy { it.costCalendarId }.eachCount()
        return calendars.map { calendar ->
            val stay = stays.getValue(calendar.hospitalizationId)
            val view = views[calendar.id]
            InpatientBilling(calendar, stay, patients.getValue(stay.patientId), stateOf(stay, month, view?.invoice), red[calendar.id] ?: 0, view)
        }.filter { states == null || it.state in states }.sortedWith(compareBy({ it.patient.patientNumber }, { it.calendar.id }))
    }

    /** 事前条件と、金額が決まらない理由 */
    private fun requireBillable(calendar: CostCalendar, stay: Hospitalization, burden: InpatientBurden) {
        val month = YearMonth.parse(calendar.yearMonth)
        if (stateOf(stay, month, null) == InpatientBillingState.未作成) reject("$month の費用は、まだ増えることがあります。月が終わるか、退院した後に請求してください")
        val view = CostCalendarViews.of(calendar)
        validate {
            view.problems.filter { it.severity == AccountingProblemReportSeverity.`赤（確定できない）` }.forEach { add("${it.serviceDate ?: month}：${it.message}", "BR-151") }
            check(view.conflicts.isEmpty()) { "処理していない競合が ${view.conflicts.size} 件あります" }
            val end = endOf(stay, month)
            val missing = InpatientAccountings.stayingDates(stay, month.atDay(1), end) - InpatientAccountings.importedDates(stay.patientId, month.atDay(1), end)
            check(missing.isEmpty()) { "費用を取り込んでいない日があります：${missing.joinToString("、")}" }
            burden.problems.forEach { add(it) }
        }
    }

    /** 手順 4。確定するまでは「作成済（未確定）」にする */
    fun create(calendarId: Long, overriddenAmount: BigDecimal? = null, overriddenMealAmount: BigDecimal? = null): Invoice {
        serialize("calendar:$calendarId")
        val calendar = CostCalendarTable.lock(calendarId)
        val old = Invoices.ofCalendar(calendarId)
        if (old != null) {
            if (PaymentTable.exists { PaymentTable.invoiceId eq old.id }) reject("すでに領収した請求は、作り直せません")
            reject("この月の請求は、すでに作成しています。作り直すときは、先に取り消してください")
        }
        Invoices.requireWholeYen(overriddenAmount)
        Invoices.requireWholeYen(overriddenMealAmount)
        val stay = HospitalizationTable.get(calendar.hospitalizationId)
        val burden = InpatientBurdens.of(PatientTable.get(stay.patientId), calendar)
        requireBillable(calendar, stay, burden)
        MonthlyBurdenAmountTable.list { MonthlyBurdenAmountTable.costCalendarId eq calendarId }.forEach { MonthlyBurdenAmountTable.remove(it.id) }
        MonthlyBurdenAmountTable.addAll(
            burden.charges.groupBy { it.insuranceCombinationId }.map { (id, all) ->
                fun sum(amount: (InpatientCharge) -> BigDecimal) = all.fold(BigDecimal.ZERO) { total, it -> total + amount(it) }
                MonthlyBurdenAmount(0, calendarId, id, all.sumOf { it.points }, sum { it.insuranceAmount }, sum { it.mealAmount }, sum { it.privateAmount })
            },
        )
        return InvoiceTable.add(
            Invoice(
                0, stay.patientId, null, calendarId, AppClock.today(), burden.points, burden.insuranceAmount, burden.mealAmount, burden.privateAmount, BigDecimal.ZERO,
                overriddenAmount, overriddenMealAmount, InvoiceStatus.`作成済（未確定）`, false,
            ),
        ).also {
            InsurerCopayments.save(it, burden.charges.mapNotNull { charge -> charge.accident })
            InvoiceSelfPayPrices.save(it, burden.charges.mapNotNull { charge -> charge.selfPay })
        }
    }

    private fun lockInpatient(invoiceId: Long): Invoice = InvoiceTable.lock(invoiceId).also { if (it.costCalendarId == null) reject("入院の請求ではありません") }

    fun confirm(invoiceIds: List<Long>): List<Invoice> = invoiceIds.distinct().sorted().map { id ->
        val invoice = lockInpatient(id)
        when (invoice.status) {
            InvoiceStatus.`作成済（未確定）` -> InvoiceTable.save(requireCurrentPrice(invoice).copy(status = InvoiceStatus.確定済))
            InvoiceStatus.確定済 -> reject("すでに確定した請求です")
            InvoiceStatus.請求後変更 -> reject("作成した後に、費用、保険、または限度額が変わっています。取り消して作り直してください")
            InvoiceStatus.取消済 -> reject("取り消した請求です")
        }
    }

    /** まだ確定していない請求は、いまの単価で作り直してもらう（BR-479） */
    private fun requireCurrentPrice(invoice: Invoice): Invoice = invoice.also {
        val calendar = CostCalendarTable.get(invoice.costCalendarId!!)
        val used = MonthlyBurdenAmountTable.list { MonthlyBurdenAmountTable.costCalendarId eq calendar.id }.map { it.insuranceCombinationId }.toSet()
        val prices = SelfPayPrices.of(InsuranceCombinationTable.listByIds(used).values)
        if (used.none(prices::isSelfPay)) return@also
        val current = InpatientBurdens.of(PatientTable.get(invoice.patientId), calendar, usesBilled = false).insuranceAmount
        if (current.compareTo(invoice.insuranceAmount) != 0) reject("作成した後に、保険のない患者の単価が変わっています。取り消して作り直してください", "BR-479")
    }

    /** FR-116。領収済みの請求は取り消せない（A5） */
    fun cancel(invoiceId: Long): Invoice {
        val invoice = lockInpatient(invoiceId)
        if (invoice.status == InvoiceStatus.取消済) reject("すでに取り消した請求です")
        if (PaymentTable.exists { PaymentTable.invoiceId eq invoiceId }) reject("領収済みの請求は、取り消して作り直せません。先に領収を削除してください")
        MonthlyBurdenAmountTable.list { MonthlyBurdenAmountTable.costCalendarId eq invoice.costCalendarId!! }.forEach { MonthlyBurdenAmountTable.remove(it.id) }
        InvoiceSelfPayPrices.remove(invoiceId)
        return InvoiceTable.save(invoice.copy(status = InvoiceStatus.取消済))
    }

    fun view(invoices: List<Invoice>): List<InpatientInvoiceView> {
        val calendars = CostCalendarTable.listByIds(invoices.mapNotNull { it.costCalendarId })
        val patients = PatientTable.listByIds(invoices.map { it.patientId })
        val burdens = MonthlyBurdenAmountTable.list { MonthlyBurdenAmountTable.costCalendarId inList calendars.keys }.groupBy { it.costCalendarId }
        return Invoices.view(invoices).map { InpatientInvoiceView(it, calendars.getValue(it.invoice.costCalendarId!!), patients.getValue(it.invoice.patientId), if (it.invoice.status == InvoiceStatus.取消済) emptyList() else burdens[it.invoice.costCalendarId].orEmpty()) }
    }

    // ここから、作成した後の変更（A1）

    private fun change(invoice: Invoice) {
        if (invoice.status == InvoiceStatus.確定済 || invoice.status == InvoiceStatus.`作成済（未確定）`) InvoiceTable.overwrite(invoice.copy(status = InvoiceStatus.請求後変更))
    }

    /** 費用が変わったカレンダー。同じ月の、後の入院の上限額にも関わるので、ほかの請求も確かめる */
    fun markChanged(calendar: CostCalendar) {
        Invoices.ofCalendar(calendar.id)?.let(::change)
        review(HospitalizationTable.get(calendar.hospitalizationId).patientId)
    }

    /** 作成した請求と、いま計算した額を比べる */
    fun review(patientId: Long) {
        val invoices = InvoiceTable.list { (InvoiceTable.patientId eq patientId) and (InvoiceTable.status inList listOf(InvoiceStatus.確定済, InvoiceStatus.`作成済（未確定）`)) }.filter { it.costCalendarId != null }
        if (invoices.isEmpty()) return
        val patient = PatientTable.get(patientId)
        val calendars = CostCalendarTable.listByIds(invoices.map { it.costCalendarId!! })
        for (invoice in invoices) {
            val burden = InpatientBurdens.of(patient, calendars.getValue(invoice.costCalendarId!!))
            val isSame = burden.problems.isEmpty() && burden.points == invoice.totalPoints && burden.insuranceAmount.compareTo(invoice.insuranceAmount) == 0 &&
                burden.mealAmount.compareTo(invoice.mealAmount) == 0 && burden.privateAmount.compareTo(invoice.privateAmount) == 0
            if (!isSame) change(invoice)
        }
    }

    // ここから、概算（A4、FR-115）

    /** 退院日までの費用を試しに取り込んで計算し、終わったら、すべて元に戻す */
    fun estimate(stay: Hospitalization, from: LocalDate?, through: LocalDate): InpatientEstimate = estimate(stay, from, through) { estimate, _ -> estimate }

    /** [read] で、元に戻す前のカレンダーを読める */
    fun <T> estimate(stay: Hospitalization, from: LocalDate?, through: LocalDate, read: (InpatientEstimate, List<CostCalendar>) -> T): T {
        if (stay.status == HospitalizationStatus.入院予定) reject("まだ入院していません")
        val start = maxOf(from ?: minOf(through, AppClock.today()).withDayOfMonth(1), stay.admittedOn!!)
        validate {
            check(through >= start) { "${stay.admittedOn} より後の日を選んでください" }
            check(stay.status != HospitalizationStatus.退院済 || through <= stay.dischargedOn) { "退院日より後の概算は計算できません" }
            check(through <= maxOf(start, AppClock.today()).plusDays(MAX_ESTIMATE_DAYS)) { "概算できるのは、$MAX_ESTIMATE_DAYS 日先までです" }
        }
        return rehearse {
            val assumed = if (stay.status == HospitalizationStatus.退院済) stay else stay.copy(status = HospitalizationStatus.退院済, dischargedOn = through, dischargedAt = null).also(HospitalizationTable::overwrite)
            val missing = InpatientAccountings.stayingDates(assumed, start, through) - InpatientAccountings.importedDates(stay.patientId, start, through)
            val months = generateSequence(YearMonth.from(start)) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(through) }.toList()
            months.map { InpatientAccountings.calendarOf(assumed, it) }.filter { it.isLocked }.forEach { CostCalendarTable.overwrite(it.copy(isLocked = false)) }
            if (missing.isNotEmpty()) {
                val request = CostSyncRequestTable.add(CostSyncRequest(0, stay.patientId, start, through, CostSyncRequestTrigger.手動, AppClock.now()))
                InpatientAccountings.import(assumed, missing, request, isRepeated = false)
            } else {
                DpcCodings.review(assumed)
            }
            val patient = PatientTable.get(stay.patientId)
            val calendars = months.map { InpatientAccountings.calendarOf(assumed, it) }
            val estimates = calendars.map { calendar -> InpatientBurdens.of(patient, calendar).let { MonthlyEstimate(calendar.yearMonth, it.points, it.charges, it.total, it.problems) } }
            read(InpatientEstimate(through, estimates, estimates.fold(BigDecimal.ZERO) { sum, it -> sum + it.amount }), calendars)
        }
    }

    // ここから、印刷（手順 5・6）

    fun print(invoiceIds: List<Long>): PrintedInvoices {
        if (invoiceIds.isEmpty()) reject("請求を選んでください")
        val views = view(InvoiceTable.getAll(invoiceIds.distinct()).onEach { if (it.costCalendarId == null) reject("入院の請求ではありません") })
        if (views.any { it.invoice.invoice.status != InvoiceStatus.確定済 }) reject("請求を確定してから印刷してください")
        val skipsZero = MedicalInstitutionTable.get(actor().medicalInstitutionId).skipsZeroInvoice
        val (skipped, printed) = views.partition { skipsZero && it.invoice.amount.signum() == 0 }
        return PrintedInvoices(documentsOf(printed), skipped.map { it.invoice.invoice.id })
    }

    /** 請求書と領収書に共通する内容 */
    fun documentsOf(printed: List<InpatientInvoiceView>): List<InpatientInvoiceDocument> {
        val institution = MedicalInstitutionTable.get(actor().medicalInstitutionId)
        val stays = HospitalizationTable.listByIds(printed.map { it.calendar.hospitalizationId })
        val departments = Hospitalizations.departmentsOf(stays.keys)
        val names = DepartmentTable.listByIds(departments.values.flatten().map { it.departmentId })
        return printed.map { view ->
            val month = YearMonth.parse(view.calendar.yearMonth)
            val stay = stays.getValue(view.calendar.hospitalizationId)
            val end = endOf(stay, month)
            val units = InpatientAccountings.unitsOf(view.calendar.id)
            val masters = ItemMasters.of(units.flatMap { it.items })
            val burden = InpatientBurdens.of(view.patient, view.calendar)
            val sections = units.filter { it.unit.categoryCode != Categories.NON_INSURED && it.unit.categoryCode != Categories.MEAL && it.unit.points != 0 }.sortedBy { it.unit.categoryCode }
                .groupBy { OutpatientDocumentBuilder.sectionOf(it.unit.categoryCode) }.map { (section, all) -> SectionPoints(section, all.sumOf { it.unit.points * it.unit.times }, all.fold(BigDecimal.ZERO) { sum, it -> sum + it.unit.feeAmount * BigDecimal(it.unit.times) }) } +
                listOfNotNull(SectionPoints("診断群分類（DPC）", burden.dpcPoints).takeIf { it.points != 0 })
            val private = units.filter { it.unit.categoryCode == Categories.NON_INSURED && it.unit.claimType != CalculationUnitClaimType.算定しない }.flatMap { target -> target.items.map { item -> masters.nameOf(item) to target.copy(items = listOf(item)) } }
                .groupBy({ it.first }, { it.second }).map { (name, all) -> PrivateLine(name, Invoices.privateAmountOf(all, masters), null) }
            val invoice = view.invoice.invoice
            InpatientInvoiceDocument(
                invoice.id, institution.name, institution.address, institution.phoneNumber, view.patient.patientNumber, view.patient.name, view.calendar.yearMonth, maxOf(stay.admittedOn!!, month.atDay(1)), end,
                with(Hospitalizations) { departments[stay.id].orEmpty().on(end) }?.let { names.getValue(it.departmentId).name }, AppClock.today(), sections, invoice.totalPoints, burden.charges,
                invoice.overriddenAmount ?: invoice.insuranceAmount, invoice.overriddenMealAmount ?: invoice.mealAmount, private, invoice.discountAmount, view.invoice.amount,
            )
        }
    }
}

val reviewInpatientInvoices = JobHandler { id -> HospitalizationTable.find(id)?.let { InpatientInvoices.review(it.patientId) } }
val reviewPatientInvoices = JobHandler { id -> InpatientInvoices.review(id) }

class InpatientInvoiceQuery : Query {
    @GraphQLDescription("UC-066 手順 1・2：入院計算一覧。states で絞り込める")
    fun inpatientBillings(yearMonth: String, states: List<InpatientBillingState>? = null): List<InpatientBilling> = InpatientInvoices.list(parseYearMonth(yearMonth), states)

    @GraphQLDescription("UC-066 A4：退院日までの概算。請求は作らず、カレンダーも変わらない。from を省けば、今月の初めから")
    fun estimateInpatientCharges(hospitalizationId: Long, through: LocalDate, from: LocalDate? = null): InpatientEstimate = InpatientInvoices.estimate(HospitalizationTable.get(hospitalizationId), from, through)
}

class InpatientInvoiceMutation : Mutation {
    private fun view(invoice: Invoice) = InpatientInvoices.view(listOf(invoice)).single()

    @GraphQLDescription("UC-066 手順 3・4：入院の請求を作成する。システムが計算できない制度では、負担額と食事の標準負担額を書き換えられる（FR-092）")
    fun createInpatientInvoice(costCalendarId: Long, overriddenAmount: BigDecimal? = null, overriddenMealAmount: BigDecimal? = null): InpatientInvoiceView =
        view(InpatientInvoices.create(costCalendarId, overriddenAmount, overriddenMealAmount))

    @GraphQLDescription("UC-066 手順 5：金額を確認した請求を確定する")
    fun confirmInpatientInvoices(invoiceIds: List<Long>): List<InpatientInvoiceView> = InpatientInvoices.view(InpatientInvoices.confirm(invoiceIds))

    @GraphQLDescription("UC-066 A1：請求を取り消す。領収済みなら取り消せない（A5）")
    fun cancelInpatientInvoice(invoiceId: Long): InpatientInvoiceView = view(InpatientInvoices.cancel(invoiceId))

    @GraphQLDescription("UC-066 手順 5・6：確定した請求書を、今日の発行日を入れて印刷する")
    fun printInpatientInvoices(invoiceIds: List<Long>): PrintedInvoices = InpatientInvoices.print(invoiceIds)
}
