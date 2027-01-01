package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.Staff
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

data class PrescriptionIssue(
    val prescription: ElectronicPrescription,
    @GraphQLDescription("発行形態を変えた理由、または失敗の原因（A2、BR-094）") val notice: String?,
    @GraphQLDescription("印刷する処方箋または控え。失敗したときは空") val sheet: PrescriptionSheet?,
)

/** 電子処方箋の登録、登録し直し、取消 */
class ElectronicPrescriptions(private val hpki: HpkiAuthenticator, private val service: ElectronicPrescriptionService, private val accounted: AccountedInsurance) {
    fun authenticate(pin: String): OffsetDateTime {
        requireDoctor("HPKI 認証")
        if (!hpki.verify(actor().staffId, pin)) reject("HPKI 認証に失敗しました")
        val now = AppClock.now()
        StaffTable.save(StaffTable.lock(actor().staffId).copy(hpkiVerifiedAt = now))
        return now
    }

    fun issue(orderId: Long, issueType: ElectronicPrescriptionIssueType): PrescriptionIssue {
        requireDoctor("処方箋の発行")
        val order = OrderTable.lock(orderId)
        if (activeOf(orderId) != null) reject("この処方は発行済みです。取り消してから発行してください")
        return register(order, issueType)
    }

    /** BR-095：発行した後に処方を修正したら、登録し直す。古いものは薬局で使えなくする */
    fun reissue(previousOrderId: Long, order: Order) {
        val old = activeOf(previousOrderId) ?: return
        // 職員が修正したものは、医師が承認してから発行する
        val isIssuable = order.status != OrderStatus.未承認
        if (isIssuable && old.issueType == ElectronicPrescriptionIssueType.電子) requireSignable(order)
        invalidate(previousOrderId, ElectronicPrescriptionStatus.再登録により無効)
        if (isIssuable) register(order, old.issueType)
    }

    /** 処方を取り消したら、登録も取り消す */
    fun withdraw(orderId: Long) {
        invalidate(orderId, ElectronicPrescriptionStatus.取消済)
    }

    private fun invalidate(orderId: Long, status: ElectronicPrescriptionStatus): ElectronicPrescription? {
        val old = activeOf(orderId) ?: return null
        old.exchangeNumber?.let { number -> service.cancel(number)?.let { reject("登録済みの処方を無効にできません：$it", "BR-095") } }
        return ElectronicPrescriptionTable.save(old.copy(status = status))
    }

    fun cancel(id: Long): ElectronicPrescription {
        requireDoctor("処方箋の登録の取消")
        // 発行と同じ順に、オーダーから先にロックする
        val order = OrderTable.lock(ElectronicPrescriptionTable.get(id).orderId)
        val prescription = ElectronicPrescriptionTable.lock(id)
        if (prescription.status != ElectronicPrescriptionStatus.登録済) reject("取り消せるのは「登録済」のものだけです")
        prescription.exchangeNumber?.let { number -> service.cancel(number)?.let { reject("登録を取り消せません：$it") } }
        deactivate(order, "処方箋の発行の取消")
        return ElectronicPrescriptionTable.save(prescription.copy(status = ElectronicPrescriptionStatus.取消済))
    }

    /** 処方箋を渡せば、薬局が受け取れるので、職員の受諾を待たない（BR-494） */
    private fun activate(order: Order) {
        if (order.status == OrderStatus.未受諾) Orders.close(order, OrderStatus.有効, ACTIVATED)
    }

    /** 発行で有効になったものだけを、未受諾に戻す。職員が受諾したものと、医師が承認したものは、そのまま（BR-494） */
    private fun deactivate(order: Order, reason: String) {
        if (order.status != OrderStatus.有効) return
        val active = OrderStatusHistoryTable.list { OrderStatusHistoryTable.orderId eq order.id }.sortedBy { it.id }.takeLastWhile { it.status == OrderStatus.有効.name }
        if (active.firstOrNull()?.reason == ACTIVATED) Orders.close(order, OrderStatus.未受諾, reason)
    }

    private fun register(order: Order, wanted: ElectronicPrescriptionIssueType): PrescriptionIssue {
        val view = OrderViews.of(order)
        val rps = (view.content as? Prescription)?.rps ?: reject("処方のオーダーを選んでください")
        if (rps.any { it.rp.dispensing != OrderRpDispensing.院外 }) reject("処方箋を発行できるのは、院外の処方だけです")
        val isElectronic = wanted == ElectronicPrescriptionIssueType.電子
        if (isElectronic) requireSignable(order)
        val sheet = Prescriptions.sheet(view, accounted)
        if (wanted == ElectronicPrescriptionIssueType.`紙（引換番号なし）`) return onPaper(order, null)
        return when (val result = service.register(PrescriptionRegistration(sheet, rps.flatMap { it.items }, isElectronic))) {
            is RegistrationResult.Registered -> {
                val signer = order.doctorId.takeIf { isElectronic }
                val saved = ElectronicPrescriptionTable.add(ElectronicPrescription(0, order.id, wanted, result.exchangeNumber, signer, AppClock.now(), ElectronicPrescriptionStatus.登録済))
                activate(order)
                PrescriptionIssue(saved, null, Prescriptions.sheet(view, accounted))
            }
            is RegistrationResult.Unsupported -> onPaper(order, "登録できない薬を含むので、紙（引換番号なし）に変えました：${result.medicineNames.joinToString("、")}")
            RegistrationResult.Interrupted -> onPaper(order, "登録の途中で取り消したので、紙（引換番号なし）に変えました")
            is RegistrationResult.Failed -> {
                // 登録し直しに失敗すると、有効な処方箋がなくなる
                deactivate(order, "処方箋の登録し直しの失敗")
                PrescriptionIssue(ElectronicPrescriptionTable.add(ElectronicPrescription(0, order.id, wanted, status = ElectronicPrescriptionStatus.失敗)), "登録に失敗しました：${result.cause}", null)
            }
        }
    }

    private fun onPaper(order: Order, notice: String?): PrescriptionIssue {
        val saved = ElectronicPrescriptionTable.add(
            ElectronicPrescription(0, order.id, ElectronicPrescriptionIssueType.`紙（引換番号なし）`, status = ElectronicPrescriptionStatus.登録済),
        )
        activate(order)
        return PrescriptionIssue(saved, notice, Prescriptions.sheet(OrderViews.of(order), accounted))
    }

    private fun requireSignable(order: Order) {
        if (order.createdBy != order.doctorId || actor().staffId != order.doctorId) reject("電子処方箋は、医師本人が入力した処方だけで、その医師が発行できます", "BR-096")
        if (!isAuthenticated(StaffTable.get(order.doctorId))) reject("HPKI 認証の期限が切れています。認証してください", "BR-093")
    }

    /** 認証した当日だけ有効とする（BR-093） */
    private fun isAuthenticated(doctor: Staff) = doctor.hpkiVerifiedAt?.toJstDate() == AppClock.today()

    companion object {
        private const val ACTIVATED = "処方箋の発行により有効"

        /** いま有効な発行 */
        fun activeOf(orderId: Long): ElectronicPrescription? = activeOf(listOf(orderId))[orderId]

        fun activeOf(orderIds: List<Long>): Map<Long, ElectronicPrescription> = ElectronicPrescriptionTable.list {
            (ElectronicPrescriptionTable.orderId inList orderIds) and (ElectronicPrescriptionTable.status eq ElectronicPrescriptionStatus.登録済)
        }.associateBy { it.orderId }
    }
}

class ElectronicPrescriptionQuery : Query {
    @GraphQLDescription("UC-036 A3：処方の登録履歴。新しい順")
    fun prescriptionIssues(orderId: Long): List<ElectronicPrescription> {
        OrderTable.get(orderId)
        return ElectronicPrescriptionTable.list { ElectronicPrescriptionTable.orderId eq orderId }.sortedByDescending { it.id }
    }
}

class ElectronicPrescriptionMutation(private val prescriptions: ElectronicPrescriptions) : Mutation {
    @GraphQLDescription("UC-036 A1：HPKI 認証をする。認証した日時を返す")
    fun authenticateWithHpki(pin: String): OffsetDateTime = prescriptions.authenticate(pin)

    @GraphQLDescription("UC-036：発行形態を選んで処方箋を発行する。失敗したら notice に原因を返すので、やり直すか、紙（引換番号なし）を選ぶ")
    fun issuePrescription(orderId: Long, issueType: ElectronicPrescriptionIssueType): PrescriptionIssue = prescriptions.issue(orderId, issueType)

    @GraphQLDescription("UC-036 A3：登録履歴から 1 件を選んで取り消す")
    fun cancelPrescriptionIssue(id: Long): ElectronicPrescription = prescriptions.cancel(id)
}
