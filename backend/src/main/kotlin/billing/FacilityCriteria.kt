package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.karte.Ward
import com.sunlightjetrans.kurasecon.medi.karte.WardCensus
import com.sunlightjetrans.kurasecon.medi.karte.WardTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull

/** 施設基準の条件の計算。計算の方法は、条件の「分子と分母の定義」の 1 行目の名前で選ぶ */
object FacilityCriteria {
    private val NEED = Regex("看護必要度([ⅠⅡ])の割合(指数)?")
    private const val AVERAGE_STAY = "平均在院日数"
    private const val NIGHT_HOURS = "月平均夜勤時間"
    private const val VALUE_PLACES = 3
    private const val CALCULATION_PLACES = 10
    private const val MAX_TOLERATED_MONTHS = 3L

    class Figures(val numerator: BigDecimal, val denominator: BigDecimal, val value: BigDecimal)

    fun metricOf(criterion: FacilityCriterion): String = criterion.formula.lines().first().trim()

    /** 対象の月から見た、実績の期間 */
    fun periodOf(type: FacilityCriterionPeriodType, month: YearMonth): Pair<LocalDate, LocalDate> {
        fun last(months: Long) = month.minusMonths(months - 1).atDay(1) to month.atEndOfMonth()
        return when (type) {
            FacilityCriterionPeriodType.直近１月 -> last(1)
            FacilityCriterionPeriodType.直近３月 -> last(3)
            FacilityCriterionPeriodType.直近４月 -> last(4)
            FacilityCriterionPeriodType.直近６月 -> last(6)
            FacilityCriterionPeriodType.直近１年 -> last(12)
            FacilityCriterionPeriodType.`前年１～１２月` -> LocalDate.of(month.year - 1, 1, 1) to LocalDate.of(month.year - 1, 12, 31)
            FacilityCriterionPeriodType.前年度 -> (if (month.monthValue >= 4) month.year - 1 else month.year - 2).let { LocalDate.of(it, 4, 1) to LocalDate.of(it + 1, 3, 31) }
        }
    }

    fun criteriaOn(notations: Collection<String>, date: LocalDate): List<FacilityCriterion> = FacilityCriterionTable.list {
        (FacilityCriterionTable.notation inList notations) and isValidOn(FacilityCriterionTable.effectiveFrom, FacilityCriterionTable.effectiveTo, date)
    }

    /** 看護必要度のものだけを計算する。種類（Ⅰ、Ⅱ）が病棟の届出と同じものに限る */
    fun calculateNursingNeeds(ward: Ward, yearMonth: String): List<FacilityCriterionResult> {
        val month = parseYearMonth(yearMonth)
        val standards = FacilityStandards.acceptedOn(WardCensus.sameWards(ward).map { it.id }, minOf(month.atEndOfMonth(), AppClock.today()))
        return calculate(standards, month) { NEED.matches(metricOf(it)) }
    }

    /** 届け出ている施設基準の、すべての条件を計算する。計算できない条件は、前の結果をそのまま残す */
    fun calculateAll(yearMonth: String): List<FacilityCriterionResult> {
        val month = parseYearMonth(yearMonth)
        return calculate(FacilityStandards.acceptedOn(month.atEndOfMonth()), month) { true }
    }

    /** まだ届け出ていない施設基準の実績 */
    fun calculateFor(standard: FacilityStandard, month: YearMonth) = calculate(listOf(standard), month) { true }

    private fun calculate(standards: List<FacilityStandard>, month: YearMonth, isTarget: (FacilityCriterion) -> Boolean): List<FacilityCriterionResult> {
        val criteria = criteriaOn(standards.mapNotNull { it.notation }.distinct(), month.atEndOfMonth()).filter(isTarget).groupBy { it.notation }
        return standards.distinctBy { it.notation to it.wardId }.flatMap { standard ->
            val wards = if (standard.wardId == null) WardTable.listAll() else WardCensus.sameWards(WardTable.get(standard.wardId))
            criteria[standard.notation].orEmpty().mapNotNull { criterion -> figures(criterion, standard, wards, month)?.let { save(criterion, standard.wardId, month, it) } }
        }
    }

    private fun figures(criterion: FacilityCriterion, standard: FacilityStandard, wards: List<Ward>, month: YearMonth): Figures? {
        val (from, to) = periodOf(criterion.periodType, month)
        return when (metricOf(criterion)) {
            AVERAGE_STAY -> averageStay(wards, from, to)
            NIGHT_HOURS -> NursingStaffing.confirmed(wards.map { it.id }, month.toString())?.let { Figures(it.averageNightHours, BigDecimal.ONE, it.averageNightHours) }
            else -> if (standard.wardId == null) null else nursingNeed(criterion, wards.single { it.id == standard.wardId }, from, to)
        }
    }

    /** 出典：保医発 0305 第 7 号（令和 8 年 3 月 5 日）別添 6 の別紙 4 */
    private fun averageStay(wards: List<Ward>, from: LocalDate, to: LocalDate): Figures? {
        val turnover = WardCensus.turnover(wards.map { it.id }, from, to)
        val denominator = BigDecimal(turnover.entered + turnover.left).divide(BigDecimal(2))
        if (denominator.signum() == 0) return null
        return Figures(BigDecimal(turnover.patientDays), denominator, BigDecimal(turnover.patientDays).divide(denominator, CALCULATION_PLACES, RoundingMode.HALF_UP))
    }

    private fun nursingNeed(criterion: FacilityCriterion, ward: Ward, from: LocalDate, to: LocalDate): Figures? {
        val (type, index) = NEED.matchEntire(metricOf(criterion))?.destructured ?: return null
        if (!NursingNeeds.isTarget(ward)) return null
        val summary = NursingNeeds.summary(ward, from, to)
        if (summary.nursingNeedType?.name != type || summary.assessedDays == 0) return null
        val value = if (index.isEmpty()) summary.ratio else summary.index ?: return null
        return Figures(BigDecimal(summary.matchingDays), BigDecimal(summary.assessedDays), value)
    }

    /** 自動で計算できない条件は、職員が分子と分母を入れる。名前が「率」か「割合」で終わるものは百分率にする */
    fun enter(criterion: FacilityCriterion, wardId: Long?, month: YearMonth, numerator: BigDecimal, denominator: BigDecimal): FacilityCriterionResult {
        val isPercent = metricOf(criterion).let { it.endsWith("率") || it.endsWith("割合") }
        val value = (if (isPercent) numerator * BigDecimal(100) else numerator).divide(denominator, CALCULATION_PLACES, RoundingMode.HALF_UP)
        return save(criterion, wardId, month, Figures(numerator, denominator, value))
    }

    fun isAutomatic(criterion: FacilityCriterion): Boolean = metricOf(criterion).let { it == AVERAGE_STAY || it == NIGHT_HOURS || NEED.matches(it) }

    fun isMet(criterion: FacilityCriterion, value: BigDecimal): Boolean = when (criterion.comparison) {
        FacilityCriterionComparison.以上 -> value >= criterion.threshold
        FacilityCriterionComparison.以下 -> value <= criterion.threshold
        FacilityCriterionComparison.未満 -> value < criterion.threshold
    }

    /** 端数処理は、条件に決められたものだけを、整数に対して行う（NFR-025） */
    fun round(criterion: FacilityCriterion, value: BigDecimal): BigDecimal = when (criterion.rounding) {
        FacilityCriterionRounding.切上げ -> value.setScale(0, RoundingMode.CEILING)
        FacilityCriterionRounding.切捨て -> value.setScale(0, RoundingMode.FLOOR)
        FacilityCriterionRounding.四捨五入 -> value.setScale(0, RoundingMode.HALF_UP)
        FacilityCriterionRounding.なし -> value.setScale(VALUE_PLACES, RoundingMode.HALF_UP)
    }

    fun resultOf(criterionId: Long, wardId: Long?, yearMonth: String): FacilityCriterionResult? = FacilityCriterionResultTable.list {
        (FacilityCriterionResultTable.facilityCriterionId eq criterionId) and (FacilityCriterionResultTable.yearMonth eq yearMonth) and
            (wardId?.let { FacilityCriterionResultTable.wardId eq it } ?: FacilityCriterionResultTable.wardId.isNull())
    }.singleOrNull()

    /** 対象の月と、その前の 3 か月の結果 */
    fun recent(criterionIds: Collection<Long>, month: YearMonth): List<FacilityCriterionResult> {
        val months = (0L..MAX_TOLERATED_MONTHS).map { month.minusMonths(it).toString() }
        return FacilityCriterionResultTable.list { (FacilityCriterionResultTable.facilityCriterionId inList criterionIds) and (FacilityCriterionResultTable.yearMonth inList months) }
    }

    /** その月までに、続けて基準を満たさなかった月の数 */
    fun unmetMonths(results: List<FacilityCriterionResult>, month: YearMonth): Int {
        val unmet = results.filter { it.judgement != FacilityCriterionResultJudgement.適合 }.map { it.yearMonth }.toSet()
        return generateSequence(month) { it.minusMonths(1) }.takeWhile { it.toString() in unmet }.count()
    }

    /** BR-140：看護必要度には、一時的な変動の規定がない */
    fun toleratedMonths(criterion: FacilityCriterion): Int = if (NEED.matches(metricOf(criterion))) 0 else criterion.toleranceMonths ?: 0

    /** 基準値から 1 割までの値 */
    private fun isWithinTolerance(criterion: FacilityCriterion, value: BigDecimal): Boolean = when (criterion.comparison) {
        FacilityCriterionComparison.以上 -> value >= criterion.threshold * BigDecimal("0.9")
        FacilityCriterionComparison.以下 -> value <= criterion.threshold * BigDecimal("1.1")
        FacilityCriterionComparison.未満 -> value < criterion.threshold * BigDecimal("1.1")
    }

    /** 計算し直すと、前の結果を置き換える。選んだ対応は残す */
    private fun save(criterion: FacilityCriterion, wardId: Long?, month: YearMonth, figures: Figures): FacilityCriterionResult {
        val value = round(criterion, figures.value)
        val recent = recent(listOf(criterion.id), month).filter { it.wardId == wardId }
        val old = recent.singleOrNull { it.yearMonth == month.toString() }
        val judgement = when {
            isMet(criterion, value) -> FacilityCriterionResultJudgement.適合
            isWithinTolerance(criterion, value) && 1 + unmetMonths(recent, month.minusMonths(1)) <= toleratedMonths(criterion) -> FacilityCriterionResultJudgement.一時的変動
            else -> FacilityCriterionResultJudgement.不適合
        }
        val record = FacilityCriterionResult(
            old?.id ?: 0, institutionId(), criterion.id, wardId, month.toString(), figures.numerator, figures.denominator, value, judgement, old?.decision,
        )
        return if (old == null) FacilityCriterionResultTable.add(record) else FacilityCriterionResultTable.save(record)
    }
}
