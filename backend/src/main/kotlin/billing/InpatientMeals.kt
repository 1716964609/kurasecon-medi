package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.karte.Ages
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.Ward
import com.sunlightjetrans.kurasecon.medi.karte.WardWardType
import com.sunlightjetrans.kurasecon.medi.order.MealOrderDetail
import com.sunlightjetrans.kurasecon.medi.order.MealOrderDetailStartTiming
import com.sunlightjetrans.kurasecon.medi.order.Meals
import com.sunlightjetrans.kurasecon.medi.order.Order
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.or

/** ある日の 1 食 */
class MealServing(val order: Order, val detail: MealOrderDetail)

/** 食事と生活療養の費用（BR-183、C-035）。条件は保医発の「入院時食事療養費に係る食事療養及び入院時生活療養費に係る生活療養の実施上の留意事項」による */
class InpatientMeals(private val patient: Patient, private val date: LocalDate, private val ward: Ward?, private val notations: Set<String>) {
    /** (Ⅰ) は、届出をした病院だけが算定できる。届出の受理番号に付く「食」で見分ける */
    private val isFirstClass = "食" in notations

    /** 療養病床に入院する、65 歳になる日の月の翌月からの患者。転棟した日は、転棟先の病棟ですべての食事を計算する */
    val isLivingCare: Boolean = ward?.wardType == WardWardType.療養 && patient.birthDate != null && date >= Ages.dateOfTurning(patient.birthDate, 65).withDayOfMonth(1).plusMonths(1)

    private val fees: Map<MealFeeKind, MealFee> by lazy {
        MealFeeTable.list { MealFeeTable.incomeCategory.isNull() and isValidOn(MealFeeTable.effectiveFrom, MealFeeTable.effectiveTo, date) }.associateBy { it.kind }
    }

    private fun kindOf(serving: MealServing): MealFeeKind {
        val isTube = serving.detail.isOnlyTubeProduct
        return when {
            isLivingCare && isFirstClass -> if (isTube) MealFeeKind.`生活療養（Ⅰ）流動食のみ` else MealFeeKind.`生活療養（Ⅰ）`
            isLivingCare -> MealFeeKind.`生活療養（Ⅱ）`
            isFirstClass -> if (isTube) MealFeeKind.`食事（Ⅰ）流動食のみ` else MealFeeKind.`食事（Ⅰ）`
            else -> if (isTube) MealFeeKind.`食事（Ⅱ）流動食のみ` else MealFeeKind.`食事（Ⅱ）`
        }
    }

    /** 費用の種類ごとの、この日の回数。特別食と食堂は (Ⅰ) だけに加算し、流動食だけの食事に特別食は加算しない */
    fun countsOf(servings: List<MealServing>): Map<MealFeeKind, Int> = buildMap {
        servings.groupingBy(::kindOf).eachCount().forEach(::put)
        val special = servings.count { it.detail.specialDietKind != null && !it.detail.isOnlyTubeProduct }
        if (isFirstClass && special > 0) put(MealFeeKind.特別食, special)
        if (isFirstClass && servings.isNotEmpty() && DINING_ROOM in notations && ward?.wardType != WardWardType.療養) put(MealFeeKind.食堂, 1)
    }

    /** 生活療養の患者には、食事をしない日も、温度、照明、給水の費用がかかる */
    fun environment(): Map<MealFeeKind, Int> = if (isLivingCare) mapOf(MealFeeKind.`温度・照明・給水` to 1) else emptyMap()

    fun drafts(counts: Map<MealFeeKind, Int>): List<UnitDraft> = counts.mapNotNull { (kind, count) -> fees[kind]?.let { draft(it, count) } }

    /** 費用が登録されていない種類 */
    fun missing(counts: Map<MealFeeKind, Int>): List<MealFeeKind> = counts.keys.filter { it !in fees }

    private fun draft(fee: MealFee, count: Int) = UnitDraft(
        Categories.MEAL, count,
        listOf(CalculationItem(calculationUnitId = 0, mealFeeId = fee.id, unitPrice = fee.amount, quantity = BigDecimal.ONE, isBroughtIn = false, origin = CalculationItemOrigin.取り込み)),
    )

    companion object {
        const val DINING_ROOM = "食堂"
        private val PER_MEAL = MealFeeKind.entries - setOf(MealFeeKind.特別食, MealFeeKind.食堂, MealFeeKind.`温度・照明・給水`)

        /** 食事そのものの回数。加算は数えない */
        fun mealCount(counts: Map<MealFeeKind, Int>): Int = counts.filterKeys { it in PER_MEAL }.values.sum()

        /** その日に出す食事。同じ時点に二つのオーダーがあれば、後のものを使う */
        fun servingsOn(stay: Hospitalization, date: LocalDate, approved: Set<OrderStatus>): List<MealServing> {
            val orders = OrderTable.list {
                (OrderTable.hospitalizationId eq stay.id) and (OrderTable.kind eq OrderKind.食事) and (OrderTable.status inList approved) and
                    (OrderTable.startDate lessEq date) and (OrderTable.endDate.isNull() or (OrderTable.endDate greaterEq date))
            }
            val details = Meals.detailsOf(orders.map { it.id })
            return MealOrderDetailStartTiming.entries.mapNotNull { timing ->
                orders.map { MealServing(it, details.getValue(it.id)) }.lastOrNull { serving ->
                    val detail = serving.detail
                    (serving.order.startDate != date || detail.startTiming.ordinal <= timing.ordinal) &&
                        (serving.order.endDate != date || detail.endTiming == null || detail.endTiming.ordinal >= timing.ordinal)
                }
            }
        }
    }
}
