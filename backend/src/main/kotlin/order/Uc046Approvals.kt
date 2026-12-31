package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.Confirmations

@GraphQLDescription("まとめて承認した件数")
data class ApprovedCount(val orders: Int, @GraphQLDescription("診療録と傷病名の確認") val confirmations: Int)

class OrderApprovals(private val changes: OrderChanges) {
    private fun lockPending(id: Long, vararg expected: OrderStatus, action: String): Order {
        val order = OrderTable.lock(id)
        if (order.status in Orders.CLOSED) reject("取り消したオーダーは元に戻せません。複製するか、新しく作ってください", "BR-115")
        if (order.status !in expected) reject("「${order.status}」のオーダーは${action}できません")
        return order
    }

    /** 職員が入力したものと、職員が取り消したものを、医師が承認する（BR-113） */
    fun approve(ids: List<Long>): List<Order> = ids.distinct().sorted().map { id ->
        val order = lockPending(id, OrderStatus.未承認, OrderStatus.取消未承認, action = "承認")
        Confirmations.requireDecider(order.doctorId, "BR-113")
        if (order.status == OrderStatus.取消未承認) changes.finishCancel(order, null) else Orders.close(order, activated(order), null)
    }

    /** 医師が入力したものを、職員が受諾する（BR-113） */
    fun accept(ids: List<Long>): List<Order> {
        if (actor().isDoctor) reject("医師が出したオーダーは、職員が受諾します", "BR-113")
        return ids.distinct().sorted().map { id ->
            val order = lockPending(id, OrderStatus.未受諾, action = "受諾")
            Orders.close(order, activated(order), null)
        }
    }

    /** A3：職員に修正を頼む。処理待ちのまま、理由を履歴に残す */
    fun requestCorrection(id: Long, reason: String): Order {
        val order = lockPending(id, OrderStatus.未承認, action = "修正を依頼")
        Confirmations.requireDecider(order.doctorId, "BR-113")
        if (reason.isBlank()) reject("修正してほしい内容を入力してください")
        Orders.recordStatus(order, "修正の依頼：$reason")
        return order
    }

    /** A4：実施日が決まっていなければ「準備中」にする */
    private fun activated(order: Order) = if (order.startDate == null) OrderStatus.準備中 else OrderStatus.有効
}

class OrderApprovalMutation(private val approvals: OrderApprovals) : Mutation {
    @GraphQLDescription("UC-046：職員が入力または取り消したオーダーを、担当医が承認する。まとめて選べる（A2）")
    fun approveOrders(ids: List<Long>): List<OrderView> = OrderViews.of(approvals.approve(ids))

    @GraphQLDescription("UC-046：医師が出したオーダーを、職員が受諾する。まとめて選べる（A2）")
    fun acceptOrders(ids: List<Long>): List<OrderView> = OrderViews.of(approvals.accept(ids))

    @GraphQLDescription("UC-046 A3：内容が正しくないオーダーの修正を、職員に頼む")
    fun requestOrderCorrection(id: Long, reason: String): OrderView = OrderViews.of(approvals.requestCorrection(id, reason))

    @GraphQLDescription("UC-046 A1、A2：オーダーと、診療録と傷病名の確認を、まとめて承認する")
    fun approveAll(orderIds: List<Long>, confirmationRequestIds: List<Long>): ApprovedCount =
        ApprovedCount(approvals.approve(orderIds).size, confirmationRequestIds.distinct().sorted().map { Confirmations.decide(it, true) }.size)
}
