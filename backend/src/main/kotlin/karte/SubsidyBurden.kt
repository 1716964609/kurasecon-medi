package com.sunlightjetrans.kurasecon.medi.karte

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

/** 公費を適用する 1 回の受診、または入院の 1 か月 */
data class SubsidyVisit(
    val date: LocalDate,
    /** 医療費（10 割）の額 */
    val medicalCost: BigDecimal,
    /** この公費を使う前の自己負担額。端数処理はまだしていない */
    val burden: BigDecimal,
    val isAfterHours: Boolean = false,
    /** 初診料を算定した受診か */
    val isFirstVisit: Boolean = false,
)

/** 窓口で徴収する額と、レセプトに書く額。端数処理が違うので、別々に計算する（BR-041） */
data class SubsidyAmount(val counter: BigDecimal, val claim: BigDecimal)

/** 一つの公費の、患者の自己負担額の計算 */
class SubsidyBurden(
    private val rules: List<PublicSubsidyBurdenRule>,
    private val isRefundLater: Boolean,
    /** 上限額管理票や生活保護の本人支払額など、患者ごとの 1 か月の上限 */
    private val patientLimit: BigDecimal? = null,
) {
    /** 1 日ごとに決まるルールか。入院でも、1 か月をまとめずに、日ごとに計算する */
    val isDaily: Boolean = rules.any { it.dailyLimit != null || it.monthlyDaysLimit != null || it.calculationType == PublicSubsidyBurdenRuleCalculationType.日上限 }

    /** 1 か月の中で積み上がる値 */
    private class Progress(var collected: BigDecimal, var benefit: BigDecimal = BigDecimal.ZERO) {
        val days = mutableSetOf<LocalDate>()
    }

    private class Day {
        var cost: BigDecimal = BigDecimal.ZERO
        var burden: BigDecimal = BigDecimal.ZERO
        var isFirstVisit = false
        var charged: BigDecimal = BigDecimal.ZERO
    }

    /**
     * 受診の順に、それぞれの自己負担額を返す。
     * [paidElsewhere] は、ほかの医療機関や入院で、同じ上限に向けて支払った額（日付と金額）。
     */
    fun calculate(visits: List<SubsidyVisit>, paidElsewhere: List<Pair<LocalDate, BigDecimal>> = emptyList()): List<SubsidyAmount> {
        val counter = run(visits, paidElsewhere) { rule, yen -> round(yen, rule?.counterRounding?.name ?: "10円未満四捨五入") }
        val claim = run(visits, paidElsewhere) { rule, yen -> round(yen, rule?.claimRounding?.name ?: "1円未満四捨五入") }
        return counter.zip(claim) { a, b -> SubsidyAmount(a, b) }
    }

    private fun run(
        visits: List<SubsidyVisit>,
        paidElsewhere: List<Pair<LocalDate, BigDecimal>>,
        round: (PublicSubsidyBurdenRule?, BigDecimal) -> BigDecimal,
    ): List<BigDecimal> {
        val months = mutableMapOf<YearMonth, Progress>()
        val days = mutableMapOf<Pair<LocalDate, Long>, Day>()
        return visits.map { visit ->
            val rule = ruleFor(visit)
            val month = YearMonth.from(visit.date)
            val progress = months.getOrPut(month) {
                Progress(paidElsewhere.filter { YearMonth.from(it.first) == month }.fold(BigDecimal.ZERO) { sum, it -> sum + it.second })
            }
            // 当てはまるルールがない区分では、公費の給付はない。償還払いでは、窓口でいったん全額を払う
            if (rule == null || isRefundLater) return@map round(rule, visit.burden)
            val day = days.getOrPut(visit.date to rule.id) { Day() }
            day.cost += visit.medicalCost
            day.burden += visit.burden
            day.isFirstVisit = day.isFirstVisit || visit.isFirstVisit
            // 同じ日の受診は合計してから上限と比べ、すでに徴収した額との差だけを徴収する
            val beforeToday = progress.collected - day.charged
            val total = round(rule, limited(rule, day, visit.date, progress, beforeToday))
            val amount = (total - day.charged).max(BigDecimal.ZERO)
            day.charged += amount
            progress.collected += amount
            if (day.charged.signum() > 0) progress.days += visit.date
            amount
        }
    }

    private fun limited(rule: PublicSubsidyBurdenRule, day: Day, date: LocalDate, progress: Progress, collectedBefore: BigDecimal): BigDecimal {
        val isFirstDayOfMonth = (progress.days - date).isEmpty()
        val base = when (rule.calculationType) {
            PublicSubsidyBurdenRuleCalculationType.負担なし -> BigDecimal.ZERO
            PublicSubsidyBurdenRuleCalculationType.月上限, PublicSubsidyBurdenRuleCalculationType.日上限 -> day.burden
            PublicSubsidyBurdenRuleCalculationType.初診時のみ -> if (day.isFirstVisit) day.burden else BigDecimal.ZERO
            PublicSubsidyBurdenRuleCalculationType.月初回のみ -> if (isFirstDayOfMonth) day.burden else BigDecimal.ZERO
            PublicSubsidyBurdenRuleCalculationType.定率と上限 -> day.burden.min(day.cost * BigDecimal(rule.burdenRate!!).movePointLeft(1))
            PublicSubsidyBurdenRuleCalculationType.医療費の分数 -> day.burden.min(
                (day.cost * BigDecimal(rule.burdenNumerator!!)).divide(BigDecimal(rule.burdenDenominator!!), 6, RoundingMode.HALF_UP),
            )
        }
        // 1 日の上限に達していない日も 1 日と数え、決められた日数を超えた日は徴収しない（BR-044）
        if (rule.monthlyDaysLimit != null && (progress.days - date).size >= rule.monthlyDaysLimit) return BigDecimal.ZERO
        val monthlyLimit = listOfNotNull(rule.monthlyLimit, patientLimit).minOrNull()
        var amount = base
        rule.dailyLimit?.let { amount = amount.min(it) }
        // 生活保護の本人支払額は、「負担なし」の制度でも患者が払う
        if (rule.calculationType == PublicSubsidyBurdenRuleCalculationType.負担なし && patientLimit != null) amount = day.burden
        monthlyLimit?.let { amount = amount.min((it - collectedBefore).max(BigDecimal.ZERO)) }
        // 現物給付の上限を超えた分は、患者が払う
        rule.benefitLimit?.let { amount = amount.max(day.burden - it) }
        return amount
    }

    /** BR-154：医療保険の負担割合（割）が、公費の負担割合より大きいときだけ、公費の給付がある */
    fun hasBenefit(visit: SubsidyVisit, insuranceRate: Int): Boolean {
        val rule = ruleFor(visit) ?: return false
        val rate = BigDecimal(insuranceRate).movePointLeft(1)
        return when (rule.calculationType) {
            PublicSubsidyBurdenRuleCalculationType.定率と上限 -> rate > BigDecimal(rule.burdenRate!!).movePointLeft(1)
            PublicSubsidyBurdenRuleCalculationType.医療費の分数 -> rate * BigDecimal(rule.burdenDenominator!!) > BigDecimal(rule.burdenNumerator!!)
            else -> rate.signum() > 0
        }
    }

    private fun ruleFor(visit: SubsidyVisit): PublicSubsidyBurdenRule? = rules.firstOrNull {
        when (it.timeCondition) {
            PublicSubsidyBurdenRuleTimeCondition.常に -> true
            PublicSubsidyBurdenRuleTimeCondition.時間内のみ -> !visit.isAfterHours
            PublicSubsidyBurdenRuleTimeCondition.時間外のみ -> visit.isAfterHours
        }
    }

    companion object {
        private fun round(yen: BigDecimal, method: String): BigDecimal = when (method) {
            "10円未満四捨五入" -> yen.setScale(-1, RoundingMode.HALF_UP).setScale(0)
            "1円未満四捨五入" -> yen.setScale(0, RoundingMode.HALF_UP)
            else -> yen
        }

        /** 患者の資格から、入外と所得区分に合うルールを選ぶ */
        fun of(patientSubsidy: PatientPublicSubsidy, isInpatient: Boolean): SubsidyBurden {
            val subsidy = PublicSubsidyTable.get(patientSubsidy.publicSubsidyId)
            val scope = if (isInpatient) PublicSubsidyBurdenRuleScope.入院 else PublicSubsidyBurdenRuleScope.外来
            val inScope = SubsidyRegistry.rulesOf(subsidy.id).filter { it.scope == scope || it.scope == PublicSubsidyBurdenRuleScope.入外通算 }
            val exact = inScope.filter { it.incomeCategory != null && it.incomeCategory == patientSubsidy.incomeCategory }
            val rules = exact.ifEmpty { inScope.filter { it.incomeCategory == null } }
            return SubsidyBurden(rules, subsidy.isRefundLater, patientSubsidy.ceilingAmount)
        }
    }
}
