package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.Problems
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("照射。装置ごとに 1 件ずつ出す（BR-101）")
data class ImagingOrderInput(
    @GraphQLDescription("装置（imagingDevices）") val imagingDeviceId: Long,
    @GraphQLDescription("部位（imagingOptions の「部位」）") val bodyPartOptionId: Long,
    @GraphQLDescription("左右。左右がある部位では必ず選ぶ。両側とも悪いときは、右と左を別のオーダーにする（BR-257）") val laterality: ImagingOrderDetailLaterality? = null,
    @GraphQLDescription("方向の名称（imagingOptions の「方向」）") val directions: List<String> = emptyList(),
    @GraphQLDescription("枚数。エックス線だけに入れる。省くと、方向の数にする（BR-257）") val imageCount: Int? = null,
    @GraphQLDescription("撮影条件") val condition: String? = null,
    @GraphQLDescription("造影の方法。CT と MRI では入れない（BR-258）") val contrastMethod: ImagingOrderDetailContrastMethod? = null,
    @GraphQLDescription("造影剤（施設薬剤）。CT と MRI では、入れると造影ありになる") val contrastMedicineId: Long? = null,
    @GraphQLDescription("造影剤の量（院内の単位）") val contrastQuantity: BigDecimal? = null,
    @GraphQLDescription("補足") val supplement: String? = null,
) : OrderInput {
    /** 装置、部位、方向、枚数 */
    private data class Content(val device: ImagingDevice, val part: ImagingOption, val directions: List<String>, val count: Int?)

    override fun checkContent(date: LocalDate, problems: Problems) {
        content(date, problems)
    }

    private fun content(date: LocalDate, problems: Problems): Content {
        val device = imagingDeviceMaster.requireUsable(imagingDeviceId, date)
        val part = imagingOptionMaster.requireUsable(bodyPartOptionId, date)
        problems.check(part.kind == ImagingOptionKind.部位) { "「${part.name}」は部位ではありません" }
        problems.check(part.method == null || part.method == device.method) { "部位「${part.name}」は、${device.method}では選べません" }
        val chosen = directions.map { it.trim() }.distinct()
        checkDirections(problems, chosen, device, date)
        val count = checkCount(problems, chosen.size, device)
        if (part.hasLaterality) problems.check(laterality != null, "BR-257") { "「${part.name}」は、右、左、両側のどれかを選んでください" }
        else problems.check(laterality == null, "BR-257") { "「${part.name}」には左右がありません" }
        checkContrast(problems, device, date)
        return Content(device, part, chosen, count)
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val (device, part, chosen, count) = content(context.masterDate, problems)
        return OrderPlan(OrderKind.照射, context.date) { orderId ->
            ImagingOrderDetailTable.add(
                ImagingOrderDetail(
                    0, orderId, device.name, part.name, laterality, condition?.ifBlank { null }, supplement?.ifBlank { null }, device.id, part.id, chosen.joinToString("、").ifEmpty { null }, count,
                    contrastMethod, contrastMedicineId, contrastQuantity,
                ),
            )
        }
    }

    private fun checkDirections(problems: Problems, chosen: List<String>, device: ImagingDevice, date: LocalDate) {
        if (chosen.isEmpty()) return
        val usable = imagingOptionMaster.list(date, false).filter { it.kind == ImagingOptionKind.方向 && (it.method == null || it.method == device.method) }.map { it.name }
        val unknown = chosen - usable.toSet()
        problems.check(unknown.isEmpty()) { "選べない方向です：${unknown.joinToString("、")}" }
        problems.check(chosen.joinToString("、").length <= MAX_DIRECTIONS) { "方向が多すぎます" }
    }

    /** エックス線では枚数が必要で、方向の数を初期値にする */
    private fun checkCount(problems: Problems, directionCount: Int, device: ImagingDevice): Int? {
        if (!device.method.needsImageCount) {
            problems.check(imageCount == null, "BR-257") { "${device.method}では、枚数を入力しないでください" }
            return null
        }
        val count = imageCount ?: directionCount.takeIf { it > 0 }
        problems.check(count != null, "BR-257") { "枚数を入力するか、方向を選んでください" }
        problems.check(count == null || count in 1..99, "BR-257") { "枚数は 1 から 99 までです" }
        return count
    }

    private fun checkContrast(problems: Problems, device: ImagingDevice, date: LocalDate) {
        val hasMedicine = contrastMedicineId != null
        when {
            device.method == ImagingDeviceMethod.造影剤使用撮影 -> {
                problems.check(contrastMethod != null, "BR-258") { "造影の方法を選んでください" }
                problems.check(hasMedicine, "BR-258") { "造影剤を選んでください" }
                problems.check(contrastQuantity != null, "BR-258") { "造影剤の量を入力してください" }
            }
            device.method.isTomography -> {
                problems.check(contrastMethod == null, "BR-258") { "${device.method}では、造影の方法を選ばないでください" }
                problems.check(hasMedicine || contrastQuantity == null, "BR-258") { "造影剤を選んでください" }
                problems.check(!hasMedicine || contrastQuantity != null, "BR-258") { "造影剤の量を入力してください" }
            }
            else -> problems.check(contrastMethod == null && !hasMedicine && contrastQuantity == null, "BR-258") { "${device.method}では、造影剤を使えません。造影剤使用撮影の装置を選んでください" }
        }
        problems.check(contrastQuantity == null || (contrastQuantity.signum() > 0 && contrastQuantity <= MAX_QUANTITY && contrastQuantity.stripTrailingZeros().scale() <= 3), "BR-258") {
            "造影剤の量は 0 より大きく、小数第 3 位までにしてください"
        }
        val medicine = contrastMedicineId?.let { facilityMedicineMaster.requireUsable(it, date) } ?: return
        problems.check(medicine.bloodKind == null, "BR-258") { "「${medicine.name}」は血液製剤なので、造影剤に選べません" }
    }

    private companion object {
        const val MAX_DIRECTIONS = 200
        val MAX_QUANTITY = BigDecimal(999999)
    }
}

data class ImagingContent(val detail: ImagingOrderDetail, @GraphQLDescription("造影剤") val contrastMedicine: FacilityMedicine?) : OrderContent

object ImagingOrders {
    fun of(orderIds: List<Long>): Map<Long, ImagingContent> {
        val details = ImagingOrderDetailTable.list { ImagingOrderDetailTable.orderId inList orderIds }
        val medicines = FacilityMedicineTable.listByIds(details.mapNotNull { it.contrastMedicineId }.toSet())
        return details.associate { it.orderId to ImagingContent(it, it.contrastMedicineId?.let(medicines::getValue)) }
    }
}

class ImagingOrderMutation : Mutation {
    @GraphQLDescription("UC-040：照射をオーダーする")
    fun orderImaging(header: OrderHeaderInput, input: ImagingOrderInput): OrderView = OrderViews.of(Orders.place(header, input))
}
