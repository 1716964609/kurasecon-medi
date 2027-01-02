package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientAlerts
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Precautions
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.compoundAnd
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.notInList

@GraphQLDescription("部門で行う検査や撮影")
data class DepartmentOrderView(
    val patient: Patient,
    val alerts: PatientAlerts,
    val wardName: String?,
    val roomName: String?,
    val order: OrderView,
    @GraphQLDescription("取り消していない受付。まだ来ていなければ空") val reception: DepartmentReception?,
    val receivedByName: String?,
    val performedByName: String?,
)

object DepartmentReceptions {
    private val DEPARTMENTS = mapOf(
        OrderKind.照射 to DepartmentReceptionDepartment.放射, OrderKind.検体検査 to DepartmentReceptionDepartment.検査, OrderKind.生体検査 to DepartmentReceptionDepartment.検査,
    )

    fun list(department: DepartmentReceptionDepartment, date: LocalDate, patientId: Long?): List<DepartmentOrderView> {
        val kinds = DEPARTMENTS.filterValues { it == department }.keys
        return view(
            OrderTable.list {
                listOfNotNull(
                    OrderTable.startDate eq date, OrderTable.kind inList kinds, OrderTable.status notInList Orders.CLOSED, patientId?.let { OrderTable.patientId eq it },
                ).compoundAnd()
            },
        )
    }

    fun view(orders: List<Order>): List<DepartmentOrderView> {
        val patients = PatientTable.listByIds(orders.map { it.patientId })
        val alerts = Precautions.alerts(patients.keys)
        val stays = Hospitalizations.view(HospitalizationTable.listByIds(orders.mapNotNull { it.hospitalizationId }).values.toList()).associateBy { it.hospitalization.id }
        val receptions = activeOf(orders.map { it.id })
        val staff = StaffTable.listByIds(receptions.values.flatMap { listOfNotNull(it.receivedBy, it.performedBy) })
        return OrderViews.of(orders).map { view ->
            val stay = view.order.hospitalizationId?.let(stays::get)
            val reception = receptions[view.order.id]
            DepartmentOrderView(
                patients.getValue(view.order.patientId), alerts.getValue(view.order.patientId), stay?.ward?.name, stay?.room?.name, view, reception,
                reception?.let { staff.getValue(it.receivedBy).name }, reception?.performedBy?.let(staff::getValue)?.name,
            )
        }
    }

    private fun activeOf(orderIds: List<Long>): Map<Long, DepartmentReception> = DepartmentReceptionTable.list {
        (DepartmentReceptionTable.orderId inList orderIds) and (DepartmentReceptionTable.status neq DepartmentReceptionStatus.取消)
    }.associateBy { it.orderId }

    private fun lockReady(orderId: Long): Order {
        val order = OrderTable.lock(orderId)
        if (order.kind !in DEPARTMENTS) reject("部門で受け付けるのは、検体検査、生体検査、照射だけです")
        if (order.status != OrderStatus.有効) reject("オーダーが「${order.status}」なので、受付も実施もできません")
        return order
    }

    fun receive(orderId: Long): DepartmentOrderView {
        val order = lockReady(orderId)
        if (activeOf(listOf(orderId)).isNotEmpty()) reject("すでに受け付けています")
        DepartmentReceptionTable.add(DepartmentReception(0, orderId, DEPARTMENTS.getValue(order.kind), AppClock.now(), actor().staffId, status = DepartmentReceptionStatus.受付済))
        return view(listOf(order)).single()
    }

    /** 実施の記録。会計に知らせる。[performedAt] は、後から記録するときの、実際に行った日時（BR-534） */
    fun perform(orderId: Long, performedAt: OffsetDateTime? = null): DepartmentOrderView {
        val order = lockReady(orderId)
        val reception = activeOf(listOf(orderId))[orderId] ?: reject("先に、部門の受付を登録してください", "BR-130")
        if (reception.status == DepartmentReceptionStatus.実施済) reject("すでに実施済みです")
        if (performedAt != null && performedAt > AppClock.now()) reject("実施した日時が、いまより後です", "BR-534")
        if (performedAt != null && order.startDate != null && performedAt.toJstDate() < order.startDate) reject("実施した日時が、オーダーの開始日（${order.startDate}）より前です", "BR-534")
        DepartmentReceptionTable.overwrite(reception.copy(status = DepartmentReceptionStatus.実施済, performedAt = performedAt ?: AppClock.now(), performedBy = actor().staffId))
        Orders.notify(order)
        return view(listOf(order)).single()
    }

    /** A2。実施した後の取消には、理由も要る（BR-119、BR-129） */
    fun cancel(orderId: Long, reason: String?): DepartmentOrderView {
        val order = OrderTable.lock(orderId)
        val reception = activeOf(listOf(orderId))[orderId] ?: reject("取り消す受付がありません")
        val isPerformed = reception.status == DepartmentReceptionStatus.実施済
        if (isPerformed && reason.isNullOrBlank()) reject("実施を取り消す理由を入力してください", "BR-129")
        DepartmentReceptionTable.overwrite(reception.copy(status = DepartmentReceptionStatus.取消))
        if (isPerformed) {
            Orders.recordStatus(order, "部門の実施を取消：$reason")
            Orders.notify(order)
        }
        return view(listOf(order)).single()
    }

    /** A3：オーダーを「未承認」に戻して、医師の依頼一覧に出す。医師が直すか承認するまで、実施できない */
    fun requestRevision(orderId: Long, reason: String): DepartmentOrderView {
        val order = lockReady(orderId)
        if (reason.isBlank()) reject("修正してほしい内容を入力してください")
        if (activeOf(listOf(orderId))[orderId]?.status == DepartmentReceptionStatus.実施済) reject("実施済みのオーダーは修正できません。先に、実施を取り消してください", "BR-118")
        return view(listOf(Orders.close(order, OrderStatus.未承認, "修正の依頼：$reason"))).single()
    }
}

class DepartmentReceptionQuery : Query {
    @GraphQLDescription("UC-051：部門の、1 日分の依頼一覧。日付を省けば今日。日付未定のオーダーは含まない")
    fun departmentOrders(department: DepartmentReceptionDepartment, date: LocalDate? = null, patientId: Long? = null): List<DepartmentOrderView> =
        DepartmentReceptions.list(department, date ?: AppClock.today(), patientId)
}

class DepartmentReceptionMutation : Mutation {
    @GraphQLDescription("UC-051：検査室に来た患者を受け付ける")
    fun receiveAtDepartment(orderId: Long): DepartmentOrderView = DepartmentReceptions.receive(orderId)

    @GraphQLDescription("UC-051：撮影または検査を、実施済みとして記録する。先に受付が要る（BR-130）")
    fun performAtDepartment(orderId: Long, @GraphQLDescription("実施した日時。後から記録するときに入れる。省けば、いま") performedAt: OffsetDateTime? = null): DepartmentOrderView =
        DepartmentReceptions.perform(orderId, performedAt)

    @GraphQLDescription("UC-051 A2：部門の受付を取り消す。実施した後なら、理由が要る")
    fun cancelDepartmentReception(orderId: Long, reason: String? = null): DepartmentOrderView = DepartmentReceptions.cancel(orderId, reason)

    @GraphQLDescription("UC-051 A3：実際に行う内容と違うオーダーの修正を、医師に頼む")
    fun requestOrderRevision(orderId: Long, reason: String): DepartmentOrderView = DepartmentReceptions.requestRevision(orderId, reason)
}
