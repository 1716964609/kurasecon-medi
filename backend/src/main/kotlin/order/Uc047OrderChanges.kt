package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("オーダーの変更。受付、入院、担当医は変えられない")
data class OrderChangeInput(
    @GraphQLDescription("省けば、元の日付のまま") val startDate: LocalDate? = null,
    val isDateUndecided: Boolean = false,
    val note: String? = null,
    val insuranceCombinationId: Long? = null,
    @GraphQLDescription("示された注意を確認したうえで続けるか") val acceptsWarnings: Boolean = false,
)

/** 実施記録と、検体検査の結果（BR-244）。取り消したものと、スキップは数えない */
object OrderExecutions {
    /** 実施した日。[rpId] を渡すと、その Rp だけを見る */
    fun datesOf(orderId: Long, rpId: Long? = null): List<LocalDate> {
        val tasks = TaskTable.list { TaskTable.orderId eq orderId }.filter { rpId == null || it.orderRpId == rpId }
        val administered = Tasks.recordsOf(tasks.map { it.id }).values.filter { it.result == AdministrationRecordResult.実施 }.map { it.performedAt.toJstDate() }
        val received = DepartmentReceptionTable.list { (DepartmentReceptionTable.orderId eq orderId) and (DepartmentReceptionTable.status eq DepartmentReceptionStatus.実施済) }
            .mapNotNull { it.performedAt?.toJstDate() }
        return administered + received + Rehabilitations.recordedDates(orderId) + LabTestResults.datesOf(orderId)
    }
}

class OrderChanges(private val prescriptions: ElectronicPrescriptions) {
    private companion object {
        /** 何日も続くので、ある日から止められるもの */
        val LASTING = setOf(OrderKind.処方, OrderKind.注射, OrderKind.リハビリ, OrderKind.食事)
    }

    private fun lockOpen(orderId: Long): Order {
        val order = OrderTable.lock(orderId)
        if (order.status in Orders.CLOSED) reject("取り消したオーダーは変えられません。複製するか、新しく作ってください", "BR-115")
        return order
    }

    /** 処方と注射は、新しい番号のオーダーにする（BR-121）。ほかは、同じ番号のまま内容を替える */
    fun change(orderId: Long, change: OrderChangeInput, input: OrderInput): Order {
        val old = lockOpen(orderId)
        if (OrderExecutions.datesOf(orderId).isNotEmpty()) reject("実施記録または検査の結果があるので編集できません。ある日からの中止だけができます", "BR-118")
        val date = change.startDate ?: old.startDate.takeIf { !change.isDateUndecided }
        val header = OrderHeaderInput(
            old.sessionId, old.hospitalizationId, old.doctorId, date, date == null, change.note, change.insuranceCombinationId ?: old.insuranceCombinationId, change.acceptsWarnings,
        )
        val before = OrderViews.of(old)
        if (old.kind != OrderKind.処方 && old.kind != OrderKind.注射) return Orders.replace(old, header, input, before)
        val new = Orders.place(header, input, previous = old)
        val differences = OrderDescriptions.differences(before, OrderViews.of(new))
        Orders.recordStatus(new, "オーダー $orderId を変更", differences)
        Orders.close(old, OrderStatus.取消済, "変更により、オーダー ${new.id} に替えた")
        prescriptions.reissue(orderId, new)
        return new
    }

    /** ある日から止める。Rp を選ぶと、その Rp だけを止める（A3） */
    fun discontinue(orderId: Long, from: LocalDate, rpNumber: Int?, reason: String?): Order {
        val order = lockOpen(orderId)
        val start = order.startDate ?: reject("日付が未定のオーダーは、取消を使ってください")
        if (order.kind !in LASTING) reject("期間のないオーダーは、取消を使ってください")
        val rps = OrderRpTable.list { OrderRpTable.orderId eq orderId }
        val chosen = rpNumber?.let { number -> rps.firstOrNull { it.rpNumber == number } ?: reject("Rp $number がありません") }
        val last = OrderExecutions.datesOf(orderId, chosen?.id).maxOrNull()
        validate {
            check(from >= AppClock.today(), "BR-120") { "中止する日は、今日以降にしてください" }
            check(last == null || from > last, "BR-120") { "中止する日は、最後に実施した日（$last）より後にしてください" }
            check(order.endDate == null || from <= order.endDate, "BR-120") { "中止する日が、オーダーの終了日より後です" }
            check(chosen != null || from > start) { "開始日から止めるときは、取消を使ってください" }
        }
        val before = OrderViews.of(order)
        val endDate = when (order.kind) {
            OrderKind.処方, OrderKind.注射 -> {
                val stopped = rps.map { if (chosen == null || it.id == chosen.id) it.copy(discontinuedFrom = from) else it }
                // 開始日から止めた Rp は、一度も使わないので、終了日の計算に入れない
                val remaining = stopped.filter { rp -> rp.discontinuedFrom.let { it == null || it > start } }
                if (remaining.isEmpty()) reject("すべての Rp を開始日から止めるときは、取消を使ってください")
                stopped.forEach(OrderRpTable::overwrite)
                remaining.mapNotNull { OrderRps.endOf(order.kind, it, start) }.maxOrNull()
            }
            OrderKind.リハビリ -> from.minusDays(1)
            OrderKind.食事 -> {
                val detail = MealOrderDetailTable.list { MealOrderDetailTable.orderId eq orderId }.single()
                MealOrderDetailTable.overwrite(detail.copy(endTiming = MealOrderDetailEndTiming.夕, isEndedByDischarge = false))
                from.minusDays(1)
            }
            OrderKind.検体検査, OrderKind.生体検査, OrderKind.照射, OrderKind.会計依頼, OrderKind.輸血 -> error("期間のないオーダー")
        }
        BarcodeLabels.invalidate(orderId, from, chosen?.id)
        val saved = OrderTable.save(order.copy(endDate = endDate, status = Orders.pending()))
        Orders.recordStatus(saved, "$from から中止${reason?.let { "：$it" }.orEmpty()}", OrderDescriptions.differences(before, OrderViews.of(saved)))
        Orders.notify(saved)
        return saved
    }

    /** 出さなかったことにする。職員が取り消すと、医師の承認を待つ（A4） */
    fun cancel(orderId: Long, reason: String): Order {
        val order = lockOpen(orderId)
        if (reason.isBlank()) reject("取り消す理由を入力してください")
        // リハビリは、職員だけでも取り消せる（BR-102）
        if (order.kind == OrderKind.リハビリ) return Rehabilitations.cancel(orderId, reason)
        if (actor().isDoctor) return finishCancel(order, reason)
        requireUnperformed(order)
        if (order.status == OrderStatus.取消未承認) reject("すでに、取消の承認を待っています")
        return Orders.close(order, OrderStatus.取消未承認, reason)
    }

    fun finishCancel(order: Order, reason: String?): Order {
        requireUnperformed(order)
        prescriptions.withdraw(order.id)
        return Orders.close(order, OrderStatus.取消済, reason)
    }

    private fun requireUnperformed(order: Order) {
        if (OrderExecutions.datesOf(order.id).isNotEmpty()) reject("実施記録または検査の結果があるので取り消せません。実施記録は、先にすべて取り消してください", "BR-119")
    }

    /** A1：日付未定のオーダーの日付を決める */
    fun decideDate(orderId: Long, date: LocalDate): Order {
        requireDoctor("実施日の決定")
        val order = lockOpen(orderId)
        if (order.status != OrderStatus.準備中) reject("日付を決められるのは、「準備中」のオーダーだけです")
        val admittedOn = order.hospitalizationId?.let(HospitalizationTable::get)?.admittedOn
        validate {
            check(date >= AppClock.today()) { "実施日は、今日以降にしてください" }
            check(admittedOn == null || date >= admittedOn) { "実施日が、入院日より前です" }
        }
        val rps = OrderRpTable.list { OrderRpTable.orderId eq orderId }
        val endDate = when (order.kind) {
            OrderKind.処方, OrderKind.注射 -> rps.mapNotNull { OrderRps.endOf(order.kind, it, date) }.maxOrNull()
            OrderKind.リハビリ, OrderKind.食事 -> order.endDate
            OrderKind.検体検査, OrderKind.生体検査, OrderKind.照射, OrderKind.会計依頼, OrderKind.輸血 -> date
        }
        if (order.kind == OrderKind.注射) {
            val timings = OrderRpTimingTable.list { OrderRpTimingTable.orderRpId inList rps.map { it.id } }.groupBy { it.orderRpId }
            rps.forEach { TaskTable.addAll(Tasks.expand(it, timings[it.id].orEmpty(), date)) }
        }
        OrderTable.overwrite(order.copy(startDate = date, endDate = endDate))
        return Orders.close(OrderTable.get(orderId), OrderStatus.有効, "実施日を $date に決めた")
    }

    /** A6：実施する職員が、取消を確認する */
    fun confirmCancel(orderId: Long): Order {
        val order = OrderTable.lock(orderId)
        if (actor().isDoctor) reject("取消は、実施する職員が確認します")
        if (order.status != OrderStatus.取消済) reject("確認できるのは、「取消済」のオーダーだけです")
        return Orders.close(order, OrderStatus.取消確認済, null)
    }
}

class OrderChangeMutation(private val changes: OrderChanges) : Mutation {
    private fun change(id: Long, change: OrderChangeInput, input: OrderInput) = OrderViews.of(changes.change(id, change, input))

    @GraphQLDescription("UC-047：処方を変更する。新しい番号のオーダーになる（BR-121）")
    fun changePrescription(id: Long, change: OrderChangeInput, input: PrescriptionInput): OrderView = change(id, change, input)

    @GraphQLDescription("UC-047：注射を変更する。新しい番号のオーダーになり、ラベルの再印刷が必要になる（BR-121）")
    fun changeInjection(id: Long, change: OrderChangeInput, input: InjectionInput): OrderView = change(id, change, input)

    @GraphQLDescription("UC-047：検体検査を変更する")
    fun changeLabTests(id: Long, change: OrderChangeInput, input: LabTestOrderInput): OrderView = change(id, change, input)

    @GraphQLDescription("UC-047：生体検査を変更する")
    fun changePhysiologicalTests(id: Long, change: OrderChangeInput, input: PhysiologicalOrderInput): OrderView = change(id, change, input)

    @GraphQLDescription("UC-047：照射を変更する")
    fun changeImaging(id: Long, change: OrderChangeInput, input: ImagingOrderInput): OrderView = change(id, change, input)

    @GraphQLDescription("UC-047：食事を変更する")
    fun changeMeal(id: Long, change: OrderChangeInput, input: MealOrderInput): OrderView = change(id, change, input)

    @GraphQLDescription("UC-047：会計依頼を変更する")
    fun changeAccountingRequest(id: Long, change: OrderChangeInput, input: AccountingRequestInput): OrderView = change(id, change, input)

    @GraphQLDescription("UC-047：輸血を変更する")
    fun changeTransfusion(id: Long, change: OrderChangeInput, input: TransfusionInput): OrderView = change(id, change, input)

    @GraphQLDescription("UC-047：ある日から中止する。rpNumber を渡すと、その Rp だけを止める（A3）")
    fun discontinueOrder(id: Long, from: LocalDate, rpNumber: Int? = null, reason: String? = null): OrderView = OrderViews.of(changes.discontinue(id, from, rpNumber, reason))

    @GraphQLDescription("UC-047：オーダーを取り消す。職員が取り消すと「取消未承認」になる（A4）")
    fun cancelOrder(id: Long, reason: String): OrderView = OrderViews.of(changes.cancel(id, reason))

    @GraphQLDescription("UC-047 A1：日付未定のオーダーの実施日を決める。「有効」になる")
    fun decideOrderDate(id: Long, date: LocalDate): OrderView = OrderViews.of(changes.decideDate(id, date))

    @GraphQLDescription("UC-047 A6：実施する職員が、取消を確認する")
    fun confirmOrderCancellation(id: Long): OrderView = OrderViews.of(changes.confirmCancel(id))
}
