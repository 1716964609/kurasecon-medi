package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.henrypoc.common.atJst
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.isValidOn
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.karte.Ages
import com.sunlightjetrans.henrypoc.karte.HealthInsurances
import com.sunlightjetrans.henrypoc.karte.InsuranceCombination
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinationSubsidyTable
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinationTable
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinations
import com.sunlightjetrans.henrypoc.karte.MedicalInstitution
import com.sunlightjetrans.henrypoc.karte.MedicalInstitutionTable
import com.sunlightjetrans.henrypoc.karte.Patient
import com.sunlightjetrans.henrypoc.karte.PatientCeilingAmountApplication
import com.sunlightjetrans.henrypoc.karte.PatientHealthInsuranceTable
import com.sunlightjetrans.henrypoc.karte.PatientLimitRules
import com.sunlightjetrans.henrypoc.karte.PatientPublicSubsidyTable
import com.sunlightjetrans.henrypoc.karte.PatientSubsidies
import com.sunlightjetrans.henrypoc.karte.PublicSubsidyTable
import com.sunlightjetrans.henrypoc.karte.SessionTable
import com.sunlightjetrans.henrypoc.karte.SubsidyBurden
import com.sunlightjetrans.henrypoc.karte.SubsidyVisit
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.selectAll

data class SubsidyCharge(
    val name: String,
    @GraphQLDescription("公費の給付があるか（BR-154）") val hasBenefit: Boolean,
    @GraphQLDescription("この公費を使った後の自己負担額") val burden: BigDecimal,
)

@GraphQLDescription("保険組合せごとの点数と自己負担額")
data class InsuranceCharge(
    val insuranceCombinationId: Long,
    val insuranceName: String,
    val points: Int,
    @GraphQLDescription("医療費（10 割）") val medicalCost: BigDecimal,
    @GraphQLDescription("医療保険の負担割合（割）。医療保険がなければ 10、労災は 0") val burdenRate: Int,
    @GraphQLDescription("外来の月の上限額で、自己負担を減らしたか") val isLimited: Boolean,
    val subsidies: List<SubsidyCharge>,
    @GraphQLDescription("窓口で受け取る額") val amount: BigDecimal,
)

/** レセプトに書く負担額。[subsidies] は、給付のある公費ごとの患者の負担額 */
class ReceiptBurden(val combinationId: Long, val date: LocalDate, val insured: BigDecimal, val isLimited: Boolean, val subsidies: Map<Long, BigDecimal>)

/** 外来の自己負担額。月の上限があるので、その月の初めの受診から順に計算する */
object PatientBurdens {
    /** 1 回の受診の、一つの保険組合せの分 */
    private class Entry(val accountingId: Long, val at: OffsetDateTime, val combination: InsuranceCombination, val points: Int, val isFirstVisit: Boolean, institution: MedicalInstitution) {
        val date: LocalDate = at.toJstDate()
        val cost: BigDecimal = AccidentPrice.costOf(combination, BigDecimal(points), institution, date)
        var rate = 10
        var burden: BigDecimal = BigDecimal.ZERO
        var counter: BigDecimal = BigDecimal.ZERO
        var isLimited = false
        val subsidies = mutableListOf<SubsidyCharge>()

        /** 公費を使う前の、医療保険の負担額 */
        var insured: BigDecimal = BigDecimal.ZERO

        /** 公費ごとの、窓口で受け取った額 */
        val collected = mutableMapOf<Long, BigDecimal>()
    }

    fun of(patient: Patient, accountingId: Long): List<InsuranceCharge> {
        val entries = calculate(patient, SessionTable.get(SessionAccountingTable.get(accountingId).sessionId).scheduledAt)
        return entries.filter { it.accountingId == accountingId }.map {
            InsuranceCharge(it.combination.id, it.combination.name, it.points, it.cost, it.rate, it.isLimited, it.subsidies, it.counter)
        }
    }

    private fun calculate(patient: Patient, until: OffsetDateTime): List<Entry> {
        val entries = entriesUntil(patient.id, until)
        applyInsurance(patient, entries)
        applyLimits(patient, entries)
        entries.forEach {
            it.insured = it.burden
            it.counter = Calculators.roundToTen(it.burden)
        }
        applySubsidies(entries)
        return entries
    }

    /** その月の外来の、受診と保険組合せごとの負担額（UC-069） */
    fun monthly(patient: Patient, month: YearMonth): List<ReceiptBurden> =
        calculate(patient, month.plusMonths(1).atDay(1).atJst().minusNanos(1000)).map { ReceiptBurden(it.combination.id, it.date, it.insured, it.isLimited, it.collected) }

    /** その月の外来で、公費ごとに受け取った額。入院と同じ上限を使う公費（BR-040、入外通算）の計算に使う */
    fun collectedIn(patient: Patient, month: YearMonth): Map<Long, List<Pair<LocalDate, BigDecimal>>> =
        calculate(patient, month.plusMonths(1).atDay(1).atJst().minusNanos(1000)).flatMap { entry -> entry.collected.map { (id, amount) -> id to (entry.date to amount) } }.groupBy({ it.first }, { it.second })

    /** その月の、この日時までの会計。古い順 */
    private fun entriesUntil(patientId: Long, until: OffsetDateTime): List<Entry> {
        val rows = CalculationUnitTable.innerJoin(SessionAccountingTable, { sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id })
            .selectAll().where {
                (SessionTable.patientId eq patientId) and (SessionTable.scheduledAt greaterEq until.toJstDate().withDayOfMonth(1).atJst()) and (SessionTable.scheduledAt lessEq until)
            }.map { Triple(it[SessionTable.scheduledAt], CalculationUnitTable.read(it), it[SessionAccountingTable.id]) }
        val combinations = InsuranceCombinationTable.listByIds(rows.map { it.second.insuranceCombinationId })
        val institution = MedicalInstitutionTable.get(institutionId())
        return rows.filter { it.second.categoryCode != Categories.NON_INSURED }.groupBy { Triple(it.first.toInstant(), it.third, it.second.insuranceCombinationId) }
            .map { (key, units) ->
                Entry(key.second, units.first().first, combinations.getValue(key.third), units.sumOf { it.second.points * it.second.times }, units.any { it.second.categoryCode == PastCalculations.FIRST_VISIT }, institution)
            }.sortedWith(compareBy({ it.at.toInstant() }, { it.accountingId }, { it.combination.id }))
    }

    private fun applyInsurance(patient: Patient, entries: List<Entry>) {
        val insurances = PatientHealthInsuranceTable.listByIds(entries.mapNotNull { it.combination.patientHealthInsuranceId })
        val exemptions = PatientLimitRules.exemptionsOf(patient.id)
        for (entry in entries) {
            val insurance = entry.combination.patientHealthInsuranceId?.let(insurances::getValue)
            entry.rate = when {
                entry.combination.patientAccidentInsuranceId != null -> 0
                insurance == null -> 10
                PatientLimitRules.isBurdenZeroOn(exemptions, entry.date) -> 0
                else -> HealthInsurances.burdenRateOn(insurance, patient.birthDate, entry.date)
            }
            entry.burden = entry.cost * BigDecimal(entry.rate).movePointLeft(1)
        }
    }

    /** 限度額適用認定があるとき、同じ月の外来の負担を上限までにする */
    private fun applyLimits(patient: Patient, entries: List<Entry>) {
        val applications = PatientLimitRules.ceilingsOf(patient.id)
        if (applications.isEmpty()) return
        val insured = entries.filter { it.combination.patientHealthInsuranceId != null }
        val date = insured.lastOrNull()?.date ?: return
        val limits = CopaymentLimitTable.list { isValidOn(CopaymentLimitTable.effectiveFrom, CopaymentLimitTable.effectiveTo, date) }
        var cost = BigDecimal.ZERO
        var paid = BigDecimal.ZERO
        for (entry in insured) {
            cost += entry.cost
            limitOf(patient, applications, limits, entry.date)?.let { (limit, isMultiple) ->
                val most = limit.outpatientAmount ?: Calculators.highCostLimit(limit, cost, isMultiple)
                val left = (most - paid).max(BigDecimal.ZERO)
                if (entry.burden > left) {
                    entry.burden = left
                    entry.isLimited = true
                }
            }
            paid += entry.burden
        }
    }

    /** その日の限度額適用認定に合う上限額と、多数回該当か */
    fun limitOf(patient: Patient, applications: List<PatientCeilingAmountApplication>, limits: List<CopaymentLimit>, date: LocalDate): Pair<CopaymentLimit, Boolean>? {
        val application = PatientLimitRules.ceilingOn(applications, date) ?: return null
        val group = if (isOver70(patient, date)) CopaymentLimitAgeGroup.`70歳以上` else CopaymentLimitAgeGroup.`70歳未満`
        return limits.firstOrNull { it.ageGroup == group && it.incomeCategory == application.incomeCategory.name }?.let { it to application.isMultipleApplicable }
    }

    /** 70 歳になった次の月から */
    private fun isOver70(patient: Patient, date: LocalDate) =
        patient.birthDate != null && date >= Ages.dateOfTurning(patient.birthDate, 70).withDayOfMonth(1).plusMonths(1)

    /** 限度額適用認定はあるのに、その区分の上限額が登録されていない */
    fun lacksLimit(patient: Patient, date: LocalDate): Boolean {
        val applications = PatientLimitRules.ceilingsOf(patient.id)
        if (PatientLimitRules.ceilingOn(applications, date) == null) return false
        return limitOf(patient, applications, CopaymentLimitTable.list { isValidOn(CopaymentLimitTable.effectiveFrom, CopaymentLimitTable.effectiveTo, date) }, date) == null
    }

    /** 公費を適用の順に使う。後の公費には、端数を請求用に処理した額を渡す */
    private fun applySubsidies(entries: List<Entry>) {
        val links = InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId inList entries.map { it.combination.id }.toSet() }
        if (links.isEmpty()) return
        val idsOf = links.groupBy({ it.insuranceCombinationId }, { it.patientPublicSubsidyId })
        val subsidies = InsuranceCombinations.inOrder(PatientPublicSubsidyTable.listByIds(links.map { it.patientPublicSubsidyId }).values.toList())
        val names = PublicSubsidyTable.listByIds(subsidies.map { it.publicSubsidyId })
        for (subsidy in subsidies) {
            val burden = SubsidyBurden.of(subsidy, isInpatient = false)
            val name = names.getValue(subsidy.publicSubsidyId).name
            val (used, unused) = entries.filter { subsidy.id in idsOf[it.combination.id].orEmpty() }.partition { burden.hasBenefit(visitOf(it), it.rate) }
            unused.forEach { it.subsidies += SubsidyCharge(name, false, it.counter) }
            val lastDate = entries.last().date
            val elsewhere = PatientSubsidies.paymentsElsewhere(subsidy.id).filter { it.paidOn <= lastDate }.map { it.paidOn to it.amount }
            used.zip(burden.calculate(used.map(::visitOf), elsewhere)).forEach { (entry, amount) ->
                entry.burden = amount.claim
                entry.counter = amount.counter
                entry.subsidies += SubsidyCharge(name, true, amount.counter)
                entry.collected[subsidy.id] = amount.counter
            }
        }
    }

    private fun visitOf(entry: Entry) = SubsidyVisit(entry.date, entry.cost, entry.burden, isFirstVisit = entry.isFirstVisit)
}
