package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMaster
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterPriceType
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterItemKind
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterPointType
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredService
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredServiceTable
import java.math.BigDecimal
import java.math.RoundingMode
import org.jetbrains.exposed.v1.core.inList

/** 算定単位と、その中の項目 */
data class UnitWithItems(val unit: CalculationUnit, val items: List<CalculationItem>) {
    /** BR-156：摘要欄にだけ送り、実日数に数えない */
    val isCommentOnly get() = items.isNotEmpty() && items.all { it.commentMasterId != null }
}

object CalculationUnits {
    fun withItems(units: List<CalculationUnit>): List<UnitWithItems> {
        val items = CalculationItemTable.list { CalculationItemTable.calculationUnitId inList units.map { it.id } }.groupBy { it.calculationUnitId }
        return units.map { UnitWithItems(it, items[it.id].orEmpty()) }
    }
}

/** 項目が指しているマスター */
class ItemMasters(
    val procedures: Map<Long, MedicalProcedureMaster>, val medicines: Map<Long, MedicineMaster>, val equipment: Map<Long, EquipmentMaster>,
    val comments: Map<Long, CommentMaster>, val services: Map<Long, NonInsuredService>, val meals: Map<Long, MealFee>,
    val accidentFees: Map<Long, AccidentFeeItem> = emptyMap(),
) {
    fun procedureOf(item: CalculationItem) = item.medicalProcedureMasterId?.let(procedures::getValue)

    fun feeOf(item: CalculationItem) = item.accidentFeeItemId?.let(accidentFees::getValue)

    /** 枚数や量で点数が変わる行為か */
    fun isStepped(item: CalculationItem) = procedureOf(item)?.isMeasured == true

    /** 労災と自賠責だけの項目に置き換えたものは、その項目の番号 */
    fun codeOf(item: CalculationItem): String? = feeOf(item)?.code ?: originalCodeOf(item)

    /** 置き換える前の、健康保険のコード */
    fun originalCodeOf(item: CalculationItem): String? =
        procedureOf(item)?.code ?: item.medicineMasterId?.let { medicines.getValue(it).code } ?: item.equipmentMasterId?.let { equipment.getValue(it).code } ?: item.commentMasterId?.let { comments.getValue(it).code }

    /** 特別の料金がかかる薬には、印を付ける（UC-060） */
    fun nameOf(item: CalculationItem): String =
        feeOf(item)?.name ?: procedureOf(item)?.name ?: item.medicineMasterId?.let { id -> medicines.getValue(id).name.let { item.specialCharge?.markOn(it) ?: it } } ?: item.equipmentMasterId?.let { equipment.getValue(it).name }
            ?: item.commentMasterId?.let { comments.getValue(it).text } ?: item.mealFeeId?.let { meals.getValue(it).kind.name } ?: services.getValue(item.nonInsuredServiceId!!).name

    companion object {
        fun of(items: Collection<CalculationItem>) = ItemMasters(
            MedicalProcedureMasterTable.listByIds(items.mapNotNull { it.medicalProcedureMasterId }), MedicineMasterTable.listByIds(items.mapNotNull { it.medicineMasterId }),
            EquipmentMasterTable.listByIds(items.mapNotNull { it.equipmentMasterId }), CommentMasterTable.listByIds(items.mapNotNull { it.commentMasterId }),
            NonInsuredServiceTable.listByIds(items.mapNotNull { it.nonInsuredServiceId }), MealFeeTable.listByIds(items.mapNotNull { it.mealFeeId }),
            AccidentFeeItemTable.listByIds(items.mapNotNull { it.accidentFeeItemId }.toSet()),
        )
    }
}

/** 診療行為ごとに、点数を変えるルール */
data class PointAdjustment(
    /** 準用する行為の点数 */
    val borrowedPoints: BigDecimal? = null,
    /** 掛ける割合（95 は 100 分の 95） */
    val ratePercents: List<Int> = emptyList(),
)

/** 包括を判定した後の、点数の計算（BR-153）。端数処理は、項目または薬剤料ごとに 1 回だけ行う */
class PointCalculator(private val masters: ItemMasters, private val adjustments: Map<String, PointAdjustment>, private val specials: SpecialPrices = SpecialPrices.NONE, private val accident: AccidentRates = AccidentRates.NONE) {
    private val rates = setOf(MedicalProcedureMasterPointType.割合加算, MedicalProcedureMasterPointType.割合減算)

    /** 合計を出した後に、足したり引いたりするもの */
    private val separate = rates + MedicalProcedureMasterPointType.減点

    fun isCounted(unit: CalculationUnit, item: CalculationItem): Boolean = Companion.isCounted(unit, item)

    /** 算定単位ごとの、1 回の点数。[includes] を渡すと、合計のうち、当てはまる項目の分だけを求める */
    fun pointsOf(units: List<UnitWithItems>, includes: (CalculationItem) -> Boolean = { true }): Map<Long, Int> {
        val bases = units.associate { it.unit.id to baseOf(it, AccidentRates.NONE, isOriginal = true) }
        return units.associate { target ->
            val own = bases.getValue(target.unit.id)
            // 前提になる行為が同じ算定単位になければ、同じ診療識別と保険の算定単位の合計に掛ける（多剤投与の減算など）
            val same by lazy { units.filter { it.unit.categoryCode == target.unit.categoryCode && it.unit.insuranceCombinationId == target.unit.insuranceCombinationId } }
            val whole by lazy { same.fold(BigDecimal.ZERO) { sum, it -> sum + bases.getValue(it.unit.id) * BigDecimal(it.unit.times) } }
            // 薬剤料の減算は、調剤料などには掛けない（BR-155）
            val medicines by lazy { same.fold(BigDecimal.ZERO) { sum, it -> sum + medicinePointsOf(it) * BigDecimal(it.unit.times) } }
            val percents = target.items.filter { isCounted(target.unit, it) && includes(it) }.mapNotNull(masters::procedureOf).filter { it.pointType in rates }
            val bySection = percents.groupBy { ratedItemsOf(target, it) }
            val inSection = bySection.filterKeys { it.isNotEmpty() }.entries.fold(BigDecimal.ZERO) { sum, (items, own) -> sum + changeOf(items, own) }
            val rated = inSection + bySection[emptyList()].orEmpty().fold(BigDecimal.ZERO) { sum, it ->
                // 割合は健保の点数に掛ける。労災の倍率は、時間外などの加算にだけ掛ける
                val base = if (own.signum() != 0) own else if (it.sectionCode == MEDICINE_FEE) medicines else whole
                val part = percentOf(base, it.points).let { part -> if (AccidentRates.isExtraHours(it)) accident.apply(target.unit, it, part) else part }
                if (it.pointType == MedicalProcedureMasterPointType.割合加算) sum + part else sum - part
            }
            val deducted = target.items.filter { isCounted(target.unit, it) && includes(it) }.mapNotNull { item -> masters.procedureOf(item)?.takeIf { it.pointType == MedicalProcedureMasterPointType.減点 }?.let { it.points * item.quantity } }.fold(BigDecimal.ZERO, BigDecimal::add)
            val points = baseOf(target.copy(items = target.items.filter(includes)), accident, isOriginal = false) + rated - deducted
            if (deducted.signum() > 0 && points.signum() < 0) reject("減点の項目は、引く元になる項目と同じ算定単位に入れてください", "BR-504")
            target.unit.id to points.intValueExact()
        }
    }

    /** 割合を掛ける項目（BR-529）。決めた区分か、自分と同じ区分の項目。通則の加算は入れない。同じ算定単位になければ空 */
    private fun ratedItemsOf(target: UnitWithItems, rate: MedicalProcedureMaster): List<CalculationItem> {
        val sections = rate.rateSections?.split(",")?.map { it.trim() } ?: listOfNotNull(rate.sectionCode)
        return target.items.filter { item ->
            isCounted(target.unit, item) && masters.procedureOf(item)?.let { it.sectionCode in sections && it.pointType !in separate && it.itemKind != MedicalProcedureMasterItemKind.通則加算 } == true
        }
    }

    /** 割合で増えるか減る点数。減算を先に掛け、端数は最後に 1 回だけ四捨五入する */
    private fun changeOf(items: List<CalculationItem>, percents: List<MedicalProcedureMaster>): BigDecimal {
        val (added, reduced) = percents.partition { it.pointType == MedicalProcedureMasterPointType.割合加算 }
        val full = items.fold(BigDecimal.ZERO) { sum, item -> sum + rawPointsOf(item, masters.procedureOf(item)!!) }
        val after = reduced.fold(full) { points, it -> points * (BigDecimal.ONE - it.points.movePointLeft(2)) } * (BigDecimal.ONE + added.fold(BigDecimal.ZERO) { sum, it -> sum + it.points.movePointLeft(2) })
        return after.setScale(0, RoundingMode.HALF_UP) - items.fold(BigDecimal.ZERO) { sum, item -> sum + pointsOf(item, masters.procedureOf(item)!!) }
    }

    private fun percentOf(points: BigDecimal, percent: BigDecimal) = (points * percent.movePointLeft(2)).setScale(0, RoundingMode.HALF_UP)

    /** 割合の行為を除いた点数。[isOriginal] なら、労災と自賠責の項目に置き換える前の、健康保険の点数 */
    private fun baseOf(target: UnitWithItems, accident: AccidentRates, isOriginal: Boolean): BigDecimal {
        val counted = target.items.filter { isCounted(target.unit, it) }
        val procedures = counted.filter { isOriginal || it.accidentFeeItemId == null }.mapNotNull { item -> masters.procedureOf(item)?.takeIf { it.pointType !in separate }?.let { item to it } }.fold(BigDecimal.ZERO) { sum, (item, procedure) ->
            val points = pointsOf(item, procedure)
            sum + if (procedure.pointType == MedicalProcedureMasterPointType.点数) accident.apply(target.unit, procedure, points) else points
        }
        val fees = if (isOriginal) BigDecimal.ZERO else counted.mapNotNull { item -> masters.feeOf(item)?.takeIf { it.valueType == AccidentFeeItemValueType.点数 }?.let { (it.value * item.quantity).setScale(0, RoundingMode.HALF_UP) } }.fold(BigDecimal.ZERO, BigDecimal::add)
        return procedures + fees + medicinePointsOf(target) + equipmentPoints(counted)
    }

    private fun medicinePointsOf(target: UnitWithItems): BigDecimal =
        Calculators.medicinePoints(yenOf(target.items.filter { isCounted(target.unit, it) }), hasMinimumPoint(target.unit.categoryCode))

    /** 15 円以下なので点数にならない薬（BR-516）。レセプトにも書かない */
    fun isTooCheap(target: UnitWithItems, item: CalculationItem): Boolean {
        if (item.medicineMasterId == null || hasMinimumPoint(target.unit.categoryCode)) return false
        return yenOf(target.items.filter { isCounted(target.unit, it) }).let { it.signum() > 0 && Calculators.medicinePoints(it, hasMinimum = false).signum() == 0 }
    }

    private fun yenOf(items: List<CalculationItem>): BigDecimal =
        items.mapNotNull { item -> item.medicineMasterId?.let { (specials.of(item)?.insuredPrice ?: masters.medicines.getValue(it).price) * item.quantity } }.fold(BigDecimal.ZERO, BigDecimal::add)

    /** 器材の価格を 10 円で割る。割合の加算（フィルムの乳幼児、酸素の補正率）と気圧は、同じ算定単位の器材の価格に掛けてから割る（BR-517） */
    private fun equipmentPoints(items: List<CalculationItem>): BigDecimal {
        val rows = items.mapNotNull { item -> item.equipmentMasterId?.let { item to masters.equipment.getValue(it) } }
        val (rates, priced) = rows.partition { (_, master) -> master.priceType in RATES }
        val prices = priced.map { (item, master) -> if (master.priceType == EquipmentMasterPriceType.購入価格) item.quantity else master.price * item.quantity }
        if (rates.isEmpty()) return prices.fold(BigDecimal.ZERO) { sum, yen -> sum + toPoints(yen) }
        val rated = rates.fold(prices.fold(BigDecimal.ZERO, BigDecimal::add)) { yen, (item, master) ->
            yen * if (master.priceType == EquipmentMasterPriceType.割合加算) BigDecimal.ONE + master.price.movePointLeft(2) else item.quantity
        }
        // 酸素の価格は、補正率を掛けた後に、1 円未満を四捨五入する（J201）
        val hasPurchased = priced.any { (_, master) -> master.priceType == EquipmentMasterPriceType.購入価格 }
        return toPoints(if (hasPurchased) Calculators.roundToYen(rated) else rated)
    }

    private fun pointsOf(item: CalculationItem, procedure: MedicalProcedureMaster): BigDecimal = rawPointsOf(item, procedure).setScale(0, RoundingMode.HALF_UP)

    /** 端数を残した点数 */
    private fun rawPointsOf(item: CalculationItem, procedure: MedicalProcedureMaster): BigDecimal {
        if (procedure.pointType == MedicalProcedureMasterPointType.金額) return toPoints(procedure.points * item.quantity)
        // 購入価格などから求める項目は、職員が数量に点数を入れる（BR-511）
        if (procedure.pointType == MedicalProcedureMasterPointType.手入力) return item.quantity
        val adjustment = adjustments[procedure.code] ?: PointAdjustment()
        val full = if (procedure.stepSize != null && adjustment.borrowedPoints == null) steppedPoints(procedure, item.quantity) else (adjustment.borrowedPoints ?: procedure.points) * item.quantity
        return (adjustment.ratePercents + listOfNotNull(item.ratePercent)).fold(full) { points, percent -> points * BigDecimal(percent).movePointLeft(2) }
    }

    /** 数量で点数が変わる行為（docs/score-references.md の第 2 節）。端数は残し、項目の最後に四捨五入する */
    private fun steppedPoints(procedure: MedicalProcedureMaster, quantity: BigDecimal): BigDecimal {
        val from = BigDecimal(procedure.stepFrom!!)
        val counted = quantity.min(BigDecimal(procedure.stepTo!!))
        if (counted <= from) return procedure.points
        return procedure.points + (counted - from).divide(BigDecimal(procedure.stepSize!!), 0, RoundingMode.CEILING) * procedure.stepPoints!!
    }

    /** 材料の価格を 10 円で割り、1 点未満を四捨五入する */
    private fun toPoints(yen: BigDecimal) = yen.divide(BigDecimal.TEN, 0, RoundingMode.HALF_UP)

    companion object {
        /** 投薬の薬剤料の区分番号 */
        private const val MEDICINE_FEE = "F200"
        private val RATES = setOf(EquipmentMasterPriceType.割合加算, EquipmentMasterPriceType.乗算割合)

        /** 15 円以下の薬でも 1 点になるのは、投薬（20 番台）と注射（30 番台） */
        private fun hasMinimumPoint(categoryCode: String) = categoryCode.take(1) in setOf("2", "3")

        /** 包括されず、点数や金額に入れるか */
        fun isCounted(unit: CalculationUnit, item: CalculationItem): Boolean = when (unit.claimType) {
            CalculationUnitClaimType.算定しない, CalculationUnitClaimType.入院料に包括 -> false
            CalculationUnitClaimType.常に出来高 -> !item.isBroughtIn
            CalculationUnitClaimType.自動 -> !item.isBroughtIn && (item.bundledBy == null || item.bundledBy == CalculationItemBundledBy.なし)
        }
    }
}
