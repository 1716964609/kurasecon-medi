package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import org.jetbrains.exposed.v1.core.eq

class CostSyncQuery : Query {
    @GraphQLDescription("UC-027：患者の費用を取り込む依頼")
    fun costSyncRequests(patientId: Long): List<CostSyncRequest> {
        PatientTable.get(patientId)
        return CostSyncRequestTable.list { CostSyncRequestTable.patientId eq patientId }
    }

    @GraphQLDescription("UC-049 BR-125：一つの依頼で取り込んだ、計上すべき費用")
    fun costInvocations(costSyncRequestId: Long): List<CostInvocation> {
        CostSyncRequestTable.get(costSyncRequestId)
        return CostInvocationTable.list { CostInvocationTable.costSyncRequestId eq costSyncRequestId }
    }
}

class OtherDepartmentOrderQuery : Query {
    @GraphQLDescription("UC-027 A5：同じ日に他の診療科で出した、未取込のオーダー。取り込まないと決めたものは返さない")
    fun otherDepartmentOrders(sessionId: Long): List<UnimportedOrder> = OutpatientAccountings.otherDepartmentOrders(SessionTable.get(sessionId))
}

class OtherDepartmentOrderMutation : Mutation {
    @GraphQLDescription("UC-027 A5：他の診療科のオーダーを、今回の会計に取り込まない。残っている未取込のオーダーを返す")
    fun declineOtherDepartmentOrder(sessionId: Long, orderId: Long): List<UnimportedOrder> {
        serialize("accounting:$sessionId")
        val session = SessionTable.get(sessionId)
        OutpatientAccountings.ofSession(sessionId)?.let { BatchSettlements.requireNotSettled(it.id) }
        OutpatientAccountings.declineOtherDepartmentOrder(session, orderId)
        return OutpatientAccountings.otherDepartmentOrders(session)
    }
}
