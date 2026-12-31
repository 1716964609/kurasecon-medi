package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.reject
import java.time.LocalDate

class RouteSwitchMutation(private val check: RouteSwitchCheck) : Mutation {
    @GraphQLDescription("UC-088：startDate の支払方法を前日で終え、その日から input の支払方法にする。期間が終わっていれば、その終わりの日まで。reason は、保険会社がやめた、患者が希望した、登録を間違えた、その他から選ぶ（BR-358）。" +
        "今の支払方法と同じ日から始めて置き換えられるのは、登録を間違えたときだけ。会計は裏側で計算し直し、確定済みなら「要再確定」にする。病名と治療計画は変えない（BR-356）")
    fun switchPaymentRoute(accidentId: Long, startDate: LocalDate, input: PaymentRouteInput, reason: AccidentPaymentRouteEndReason, note: String? = null): TrafficAccidentView {
        val accident = PatientTrafficAccidentTable.lock(accidentId)
        if (reason !in PaymentRoutes.SWITCH_REASONS) reject("理由を、${PaymentRoutes.SWITCH_REASONS.joinToString("、")}から選んでください", "BR-358")
        if ((note?.length ?: 0) > MAX_NOTE) reject("理由の補足は $MAX_NOTE 文字までにしてください")
        val target = PaymentRoutes.requireSwitchable(accidentId, startDate)
        if (startDate == target.startDate && reason != AccidentPaymentRouteEndReason.登録を間違えた) reject("今の支払方法の開始日と同じです。その日から変えられるのは、登録を間違えたときだけです", "BR-355")
        val blockers = check.blockersOf(target, startDate)
        if (blockers.isNotEmpty()) throw BusinessException(ErrorCode.INVALID, blockers, "BR-357")
        val new = PaymentRoutes.check(accident, input, startDate).also { PaymentRoutes.requireDifferent(target, it) }
        PaymentRoutes.replace(target, new.toRoute(), reason, note?.trim()?.ifEmpty { null })
        return TrafficAccidents.view(listOf(PatientTrafficAccidentTable.get(accidentId))).single()
    }

    private companion object {
        const val MAX_NOTE = 500
    }
}
