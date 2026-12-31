package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRoute
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteCopaymentPayer
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteMethod
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombination
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import com.sunlightjetrans.kurasecon.medi.karte.period
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.or

@GraphQLDescription("事故の組合せの、計算の内訳と、払う人（UC-082）")
data class AccidentCharge(
    val trafficAccidentId: Long,
    @GraphQLDescription("診療した日の支払方法。期間の外なら空") val method: AccidentPaymentRouteMethod?,
    @GraphQLDescription("払う人。保険会社の名称、「患者」、「労災保険」のどれか。決まっていなければ空（BR-325）") val payer: String?,
    @GraphQLDescription("自賠責の基準で計算した、技術と薬剤等の点数。健康保険と労災では空") val technicalPoints: Int?, val medicinePoints: Int?,
    @GraphQLDescription("自賠責の基準で計算した A～D と合計。健康保険と労災、計算基準がないときは空（BR-322、BR-323）") val amounts: StatementAmounts?,
    @GraphQLDescription("支払方法の期間") val paymentRouteId: Long? = null,
    @GraphQLDescription("健康保険の一部負担金のうち、保険会社が患者の代わりに払う額。患者が払うときは空（UC-087 A2）") val copayment: BigDecimal? = null,
)

/** 明細書の欄の決め方（BR-308）。例外の登録があれば、初期値より優先し、診療行為の指定を区分番号の指定より優先する */
class StatementColumns private constructor(private val procedures: Map<String, StatementColumn>, private val equipment: Map<String, StatementColumn>, private val sections: Map<String, StatementColumn>) {
    fun of(item: CalculationItem, masters: ItemMasters): StatementColumn? {
        val fee = masters.feeOf(item)
        val procedure = masters.procedureOf(item)
        return when {
            item.commentMasterId != null || item.nonInsuredServiceId != null -> null
            item.mealFeeId != null -> StatementColumn.食事
            fee != null -> fee.statementColumn ?: if (fee.valueType == AccidentFeeItemValueType.点数) StatementColumn.技術 else StatementColumn.その他
            procedure != null -> procedures[procedure.code] ?: procedure.sectionCode?.let(sections::get) ?: if (FIXING_BELT in procedure.name) StatementColumn.薬剤等 else StatementColumn.技術
            item.equipmentMasterId != null -> equipment[masters.equipment.getValue(item.equipmentMasterId).code] ?: StatementColumn.薬剤等
            else -> StatementColumn.薬剤等
        }
    }

    companion object {
        private const val FIXING_BELT = "固定帯加算"

        /** 点数の項目と、金額の項目で、選べる欄が違う。式の中で点数と金額を混ぜないため（BR-322） */
        fun allowedFor(item: CalculationItem, masters: ItemMasters): Set<StatementColumn> = when {
            item.commentMasterId != null || item.nonInsuredServiceId != null -> emptySet()
            item.mealFeeId != null || masters.feeOf(item)?.valueType == AccidentFeeItemValueType.金額 -> setOf(StatementColumn.診察, StatementColumn.その他, StatementColumn.食事)
            else -> setOf(StatementColumn.技術, StatementColumn.薬剤等)
        }

        fun on(date: LocalDate): StatementColumns {
            val classes = AutoLiabilityStandards.on(date)?.let { standard -> AutoLiabilityItemClassTable.list { AutoLiabilityItemClassTable.autoLiabilityStandardId eq standard.id } }.orEmpty()
            val procedures = MedicalProcedureMasterTable.listByIds(classes.mapNotNull { it.medicalProcedureMasterId }.toSet())
            val equipment = EquipmentMasterTable.listByIds(classes.mapNotNull { it.equipmentMasterId }.toSet())
            return StatementColumns(
                classes.mapNotNull { row -> row.medicalProcedureMasterId?.let { procedures.getValue(it).code to row.statementColumn } }.toMap(),
                classes.mapNotNull { row -> row.equipmentMasterId?.let { equipment.getValue(it).code to row.statementColumn } }.toMap(),
                classes.mapNotNull { row -> row.sectionCode?.let { it to row.statementColumn } }.toMap(),
            )
        }
    }
}

/**
 * 自賠責の基準での計算（BR-321～BR-326）。点数は算定単位に保存したものを使い、金額の項目は 1 回の額から求める。
 * 期間の分をまとめて 1 回だけ読むので、会計ごとの計算では読まない（NFR-005）
 */
class LiabilityCosts(combinations: Collection<InsuranceCombination>, units: Collection<UnitWithItems>, from: LocalDate, to: LocalDate) {
    private val own = combinations.filter { AccidentSystem.of(it) == AccidentSystem.自賠責 }.map { it.id }.toSet()
    private val fees = if (own.isEmpty()) emptyMap() else AccidentFeeItemTable.listByIds(units.filter { it.unit.insuranceCombinationId in own }.flatMap { it.items }.mapNotNull { it.accidentFeeItemId }.toSet())
    private val standards = if (own.isEmpty()) emptyList() else AutoLiabilityStandardTable.list {
        (AutoLiabilityStandardTable.validFrom lessEq to) and (AutoLiabilityStandardTable.validTo.isNull() or (AutoLiabilityStandardTable.validTo greaterEq from))
    }
    private val accidents = combinations.mapNotNull { it.patientTrafficAccidentId }.toSet()
    private val routes = TrafficAccidents.routesOf(accidents)
    private val insurerNames = if (accidents.isEmpty()) emptyMap() else TrafficAccidents.insurersOf(accidents).associate { it.accidentInsurer.id to it.autoInsurer.name }

    fun standardOn(date: LocalDate): AutoLiabilityStandard? = standards.firstOrNull { date in Period(it.validFrom, it.validTo) }

    fun routeOn(combination: InsuranceCombination, date: LocalDate): AccidentPaymentRoute? =
        combination.patientTrafficAccidentId?.let { id -> routes[id].orEmpty().firstOrNull { date in it.period && it.insuranceCombinationId == combination.id } }

    fun isLiability(combination: InsuranceCombination) = combination.id in own

    /** 端数を処理する前の額。基準がまだ登録されていなければ空 */
    fun totalsOf(units: List<UnitWithItems>, date: LocalDate): StatementTotals? = standardOn(date)?.let { StatementRates(it) }?.let { basisOf(units, it).totals(it) }

    fun basisOf(units: List<UnitWithItems>, rates: StatementRates): StatementBasis = units.filter { it.unit.categoryCode != Categories.NON_INSURED }.fold(StatementBasis()) { sum, (unit, items) ->
        val times = BigDecimal(unit.times)
        fun yenOf(isIncluded: (CalculationItem) -> Boolean) = items.filter { it.unitPrice != null && PointCalculator.isCounted(unit, it) && (it.mealFeeId != null || fees[it.accidentFeeItemId]?.valueType == AccidentFeeItemValueType.金額) && isIncluded(it) }
            .fold(BigDecimal.ZERO) { all, it -> all + it.unitPrice!! * it.quantity * times }
        val rated = yenOf { it.statementColumn != StatementColumn.診察 && usesRate(it) }
        val flat = yenOf { it.statementColumn != StatementColumn.診察 && !usesRate(it) }
        sum + StatementBasis((unit.points - unit.medicinePoints) * unit.times, unit.medicinePoints * unit.times, yenOf { it.statementColumn == StatementColumn.診察 }, rates.withRate(rated) + flat)
    }

    /** 食事と室料には加算率を掛け、初回入院時諸費用には掛けない（BR-324） */
    private fun usesRate(item: CalculationItem) = item.accidentFeeItemId?.let { fees.getValue(it).usesTechnicalRate } ?: true

    /** 健康保険の一部負担金を、保険会社が払うか（UC-087 A2）。上限額もレセプトも、患者が払うときと同じに計算し、最後に請求する相手だけを変える */
    fun isCopaymentCovered(combination: InsuranceCombination, date: LocalDate) = combination.patientHealthInsuranceId != null && routeOn(combination, date)?.copaymentPayer == AccidentPaymentRouteCopaymentPayer.保険会社

    /** 患者が払う割合（割）。事故でないものと健康保険では空にして、ふだんの負担割合を使う（BR-325、BR-354） */
    fun burdenRateOf(combination: InsuranceCombination, date: LocalDate): Int? {
        val route = routeOn(combination, date)
        return when {
            combination.patientAccidentInsuranceId != null -> 0
            isLiability(combination) -> if (route?.method == AccidentPaymentRouteMethod.一括対応) 0 else 10
            else -> null
        }
    }

    fun chargeOf(combination: InsuranceCombination, units: List<UnitWithItems>, date: LocalDate): AccidentCharge? {
        val accidentId = combination.patientTrafficAccidentId ?: return null
        val route = routeOn(combination, date)
        val payer = when (route?.method) {
            null, AccidentPaymentRouteMethod.確認中 -> null
            AccidentPaymentRouteMethod.労災 -> "労災保険"
            AccidentPaymentRouteMethod.窓口で全額 -> "患者"
            else -> route.trafficAccidentInsurerId?.let(insurerNames::get) ?: "患者"
        }
        if (!isLiability(combination)) return AccidentCharge(accidentId, route?.method, payer, null, null, null, route?.id)
        val counted = units.filter { it.unit.categoryCode != Categories.NON_INSURED }
        return AccidentCharge(
            accidentId, route?.method, payer, counted.sumOf { (it.unit.points - it.unit.medicinePoints) * it.unit.times }, counted.sumOf { it.unit.medicinePoints * it.unit.times }, totalsOf(units, date)?.rounded(), route?.id,
        )
    }
}
