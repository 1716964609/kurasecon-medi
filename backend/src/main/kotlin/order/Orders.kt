package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationStatus
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationUsage
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinations
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionStatus
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.Staff
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.eq

@GraphQLDescription("すべてのオーダーに共通する部分")
data class OrderHeaderInput(
    @GraphQLDescription("外来の受付。入院のときは空") val sessionId: Long? = null,
    @GraphQLDescription("入院。外来のときは空") val hospitalizationId: Long? = null,
    @GraphQLDescription("担当医。医師が入力するときは本人になる。職員が代行入力するときは必ず選ぶ") val doctorId: Long? = null,
    @GraphQLDescription("開始日または実施日。省けば、外来は受付の日、入院は今日") val startDate: LocalDate? = null,
    @GraphQLDescription("日付未定（BR-100）") val isDateUndecided: Boolean = false,
    val note: String? = null,
    val insuranceCombinationId: Long? = null,
    @GraphQLDescription("示された注意を確認したうえで続けるか") val acceptsWarnings: Boolean = false,
)

/** オーダーを出す相手と日付。種類ごとの検査で使う */
class OrderContext(
    val patient: Patient,
    val session: Session?,
    val hospitalization: Hospitalization?,
    val doctor: Staff,
    /** 日付未定なら null */
    val date: LocalDate?,
    /** 変更するとき、元になるオーダー */
    val replacedOrderId: Long? = null,
) {
    val scope = if (session != null) OrderScope.外来 else OrderScope.入院

    /** マスターを選ぶ日 */
    val masterDate: LocalDate = date ?: AppClock.today()
    private val warnings = mutableListOf<String>()

    /** 医師が確かめれば続けられる注意 */
    fun warn(warning: String) {
        warnings += warning
    }

    fun requireAccepted(acceptsWarnings: Boolean) {
        if (warnings.isNotEmpty() && !acceptsWarnings) throw BusinessException(ErrorCode.NEEDS_CONFIRMATION, warnings.toList())
    }
}

/** 検査を終えた内容。[store] が、種類ごとの表に書く */
class OrderPlan(val kind: OrderKind, val endDate: LocalDate? = null, val refillCount: Int? = null, val store: (Long) -> Unit)

/** オーダーの種類ごとの入力（NFR-041）。種類を足すと、扱いを書いていない場所がコンパイルで分かる */
sealed interface OrderInput {
    /** 患者がいなくても分かる検査（BR-278）。セットを登録するときにも使う */
    fun checkContent(date: LocalDate, problems: Problems)

    /** 問題がなければ、書き込む内容を返す */
    fun plan(context: OrderContext, problems: Problems): OrderPlan

    /** 入院する前から出せるか */
    fun acceptsPlannedStay(): Boolean = false
}

object Orders {
    val CLOSED = setOf(OrderStatus.取消済, OrderStatus.取消確認済)

    /** 終了日がなければ、ずっと続くもの */
    val CONTINUING = listOf(OrderKind.リハビリ, OrderKind.食事)

    fun place(header: OrderHeaderInput, input: OrderInput, previous: Order? = null): Order {
        val (context, plan) = check(header, input, previous)
        val order = OrderTable.add(
            Order(
                0, context.patient.id, plan.kind, context.scope, context.session?.id, context.hospitalization?.id, context.doctor.id, actor().staffId,
                header.insuranceCombinationId, initialStatus(context.date), context.date, plan.endDate, header.note?.ifBlank { null }, previous?.id, plan.refillCount,
            ),
        )
        plan.store(order.id)
        recordStatus(order, null)
        notify(order)
        return order
    }

    /** 同じ番号のまま、内容を替える（UC-047）。処理待ちに戻し、差分を残す */
    fun replace(old: Order, header: OrderHeaderInput, input: OrderInput, before: OrderView): Order {
        val (context, plan) = check(header, input, old)
        clearDetails(old)
        val saved = OrderTable.save(
            old.copy(
                doctorId = context.doctor.id, insuranceCombinationId = header.insuranceCombinationId, status = initialStatus(context.date), startDate = context.date, endDate = plan.endDate,
                note = header.note?.ifBlank { null },
            ),
        )
        plan.store(saved.id)
        recordStatus(saved, null, OrderDescriptions.differences(before, OrderViews.of(saved)))
        notify(saved)
        return saved
    }

    private fun check(header: OrderHeaderInput, input: OrderInput, previous: Order?): Pair<OrderContext, OrderPlan> {
        val context = contextOf(header, input.acceptsPlannedStay(), previous?.id)
        lateinit var plan: OrderPlan
        validate { plan = input.plan(context, this) }
        if (previous != null && previous.kind != plan.kind) reject("種類の違うオーダーには変えられません")
        context.requireAccepted(header.acceptsWarnings)
        header.insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, context.patient.id, context.masterDate) }
        return context to plan
    }

    private fun clearDetails(order: Order) {
        fun <R : Any> RecordTable<R>.clear(orderId: Column<Long>) = list { orderId eq order.id }.forEach { remove(idOf(it)) }
        when (order.kind) {
            OrderKind.検体検査 -> LabTestOrderItemTable.clear(LabTestOrderItemTable.orderId)
            OrderKind.生体検査 -> PhysiologicalOrderItemTable.clear(PhysiologicalOrderItemTable.orderId)
            OrderKind.照射 -> ImagingOrderDetailTable.clear(ImagingOrderDetailTable.orderId)
            OrderKind.食事 -> MealOrderDetailTable.clear(MealOrderDetailTable.orderId)
            OrderKind.会計依頼 -> {
                AccountingRequestItemTable.clear(AccountingRequestItemTable.orderId)
                AccountingRequestChoiceTable.clear(AccountingRequestChoiceTable.orderId)
            }
            OrderKind.輸血 -> TransfusionOrderDetailTable.clear(TransfusionOrderDetailTable.orderId)
            // 処方と注射は新しい番号のオーダーにし、リハビリは専用の操作で変える
            OrderKind.処方, OrderKind.注射, OrderKind.リハビリ -> error("${order.kind}は、内容を替えられない")
        }
    }

    /** 処理待ちの状態。職員の操作は医師の承認を、医師の操作は職員の受諾を待つ */
    fun pending() = if (actor().isDoctor) OrderStatus.未受諾 else OrderStatus.未承認

    /** 職員が入力したものは「未承認」、医師が入力したものは「未受諾」。医師が日付を決めていなければ「準備中」（UC-039 A1） */
    private fun initialStatus(date: LocalDate?) = when {
        actor().isDoctor && date == null -> OrderStatus.準備中
        else -> pending()
    }

    fun contextOf(header: OrderHeaderInput, acceptsPlannedStay: Boolean, replacedOrderId: Long? = null): OrderContext {
        if ((header.sessionId == null) == (header.hospitalizationId == null)) reject("受付か入院の、どちらか一つを選んでください")
        if (header.isDateUndecided && header.startDate != null) reject("日付未定のときは、日付を入れないでください")
        val session = header.sessionId?.let(SessionTable::get)
        val hospitalization = header.hospitalizationId?.let(HospitalizationTable::get)
        val date = if (header.isDateUndecided) null else header.startDate ?: session?.scheduledAt?.toJstDate() ?: AppClock.today()
        if (hospitalization != null) {
            val isUsable = hospitalization.status in Hospitalizations.STAYING || (acceptsPlannedStay && hospitalization.status == HospitalizationStatus.入院予定)
            if (!isUsable) reject("この患者は入院中ではありません")
            if (date != null && hospitalization.admittedOn != null && date < hospitalization.admittedOn) reject("開始日が入院日より前です")
        }
        val doctorId = if (actor().isDoctor) actor().staffId else header.doctorId ?: reject("担当医を選んでください")
        Hospitalizations.requireDoctorOn(doctorId, AppClock.today())
        val patient = PatientTable.get(session?.patientId ?: hospitalization!!.patientId)
        return OrderContext(patient, session, hospitalization, StaffTable.get(doctorId), date, replacedOrderId).also {
            // UC-034 A7
            if (session != null && Hospitalizations.ofPatient(patient.id).any { stay -> Hospitalizations.isStayingOn(stay, it.masterDate) }) {
                it.warn("この患者は入院中です。入院のオーダーに変えてください")
            }
        }
    }

    fun recordStatus(order: Order, reason: String?, changes: String? = null) =
        OrderStatusHistoryTable.add(OrderStatusHistory(0, order.id, order.status.name, actor().staffId, AppClock.now(), reason, changes))

    /** 状態を変え、理由を履歴に残し、会計に知らせる */
    fun close(order: Order, status: OrderStatus, reason: String?): Order {
        val saved = OrderTable.save(order.copy(status = status))
        if (status in CLOSED) BarcodeLabels.invalidate(order.id)
        recordStatus(saved, reason)
        notify(saved)
        return saved
    }

    /** 後ろのモジュール（会計）に、内容が変わったことを知らせる（C-002） */
    fun notify(order: Order) {
        enqueue(Topic.オーダーの内容変更, order.id)
        order.hospitalizationId?.let { enqueue(Topic.入院の内容変更, it) }
        order.sessionId?.let(SessionTable::get)?.takeIf { it.status == SessionStatus.会計待 || it.status == SessionStatus.会計済 }
            ?.let { enqueue(Topic.外来会計の内容変更, it.id) }
    }
}

/** 取り消したオーダーも記録として残るので、入院を消せない */
val ordersOfHospitalization = HospitalizationUsage { id ->
    listOfNotNull("オーダーがあります。取り消したものも含めて、オーダーのある入院は取り消せません".takeIf { OrderTable.exists { OrderTable.hospitalizationId eq id } })
}
