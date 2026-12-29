package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.henrypoc.common.JobHandler
import com.sunlightjetrans.henrypoc.common.Problems
import com.sunlightjetrans.henrypoc.karte.HospitalizationStatus
import com.sunlightjetrans.henrypoc.karte.HospitalizationTable
import com.sunlightjetrans.henrypoc.karte.PatientDiseaseTable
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
    @GraphQLDescription("治療食") val dietType: String? = null,
    @GraphQLDescription("特別食加算の種類（BR-107）") val specialDietKind: MealOrderDetailSpecialDietKind? = null,
    @GraphQLDescription("特別食加算の根拠になる傷病名") val specialDietDiseaseId: Long? = null,
    @GraphQLDescription("市販の流動食だけを使うか") val isOnlyTubeProduct: Boolean = false,
    @GraphQLDescription("主食") val stapleFood: String? = null,
    @GraphQLDescription("副食") val sideDish: String? = null,
    @GraphQLDescription("経管食") val tubeFeeding: String? = null,
    @GraphQLDescription("飲料") val drink: String? = null,
    @GraphQLDescription("注意事項") val caution: String? = null,
) : OrderInput {
    override fun acceptsPlannedStay() = true

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val start = context.masterDate
        val disease = specialDietDiseaseId?.let(PatientDiseaseTable::get)
        with(problems) {
            check(context.hospitalization != null) { "食事は、入院中か入院予定の患者だけに出せます" }
            check(listOf(stapleFood, sideDish, tubeFeeding, drink).any { !it.isNullOrBlank() }, "BR-106") { "主食、副食、経管食、飲料から一つ以上を選んでください" }
            check((endDate == null) == (endTiming == null)) { "終了日と、最後の食事は、両方を入力してください" }
            check(endDate == null || endTiming == null || endDate > start || (endDate == start && endTiming.ordinal >= startTiming.ordinal)) { "終わりの食事が、始まりの食事より前です" }
            check(specialDietKind != MealOrderDetailSpecialDietKind.要嚥下調整食 || start >= SPECIAL_DIET_SPLIT_ON, "BR-107") { "「要嚥下調整食」は、$SPECIAL_DIET_SPLIT_ON 以降に始まる食事で選べます" }
            check((specialDietKind == null) == (disease == null)) { "特別食加算の種類と、対応する傷病名は、両方を選んでください" }
            check(disease == null || disease.patientId == context.patient.id) { "ほかの患者の傷病名です" }
            check(!isOnlyTubeProduct || (!tubeFeeding.isNullOrBlank() && stapleFood.isNullOrBlank() && sideDish.isNullOrBlank())) { "市販の流動食だけを使うときは、経管食を選び、主食と副食を空にしてください" }
        }
        return OrderPlan(OrderKind.食事, endDate) { orderId ->
            MealOrderDetailTable.add(
                MealOrderDetail(
                    0, orderId, startTiming, endTiming, dietType?.ifBlank { null }, specialDietKind, disease?.displayName?.take(100), isOnlyTubeProduct, stapleFood?.ifBlank { null },
                    sideDish?.ifBlank { null }, tubeFeeding?.ifBlank { null }, drink?.ifBlank { null }, caution?.ifBlank { null }, isEndedByDischarge = false,
                ),
            )
        }
    }

    private companion object {
        val SPECIAL_DIET_SPLIT_ON: LocalDate = LocalDate.of(2026, 6, 1)
    }
}

data class MealContent(val detail: MealOrderDetail) : OrderContent

object Meals {
    fun of(orderIds: List<Long>): Map<Long, MealContent> =
        MealOrderDetailTable.list { MealOrderDetailTable.orderId inList orderIds }.associate { it.orderId to MealContent(it) }
}

/** BR-054：退院したら、食事を退院日の夕食で止める。BR-108：退院を取り消したら、終了日を空に戻す */
val adjustMealsToDischarge = JobHandler { hospitalizationId ->
    val stay = HospitalizationTable.find(hospitalizationId) ?: return@JobHandler
    val orders = OrderTable.list {
        (OrderTable.hospitalizationId eq hospitalizationId) and (OrderTable.kind eq OrderKind.食事) and (OrderTable.status notInList Orders.CLOSED)
    }
    val details = Meals.of(orders.map { it.id }).mapValues { it.value.detail }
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
