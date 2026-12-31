package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Coalesce
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.compoundAnd
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.javatime.dateLiteral

data class PatientOrders(
    @GraphQLDescription("続いているもの、これから始まるもの、日付未定のもの。すべて返す。開始日の古い順で、日付未定は最後") val activeOrders: List<OrderView>,
    @GraphQLDescription("終わったものと、取り消したもの。最後の日の新しい順") val endedOrders: List<OrderView>,
    @GraphQLDescription("終わったものに続きがあるか。あれば、endedOrders の最後のオーダーの番号を after に渡す") val hasMoreEnded: Boolean,
)

/** 患者のオーダーを、終わったかどうかで分けて読む（BR-271） */
internal object PatientOrderHistory {
    private const val MAX_LIMIT = 100

    /** 日付未定のまま取り消したものは、終わったものの最後に並べる */
    private val UNDATED: LocalDate = LocalDate.of(1, 1, 1)
    private val lastDay = Coalesce(OrderTable.endDate, OrderTable.startDate, dateLiteral(UNDATED))
    private val isOpen = OrderTable.status notInList Orders.CLOSED
    private val isEndless = OrderTable.endDate.isNull() and (OrderTable.kind inList Orders.CONTINUING)

    fun active(patientId: Long, kind: OrderKind?, today: LocalDate): List<Order> = OrderTable.list {
        of(patientId, kind) and isOpen and (OrderTable.startDate.isNull() or (OrderTable.startDate greaterEq today) or (OrderTable.endDate greaterEq today) or isEndless)
    }.sortedWith(compareBy(nullsLast<LocalDate>()) { order: Order -> order.startDate }.thenBy { it.id })

    /** 新しい順に、最大で [limit] 件 */
    fun ended(patientId: Long, kind: OrderKind?, today: LocalDate, includesCancelled: Boolean, after: Order?, limit: Int): List<Order> = OrderTable.newest(lastDay, limit) {
        val isPast = isOpen and (OrderTable.startDate less today) and
            ((OrderTable.endDate less today) or (OrderTable.endDate.isNull() and (OrderTable.kind notInList Orders.CONTINUING)))
        val isShown = if (includesCancelled) isPast or (OrderTable.status inList Orders.CLOSED) else isPast
        if (after == null) of(patientId, kind) and isShown
        else {
            val day = dateLiteral(after.endDate ?: after.startDate ?: UNDATED)
            of(patientId, kind) and isShown and ((lastDay less day) or ((lastDay eq day) and (OrderTable.id less after.id)))
        }
    }

    private fun of(patientId: Long, kind: OrderKind?): Op<Boolean> = listOfNotNull(OrderTable.patientId eq patientId, kind?.let { OrderTable.kind eq it }).compoundAnd()

    fun read(patientId: Long, kind: OrderKind?, includesCancelled: Boolean, after: Long?, limit: Int): PatientOrders {
        val today = AppClock.today()
        val size = limit.coerceIn(1, MAX_LIMIT)
        val last = after?.let(OrderTable::get)
        if (last != null && last.patientId != patientId) reject("ほかの患者のオーダーの続きは読めません")
        val active = if (last == null) active(patientId, kind, today) else emptyList()
        // 続きがあるかを知るために、1 件多く読む
        val ended = ended(patientId, kind, today, includesCancelled, last, size + 1)
        val views = OrderViews.of(active + ended.take(size))
        return PatientOrders(views.take(active.size), views.drop(active.size), ended.size > size)
    }
}

class PatientOrderQuery : Query {
    @GraphQLDescription(
        "UC-034～UC-047：患者の外来と入院のオーダー（BR-271）。after を渡すと、終わったものの続きだけを返す。limit は終わったものの件数で、100 件まで。" +
            "取り消したものは、includesCancelled のときだけ、終わったものとして返す",
    )
    fun patientOrders(patientId: Long, kind: OrderKind? = null, includesCancelled: Boolean = false, after: Long? = null, limit: Int = 20): PatientOrders {
        PatientTable.get(patientId)
        return PatientOrderHistory.read(patientId, kind, includesCancelled, after, limit)
    }
}
