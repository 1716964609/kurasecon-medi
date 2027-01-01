package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.like

data class PhysiologicalOrderItemInput(@GraphQLDescription("診療行為コード") val procedureCode: String, @GraphQLDescription("備考") val comment: String? = null)

@GraphQLDescription("心電図、超音波などの生体検査")
data class PhysiologicalOrderInput(val items: List<PhysiologicalOrderItemInput>) : OrderInput {
    override fun checkContent(date: LocalDate, problems: Problems) {
        content(date, problems)
    }

    private fun content(date: LocalDate, problems: Problems): Map<String, MedicalProcedureMaster> {
        val procedures = NationalMasterLookup.proceduresOn(items.map { it.procedureCode }, date)
        problems.check(items.isNotEmpty()) { "検査項目を一つ以上選んでください" }
        items.filter { it.procedureCode !in procedures }.forEach { problems.add("$date に有効な検査項目がありません：${it.procedureCode}") }
        return procedures
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val procedures = content(context.masterDate, problems)
        return OrderPlan(OrderKind.生体検査, context.date) { orderId ->
            PhysiologicalOrderItemTable.addAll(items.map { PhysiologicalOrderItem(0, orderId, procedures.getValue(it.procedureCode).id, it.comment?.ifBlank { null }) })
        }
    }
}

data class PhysiologicalOrderItemView(val item: PhysiologicalOrderItem, val procedure: MedicalProcedureMaster)

data class PhysiologicalContent(val items: List<PhysiologicalOrderItemView>) : OrderContent

object PhysiologicalOrders {
    private const val TEST_CATEGORY = "60"

    /** 診療識別の先頭の 2 桁が 60（検査）の診療行為から探す。マスターの診療識別は、「600」のような 3 桁である */
    fun search(keyword: String, date: LocalDate, usage: ProcedureUsage, setting: MedicalProcedureMasterSetting?): List<MedicalProcedureMaster> =
        ProcedureSearch.search(keyword, date, usage, setting, MedicalProcedureMasterTable.categoryCode like "$TEST_CATEGORY%").procedures

    fun of(orderIds: List<Long>): Map<Long, PhysiologicalContent> {
        val items = PhysiologicalOrderItemTable.list { PhysiologicalOrderItemTable.orderId inList orderIds }
        val procedures = MedicalProcedureMasterTable.listByIds(items.map { it.medicalProcedureMasterId })
        val byOrder = items.groupBy({ it.orderId }) { PhysiologicalOrderItemView(it, procedures.getValue(it.medicalProcedureMasterId)) }
        return orderIds.associateWith { PhysiologicalContent(byOrder[it].orEmpty()) }
    }
}

class PhysiologicalOrderQuery(private val usage: ProcedureUsage) : Query {
    @GraphQLDescription("UC-039：生体検査の項目を名称で探す。50 件まで返す")
    fun searchPhysiologicalTests(
        keyword: String, on: LocalDate? = null,
        @GraphQLDescription("検査する患者が、入院か外来か。渡すと、もう一方だけの検査を除く") setting: MedicalProcedureMasterSetting? = null,
    ): List<MedicalProcedureMaster> {
        if (keyword.isBlank()) reject("検査の名称を入力してください")
        return PhysiologicalOrders.search(keyword, on ?: AppClock.today(), usage, setting)
    }
}

class PhysiologicalOrderMutation : Mutation {
    @GraphQLDescription("UC-039：生体検査をオーダーする。日付が決まっていなければ、isDateUndecided を選ぶ（A1）")
    fun orderPhysiologicalTests(header: OrderHeaderInput, input: PhysiologicalOrderInput): OrderView = OrderViews.of(Orders.place(header, input))
}
