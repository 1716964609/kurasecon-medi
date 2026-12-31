package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.notInList

data class LabTestOrderItemInput(val labTestId: Long, @GraphQLDescription("至急か") val isUrgent: Boolean = false)

@GraphQLDescription("検体検査。開始日が採取日になる")
data class LabTestOrderInput(val items: List<LabTestOrderItemInput>) : OrderInput {
    override fun checkContent(date: LocalDate, problems: Problems) {
        content(date, problems)
    }

    private fun content(date: LocalDate, problems: Problems): Map<Long, LabTestMaster> {
        val ids = items.map { it.labTestId }.distinct()
        val tests = LabTestMasterTable.listByIds(ids)
        problems.check(items.isNotEmpty()) { "検査項目を一つ以上選んでください" }
        problems.check(ids.all { id -> tests[id]?.let { it.isOrderable && date in Period(it.validFrom, it.validTo) } == true }) {
            "$date にオーダーできない検査項目があります"
        }
        return tests
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val ids = items.map { it.labTestId }.distinct()
        warnDuplicates(context, content(context.masterDate, problems))
        return OrderPlan(OrderKind.検体検査, context.date) { orderId ->
            LabTestOrderItemTable.addAll(ids.map { id -> LabTestOrderItem(0, orderId, id, items.any { it.labTestId == id && it.isUrgent }) })
        }
    }

    /** 手順 4：同じオーダーの中と、同じ採取日のほかのオーダーとの重複を知らせる */
    private fun warnDuplicates(context: OrderContext, tests: Map<Long, LabTestMaster>) {
        val repeated = items.groupBy { it.labTestId }.filter { it.value.size > 1 }.keys
        if (repeated.isNotEmpty()) context.warn("同じ検査項目を重ねて選んでいます。続けると一つにまとめます：${namesOf(repeated, tests)}")
        val children = tests.values.filter { it.parentTestId in tests.keys }.map { it.id }
        if (children.isNotEmpty()) context.warn("親項目に含まれる検査項目を選んでいます：${namesOf(children, tests)}")
        val date = context.date ?: return
        val sameDay = OrderTable.list {
            (OrderTable.patientId eq context.patient.id) and (OrderTable.startDate eq date) and (OrderTable.kind eq OrderKind.検体検査) and (OrderTable.status notInList Orders.CLOSED)
        }.map { it.id } - setOfNotNull(context.replacedOrderId)
        val ordered = LabTestOrderItemTable.list { (LabTestOrderItemTable.orderId inList sameDay) and (LabTestOrderItemTable.labTestMasterId inList tests.keys) }.map { it.labTestMasterId }.toSet()
        if (ordered.isNotEmpty()) context.warn("同じ採取日に、すでにオーダーした検査項目があります：${namesOf(ordered, tests)}")
    }

    private fun namesOf(ids: Collection<Long>, tests: Map<Long, LabTestMaster>) = ids.mapNotNull { tests[it]?.name }.joinToString("、")
}

data class LabTestOrderItemView(val item: LabTestOrderItem, val labTest: LabTestMaster)

data class LabTestContent(
    val items: List<LabTestOrderItemView>,
    @GraphQLDescription("費用を計算する項目。親項目があるものは、親項目だけになる（BR-099）") val billedTests: List<LabTestMaster>,
) : OrderContent

object LabTestOrders {
    fun of(orderIds: List<Long>): Map<Long, LabTestContent> {
        val items = LabTestOrderItemTable.list { LabTestOrderItemTable.orderId inList orderIds }.groupBy { it.orderId }
        val tests = LabTestMasterTable.listByIds(items.values.flatten().map { it.labTestMasterId })
        val parents = LabTestMasterTable.listByIds(tests.values.mapNotNull { it.parentTestId })
        return orderIds.associateWith { id ->
            val views = items[id].orEmpty().map { LabTestOrderItemView(it, tests.getValue(it.labTestMasterId)) }
            LabTestContent(views, views.map { it.labTest.parentTestId?.let(parents::getValue) ?: it.labTest }.distinctBy { it.id }.filter { it.isClaimable })
        }
    }
}

class LabTestOrderMutation : Mutation {
    @GraphQLDescription("UC-038：検体検査をオーダーする")
    fun orderLabTests(header: OrderHeaderInput, input: LabTestOrderInput): OrderView = OrderViews.of(Orders.place(header, input))
}
