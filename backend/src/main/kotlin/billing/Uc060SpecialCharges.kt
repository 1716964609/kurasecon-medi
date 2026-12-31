package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMaster
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderRpItemGenericSubstitution
import com.sunlightjetrans.kurasecon.medi.order.OrderScope
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.OrderViews
import com.sunlightjetrans.kurasecon.medi.order.OtcSimilarJudgementResult
import com.sunlightjetrans.kurasecon.medi.order.OtcSimilarMedicine
import com.sunlightjetrans.kurasecon.medi.order.OtcSimilars
import com.sunlightjetrans.kurasecon.medi.order.RpItemView
import java.math.BigDecimal
import java.time.LocalDate

/** 帳票とレセプトで、薬名の後に付ける印 */
val CalculationItemSpecialCharge.mark: String
    get() = when (this) {
        CalculationItemSpecialCharge.一部保険外療養 -> "（類）"
        CalculationItemSpecialCharge.長期収載品 -> "（選）"
    }

/** 名称にすでに印があれば、重ねて付けない */
fun CalculationItemSpecialCharge.markOn(name: String) = if (name.endsWith(mark)) name else name + mark

/** 特別の料金がかかる薬の、その日の価格 */
class SpecialPrices private constructor(private val prices: Map<Pair<CalculationItemSpecialCharge, String>, Price>, private val codeOf: (Long) -> String) {
    class Price(val chargePrice: BigDecimal, val insuredPrice: BigDecimal)

    fun of(item: CalculationItem): Price? = item.specialCharge?.let { kind -> item.medicineMasterId?.let { prices[kind to codeOf(it)] } }

    /** BR-165：「○」なら一部保険外療養だけを徴収する。それ以外で、患者が先発品を希望したときだけ、長期収載品の料金を徴収する */
    fun kindOf(view: RpItemView, code: String): CalculationItemSpecialCharge? = when {
        view.item.isBroughtIn -> null
        view.otcSimilarJudgement?.result == OtcSimilarJudgementResult.`○` -> CalculationItemSpecialCharge.一部保険外療養
        view.item.genericSubstitution == OrderRpItemGenericSubstitution.患者希望 -> CalculationItemSpecialCharge.長期収載品
        else -> null
    }?.takeIf { (it to code) in prices }

    /** 日付の違う会計をまとめて計算するときの価格。マスターを、日付ごとに読まない（NFR-005） */
    class History(items: Collection<CalculationItem>, private val medicines: Map<Long, MedicineMaster>) {
        private val codes = codesOf(items, medicines)
        private val otcSimilars = if (codes.isEmpty()) emptyList() else OtcSimilars.versionsOf(codes)
        private val longListed = if (codes.isEmpty()) emptyList() else SpecialChargeMedicines.versionsOf(codes)

        fun on(date: LocalDate) = SpecialPrices(
            pricesOf(
                otcSimilars.filter { (_, it) -> date >= OtcSimilars.STARTS_ON && date in Period(it.effectiveFrom, it.effectiveTo) }.toMap(),
                longListed.filter { (_, it) -> date in Period(it.effectiveFrom, it.effectiveTo) }.toMap(),
            ),
        ) { medicines.getValue(it).code }
    }

    companion object {
        val NONE = SpecialPrices(emptyMap()) { "" }

        private fun codesOf(items: Collection<CalculationItem>, medicines: Map<Long, MedicineMaster>) =
            items.filter { it.specialCharge != null }.mapNotNull { it.medicineMasterId }.map { medicines.getValue(it).code }.toSet()

        /** 保存した項目のうち、特別の料金がかかるものの価格 */
        fun of(items: Collection<CalculationItem>, medicines: Map<Long, MedicineMaster>, date: LocalDate): SpecialPrices {
            val codes = codesOf(items, medicines)
            return if (codes.isEmpty()) NONE else SpecialPrices(pricesOn(codes, date)) { medicines.getValue(it).code }
        }

        fun on(codes: Set<String>, date: LocalDate): SpecialPrices = SpecialPrices(pricesOn(codes, date)) { "" }

        private fun pricesOn(codes: Set<String>, date: LocalDate) = pricesOf(OtcSimilars.targetsOn(codes, date), SpecialChargeMedicines.longListedOn(codes, date))

        private fun pricesOf(otcSimilars: Map<String, OtcSimilarMedicine>, longListed: Map<String, LongListedMedicine>) =
            otcSimilars.map { (code, it) -> (CalculationItemSpecialCharge.一部保険外療養 to code) to Price(it.quarterPrice, it.insuredPrice) }.toMap() +
                longListed.map { (code, it) -> (CalculationItemSpecialCharge.長期収載品 to code) to Price(it.halfDifference, it.insuredPrice) }
    }
}

@GraphQLDescription("一つの処方の、特別の料金（BR-160、BR-163、BR-164）。高額療養費の合計には含めない（BR-166）")
data class SpecialChargeView(
    val kind: PartialUninsuredChargeKind,
    @GraphQLDescription("印の付いた薬名") val medicineNames: List<String>,
    @GraphQLDescription("端数処理前の合計") val rawAmount: BigDecimal,
    @GraphQLDescription("端数処理後の金額") val amount: BigDecimal,
    @GraphQLDescription("消費税。一部保険外療養は 0") val taxAmount: BigDecimal,
    @GraphQLDescription("患者から受け取る額（税込）") val total: BigDecimal,
)

object OutpatientSpecialCharges {
    /** 処方ごと、種類ごとに合計してから端数処理する（A2、C-029）。包括されて点数にならない薬では徴収しない（A3） */
    fun of(units: List<UnitWithItems>, masters: ItemMasters, date: LocalDate, prices: SpecialPrices = SpecialPrices.of(units.flatMap { it.items }, masters.medicines, date)): List<SpecialChargeView> {
        val calculator = PointCalculator(masters, emptyMap())
        val lines = units.flatMap { target -> target.items.filter { calculator.isCounted(target.unit, it) }.mapNotNull { item -> prices.of(item)?.let { Triple(target.unit, item, it) } } }
        return lines.groupBy { (unit, item) -> unit.costInvocationId to PartialUninsuredChargeKind.valueOf(item.specialCharge!!.name) }.map { (key, all) ->
            val medicines = all.map { (unit, item, price) -> ChargedMedicine(price.chargePrice, price.insuredPrice, item.quantity, unit.times) }
            val charge = when (key.second) {
                PartialUninsuredChargeKind.一部保険外療養 -> SpecialCharges.otcSimilar(medicines)
                PartialUninsuredChargeKind.長期収載品 -> SpecialCharges.longListed(medicines, date, CONSUMPTION_TAX_PERCENT)
            }
            SpecialChargeView(key.second, all.map { masters.nameOf(it.second) }, charge.rawAmount, charge.amount, charge.tax, charge.total)
        }
    }

    /** 会計を開く前の処方から求める（UC-034 A1）。院外処方では、薬局が徴収するので空になる（A1） */
    fun ofOrder(orderId: Long): List<SpecialChargeView> {
        val order = OrderTable.get(orderId)
        if (order.kind != OrderKind.処方) reject("処方のオーダーを選んでください")
        if (order.scope == OrderScope.入院) return emptyList()
        val date = order.startDate ?: AppClock.today()
        val drafts = OrderCosts(MasterCatalog(), date, PatientTable.get(order.patientId)) { emptySet() }.of(OrderViews.of(listOf(order))).getValue(orderId).units
        val units = drafts.map { draft -> UnitWithItems(CalculationUnit(0, null, null, 0, null, draft.categoryCode, CalculationUnitClaimType.自動, false, null, draft.times, 0), draft.items) }
        return of(units, ItemMasters.of(units.flatMap { it.items }), date)
    }
}

class SpecialChargeQuery : Query {
    @GraphQLDescription("UC-060、UC-034 A1：院内処方にかかる、一部保険外療養と長期収載品の特別の料金")
    fun prescriptionSpecialCharges(orderId: Long): List<SpecialChargeView> = OutpatientSpecialCharges.ofOrder(orderId)
}
