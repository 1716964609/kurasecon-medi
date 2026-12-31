package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.AllergyStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientAlerts
import com.sunlightjetrans.kurasecon.medi.karte.PatientAllergyCategory
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Precautions
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.WardCatalog
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.compoundAnd
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull

/** 種類ごとの内容（NFR-041）。GraphQL では union になる */
@GraphQLDescription("オーダーの種類ごとの内容")
sealed interface OrderContent

data class OrderView(
    val order: Order,
    val content: OrderContent,
    val doctorName: String,
    @GraphQLDescription("入力した職員") val createdByName: String,
)

data class OrderRequest(
    val patient: Patient, val alerts: PatientAlerts, val wardName: String?, val roomName: String?, val request: OrderView,
    @GraphQLDescription("変更する前のオーダー。変更したものでなければ空") val previous: OrderView?,
    @GraphQLDescription("同じオーダーを編集したときの、最後の差分") val changes: String?,
)

data class OrderHistoryEntry(val status: String, val changedBy: String, val changedAt: OffsetDateTime, val reason: String?, @GraphQLDescription("編集の前後の差分") val changes: String?)

object OrderViews {
    fun of(order: Order): OrderView = of(listOf(order)).single()

    fun of(orders: List<Order>): List<OrderView> {
        val contents = orders.groupBy { it.kind }.flatMap { (kind, group) -> contentsOf(kind, group.map { it.id }).entries }.associate { it.key to it.value }
        val staff = StaffTable.listByIds(orders.flatMap { listOf(it.doctorId, it.createdBy) })
        return orders.map { OrderView(it, contents.getValue(it.id), staff.getValue(it.doctorId).name, staff.getValue(it.createdBy).name) }
    }

    fun contentsOf(kind: OrderKind, ids: List<Long>): Map<Long, OrderContent> = when (kind) {
        OrderKind.処方 -> OrderRps.of(ids).mapValues { Prescription(it.value) }
        OrderKind.注射 -> OrderRps.of(ids).mapValues { Injection(it.value) }
        OrderKind.検体検査 -> LabTestOrders.of(ids)
        OrderKind.生体検査 -> PhysiologicalOrders.of(ids)
        OrderKind.照射 -> ImagingOrders.of(ids)
        OrderKind.リハビリ -> Rehabilitations.of(ids)
        OrderKind.食事 -> Meals.of(ids)
        OrderKind.会計依頼 -> AccountingRequests.of(ids)
        OrderKind.輸血 -> Transfusions.of(ids)
    }
}

private val WITHOUT_APPROVAL_HISTORY = setOf(OrderKind.リハビリ, OrderKind.食事, OrderKind.会計依頼)
private val APPROVED = setOf(OrderStatus.有効.name, OrderStatus.準備中.name)

class OrderQuery : Query {
    @GraphQLDescription("UC-027、UC-034～UC-044：受付または入院のオーダー。取り消したものは、includesCancelled のときだけ返す")
    fun orders(sessionId: Long? = null, hospitalizationId: Long? = null, kind: OrderKind? = null, includesCancelled: Boolean = false): List<OrderView> {
        if ((sessionId == null) == (hospitalizationId == null)) reject("受付か入院の、どちらか一つを選んでください")
        val orders = OrderTable.list {
            listOfNotNull(sessionId?.let { OrderTable.sessionId eq it }, hospitalizationId?.let { OrderTable.hospitalizationId eq it }, kind?.let { OrderTable.kind eq it }).compoundAnd()
        }
        return OrderViews.of(orders.filter { includesCancelled || it.status !in Orders.CLOSED })
    }

    fun order(id: Long): OrderView = OrderViews.of(OrderTable.get(id))

    @GraphQLDescription("オーダーの登録、編集、取消などの履歴。古い順。リハビリ、食事、会計依頼では、承認と受諾の履歴を返さない（BR-114）")
    fun orderHistory(orderId: Long): List<OrderHistoryEntry> {
        val hidesApproval = OrderTable.get(orderId).kind in WITHOUT_APPROVAL_HISTORY
        val entries = OrderStatusHistoryTable.list { OrderStatusHistoryTable.orderId eq orderId }.sortedBy { it.id }
            .filter { !hidesApproval || it.status !in APPROVED || it.changes != null || it.reason != null }
        val staff = StaffTable.listByIds(entries.map { it.changedBy })
        return entries.map { OrderHistoryEntry(it.status, staff.getValue(it.changedBy).name, it.changedAt, it.reason, it.changes) }
    }

    @GraphQLDescription("UC-046：依頼一覧。状態を省けば「未承認」と「取消未承認」だけを返す（BR-116）。「取消済」は、実施する職員がまだ確認していない取消（UC-047 A6）")
    fun orderRequests(
        kinds: List<OrderKind>? = null, statuses: List<OrderStatus>? = null, doctorId: Long? = null, wardId: Long? = null, roomId: Long? = null,
    ): List<OrderRequest> {
        val shown = statuses ?: listOf(OrderStatus.未承認, OrderStatus.取消未承認)
        if (shown.any { it == OrderStatus.有効 || it == OrderStatus.取消確認済 }) reject("依頼一覧で選べるのは、未処理の状態だけです")
        val orders = OrderTable.list {
            listOfNotNull(OrderTable.status inList shown, kinds?.let { OrderTable.kind inList it }, doctorId?.let { OrderTable.doctorId eq it }).compoundAnd()
        }
        val stays = Hospitalizations.view(HospitalizationTable.listByIds(orders.mapNotNull { it.hospitalizationId }).values.toList()).associateBy { it.hospitalization.id }
        val (wards, rooms) = wardId?.let(WardCatalog::sameWardIds) to roomId?.let(WardCatalog::sameRoomIds)
        val selected = orders.filter { order ->
            val stay = order.hospitalizationId?.let(stays::get)
            (wards == null || stay?.ward?.id in wards) && (rooms == null || stay?.room?.id in rooms)
        }
        val patients = PatientTable.listByIds(selected.map { it.patientId })
        val alerts = Precautions.alerts(patients.keys)
        val previous = OrderViews.of(OrderTable.listByIds(selected.mapNotNull { it.previousOrderId }).values.toList()).associateBy { it.order.id }
        val changes = OrderStatusHistoryTable.list { (OrderStatusHistoryTable.orderId inList selected.map { it.id }) and OrderStatusHistoryTable.changes.isNotNull() }
            .sortedBy { it.id }.associate { it.orderId to it.changes }
        return OrderViews.of(selected).map { view ->
            val stay = view.order.hospitalizationId?.let(stays::get)
            OrderRequest(patients.getValue(view.order.patientId), alerts.getValue(view.order.patientId), stay?.ward?.name, stay?.room?.name, view, view.order.previousOrderId?.let(previous::get), changes[view.order.id])
        }
    }

    @GraphQLDescription("UC-074 BR-224：処方と注射では薬剤、食事では食品のアレルギーと、「未確認」であることを返す。薬や食材との照合はしない")
    fun allergiesForOrder(patientId: Long, kind: OrderKind): AllergyStatus {
        PatientTable.get(patientId)
        val category = when (kind) {
            OrderKind.処方, OrderKind.注射 -> PatientAllergyCategory.薬剤
            OrderKind.食事 -> PatientAllergyCategory.食品
            else -> reject("アレルギーを示すのは、処方、注射、食事のオーダーだけです")
        }
        return Precautions.statuses(patientId).first { it.category == category }
    }
}
