package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.karte.PatientTable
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
