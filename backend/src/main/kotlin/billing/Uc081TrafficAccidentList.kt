package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.karte.AccidentConsents
import com.sunlightjetrans.henrypoc.karte.AccidentPaymentRouteMethod
import com.sunlightjetrans.henrypoc.karte.Patient
import com.sunlightjetrans.henrypoc.karte.PatientTable
import com.sunlightjetrans.henrypoc.karte.PatientTrafficAccident
import com.sunlightjetrans.henrypoc.karte.PatientTrafficAccidentStatus
import com.sunlightjetrans.henrypoc.karte.PatientTrafficAccidentTable
import com.sunlightjetrans.henrypoc.karte.PatientTrafficAccidentWorkRelation
import com.sunlightjetrans.henrypoc.karte.PaymentRouteView
import com.sunlightjetrans.henrypoc.karte.PaymentRoutes
import com.sunlightjetrans.henrypoc.karte.TrafficAccidentView
import com.sunlightjetrans.henrypoc.karte.TrafficAccidents
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.eq

@GraphQLDescription("事故について、まだ済んでいないことの種類")
enum class AccidentTaskKind { 支払方法が未定, 仕事中か不明, 同意書がない }

data class AccidentTask(val kind: AccidentTaskKind, val message: String, @GraphQLDescription("支払方法が未定の日数。始まりの日を 1 日目とする") val days: Int? = null)

@GraphQLDescription("交通事故の一覧の 1 行（UC-081 A2）")
data class TrafficAccidentRow(
    val patient: Patient, val accident: PatientTrafficAccident,
    @GraphQLDescription("今の支払方法と、支払う保険会社") val route: PaymentRouteView,
    @GraphQLDescription("確かめること") val tasks: List<AccidentTask>,
)

data class TrafficAccidentList(@GraphQLDescription("登録の新しい順") val accidents: List<TrafficAccidentRow>, @GraphQLDescription("limit を超えて、まだあるか") val hasMore: Boolean)

/** 患者を横断した事故の一覧と、確かめること */
object TrafficAccidentLists {
    const val MAX_LIMIT = 500

    fun of(methods: Set<AccidentPaymentRouteMethod>, onlyWithTasks: Boolean, status: PatientTrafficAccidentStatus?, limit: Int): TrafficAccidentList {
        if (limit !in 1..MAX_LIMIT) reject("件数は 1 から $MAX_LIMIT までにしてください")
        // 絞り込む前の件数を抑える。確かめることが残るのは、治療中か、請求の期限が来ていない事故だけである
        val candidates = PatientTrafficAccidentTable.newest(PatientTrafficAccidentTable.id, SCAN_LIMIT + 1) {
            if (status == null) Op.TRUE else PatientTrafficAccidentTable.status eq status
        }
        val today = AppClock.today()
        val rows = TrafficAccidents.view(candidates.take(SCAN_LIMIT)).map { it to currentRoute(it, today) }
            .filter { (_, route) -> methods.isEmpty() || route.route.method in methods }
            .map { (view, route) -> Triple(view, route, tasksOf(view, route, today)) }.filter { !onlyWithTasks || it.third.isNotEmpty() }
        val shown = rows.take(limit)
        val patients = PatientTable.listByIds(shown.map { it.first.accident.patientId }.toSet())
        return TrafficAccidentList(shown.map { (view, route, tasks) -> TrafficAccidentRow(patients.getValue(view.accident.patientId), view.accident, route, tasks) }, rows.size > limit || candidates.size > SCAN_LIMIT)
    }

    fun currentRoute(view: TrafficAccidentView, today: LocalDate): PaymentRouteView = view.routes.lastOrNull { it.route.startDate <= today } ?: view.routes.first()

    private fun tasksOf(view: TrafficAccidentView, current: PaymentRouteView, today: LocalDate): List<AccidentTask> = buildList {
        val route = current.route
        view.routes.firstOrNull { it.route.method == AccidentPaymentRouteMethod.確認中 }?.let {
            val days = ChronoUnit.DAYS.between(it.route.startDate, it.route.endDate ?: today).toInt() + 1
            add(AccidentTask(AccidentTaskKind.支払方法が未定, "支払方法が決まらないまま $days 日目です。決まるまで、会計は確定できません", days))
        }
        if (view.accident.workRelation == PatientTrafficAccidentWorkRelation.不明) add(AccidentTask(AccidentTaskKind.仕事中か不明, "仕事中か通勤中なら労災になり、健康保険は使えません"))
        val missing = route.trafficAccidentInsurerId?.let { AccidentConsents.missing(view.consents.map { it.consent }, it, PaymentRoutes.documentsFor(route.method), today) }.orEmpty()
        if (missing.isNotEmpty()) add(AccidentTask(AccidentTaskKind.同意書がない, "${missing.joinToString("と") { "「$it」" }}を保険会社に渡すことへの、有効な同意がありません"))
    }

    private const val SCAN_LIMIT = 1000
}

class TrafficAccidentListQuery : Query {
    @GraphQLDescription("UC-081 A2：患者を横断した交通事故の一覧。登録の新しい順。methods で今の支払方法を、onlyWithTasks で確かめることが残るものを選ぶ。limit は 500 件まで")
    fun trafficAccidentList(
        methods: List<AccidentPaymentRouteMethod> = emptyList(), onlyWithTasks: Boolean = false, status: PatientTrafficAccidentStatus? = null, limit: Int = 100,
    ): TrafficAccidentList = TrafficAccidentLists.of(methods.toSet(), onlyWithTasks, status, limit)
}
