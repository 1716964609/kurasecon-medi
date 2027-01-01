package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** 労災の診療費の単価（BR-212） */
object AccidentPrice {
    private val STANDARD = BigDecimal("12")
    private val TAX_EXEMPT = BigDecimal("11.50")

    fun isTaxExemptOn(institution: MedicalInstitution, date: LocalDate) = institution.isTaxExempt && (institution.taxExemptFrom == null || institution.taxExemptFrom <= date)

    /** 1 点の単価。自賠責の基準でも同じ値を使う（BR-307） */
    fun unitPriceOn(institution: MedicalInstitution, date: LocalDate): BigDecimal = if (isTaxExemptOn(institution, date)) TAX_EXEMPT else STANDARD

    /** 1 円未満は切り捨てる（国等の債権債務等の金額の端数計算に関する法律） */
    fun yen(points: BigDecimal, isTaxExempt: Boolean): BigDecimal = (points * if (isTaxExempt) TAX_EXEMPT else STANDARD).setScale(0, RoundingMode.DOWN)

    /** 医療費（10 割）。労災でなければ 1 点 10 円。[feeAmount] は、単価を掛けない金額の項目（BR-368） */
    fun costOf(combination: InsuranceCombination, points: BigDecimal, feeAmount: BigDecimal, institution: MedicalInstitution, date: LocalDate): BigDecimal =
        if (combination.patientAccidentInsuranceId == null) Calculators.medicalCost(points) else yen(points, isTaxExemptOn(institution, date)) + feeAmount
}

/** 示すための、1 点の額。自賠責は、加算率を掛ける前の、技術の単価 */
internal fun yenPerPointOf(combination: InsuranceCombination, institution: MedicalInstitution, liability: LiabilityCosts, date: LocalDate): BigDecimal = when {
    liability.isLiability(combination) -> liability.standardOn(date)?.technicalUnitPrice ?: AccidentPrice.unitPriceOn(institution, date)
    combination.patientAccidentInsuranceId != null -> AccidentPrice.unitPriceOn(institution, date)
    else -> Calculators.medicalCost(BigDecimal.ONE)
}

/** 労災の点数の倍率（BR-214）。自賠責にも同じものを使う（BR-321）。項目ごとの健保の点数を求めた後に掛け、その場で 1 点単位にする（NFR-025） */
class AccidentRates private constructor(private val combinationIds: Set<Long>, private val dayNumber: Int?) {
    /** 四肢と手は 1 点未満を切り上げ、入院基本料は四捨五入する */
    fun apply(unit: CalculationUnit, procedure: MedicalProcedureMaster, points: BigDecimal): BigDecimal = when {
        unit.insuranceCombinationId !in combinationIds -> points
        unit.accidentSite != null -> (points * SITES.getValue(unit.accidentSite)).setScale(0, RoundingMode.CEILING)
        dayNumber != null && isBasicWardFee(procedure) -> (points * if (dayNumber <= EARLY_DAYS) EARLY else LATER).setScale(0, RoundingMode.HALF_UP)
        else -> points
    }

    companion object {
        val NONE = AccidentRates(emptySet(), null)
        private const val EARLY_DAYS = 14
        private val EARLY = BigDecimal("1.30")
        private val LATER = BigDecimal("1.01")
        private val SITES = mapOf(CalculationUnitAccidentSite.四肢 to BigDecimal("1.5"), CalculationUnitAccidentSite.手 to BigDecimal("2"))
        private const val SURGERY = "50"
        private val ALLOWED = mapOf(
            CalculationUnitAccidentSite.四肢 to setOf(Categories.TREATMENT, SURGERY, Categories.OTHER), CalculationUnitAccidentSite.手 to setOf(Categories.TREATMENT, SURGERY),
        )
        private val BASIC_WARD_FEE = Regex("A10[0-9].*")
        private val EXTRA_HOURS = Regex("時間外|休日|深夜")

        fun isExtraHours(procedure: MedicalProcedureMaster) = EXTRA_HOURS.containsMatchIn(procedure.name)

        /** 点数表の第 1 章第 2 部第 1 節。入院の期間などに応じた加算は含まない */
        private fun isBasicWardFee(procedure: MedicalProcedureMaster) = procedure.sectionCode?.matches(BASIC_WARD_FEE) == true && "加算" !in procedure.name

        fun of(units: List<CalculationUnit>, dayNumber: Int?): AccidentRates {
            val combinations = InsuranceCombinationTable.listByIds(units.map { it.insuranceCombinationId }.toSet()).values
            return AccidentRates(combinations.filter { AccidentSystem.of(it) != null }.map { it.id }.toSet(), dayNumber)
        }

        /** 算定単位を変えた後の部位。労災でなくなるか、対象の診療識別でなくなれば消す */
        fun siteOf(unit: CalculationUnit, requested: CalculationUnitAccidentSite?, isCleared: Boolean, combinationId: Long?, categoryCode: String?): CalculationUnitAccidentSite? {
            val site = requested ?: unit.accidentSite?.takeUnless { isCleared } ?: return null
            val isAccident = AccidentSystem.of(InsuranceCombinationTable.get(combinationId ?: unit.insuranceCombinationId)) != null
            val isAllowed = isAccident && (categoryCode ?: unit.categoryCode) in ALLOWED.getValue(site)
            if (requested != null && !isAllowed) reject("労災の倍率は、労災と自賠責の処置、手術、リハビリにだけ付けられます。「手」は、処置と手術だけです", "BR-214")
            return site.takeIf { isAllowed }
        }
    }
}
