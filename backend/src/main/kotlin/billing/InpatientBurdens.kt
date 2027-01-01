package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLIgnore
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.isValidAfter
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.karte.HealthInsurances
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientLimitRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientPublicSubsidy
import com.sunlightjetrans.kurasecon.medi.karte.PatientPublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientSubsidies
import com.sunlightjetrans.kurasecon.medi.karte.PublicSubsidy
import com.sunlightjetrans.kurasecon.medi.karte.PublicSubsidyMealSubsidy
import com.sunlightjetrans.kurasecon.medi.karte.PublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.SubsidyBurden
import com.sunlightjetrans.kurasecon.medi.karte.SubsidyVisit
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull

@GraphQLDescription("入院 1 か月の、保険組合せごとの費用と自己負担額。月の途中で自院の単価が変わると、組合せが同じでも、単価ごとに分けて返す（BR-479）")
data class InpatientCharge(
    val insuranceCombinationId: Long,
    val insuranceName: String,
    @GraphQLDescription("DPC の包括の点数を含む") val points: Int,
    @GraphQLDescription("DPC の包括の点数と、退院月の調整") val dpcPoints: Int,
    @GraphQLDescription("医療費（10 割）") val medicalCost: BigDecimal,
    @GraphQLDescription("医療保険の負担割合（割）。医療保険がなければ 10、労災と、保険会社が払う自賠責は 0") val burdenRate: Int,
    @GraphQLDescription("診療月の高額療養費の上限額。限度額適用の登録がなければ空") val limitAmount: BigDecimal?,
    @GraphQLDescription("上限額で、自己負担を減らしたか") val isLimited: Boolean,
    val subsidies: List<SubsidyCharge>,
    @GraphQLDescription("1 点の額（円）。公的な保険では、その制度の額") val yenPerPoint: BigDecimal,
    @GraphQLDescription("保険診療の自己負担額") val insuranceAmount: BigDecimal,
    @GraphQLDescription("食事と生活療養の費用") val mealCost: BigDecimal,
    @GraphQLDescription("食事と生活療養の標準負担額") val mealAmount: BigDecimal,
    @GraphQLDescription("保険外の金額（税込）") val privateAmount: BigDecimal,
    @GraphQLDescription("事故の組合せのとき、A～D と払う人（UC-082）。自賠責の食事は D に入れ、mealCost と mealAmount は 0 にする。月の途中で支払方法が変わると、組合せが同じでも分けて返す") val accident: AccidentCharge? = null,
    /** 自院の単価の使い方。公的な保険を使う分では空（BR-479） */
    @get:GraphQLIgnore val selfPay: SelfPayUse? = null,
)

/** 1 か月の負担額と、計算できなかった理由 */
class InpatientBurden(val charges: List<InpatientCharge>, val problems: List<String>, val receiptBurdens: List<ReceiptBurden>) {
    val points = charges.sumOf { it.points }
    val dpcPoints = charges.sumOf { it.dpcPoints }
    val insuranceAmount = charges.fold(BigDecimal.ZERO) { sum, it -> sum + it.insuranceAmount }
    val mealAmount = charges.fold(BigDecimal.ZERO) { sum, it -> sum + it.mealAmount }
    val privateAmount = charges.fold(BigDecimal.ZERO) { sum, it -> sum + it.privateAmount }
    val total: BigDecimal = insuranceAmount + mealAmount + privateAmount
}

/** 入院の自己負担額。上限額と公費の上限は月ごとなので、同じ月の、前の入院の分も合わせて計算する */
object InpatientBurdens {
    /** 限度額適用の登録がない患者の、食事の標準負担額の区分 */
    const val STANDARD_CATEGORY = "一般"
    const val LONG_TERM = "（長期入院該当）"

    /** 一つのカレンダーの、一つの保険組合せの分 */
    private class Entry(val calendar: CostCalendar, val stay: Hospitalization, val combination: InsuranceCombination, val units: List<UnitWithItems>, val days: Map<Long, List<CalculationDailyCount>>, val dpcPoints: Int, institution: MedicalInstitution, val liability: LiabilityCosts, val prices: SelfPayPrices) {
        private val insured = units.filter { it.unit.categoryCode != Categories.NON_INSURED && it.unit.categoryCode != Categories.MEAL }
        val points = insured.sumOf { it.unit.points * it.unit.times } + dpcPoints
        /** 日ごとの点数。DPC の包括の点数は、費用のある日に等しく分ける */
        val pointsByDay: Map<LocalDate, BigDecimal> = insured.flatMap { target -> days[target.unit.id].orEmpty().map { it.serviceDate to BigDecimal(target.unit.points * it.count) } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.fold(BigDecimal.ZERO, BigDecimal::add) }.let { all ->
                if (dpcPoints == 0 || all.isEmpty()) all else all.mapValues { it.value + BigDecimal(dpcPoints).divide(BigDecimal(all.size), SCALE, RoundingMode.HALF_UP) }
            }.toSortedMap()

        /** この組合せを使った最後の日。負担割合と所得区分は、この日のものを使う */
        val date: LocalDate = units.flatMap { days[it.unit.id].orEmpty() }.maxOfOrNull { it.serviceDate } ?: YearMonth.parse(calendar.yearMonth).atEndOfMonth()
        val accident: AccidentCharge? = liability.chargeOf(combination, units, date)
        val isLiability = liability.isLiability(combination)
        /** 単価を選ぶ日。一つの分の中では、どの日も同じ単価になる */
        val serviceDates = (insured.flatMap { days[it.unit.id].orEmpty() }.filter { it.count > 0 }.map { it.serviceDate } + listOfNotNull(date.takeIf { dpcPoints != 0 })).toSet()
        var yenPerPoint: BigDecimal = yenPerPointOf(combination, institution, liability, date)
        var cost: BigDecimal = if (isLiability) accident?.amounts?.total ?: BigDecimal.ZERO else AccidentPrice.costOf(combination, BigDecimal(points), insured.fold(BigDecimal.ZERO) { sum, it -> sum + it.unit.feeAmount * BigDecimal(it.unit.times) }, institution, date)
        var rate = 10
        var burden: BigDecimal = BigDecimal.ZERO
        var counter: BigDecimal = BigDecimal.ZERO
        var limit: BigDecimal? = null
        var isLimited = false
        val subsidies = mutableListOf<SubsidyCharge>()

        /** 公費を使う前の、医療保険の負担額 */
        var insuredBurden: BigDecimal = BigDecimal.ZERO
        val collected = mutableMapOf<Long, BigDecimal>()
    }

    private const val SCALE = 6

    /** [usesBilled] を外すと、請求で使った単価ではなく、いまの単価で計算する */
    fun of(patient: Patient, calendar: CostCalendar, usesBilled: Boolean = true): InpatientBurden {
        val month = YearMonth.parse(calendar.yearMonth)
        val problems = mutableListOf<String>()
        val entries = entriesOf(patient, calendar, usesBilled)
        applyInsurance(patient, entries)
        applyLimits(patient, entries, month, problems)
        entries.forEach {
            it.insuredBurden = it.burden
            it.counter = if (it.isLiability) it.burden else Calculators.roundToTen(it.burden)
        }
        val links = InsuranceCombinationSubsidyTable.list { InsuranceCombinationSubsidyTable.insuranceCombinationId inList entries.map { it.combination.id }.toSet() }
            .groupBy({ it.insuranceCombinationId }, { it.patientPublicSubsidyId })
        val subsidies = InsuranceCombinations.inOrder(PatientPublicSubsidyTable.listByIds(links.values.flatten()).values.toList())
        val systems = PublicSubsidyTable.listByIds(subsidies.map { it.publicSubsidyId })
        applySubsidies(patient, entries, month, links, subsidies, systems)
        applySelfPay(entries)
        val meals = MealBurdens(patient, month, problems)
        val own = entries.filter { it.calendar.id == calendar.id }
        val masters = ItemMasters.of(own.flatMap { it.units }.flatMap { it.items })
        val charges = own.map { entry ->
            val used = links[entry.combination.id].orEmpty().map { id -> systems.getValue(subsidies.first { it.id == id }.publicSubsidyId) }
            val meal = if (entry.isLiability) BigDecimal.ZERO else meals.of(entry.units, entry.days, masters, entry.combination, used)
            // 患者の窓口負担を 0 円にするので、食事の標準負担額も保険会社の分に入れる（UC-087 A2）
            val isCovered = entry.liability.isCopaymentCovered(entry.combination, entry.date)
            InpatientCharge(
                entry.combination.id, entry.combination.name, entry.points, entry.dpcPoints, entry.cost, entry.rate, entry.limit, entry.isLimited, entry.subsidies, entry.yenPerPoint, if (isCovered) BigDecimal.ZERO else entry.counter,
                if (entry.isLiability) BigDecimal.ZERO else CostCalendarViews.mealAmountOf(entry.units), if (isCovered) BigDecimal.ZERO else meal, Invoices.privateAmountOf(entry.units, masters),
                if (isCovered) entry.accident?.copy(copayment = entry.counter + meal) else entry.accident,
                entry.prices.useOf(entry.combination.id, entry.calendar.id, entry.serviceDates),
            )
        }
        return InpatientBurden(charges, problems.distinct(), own.map { ReceiptBurden(it.combination.id, it.date, it.insuredBurden, it.isLimited, it.collected) })
    }

    /** 同じ患者の、同じ月のカレンダー。[calendar] の入院までを、入院した順に並べる */
    private fun entriesOf(patient: Patient, calendar: CostCalendar, usesBilled: Boolean): List<Entry> {
        val stays = Hospitalizations.ofPatient(patient.id).filter { it.admittedOn != null }.sortedWith(compareBy({ it.admittedOn }, { it.id })).let { all -> all.take(all.indexOfFirst { it.id == calendar.hospitalizationId } + 1) }
        val calendars = CostCalendarTable.list { (CostCalendarTable.hospitalizationId inList stays.map { it.id }) and (CostCalendarTable.yearMonth eq calendar.yearMonth) }.associateBy { it.hospitalizationId }
        val units = CalculationUnits.withItems(CalculationUnitTable.list { CalculationUnitTable.costCalendarId inList calendars.values.map { it.id } })
        val days = InpatientAccountings.countsOf(units.map { it.unit.id })
        val bundled = DpcCodings.pointsIn(stays.map { it.id }, calendar.yearMonth)
        val combinations = InsuranceCombinations.of(patient.id).map { it.record }.associateBy { it.id }
        val institution = MedicalInstitutionTable.get(institutionId())
        val month = YearMonth.parse(calendar.yearMonth)
        val liability = LiabilityCosts(units.map { combinations.getValue(it.unit.insuranceCombinationId) }.distinct(), units, month.atDay(1), month.atEndOfMonth())
        val prices = SelfPayPrices.of(combinations.values) { if (usesBilled) InvoiceSelfPayPrices.ofCalendars(calendars.values.map { it.id }) else emptyMap() }
        return stays.mapNotNull { stay -> calendars[stay.id]?.let { stay to it } }.flatMap { (stay, own) ->
            val groups = units.filter { it.unit.costCalendarId == own.id }.groupBy { it.unit.insuranceCombinationId }
            val points = bundled[stay.id] ?: 0
            val dpcCombination = if (points == 0) null else combinationForDpc(stay, own, groups.keys, combinations.values)
            (groups.keys + setOfNotNull(dpcCombination)).sorted().flatMap { id ->
                val combination = combinations.getValue(id)
                val parts = partsOf(combination, groups[id].orEmpty(), days, liability, own, prices)
                val shares = if (id != dpcCombination) parts.map { 0 } else if (prices.isSelfPay(id)) sharesOf(points, parts) else parts.indices.map { if (it == 0) points else 0 }
                parts.mapIndexed { i, (part, counts) -> Entry(own, stay, combination, part, counts, shares[i], institution, liability, prices) }
            }
        }
    }

    /** 一括対応と窓口で全額は同じ組合せを使うので、月の途中で変わると、払う人ごとに日を分ける（BR-325、BR-355）。自院の単価が変わるときも、単価ごとに分ける（BR-479） */
    private fun partsOf(combination: InsuranceCombination, units: List<UnitWithItems>, days: Map<Long, List<CalculationDailyCount>>, liability: LiabilityCosts, calendar: CostCalendar, prices: SelfPayPrices): List<Pair<List<UnitWithItems>, Map<Long, List<CalculationDailyCount>>>> {
        val dates = units.flatMap { days[it.unit.id].orEmpty() }.filter { it.count > 0 }.map { it.serviceDate }.distinct().sorted()
        val routes = when {
            combination.patientTrafficAccidentId != null -> dates.groupBy { liability.routeOn(combination, it)?.id }.values.toList()
            prices.isSelfPay(combination.id) -> dates.groupBy { prices.standardFor(combination.id, calendar.id, it)?.yenPerPoint?.stripTrailingZeros() }.values.toList()
            else -> emptyList()
        }
        if (routes.size <= 1) return listOf(units to days)
        return routes.map { own ->
            val counts = units.associate { target -> target.unit.id to days[target.unit.id].orEmpty().filter { it.serviceDate in own } }.filterValues { all -> all.any { it.count > 0 } }
            units.filter { it.unit.id in counts }.map { it.copy(unit = it.unit.copy(times = counts.getValue(it.unit.id).sumOf { day -> day.count })) } to counts
        }
    }

    /** 単価ごとに分けたとき、DPC の包括の点数を日数の割合で分ける。割り切れない点は、初めの分に足す */
    private fun sharesOf(points: Int, parts: List<Pair<List<UnitWithItems>, Map<Long, List<CalculationDailyCount>>>>): List<Int> {
        val lengths = parts.map { (units, days) -> units.flatMap { days[it.unit.id].orEmpty() }.filter { it.count > 0 }.map { it.serviceDate }.distinct().size }
        val all = lengths.sum()
        if (all == 0) return parts.indices.map { if (it == 0) points else 0 }
        val shares = lengths.map { points * it / all }
        return shares.mapIndexed { i, share -> if (i == 0) share + points - shares.sum() else share }
    }

    /** 公的な保険を使わない分は、自院の単価で全額を払う（BR-479）。最後に直すので、公的な保険の分の計算には影響しない */
    private fun applySelfPay(entries: List<Entry>) {
        for (entry in entries) {
            val standard = entry.prices.standardFor(entry.combination.id, entry.calendar.id, entry.date) ?: continue
            entry.yenPerPoint = standard.yenPerPoint
            entry.cost = BigDecimal(entry.points) * standard.yenPerPoint
            entry.rate = 10
            entry.burden = entry.cost
            entry.counter = Calculators.roundToTen(entry.cost)
            entry.limit = null
            entry.isLimited = false
        }
    }

    /** DPC の包括の点数は、その月の最後の日の保険で請求する。まだ何も取り込んでいなければ、組合せがないこともある */
    private fun combinationForDpc(stay: Hospitalization, calendar: CostCalendar, used: Set<Long>, all: Collection<InsuranceCombination>): Long? {
        val end = YearMonth.parse(calendar.yearMonth).atEndOfMonth()
        val rows = Hospitalizations.insurancesOf(listOf(stay.id))[stay.id].orEmpty()
        return DpcCodings.insuranceFor(rows, AccidentAccountings.liabilityOf(rows.map { it.insuranceCombinationId }), listOfNotNull(stay.dischargedOn, end).min()) ?: used.firstOrNull()
            ?: all.firstOrNull { it.isWithoutInsurance }?.id
    }

    private fun applyInsurance(patient: Patient, entries: List<Entry>) {
        val insurances = PatientHealthInsuranceTable.listByIds(entries.mapNotNull { it.combination.patientHealthInsuranceId })
        val exemptions = PatientLimitRules.exemptionsOf(patient.id)
        for (entry in entries) {
            val insurance = entry.combination.patientHealthInsuranceId?.let(insurances::getValue)
            val accidentRate = entry.liability.burdenRateOf(entry.combination, entry.date)
            entry.rate = when {
                accidentRate != null -> accidentRate
                insurance == null -> 10
                PatientLimitRules.isBurdenZeroOn(exemptions, entry.date) -> 0
                else -> HealthInsurances.burdenRateOn(insurance, patient.birthDate, entry.date)
            }
            entry.burden = entry.cost * BigDecimal(entry.rate).movePointLeft(1)
        }
    }

    /** 診療月の上限額（BR-192）を、保険ごとに、同じ月の入院の合計に適用する */
    private fun applyLimits(patient: Patient, entries: List<Entry>, month: YearMonth, problems: MutableList<String>) {
        val applications = PatientLimitRules.ceilingsOf(patient.id)
        if (applications.isEmpty()) return
        val limits = CopaymentLimitTable.list { isValidOn(CopaymentLimitTable.effectiveFrom, CopaymentLimitTable.effectiveTo, month.atDay(1)) }
        for (group in entries.filter { it.combination.patientHealthInsuranceId != null }.groupBy { it.combination.patientHealthInsuranceId }.values) {
            var cost = BigDecimal.ZERO
            var paid = BigDecimal.ZERO
            for (entry in group) {
                cost += entry.cost
                val application = PatientLimitRules.ceilingOn(applications, entry.date)
                val found = PatientBurdens.limitOf(patient, applications, limits, entry.date)
                if (application != null && found == null) problems += "$month の、所得区分「${application.incomeCategory}」の上限額が登録されていません"
                if (found != null) {
                    val limit = Calculators.highCostLimit(found.first, cost, found.second)
                    entry.limit = limit
                    val left = (limit - paid).max(BigDecimal.ZERO)
                    if (entry.burden > left) {
                        entry.burden = left
                        entry.isLimited = true
                    }
                }
                paid += entry.burden
            }
        }
    }

    private fun applySubsidies(patient: Patient, entries: List<Entry>, month: YearMonth, links: Map<Long, List<Long>>, subsidies: List<PatientPublicSubsidy>, systems: Map<Long, PublicSubsidy>) {
        val outpatient by lazy { PatientBurdens.collectedIn(patient, month) }
        for (subsidy in subsidies) {
            val rule = SubsidyBurden.of(subsidy, isInpatient = true)
            val name = systems.getValue(subsidy.publicSubsidyId).name
            val (used, unused) = entries.filter { subsidy.id in links[it.combination.id].orEmpty() }.partition { rule.hasBenefit(SubsidyVisit(it.date, it.cost, it.burden), it.rate) }
            unused.forEach { it.subsidies += SubsidyCharge(name, false, it.counter) }
            val visits = used.flatMap { entry -> visitsOf(entry, rule.isDaily).map { entry to it } }
            val elsewhere = PatientSubsidies.paymentsElsewhere(subsidy.id).map { it.paidOn to it.amount } + if (PatientSubsidies.isCombined(subsidy)) outpatient[subsidy.id].orEmpty() else emptyList()
            for ((entry, amounts) in visits.zip(rule.calculate(visits.map { it.second }, elsewhere)).groupBy({ it.first.first }, { it.second })) {
                entry.burden = amounts.fold(BigDecimal.ZERO) { sum, it -> sum + it.claim }
                entry.counter = amounts.fold(BigDecimal.ZERO) { sum, it -> sum + it.counter }
                entry.subsidies += SubsidyCharge(name, true, entry.counter)
                entry.collected[subsidy.id] = entry.counter
            }
        }
    }

    /** 1 日の上限がある公費では、自己負担額を、日ごとの点数の割合で分ける */
    private fun visitsOf(entry: Entry, isDaily: Boolean): List<SubsidyVisit> {
        val total = entry.pointsByDay.values.fold(BigDecimal.ZERO, BigDecimal::add)
        if (!isDaily || total.signum() == 0) return listOf(SubsidyVisit(entry.date, entry.cost, entry.burden))
        return entry.pointsByDay.map { (date, points) -> SubsidyVisit(date, Calculators.medicalCost(points), (entry.burden * points).divide(total, SCALE, RoundingMode.HALF_UP)) }
    }

    /** 食事と生活療養の標準負担額（BR-183）。1 食の金額は、所得区分ごとに食事のマスターにある */
    private class MealBurdens(patient: Patient, private val month: YearMonth, private val problems: MutableList<String>) {
        private val applications = PatientLimitRules.ceilingsOf(patient.id)
        private val rows by lazy { MealFeeTable.list { MealFeeTable.incomeCategory.isNotNull() and isValidAfter(MealFeeTable.effectiveTo, month.atDay(1).minusDays(1)) } }

        fun of(units: List<UnitWithItems>, days: Map<Long, List<CalculationDailyCount>>, masters: ItemMasters, combination: InsuranceCombination, subsidies: List<PublicSubsidy>): BigDecimal {
            if (combination.patientAccidentInsuranceId != null || subsidies.any { it.mealSubsidy == PublicSubsidyMealSubsidy.有 }) return BigDecimal.ZERO
            // 医療保険がなければ、費用の全額を払う
            val amount = if (combination.patientHealthInsuranceId == null) CostCalendarViews.mealAmountOf(units) else standard(units, days, masters)
            return Calculators.roundToYen(if (subsidies.any { it.mealSubsidy == PublicSubsidyMealSubsidy.半額 }) amount.divide(BigDecimal(2), 2, RoundingMode.HALF_UP) else amount)
        }

        private fun standard(units: List<UnitWithItems>, days: Map<Long, List<CalculationDailyCount>>, masters: ItemMasters): BigDecimal {
            var sum = BigDecimal.ZERO
            for (target in units.filter { it.unit.claimType != CalculationUnitClaimType.算定しない }) {
                for (item in target.items) {
                    val kind = item.mealFeeId?.let(masters.meals::getValue)?.kind ?: continue
                    // 特別食と食堂の費用は、患者に請求しない
                    if (kind == MealFeeKind.特別食 || kind == MealFeeKind.食堂) continue
                    for (day in days[target.unit.id].orEmpty()) sum += (rateOn(kind, day.serviceDate) ?: continue).min(item.unitPrice!!) * item.quantity * BigDecimal(day.count)
                }
            }
            return sum
        }

        private fun rateOn(kind: MealFeeKind, date: LocalDate): BigDecimal? {
            val application = PatientLimitRules.ceilingOn(applications, date)
            val category = (application?.incomeCategory?.name ?: STANDARD_CATEGORY) + if (application?.isLongTerm == true) LONG_TERM else ""
            val valid = rows.filter { it.incomeCategory == category && date in Period(it.effectiveFrom, it.effectiveTo) }.associateBy { it.kind }
            // 流動食だけの食事も、標準負担額は同じなので、別に登録がなければ、もとの食事の額を使う
            val row = valid[kind] ?: valid[BASE_KINDS[kind]]
            if (row == null) problems += "「$kind」の、所得区分「$category」の標準負担額が登録されていません"
            return row?.amount
        }
    }

    private val BASE_KINDS = mapOf(
        MealFeeKind.`食事（Ⅰ）流動食のみ` to MealFeeKind.`食事（Ⅰ）`, MealFeeKind.`食事（Ⅱ）流動食のみ` to MealFeeKind.`食事（Ⅱ）`, MealFeeKind.`生活療養（Ⅰ）流動食のみ` to MealFeeKind.`生活療養（Ⅰ）`,
    )
}
