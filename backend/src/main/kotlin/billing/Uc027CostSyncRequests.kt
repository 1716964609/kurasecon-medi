package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.JobHandler
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.karte.PatientTable
import com.sunlightjetrans.henrypoc.karte.SessionTable
import org.jetbrains.exposed.v1.core.eq

/** UC-027 BR-060：診察終了を選んだときだけ、その日の費用の取り込みを依頼する */
val requestOutpatientCosts = JobHandler { id ->
    val session = SessionTable.find(id) ?: return@JobHandler
    val date = session.scheduledAt.toJstDate()
    CostSyncRequestTable.add(CostSyncRequest(0, session.patientId, date, date, CostSyncRequestTrigger.診察終了, AppClock.now()))
}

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
