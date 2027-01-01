package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Ages
import com.sunlightjetrans.kurasecon.medi.karte.HealthInsurances
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.OtherInstitutionPayment
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientCeilingAmountApplication
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientLimitRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientPublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientSubsidies
import com.sunlightjetrans.kurasecon.medi.karte.PublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.SubsidyBurden
import com.sunlightjetrans.kurasecon.medi.karte.SubsidyVisit
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.innerJoin
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.or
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
    @GraphQLDescription("医療保険の負担割合（割）。医療保険がなければ 10、労災と、保険会社が払う自賠責は 0") val burdenRate: Int,
    @GraphQLDescription("外来の月の上限額で、自己負担を減らしたか") val isLimited: Boolean,
    val subsidies: List<SubsidyCharge>,
    @GraphQLDescription("1 点の額（円）。公的な保険では、その制度の額") val yenPerPoint: BigDecimal,
    @GraphQLDescription("窓口で受け取る額。自賠責の分は 1 円単位（BR-326）。保険会社が一部負担金を払うときは 0 円で、その額は accident の copayment にある") val amount: BigDecimal,
    @GraphQLDescription("事故の組合せのとき、A～D と払う人（UC-082）") val accident: AccidentCharge? = null,
    /** その月の外来の、高額療養費の上限額。限度額適用の登録がなければ空 */
    @get:GraphQLIgnore val limitAmount: BigDecimal? = null,
    /** 自院の単価の使い方。公的な保険を使う分では空（BR-479） */
    @get:GraphQLIgnore val selfPay: SelfPayUse? = null,
)

/** レセプトに書く負担額。[subsidies] は、給付のある公費ごとの患者の負担額 */
class ReceiptBurden(val combinationId: Long, val date: LocalDate, val insured: BigDecimal, val isLimited: Boolean, val subsidies: Map<Long, BigDecimal>)

/** 外来の自己負担額。月の上限があるので、その月の初めの受診から順に計算する */
object PatientBurdens {
    /** 1 回の受診の、一つの保険組合せの分 */
    private class Entry(val accountingId: Long, val at: OffsetDateTime, val combination: InsuranceCombination, val points: Int, feeAmount: BigDecimal, val isFirstVisit: Boolean, institution: MedicalInstitution, liability: LiabilityCosts, items: List<UnitWithItems>) {
        val date: LocalDate = at.toJstDate()
        val accident: AccidentCharge? = liability.chargeOf(combination, items, date)

        /** 自賠責の分は 1 円単位で請求する（BR-326） */
        val isLiability = liability.isLiability(combination)
        var yenPerPoint: BigDecimal = yenPerPointOf(combination, institution, liability, date)
        var cost: BigDecimal = if (isLiability) accident?.amounts?.total ?: BigDecimal.ZERO else AccidentPrice.costOf(combination, BigDecimal(points), feeAmount, institution, date)
        var rate = 10
        var burden: BigDecimal = BigDecimal.ZERO
        var counter: BigDecimal = BigDecimal.ZERO
        var isLimited = false
        var limit: BigDecimal? = null
        val subsidies = mutableListOf<SubsidyCharge>()

        /** 公費を使う前の、医療保険の負担額 */
        var insured: BigDecimal = BigDecimal.ZERO

        /** 公費ごとの、窓口で受け取った額 */
        val collected = mutableMapOf<Long, BigDecimal>()
    }

    private class Row(val at: OffsetDateTime, val accountingId: Long, val unit: CalculationUnit)

    /** 計算の材料。期間の分をまとめて 1 回だけ読み、受診ごとの計算では読まない（NFR-005） */
    private class Materials(val patient: Patient, from: LocalDate, until: OffsetDateTime) {
        val rows = CalculationUnitTable.innerJoin(SessionAccountingTable, { sessionAccountingId }, { id }).innerJoin(SessionTable, { SessionAccountingTable.sessionId }, { id })
            .selectAll().where { (SessionTable.patientId eq patient.id) and (SessionTable.scheduledAt greaterEq from.atJst()) and (SessionTable.scheduledAt lessEq until) }
            .map { Row(it[SessionTable.scheduledAt], it[SessionAccountingTable.id], CalculationUnitTable.read(it)) }.filter { it.unit.categoryCode != Categories.NON_INSURED }
        val combinations = InsuranceCombinationTable.listByIds(rows.map { it.unit.insuranceCombinationId })
        val institution = MedicalInstitutionTable.get(institutionId())
        val insurances = PatientHealthInsuranceTable.listByIds(combinations.values.mapNotNull { it.patientHealthInsuranceId })
        val exemptions = PatientLimitRules.exemptionsOf(patient.id)
        val applications = PatientLimitRules.ceilingsOf(patient.id)
        private val limits = if (applications.isEmpty()) emptyList() else CopaymentLimitTable.list {
            (CopaymentLimitTable.effectiveFrom lessEq until.toJstDate()) and (CopaymentLimitTable.effectiveTo.isNull() or (CopaymentLimitTable.effectiveTo greaterEq from))
        }
        private val links = InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId inList combinations.keys }
        private val subsidyIds = links.groupBy({ it.insuranceCombinationId }, { it.patientPublicSubsidyId })

        /** 適用の順 */
        val subsidies: List<UsedSubsidy>

        init {
            val held = InsuranceCombinations.inOrder(PatientPublicSubsidyTable.listByIds(links.map { it.patientPublicSubsidyId }).values.toList())
            val names = PublicSubsidyTable.listByIds(held.map { it.publicSubsidyId })
            subsidies = held.map { UsedSubsidy(it.id, names.getValue(it.publicSubsidyId).name, SubsidyBurden.of(it, isInpatient = false), PatientSubsidies.paymentsElsewhere(it.id)) }
        }

        /** 自賠責の分だけは、項目の金額も要る */
        val itemsOf: Map<Long, UnitWithItems> = CalculationUnits.withItems(rows.map { it.unit }.filter { AccidentSystem.of(combinations.getValue(it.insuranceCombinationId)) == AccidentSystem.自賠責 }).associateBy { it.unit.id }
        val liability = LiabilityCosts(combinations.values, itemsOf.values, from, until.toJstDate())

        val prices = SelfPayPrices.of(combinations.values) { InvoiceSelfPayPrices.ofAccountings(rows.map { it.accountingId }.toSet()) }

        fun limitsOn(date: LocalDate) = limits.filter { date in Period(it.effectiveFrom, it.effectiveTo) }
        fun uses(combination: InsuranceCombination, subsidyId: Long) = subsidyId in subsidyIds[combination.id].orEmpty()
    }

    private class UsedSubsidy(val id: Long, val name: String, val burden: SubsidyBurden, val elsewhere: List<OtherInstitutionPayment>)

    fun of(patient: Patient, accountingId: Long): List<InsuranceCharge> {
        val session = SessionTable.get(SessionAccountingTable.get(accountingId).sessionId)
        return of(patient, mapOf(accountingId to session)).getValue(accountingId)
    }

    /** 会計の番号ごとの負担額。どの会計も、その月の初めからその受診までで計算する */
    fun of(patient: Patient, sessions: Map<Long, Session>): Map<Long, List<InsuranceCharge>> {
        if (sessions.isEmpty()) return emptyMap()
        val times = sessions.values.map { it.scheduledAt }
        val materials = Materials(patient, times.minBy { it.toInstant() }.toJstDate().withDayOfMonth(1), times.maxBy { it.toInstant() })
        return sessions.mapValues { (accountingId, session) ->
            calculate(materials, session.scheduledAt).filter { it.accountingId == accountingId }.map {
                val isCovered = materials.liability.isCopaymentCovered(it.combination, it.date)
                InsuranceCharge(
                    it.combination.id, it.combination.name, it.points, it.cost, it.rate, it.isLimited, it.subsidies, it.yenPerPoint, if (isCovered) BigDecimal.ZERO else it.counter, if (isCovered) it.accident?.copy(copayment = it.counter) else it.accident, it.limit,
                    materials.prices.useOf(it.combination.id, it.accountingId, listOf(it.date)),
                )
            }
        }
    }

    private fun calculate(patient: Patient, month: YearMonth): List<Entry> {
        val until = month.plusMonths(1).atDay(1).atJst().minusNanos(1000)
        return calculate(Materials(patient, month.atDay(1), until), until)
    }

    private fun calculate(materials: Materials, until: OffsetDateTime): List<Entry> {
        val entries = entriesUntil(materials, until)
        applyInsurance(materials, entries)
        applyLimits(materials, entries)
        entries.forEach {
            it.insured = it.burden
            it.counter = if (it.isLiability) it.burden else Calculators.roundToTen(it.burden)
        }
        applySubsidies(materials, entries)
        applySelfPay(materials, entries)
        return entries
    }

    /** 公的な保険を使わない分は、自院の単価で全額を払う（BR-479）。最後に直すので、公的な保険の分の計算には影響しない */
    private fun applySelfPay(materials: Materials, entries: List<Entry>) {
        for (entry in entries) {
            val standard = materials.prices.standardFor(entry.combination.id, entry.accountingId, entry.date) ?: continue
            entry.yenPerPoint = standard.yenPerPoint
            entry.cost = BigDecimal(entry.points) * standard.yenPerPoint
            entry.rate = 10
            entry.burden = entry.cost
            entry.counter = Calculators.roundToTen(entry.cost)
            entry.limit = null
            entry.isLimited = false
        }
    }

    /** その月の外来の、受診と保険組合せごとの負担額（UC-069） */
    fun monthly(patient: Patient, month: YearMonth): List<ReceiptBurden> =
        calculate(patient, month).map { ReceiptBurden(it.combination.id, it.date, it.insured, it.isLimited, it.collected) }

    /** その月の外来で、公費ごとに受け取った額。入院と同じ上限を使う公費（BR-040、入外通算）の計算に使う */
    fun collectedIn(patient: Patient, month: YearMonth): Map<Long, List<Pair<LocalDate, BigDecimal>>> =
        calculate(patient, month).flatMap { entry -> entry.collected.map { (id, amount) -> id to (entry.date to amount) } }.groupBy({ it.first }, { it.second })

    /** その月の、この日時までの会計。古い順 */
    private fun entriesUntil(materials: Materials, until: OffsetDateTime): List<Entry> {
        val from = until.toJstDate().withDayOfMonth(1).atJst()
        return materials.rows.filter { it.at >= from && it.at <= until }.groupBy { it.accountingId to it.unit.insuranceCombinationId }
            .map { (key, rows) ->
                Entry(key.first, rows.first().at, materials.combinations.getValue(key.second), rows.sumOf { it.unit.points * it.unit.times }, rows.fold(BigDecimal.ZERO) { sum, it -> sum + it.unit.feeAmount * BigDecimal(it.unit.times) }, rows.any { it.unit.categoryCode == PastCalculations.FIRST_VISIT }, materials.institution, materials.liability, rows.mapNotNull { materials.itemsOf[it.unit.id] })
            }.sortedWith(compareBy({ it.at.toInstant() }, { it.accountingId }, { it.combination.id }))
    }

    private fun applyInsurance(materials: Materials, entries: List<Entry>) {
        for (entry in entries) {
            val insurance = entry.combination.patientHealthInsuranceId?.let(materials.insurances::getValue)
            val accidentRate = materials.liability.burdenRateOf(entry.combination, entry.date)
            entry.rate = when {
                accidentRate != null -> accidentRate
                insurance == null -> 10
                PatientLimitRules.isBurdenZeroOn(materials.exemptions, entry.date) -> 0
                else -> HealthInsurances.burdenRateOn(insurance, materials.patient.birthDate, entry.date)
            }
            entry.burden = entry.cost * BigDecimal(entry.rate).movePointLeft(1)
        }
    }

    /** 限度額適用認定があるとき、同じ月の外来の負担を上限までにする */
    private fun applyLimits(materials: Materials, entries: List<Entry>) {
        if (materials.applications.isEmpty()) return
        val insured = entries.filter { it.combination.patientHealthInsuranceId != null }
        val date = insured.lastOrNull()?.date ?: return
        val limits = materials.limitsOn(date)
        var cost = BigDecimal.ZERO
        var paid = BigDecimal.ZERO
        for (entry in insured) {
            cost += entry.cost
            limitOf(materials.patient, materials.applications, limits, entry.date)?.let { (limit, isMultiple) ->
                val most = limit.outpatientAmount ?: Calculators.highCostLimit(limit, cost, isMultiple)
                entry.limit = most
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
    private fun applySubsidies(materials: Materials, entries: List<Entry>) {
        val lastDate = entries.lastOrNull()?.date ?: return
        for (subsidy in materials.subsidies) {
            val name = subsidy.name
            val (used, unused) = entries.filter { materials.uses(it.combination, subsidy.id) }.partition { subsidy.burden.hasBenefit(visitOf(it), it.rate) }
            unused.forEach { it.subsidies += SubsidyCharge(name, false, it.counter) }
            val elsewhere = subsidy.elsewhere.filter { it.paidOn <= lastDate }.map { it.paidOn to it.amount }
            used.zip(subsidy.burden.calculate(used.map(::visitOf), elsewhere)).forEach { (entry, amount) ->
                entry.burden = amount.claim
                entry.counter = amount.counter
                entry.subsidies += SubsidyCharge(name, true, amount.counter)
                entry.collected[subsidy.id] = amount.counter
            }
        }
    }

    private fun visitOf(entry: Entry) = SubsidyVisit(entry.date, entry.cost, entry.burden, isFirstVisit = entry.isFirstVisit)
}
