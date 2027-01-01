package com.sunlightjetrans.kurasecon.medi.billing

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** 金額と点数の計算。端数処理は、ルールで定められた段階でだけ行う（NFR-025） */
object Calculators {
    private val TEN = BigDecimal.TEN
    private val YEN_PER_POINT = BigDecimal.TEN

    /** 一部保険外療養の開始日で、長期収載品の計算方法もこの日から変わる（C-027、C-028） */
    val NEW_SPECIAL_CHARGE_FROM: LocalDate = LocalDate.of(2027, 3, 1)

    /**
     * 薬剤の 1 単位（1 日分など）の点数。15 円を超えるときは、10 円またはその端数ごとに 1 点を足す。
     * 15 円以下は、投薬と注射（F200、G100）なら 1 点、ほかの部（処置、検査など）なら算定しない（BR-516）
     */
    fun medicinePoints(yen: BigDecimal, hasMinimum: Boolean = true): BigDecimal {
        if (yen.signum() == 0) return BigDecimal.ZERO
        if (yen <= BigDecimal(15)) return if (hasMinimum) BigDecimal.ONE else BigDecimal.ZERO
        return (yen - BigDecimal(15)).divide(TEN, 0, RoundingMode.CEILING) + BigDecimal.ONE
    }

    /** 窓口の一部負担金。10 円未満は四捨五入する */
    fun counterBurden(points: BigDecimal, burdenRate: Int): BigDecimal = roundToTen(medicalCost(points) * BigDecimal(burdenRate).movePointLeft(1))

    /** 1 点は 10 円（C-016） */
    fun medicalCost(points: BigDecimal): BigDecimal = points * YEN_PER_POINT

    fun roundToTen(yen: BigDecimal): BigDecimal = yen.divide(TEN, 0, RoundingMode.HALF_UP) * TEN
    fun roundToYen(yen: BigDecimal): BigDecimal = yen.setScale(0, RoundingMode.HALF_UP)

    /** 特別の料金の端数処理。10 円未満は 10 円に切り上げ、10 円以上は 10 円未満を四捨五入する（C-029） */
    fun roundSpecialCharge(yen: BigDecimal): BigDecimal = when {
        yen.signum() == 0 -> BigDecimal.ZERO
        yen < TEN -> TEN
        else -> roundToTen(yen)
    }

    /** 高額療養費の上限（C-026、BR-192）。医療費が基準を超えた分の 1% を加える */
    fun highCostLimit(limit: CopaymentLimit, medicalCost: BigDecimal, isMultiple: Boolean): BigDecimal {
        if (isMultiple && limit.multipleAmount != null) return limit.multipleAmount
        val threshold = limit.baseMedicalCost ?: return limit.baseAmount
        val excess = (medicalCost - threshold).max(BigDecimal.ZERO)
        return limit.baseAmount + roundToYen(excess.movePointLeft(2))
    }

    /** 期間ごとの日数。Ⅲを超えた日は出来高になる（BR-175） */
    data class DpcDays(val first: Int, val second: Int, val third: Int, val beyond: Int)

    /** 入院の何日目から何日目まで（両端を含む）を、入院期間Ⅰ・Ⅱ・Ⅲに分ける */
    fun dpcDays(classification: DpcClassification, fromDay: Int, toDay: Int): DpcDays {
        fun within(start: Int, end: Int) = (minOf(toDay, end) - maxOf(fromDay, start) + 1).coerceAtLeast(0)
        return DpcDays(
            within(1, classification.day1), within(classification.day1 + 1, classification.day2),
            within(classification.day2 + 1, classification.day3), within(classification.day3 + 1, Int.MAX_VALUE - 1),
        )
    }

    /** 1 か月の点数の合計に係数を掛けた後、1 点未満を四捨五入する（BR-177） */
    fun dpcPoints(classification: DpcClassification, days: DpcDays, coefficient: BigDecimal): BigDecimal {
        val sum = classification.points1.toLong() * days.first + classification.points2.toLong() * days.second + classification.points3.toLong() * days.third
        return (BigDecimal(sum) * coefficient).setScale(0, RoundingMode.HALF_UP)
    }
}

/** 処方の中の、特別の料金がかかる一つの薬 */
data class ChargedMedicine(
    /** 特別の料金の、1 単位あたりの額（四分の一の価格、または差額の二分の一） */
    val chargePrice: BigDecimal,
    /** 保険の計算に使う 1 単位あたりの価格 */
    val insuredPrice: BigDecimal,
    /** 1 日分（外用と頓服は 1 回の調剤分）の数量 */
    val quantityPerUnit: BigDecimal,
    /** 日数（外用と頓服は調剤の回数） */
    val units: Int,
)

object SpecialCharges {
    data class Charge(val rawAmount: BigDecimal, val amount: BigDecimal, val tax: BigDecimal) {
        val total get() = amount + tax
    }

    /** 対象薬を合計してから端数処理する（BR-160）。消費税は非課税（C-027） */
    fun otcSimilar(medicines: List<ChargedMedicine>): Charge {
        val raw = totalByQuantity(medicines)
        return Charge(raw, Calculators.roundSpecialCharge(raw), BigDecimal.ZERO)
    }

    /** 長期収載品。診療日で計算方法が変わる（BR-163、BR-164）。税率は百分率 */
    fun longListed(medicines: List<ChargedMedicine>, serviceDate: LocalDate, taxRate: Int): Charge {
        val raw: BigDecimal
        val amount: BigDecimal
        if (serviceDate < Calculators.NEW_SPECIAL_CHARGE_FROM) {
            raw = medicines.fold(BigDecimal.ZERO) { sum, it ->
                sum + Calculators.medicalCost(Calculators.medicinePoints(it.chargePrice * it.quantityPerUnit) * BigDecimal(it.units))
            }
            amount = raw
        } else {
            raw = totalByQuantity(medicines)
            amount = Calculators.roundSpecialCharge(raw)
        }
        return Charge(raw, amount, Calculators.roundToYen(amount * BigDecimal(taxRate).movePointLeft(2)))
    }

    private fun totalByQuantity(medicines: List<ChargedMedicine>) =
        medicines.fold(BigDecimal.ZERO) { sum, it -> sum + it.chargePrice * it.quantityPerUnit * BigDecimal(it.units) }

    /** 保険部分の点数。残りの価格を 1 日分の用量で点数に換算し、日数を掛ける */
    fun insuredPoints(medicine: ChargedMedicine): BigDecimal =
        Calculators.medicinePoints(medicine.insuredPrice * medicine.quantityPerUnit) * BigDecimal(medicine.units)
}
