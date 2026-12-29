package com.sunlightjetrans.henrypoc.billing

import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.Period
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.isValidOn
import com.sunlightjetrans.henrypoc.common.parseYearMonth
import com.sunlightjetrans.henrypoc.karte.Ward
import com.sunlightjetrans.henrypoc.karte.WardCensus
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
    private const val VALUE_PLACES = 3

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

    /** 病棟に受理されている施設基準の条件のうち、看護必要度のもの。種類（Ⅰ、Ⅱ）が病棟と同じものだけを計算する */
    fun calculateNursingNeeds(ward: Ward, yearMonth: String): List<FacilityCriterionResult> {
        val month = parseYearMonth(yearMonth)
        val notations = FacilityStandards.acceptedOn(WardCensus.sameWards(ward).map { it.id }, minOf(month.atEndOfMonth(), AppClock.today())).mapNotNull { it.notation }
        return criteriaOn(notations, month.atEndOfMonth()).mapNotNull { criterion -> nursingNeed(criterion, ward, month)?.let { save(criterion, ward.id, yearMonth, it, null) } }
    }

    fun nursingNeed(criterion: FacilityCriterion, ward: Ward, month: YearMonth): Figures? {
        val (type, index) = NEED.matchEntire(metricOf(criterion))?.destructured ?: return null
        val (from, to) = periodOf(criterion.periodType, month)
        val summary = NursingNeeds.summary(ward, from, to)
        if (summary.nursingNeedType?.name != type || summary.assessedDays == 0) return null
        val value = if (index.isEmpty()) summary.ratio else summary.index ?: return null
        return Figures(BigDecimal(summary.matchingDays), BigDecimal(summary.assessedDays), value)
    }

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

    /** 計算し直すと、前の結果を置き換える。選んだ対応は残す */
    fun save(criterion: FacilityCriterion, wardId: Long?, yearMonth: String, figures: Figures, judgement: FacilityCriterionResultJudgement?): FacilityCriterionResult {
        val value = round(criterion, figures.value)
        val old = resultOf(criterion.id, wardId, yearMonth)
        val record = FacilityCriterionResult(
            old?.id ?: 0, institutionId(), criterion.id, wardId, yearMonth, figures.numerator, figures.denominator, value,
            judgement ?: if (isMet(criterion, value)) FacilityCriterionResultJudgement.適合 else FacilityCriterionResultJudgement.不適合, old?.decision,
        )
        return if (old == null) FacilityCriterionResultTable.add(record) else FacilityCriterionResultTable.save(record)
    }
}
