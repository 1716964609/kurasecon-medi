package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.henrypoc.common.serialize

class CostCalendarEditingMutation : Mutation {
    @GraphQLDescription("UC-065 手順 7・8：点検が終わったカレンダーをロックする。ロックしている間は、取り込みも編集もできない（FR-113）")
    fun lockCostCalendar(id: Long): CostCalendar = setLock(id, true)

    @GraphQLDescription("UC-065：カレンダーのロックを外す")
    fun unlockCostCalendar(id: Long): CostCalendar = setLock(id, false)

    private fun setLock(id: Long, isLocked: Boolean): CostCalendar {
        serialize("calendar:$id")
        return CostCalendarTable.save(CostCalendarTable.lock(id).copy(isLocked = isLocked))
    }
}
