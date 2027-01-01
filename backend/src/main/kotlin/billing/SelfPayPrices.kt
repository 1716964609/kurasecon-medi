package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceInsuranceSystem
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.deleteWhere

private val SelfPayStandard.period get() = Period(validFrom, validTo)

/** 日本の公的な保険がない患者の、1 点の単価（BR-479） */
object SelfPayStandards {
    private val MAX = BigDecimal(1000)

    fun all(): List<SelfPayStandard> = SelfPayStandardTable.listAll().sortedByDescending { it.validFrom }

    fun save(id: Long?, input: SelfPayStandardInput): SelfPayStandard {
        serialize("self-pay-standard:${institutionId()}")
        val old = id?.let(SelfPayStandardTable::lock)
        val record = SelfPayStandard(id ?: 0, institutionId(), input.yenPerPoint, input.validFrom, input.validTo)
        val overlapping = all().filter { it.id != id && it.period.overlaps(record.period) }
        val used = if (old == null) emptyList() else CostEstimateTable.list { CostEstimateTable.selfPayStandardId eq old.id }.map { it.presentedAt.toJstDate() } +
            InvoiceSelfPayStandardTable.list { InvoiceSelfPayStandardTable.selfPayStandardId eq old.id }.map { it.lastUsedOn }
        validate {
            if (input.yenPerPoint.signum() <= 0 || input.yenPerPoint > MAX || input.yenPerPoint.stripTrailingZeros().scale() > 2) add("1 点の単価は、0 より大きく 1000 円以下で、1 銭の単位にしてください", "BR-479")
            check(record.period.isOrdered, "BR-479") { "終了日が開始日より前です" }
            overlapping.forEach { add("ほかの単価（${it.validFrom}～${it.validTo ?: ""}）と期間が重なります。前の単価に終了日を付けてください", "BR-479") }
            if (old != null && used.isNotEmpty()) {
                check(old.yenPerPoint.compareTo(record.yenPerPoint) == 0 && old.validFrom == record.validFrom, "BR-479") { "患者に伝えた見込みか、会計に使った単価です。変えられるのは終了日だけです。新しい単価は、別に登録してください" }
                val lastUsed = used.max()
                check(record.validTo == null || record.validTo >= lastUsed, "BR-479") { "$lastUsed の見込みか会計に使っているので、終了日をそれより前にできません" }
            }
        }
        return (if (old == null) SelfPayStandardTable.add(record) else SelfPayStandardTable.save(record)).also(SelfPayProblems::resolve)
    }

    fun remove(id: Long) {
        SelfPayStandardTable.lock(id)
        if (CostEstimateTable.exists { CostEstimateTable.selfPayStandardId eq id }) reject("患者に伝えた見込みに使った単価なので、消せません。終了日を付けてください", "BR-479")
        if (InvoiceSelfPayStandardTable.exists { InvoiceSelfPayStandardTable.selfPayStandardId eq id }) reject("会計に使った単価なので、消せません。終了日を付けてください", "BR-479")
        SelfPayStandardTable.remove(id)
    }
}

/** 自院の単価の使い方。[standards] は、使った単価と、使った最後の日。[isUndecided] は、まだ請求していないのに、単価を決めていない */
class SelfPayUse(val standards: Map<SelfPayStandard, LocalDate>, val isUndecided: Boolean)

/**
 * 日本の公的な保険を使わない分の、1 点の単価（BR-479、BR-480）。見込み、会計、請求、領収、明細で、同じものを使う（BR-482）。
 * 公的な保険には、医療保険のほか、労災、自賠責、公費を含める。
 * [billed] は、確定した請求で使った単価。会計かカレンダーの番号ごとに持ち、請求があれば、その単価だけを使う
 */
class SelfPayPrices private constructor(private val selfPay: Set<Long>, billed: () -> Map<Long, List<SelfPayStandard>>) {
    private val standards by lazy { SelfPayStandards.all() }
    private val billed by lazy(billed)

    fun isSelfPay(combinationId: Long) = combinationId in selfPay
    fun standardOn(date: LocalDate): SelfPayStandard? = standards.firstOrNull { date in it.period }
    fun requireOn(date: LocalDate): SelfPayStandard = standardOn(date) ?: rejectUndecided()

    /** [ownerId] の会計かカレンダーで使う単価。公的な保険を使う分と、単価を決めていない日は空 */
    fun standardFor(combinationId: Long, ownerId: Long, date: LocalDate): SelfPayStandard? = when {
        !isSelfPay(combinationId) -> null
        ownerId in billed -> billed.getValue(ownerId).firstOrNull { date in it.period }
        else -> standardOn(date)
    }

    fun useOf(combinationId: Long, ownerId: Long, dates: Collection<LocalDate>): SelfPayUse? {
        if (!isSelfPay(combinationId)) return null
        val found = dates.associateWith { standardFor(combinationId, ownerId, it) }
        val used = found.entries.mapNotNull { (date, standard) -> standard?.let { it to date } }.groupBy({ it.first }, { it.second }).mapValues { it.value.max() }
        return SelfPayUse(used, ownerId !in billed && found.values.any { it == null })
    }

    companion object {
        fun rejectUndecided(): Nothing = reject("保険のない患者の単価を、設定で決めてください", "BR-479")

        /** 会計が初めに使う組合せ。まだ何も計算していないときに、保険の有無を調べる。なければ、保険はない */
        fun defaultOf(session: Session): InsuranceCombination? =
            InsuranceCombinations.defaultOf(InsuranceCombinations.usable(InsuranceCombinations.of(session.patientId), session.scheduledAt.toJstDate()))?.record

        fun defaultOf(stay: Hospitalization): InsuranceCombination? = Hospitalizations.insuranceOn(stay.id, maxOf(AppClock.today(), stay.admittedOn ?: LocalDate.MIN))

        fun of(combinations: Collection<InsuranceCombination>, billed: () -> Map<Long, List<SelfPayStandard>> = { emptyMap() }): SelfPayPrices {
            val candidates = combinations.filter { it.patientAccidentInsuranceId == null && it.patientTrafficAccidentId == null }
            val insurances = PatientHealthInsuranceTable.listByIds(candidates.mapNotNull { it.patientHealthInsuranceId }.toSet())
            val uninsured = candidates.filter { combination -> combination.patientHealthInsuranceId?.let(insurances::getValue).let { it == null || it.insuranceSystem == PatientHealthInsuranceInsuranceSystem.自費 } }.map { it.id }.toSet()
            val subsidized = if (uninsured.isEmpty()) emptySet() else InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId inList uninsured }.map { it.insuranceCombinationId }.toSet()
            return SelfPayPrices(uninsured - subsidized, billed)
        }
    }
}

/** 請求で使った単価。確定した請求の額は、後から単価を登録しても変えない（BR-479） */
object InvoiceSelfPayPrices {
    /** 確定した請求のある外来会計と、使った単価。単価がなければ、1 点 10 円で請求している */
    fun ofAccountings(accountingIds: Collection<Long>): Map<Long, List<SelfPayStandard>> =
        standardsOf(InvoiceTable.list { (InvoiceTable.sessionAccountingId inList accountingIds) and (InvoiceTable.status eq InvoiceStatus.確定済) }.associate { it.sessionAccountingId!! to it.id })

    /** 入院は、作成して確定を待っている請求も、作ったときの単価で示す */
    fun ofCalendars(calendarIds: Collection<Long>): Map<Long, List<SelfPayStandard>> = standardsOf(
        InvoiceTable.list { (InvoiceTable.costCalendarId inList calendarIds) and (InvoiceTable.status inList listOf(InvoiceStatus.確定済, InvoiceStatus.`作成済（未確定）`)) }.associate { it.costCalendarId!! to it.id },
    )

    private fun standardsOf(invoices: Map<Long, Long>): Map<Long, List<SelfPayStandard>> {
        if (invoices.isEmpty()) return emptyMap()
        val used = InvoiceSelfPayStandardTable.list { InvoiceSelfPayStandardTable.invoiceId inList invoices.values }.groupBy({ it.invoiceId }, { it.selfPayStandardId })
        val standards = SelfPayStandardTable.listByIds(used.values.flatten().toSet())
        return invoices.mapValues { (_, invoiceId) -> used[invoiceId].orEmpty().map(standards::getValue) }
    }

    fun save(invoice: Invoice, uses: List<SelfPayUse>) {
        remove(invoice.id)
        val last = uses.flatMap { it.standards.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.max() }
        for (standard in last.keys.sortedBy { it.id }) {
            // 計算してからここまでの間に、単価が直されていないか
            if (SelfPayStandardTable.find(standard.id) == null || SelfPayStandardTable.lock(standard.id) != standard) reject("保険のない患者の単価が、いま変わりました。もう一度確定してください", "BR-479")
        }
        InvoiceSelfPayStandardTable.addAll(last.map { (standard, date) -> InvoiceSelfPayStandard(0, invoice.id, standard.id, date) })
    }

    fun remove(invoiceId: Long) = InvoiceSelfPayStandardTable.list { InvoiceSelfPayStandardTable.invoiceId eq invoiceId }.forEach { InvoiceSelfPayStandardTable.remove(it.id) }
}

/** 単価を決めていない日の、会計の問題（BR-479） */
object SelfPayProblems {
    const val UNDECIDED = "保険のない患者の単価が決まっていません"

    fun of(units: List<UnitWithItems>, combinations: List<InsuranceCombination>, date: LocalDate): List<Problem> {
        val used = units.filter { it.unit.points != 0 }.map { it.unit.insuranceCombinationId }.toSet()
        val prices = SelfPayPrices.of(combinations.filter { it.id in used })
        return if (used.any(prices::isSelfPay) && prices.standardOn(date) == null) listOf(AccountingProblemReportSeverity.`黄（請求に問題のおそれ）` to UNDECIDED) else emptyList()
    }

    /** 単価を登録した期間の、まだ請求していない会計から消す。1 点 10 円で請求した会計には残す */
    fun resolve(standard: SelfPayStandard) {
        val reports = AccountingProblemReportTable.list {
            val isSince = (AccountingProblemReportTable.message eq UNDECIDED) and (AccountingProblemReportTable.serviceDate greaterEq standard.validFrom)
            if (standard.validTo == null) isSince else isSince and (AccountingProblemReportTable.serviceDate lessEq standard.validTo)
        }
        if (reports.isEmpty()) return
        val accountings = InvoiceSelfPayPrices.ofAccountings(reports.mapNotNull { it.sessionAccountingId }.toSet()).keys
        val calendars = InvoiceSelfPayPrices.ofCalendars(reports.mapNotNull { it.costCalendarId }.toSet()).keys
        val resolved = reports.filter { it.sessionAccountingId !in accountings && it.costCalendarId !in calendars }.map { it.id }
        AccountingProblemReportTable.deleteWhere { AccountingProblemReportTable.id inList resolved }
    }
}
