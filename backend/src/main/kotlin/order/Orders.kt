package com.sunlightjetrans.henrypoc.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.BusinessException
import com.sunlightjetrans.henrypoc.common.ErrorCode
import com.sunlightjetrans.henrypoc.common.Problems
import com.sunlightjetrans.henrypoc.common.Topic
import com.sunlightjetrans.henrypoc.common.actor
import com.sunlightjetrans.henrypoc.common.enqueue
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.toJstDate
import com.sunlightjetrans.henrypoc.common.validate
import com.sunlightjetrans.henrypoc.karte.Hospitalization
import com.sunlightjetrans.henrypoc.karte.HospitalizationStatus
import com.sunlightjetrans.henrypoc.karte.HospitalizationTable
import com.sunlightjetrans.henrypoc.karte.Hospitalizations
import com.sunlightjetrans.henrypoc.karte.InsuranceCombinations
import com.sunlightjetrans.henrypoc.karte.Patient
import com.sunlightjetrans.henrypoc.karte.PatientTable
import com.sunlightjetrans.henrypoc.karte.Session
import com.sunlightjetrans.henrypoc.karte.SessionStatus
import com.sunlightjetrans.henrypoc.karte.SessionTable
import com.sunlightjetrans.henrypoc.karte.Staff
import com.sunlightjetrans.henrypoc.karte.StaffTable
import java.time.LocalDate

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
    /** 問題がなければ、書き込む内容を返す */
    fun plan(context: OrderContext, problems: Problems): OrderPlan

    /** 入院する前から出せるか */
    fun acceptsPlannedStay(): Boolean = false
}

object Orders {
    val CLOSED = setOf(OrderStatus.取消済, OrderStatus.取消確認済)

    fun place(header: OrderHeaderInput, input: OrderInput, previous: Order? = null): Order {
        val context = contextOf(header, input.acceptsPlannedStay())
        var plan: OrderPlan? = null
        validate { plan = input.plan(context, this) }
        context.requireAccepted(header.acceptsWarnings)
        header.insuranceCombinationId?.let { InsuranceCombinations.requireUsable(it, context.patient.id, context.masterDate) }
        val order = OrderTable.add(
            Order(
                0, context.patient.id, plan!!.kind, context.scope, context.session?.id, context.hospitalization?.id, context.doctor.id, actor().staffId,
                header.insuranceCombinationId, initialStatus(context.date), context.date, plan.endDate, header.note?.ifBlank { null }, previous?.id, plan.refillCount,
            ),
        )
        plan.store(order.id)
        recordStatus(order, null)
        notify(order)
        return order
    }

    /** 職員が入力したものは「未承認」、医師が入力したものは「未受諾」。医師が日付を決めていなければ「準備中」（UC-039 A1） */
    private fun initialStatus(date: LocalDate?) = when {
        !actor().isDoctor -> OrderStatus.未承認
        date == null -> OrderStatus.準備中
        else -> OrderStatus.未受諾
    }

    private fun contextOf(header: OrderHeaderInput, acceptsPlannedStay: Boolean): OrderContext {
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
        return OrderContext(patient, session, hospitalization, StaffTable.get(doctorId), date).also {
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
