package com.sunlightjetrans.henrypoc.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.Topic
import com.sunlightjetrans.henrypoc.common.actor
import com.sunlightjetrans.henrypoc.common.enqueue
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("新しい支払方法（UC-081、UC-087、UC-088）")
data class PaymentRouteInput(
    @GraphQLDescription("確認中のほかの四つから選ぶ（BR-315）") val method: AccidentPaymentRouteMethod,
    @GraphQLDescription("支払う保険会社。一括対応では必ず要る") val accidentInsurerId: Long? = null,
    @GraphQLDescription("保険会社が認めた傷病と部位") val coveredRange: String? = null,
    @GraphQLDescription("途中で止まることがあると患者に説明した日。一括対応では必ず要る（BR-318）") val explainedOn: LocalDate? = null,
    @GraphQLDescription("労災で使う、患者の労災保険") val accidentInsuranceId: Long? = null,
)

/** 事故の支払方法の期間。決めるときも切り替えるときも、同じ検査をする */
object PaymentRoutes {
    private const val MAX_RANGE = 500

    /** 保険会社に渡すことになる文書（UC-081 手順 4） */
    fun documentsFor(method: AccidentPaymentRouteMethod): List<AccidentDocument> = when (method) {
        AccidentPaymentRouteMethod.一括対応 -> listOf(AccidentDocument.診断書, AccidentDocument.診療報酬明細書)
        else -> emptyList()
    }

    /** 検査をして、[start] から始まる支払方法を作る。まだ保存しない */
    fun routeOf(accident: PatientTrafficAccident, input: PaymentRouteInput, start: LocalDate): AccidentPaymentRoute {
        val isLumpSum = input.method == AccidentPaymentRouteMethod.一括対応
        if (input.method == AccidentPaymentRouteMethod.確認中) reject("支払方法を選んでください", "BR-315")
        if (input.method == AccidentPaymentRouteMethod.健康保険) reject("健康保険は、まだ選べません", "BR-315")
        validate {
            check(!isLumpSum || input.accidentInsurerId != null, "BR-315") { "一括対応では、支払う保険会社を選んでください" }
            check(!isLumpSum || input.explainedOn != null, "BR-318") { "保険会社が途中でやめることがあり、そのときは患者が払うことになると説明した日を入力してください" }
            check(input.explainedOn == null || input.explainedOn <= AppClock.today()) { "説明した日が未来の日付です" }
            check((input.coveredRange?.length ?: 0) <= MAX_RANGE) { "保険会社が認めた傷病と部位は $MAX_RANGE 文字までにしてください" }
            check(input.method != AccidentPaymentRouteMethod.労災 || TrafficAccidents.isAtWork(accident.workRelation), "BR-312") { "労災は、仕事中か通勤中の事故だけで選べます" }
            check(input.method != AccidentPaymentRouteMethod.労災 || input.accidentInsuranceId != null, "BR-312") { "先に労災保険を登録して、選んでください" }
        }
        val insurer = input.accidentInsurerId?.takeIf { isLumpSum }?.let { TrafficAccidents.insurerOf(accident.id, it) }
        if (insurer != null) {
            val missing = AccidentConsents.missing(AccidentConsents.ofAccidents(listOf(accident.id)), insurer.id, documentsFor(input.method), AppClock.today())
            if (missing.isNotEmpty()) reject("この保険会社に${missing.joinToString("と") { "「$it」" }}を渡すことへの同意がないので、「${input.method}」にできません。先に同意書を登録してください", "BR-319")
        }
        val workers = input.accidentInsuranceId?.takeIf { input.method == AccidentPaymentRouteMethod.労災 }?.let { TrafficAccidents.requireWorkersInsurance(accident, it) }
        return TrafficAccidents.newRoute(accident, input.method, TrafficAccidents.combinationFor(accident, workers = workers), start).copy(
            trafficAccidentInsurerId = insurer?.id, coveredRange = input.coveredRange?.trim()?.ifEmpty { null }?.takeIf { isLumpSum },
            explainedOn = input.explainedOn.takeIf { isLumpSum }, explainedBy = actor().staffId.takeIf { isLumpSum },
        )
    }

    /** [target] を [new] の前日で終え、残りの期間を [new] にする。始まりが同じなら、置き換える（BR-316） */
    fun replace(target: AccidentPaymentRoute, new: AccidentPaymentRoute, reason: AccidentPaymentRouteEndReason, note: String?): AccidentPaymentRoute {
        val rest = new.copy(endDate = target.endDate, endReason = target.endReason, endNote = target.endNote)
        val saved = if (new.startDate == target.startDate) rest.copy(id = target.id).also(AccidentPaymentRouteTable::overwrite) else {
            AccidentPaymentRouteTable.overwrite(target.copy(endDate = new.startDate.minusDays(1), endReason = reason, endNote = note))
            AccidentPaymentRouteTable.add(rest)
        }
        changed(target.patientTrafficAccidentId)
        return saved
    }

    /** 入院の保険組合せをそろえ、会計は、キューで知らせてレセコンが直す（C-002） */
    fun changed(accidentId: Long) {
        followInHospital(PatientTrafficAccidentTable.get(accidentId))
        enqueue(Topic.事故の支払方法の変更, accidentId)
    }

    /** 事故の組合せで入院している期間を、支払方法の期間に合わせて分ける（UC-088 A3） */
    private fun followInHospital(accident: PatientTrafficAccident) {
        val stays = HospitalizationTable.list { HospitalizationTable.patientId eq accident.patientId }
        if (stays.isEmpty()) return
        val own = InsuranceCombinationTable.list { InsuranceCombinationTable.patientTrafficAccidentId eq accident.id }.map { it.id }.toSet()
        val routes = TrafficAccidents.routesOf(listOf(accident.id))[accident.id].orEmpty()
        for (rows in HospitalizationInsuranceTable.list { HospitalizationInsuranceTable.hospitalizationId inList stays.map { it.id } }.groupBy { it.hospitalizationId }.values.map { all -> all.sortedBy { it.startDate } }) {
            rows.forEachIndexed { i, row ->
                if (row.insuranceCombinationId !in own) return@forEachIndexed
                val end = rows.getOrNull(i + 1)?.startDate?.minusDays(1)
                val parts = routes.filter { (end == null || it.startDate <= end) && (it.endDate == null || it.endDate >= row.startDate) }
                parts.forEachIndexed { n, route ->
                    if (n == 0) { if (route.insuranceCombinationId != row.insuranceCombinationId) HospitalizationInsuranceTable.overwrite(row.copy(insuranceCombinationId = route.insuranceCombinationId)) }
                    else if (route.insuranceCombinationId != parts[n - 1].insuranceCombinationId) HospitalizationInsuranceTable.add(HospitalizationInsurance(0, row.hospitalizationId, route.insuranceCombinationId, route.startDate))
                }
            }
        }
    }
}
