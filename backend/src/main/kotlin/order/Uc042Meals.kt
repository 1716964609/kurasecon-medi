package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientDiseaseTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.notInList

@GraphQLDescription("入院中の食事。入院する前から出せる")
data class MealOrderInput(
    @GraphQLDescription("開始日の、どの食事から始めるか") val startTiming: MealOrderDetailStartTiming,
    val endDate: LocalDate? = null,
    @GraphQLDescription("終了日の、どの食事まで続けるか") val endTiming: MealOrderDetailEndTiming? = null,
    @GraphQLDescription("治療食の項目。項目は mealItems で一覧できる") val dietItemId: Long? = null,
    @GraphQLDescription("特別食加算の種類（BR-107、BR-263）") val specialDietKind: MealOrderDetailSpecialDietKind? = null,
    @GraphQLDescription("特別食加算の根拠になる傷病名") val specialDietDiseaseId: Long? = null,
    @GraphQLDescription("市販の流動食だけを使うか") val isOnlyTubeProduct: Boolean = false,
    @GraphQLDescription("主食の項目") val stapleItemId: Long? = null,
    @GraphQLDescription("副食の項目") val sideItemId: Long? = null,
    @GraphQLDescription("経管食の項目") val tubeItemId: Long? = null,
    @GraphQLDescription("飲料の項目") val drinkItemId: Long? = null,
    @GraphQLDescription("注意事項") val caution: String? = null,
) : OrderInput {
    override fun acceptsPlannedStay() = true

    /** 選んだ項目 */
    private data class Content(val diet: MealItem?, val staple: MealItem?, val side: MealItem?, val tube: MealItem?, val drink: MealItem?)

    override fun checkContent(date: LocalDate, problems: Problems) {
        content(date, problems)
    }

    private fun content(date: LocalDate, problems: Problems): Content {
        val diet = item(dietItemId, MealItemCategory.治療食, date)
        val staple = item(stapleItemId, MealItemCategory.主食, date)
        val side = item(sideItemId, MealItemCategory.副食, date)
        val tube = item(tubeItemId, MealItemCategory.経管食, date)
        val drink = item(drinkItemId, MealItemCategory.飲料, date)
        with(problems) {
            check(listOf(staple, side, tube, drink).any { it.isServed() }, "BR-106") { "主食、副食、経管食、飲料から一つ以上を選んでください" }
            check(specialDietKind != MealOrderDetailSpecialDietKind.治療食 || diet?.isSpecialDiet == true, "BR-263") {
                if (diet.isServed()) "治療食「${diet?.name}」は、特別食加算の対象ではありません" else "特別食加算の対象になる治療食を選んでください"
            }
            check(specialDietKind != MealOrderDetailSpecialDietKind.治療食 || !isOnlyTubeProduct, "BR-263") { "市販の流動食だけを使う食事は、特別食加算の対象ではありません" }
            check(!isOnlyTubeProduct || (tube.isServed() && !staple.isServed() && !side.isServed())) { "市販の流動食だけを使うときは、経管食を選び、主食と副食を空にしてください" }
        }
        return Content(diet, staple, side, tube, drink)
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val start = context.masterDate
        val disease = specialDietDiseaseId?.let(PatientDiseaseTable::get)
        val (diet, staple, side, tube, drink) = content(start, problems)
        with(problems) {
            check(context.hospitalization != null) { "食事は、入院中か入院予定の患者だけに出せます" }
            check((endDate == null) == (endTiming == null)) { "終了日と、最後の食事は、両方を入力してください" }
            check(endDate == null || endTiming == null || endDate > start || (endDate == start && endTiming.ordinal >= startTiming.ordinal)) { "終わりの食事が、始まりの食事より前です" }
            check(specialDietKind != MealOrderDetailSpecialDietKind.要嚥下調整食 || start >= SPECIAL_DIET_SPLIT_ON, "BR-107") { "「要嚥下調整食」は、$SPECIAL_DIET_SPLIT_ON 以降に始まる食事で選べます" }
            check((specialDietKind == null) == (disease == null)) { "特別食加算の種類と、対応する傷病名は、両方を選んでください" }
            check(disease == null || disease.patientId == context.patient.id) { "ほかの患者の傷病名です" }
        }
        return OrderPlan(OrderKind.食事, endDate) { orderId ->
            MealOrderDetailTable.add(
                MealOrderDetail(
                    0, orderId, startTiming, endTiming, diet?.id, specialDietKind, disease?.displayName?.take(100), isOnlyTubeProduct, staple?.id, side?.id, tube?.id, drink?.id,
                    caution?.ifBlank { null }, isEndedByDischarge = false,
                ),
            )
        }
    }

    private fun item(id: Long?, category: MealItemCategory, date: LocalDate): MealItem? =
        id?.let { mealItemMaster.requireUsable(it, date) }?.also { if (it.category != category) reject("「${it.name}」は、${category}の項目ではありません") }

    /** 「なし」の項目は、選んだことにしない（BR-106） */
    private fun MealItem?.isServed() = this != null && !isNone

    private companion object {
        val SPECIAL_DIET_SPLIT_ON: LocalDate = LocalDate.of(2026, 6, 1)
    }
}

@GraphQLDescription("食事オーダーの内容。項目の名称は、いまのマスターの名称である（BR-252）")
data class MealContent(val detail: MealOrderDetail, val diet: MealItem?, val staple: MealItem?, val side: MealItem?, val tube: MealItem?, val drink: MealItem?) : OrderContent

object Meals {
    fun of(orderIds: List<Long>): Map<Long, MealContent> {
        val details = detailsOf(orderIds)
        val items = MealItemTable.listByIds(details.values.flatMap { listOfNotNull(it.dietItemId, it.stapleItemId, it.sideItemId, it.tubeItemId, it.drinkItemId) }.distinct())
        return details.mapValues { (_, it) -> MealContent(it, items[it.dietItemId], items[it.stapleItemId], items[it.sideItemId], items[it.tubeItemId], items[it.drinkItemId]) }
    }

    fun detailsOf(orderIds: List<Long>): Map<Long, MealOrderDetail> = MealOrderDetailTable.list { MealOrderDetailTable.orderId inList orderIds }.associateBy { it.orderId }
}

/** BR-054：退院したら、食事を退院日の夕食で止める。BR-108：退院を取り消したら、終了日を空に戻す */
val adjustMealsToDischarge = JobHandler { hospitalizationId ->
    val stay = HospitalizationTable.find(hospitalizationId) ?: return@JobHandler
    val orders = OrderTable.list {
        (OrderTable.hospitalizationId eq hospitalizationId) and (OrderTable.kind eq OrderKind.食事) and (OrderTable.status notInList Orders.CLOSED)
    }
    val details = Meals.detailsOf(orders.map { it.id })
    val dischargedOn = stay.dischargedOn.takeIf { stay.status == HospitalizationStatus.退院済 }
    for (order in orders) {
        val detail = details.getValue(order.id)
        val start = order.startDate ?: continue
        if (dischargedOn == null) {
            if (!detail.isEndedByDischarge) continue
            OrderTable.overwrite(order.copy(endDate = null))
            MealOrderDetailTable.overwrite(detail.copy(endTiming = null, isEndedByDischarge = false))
        } else if (start <= dischargedOn && (detail.isEndedByDischarge || order.endDate == null || order.endDate > dischargedOn)) {
            OrderTable.overwrite(order.copy(endDate = dischargedOn))
            MealOrderDetailTable.overwrite(detail.copy(endTiming = MealOrderDetailEndTiming.夕, isEndedByDischarge = true))
        }
    }
}

class MealOrderMutation : Mutation {
    @GraphQLDescription("UC-042：食事をオーダーする")
    fun orderMeal(header: OrderHeaderInput, input: MealOrderInput): OrderView = OrderViews.of(Orders.place(header, input))
}
