package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import java.math.BigDecimal
import java.math.RoundingMode

/** 1 点の単価と加算率 */
class StatementRates(val technicalUnitPrice: BigDecimal, val medicineUnitPrice: BigDecimal, val technicalRatePercent: Int) {
    private val factor = BigDecimal(100 + technicalRatePercent).movePointLeft(2)

    /** 加算率を掛けた額 */
    fun withRate(yen: BigDecimal): BigDecimal = yen * factor

    constructor(standard: AutoLiabilityStandard) : this(standard.technicalUnitPrice, standard.medicineUnitPrice, standard.technicalRatePercent)
}

/** 計算の式（BR-322）に入れる値。[other] は、加算率を掛けた後の額（BR-324） */
data class StatementBasis(val technicalPoints: Int = 0, val medicinePoints: Int = 0, val examination: BigDecimal = BigDecimal.ZERO, val other: BigDecimal = BigDecimal.ZERO) {
    operator fun plus(more: StatementBasis) = StatementBasis(technicalPoints + more.technicalPoints, medicinePoints + more.medicinePoints, examination + more.examination, other + more.other)

    /** A～D は丸めずに持つ */
    fun totals(rates: StatementRates) = StatementTotals(
        rates.withRate(BigDecimal(technicalPoints) * rates.technicalUnitPrice), BigDecimal(medicinePoints) * rates.medicineUnitPrice, rates.withRate(examination), other,
    )
}

/** 端数を処理する前の A～D。合計で 1 回だけ四捨五入する（BR-323） */
data class StatementTotals(val technical: BigDecimal, val medicine: BigDecimal, val examination: BigDecimal, val other: BigDecimal) {
    val total: BigDecimal = (technical + medicine + examination + other).setScale(0, RoundingMode.HALF_UP)
    fun rounded() = StatementAmounts(technical.yen(), medicine.yen(), examination.yen(), other.yen(), total)

    private fun BigDecimal.yen() = setScale(0, RoundingMode.HALF_UP)
}

@GraphQLDescription("自賠責の A～D と合計（円）。A～D は示すためだけに四捨五入した額で、合計は四捨五入する前の値から求める（BR-323）")
data class StatementAmounts(
    @GraphQLDescription("A 技術") val technical: BigDecimal, @GraphQLDescription("B 薬剤等") val medicine: BigDecimal, @GraphQLDescription("C 診察") val examination: BigDecimal,
    @GraphQLDescription("D その他と食事") val other: BigDecimal, @GraphQLDescription("合計") val total: BigDecimal,
)

/** 検算例（NFR-047）。1 は東京都医師会の手引きの記入例で、2～5 の点数は、外来管理加算のほかは架空の値 */
class StatementExample(val number: Int, val description: String, val rates: StatementRates, private val basis: (StatementRates) -> StatementBasis, val expected: StatementAmounts) {
    fun calculate(rates: StatementRates): StatementAmounts = basis(rates).totals(rates).rounded()

    companion object {
        private val STANDARD = StatementRates(BigDecimal("12"), BigDecimal("12"), 20)
        private val TAX_EXEMPT = StatementRates(BigDecimal("11.50"), BigDecimal("11.50"), 20)
        private fun yen(value: Int) = BigDecimal(value)
        private fun expected(technical: Int, medicine: Int, examination: Int, other: Int, total: Int) = StatementAmounts(yen(technical), yen(medicine), yen(examination), yen(other), yen(total))

        val ALL = listOf(
            StatementExample(1, "東京都医師会の手引きの記入例。技術 15,519 点、薬剤等 148 点、診察 10,120 円、その他 21,088 円", STANDARD, { StatementBasis(15519, 148, yen(10120), yen(21088)) }, expected(223474, 1776, 12144, 21088, 258482)),
            StatementExample(2, "外来の再診。再診料 1,430 円、再診時療養指導管理料 920 円、外来管理加算 52 点、薬剤 30 点", STANDARD, { StatementBasis(52, 30, yen(1430 + 920)) }, expected(749, 360, 2820, 0, 3929)),
            StatementExample(3, "四肢の処置。101 点の 1.5 倍を切り上げて 152 点、再診料 1,430 円", STANDARD, { StatementBasis(152, 0, yen(1430)) }, expected(2189, 0, 1716, 0, 3905)),
            StatementExample(
                4, "入院 10 日（2 週間以内）。入院基本料 1,000 点の 1.3 倍を 10 日、食事（Ⅰ）880 円を 27 食、初回入院時諸費用 2,000 円、文書料 8,000 円", STANDARD,
                { StatementBasis(13000, 0, BigDecimal.ZERO, it.withRate(yen(880 * 27)) + yen(2000 + 8000)) }, expected(187200, 0, 0, 38512, 225712),
            ),
            StatementExample(5, "端数が出る例。技術 331 点、薬剤等 77 点（非課税の医療機関の単価）", TAX_EXEMPT, { StatementBasis(331, 77) }, expected(4568, 886, 0, 0, 5453)),
        )
    }
}
