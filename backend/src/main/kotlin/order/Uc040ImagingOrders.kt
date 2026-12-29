package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.henrypoc.common.Problems
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("照射。装置ごとに 1 件ずつ出す（BR-101）")
data class ImagingOrderInput(
    @GraphQLDescription("装置") val modality: String,
    @GraphQLDescription("部位") val bodyPart: String,
    val laterality: ImagingOrderDetailLaterality? = null,
    @GraphQLDescription("方向などの撮影条件") val condition: String? = null,
    @GraphQLDescription("補足") val supplement: String? = null,
) : OrderInput {
    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        problems.check(modality.isNotBlank()) { "装置を選んでください" }
        problems.check(SEPARATORS.none { it in modality }, "BR-101") { "装置が異なるときは、オーダーを 1 件ずつ分けてください" }
        problems.check(bodyPart.isNotBlank()) { "部位を入力してください" }
        return OrderPlan(OrderKind.照射, context.date) { orderId ->
            ImagingOrderDetailTable.add(ImagingOrderDetail(0, orderId, modality.trim(), bodyPart.trim(), laterality, condition?.ifBlank { null }, supplement?.ifBlank { null }))
        }
    }

    private companion object {
        const val SEPARATORS = "、,，\n"
    }
}

data class ImagingContent(val detail: ImagingOrderDetail) : OrderContent

object ImagingOrders {
    fun of(orderIds: List<Long>): Map<Long, ImagingContent> =
        ImagingOrderDetailTable.list { ImagingOrderDetailTable.orderId inList orderIds }.associate { it.orderId to ImagingContent(it) }
}

class ImagingOrderMutation : Mutation {
    @GraphQLDescription("UC-040：照射をオーダーする")
    fun orderImaging(header: OrderHeaderInput, input: ImagingOrderInput): OrderView = OrderViews.of(Orders.place(header, input))
}
