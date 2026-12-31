package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.AccidentConsents
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteIllnessReportStatus
import com.sunlightjetrans.kurasecon.medi.karte.AccidentPaymentRouteMethod
import com.sunlightjetrans.kurasecon.medi.karte.ClaimDeadlineKind
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccident
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentStatus
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTrafficAccidentWorkRelation
import com.sunlightjetrans.kurasecon.medi.karte.PaymentRouteView
import com.sunlightjetrans.kurasecon.medi.karte.PaymentRoutes
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidentView
import com.sunlightjetrans.kurasecon.medi.karte.TrafficAccidents
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.eq

@GraphQLDescription("事故について、まだ済んでいないことの種類")
enum class AccidentTaskKind { 支払方法が未定, 仕事中か不明, 同意書がない, 傷病届が未提出, 書類が未交付, 請求の期限が近い }

data class AccidentTask(val kind: AccidentTaskKind, val message: String, @GraphQLDescription("支払方法が未定のときは、始まりの日を 1 日目とする日数。請求の期限が近いときは、最後の日までの残りの日数") val days: Int? = null)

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
        val views = TrafficAccidents.view(candidates.take(SCAN_LIMIT))
        val handovers = handoversOf(views, today)
        val rows = views.map { it to currentRoute(it, today) }
            .filter { (_, route) -> methods.isEmpty() || route.route.method in methods }
            .map { (view, route) -> Triple(view, route, tasksOf(view, route, today, handovers[view.accident.id])) }.filter { !onlyWithTasks || it.third.isNotEmpty() }
        val shown = rows.take(limit)
        val patients = PatientTable.listByIds(shown.map { it.first.accident.patientId }.toSet())
        return TrafficAccidentList(shown.map { (view, route, tasks) -> TrafficAccidentRow(patients.getValue(view.accident.patientId), view.accident, route, tasks) }, rows.size > limit || candidates.size > SCAN_LIMIT)
    }

    fun currentRoute(view: TrafficAccidentView, today: LocalDate): PaymentRouteView = view.routes.lastOrNull { it.route.startDate <= today } ?: view.routes.first()

    private fun tasksOf(view: TrafficAccidentView, current: PaymentRouteView, today: LocalDate, handover: Handover?): List<AccidentTask> = buildList {
        val route = current.route
        view.routes.firstOrNull { it.route.method == AccidentPaymentRouteMethod.確認中 }?.let {
            val days = ChronoUnit.DAYS.between(it.route.startDate, it.route.endDate ?: today).toInt() + 1
            add(AccidentTask(AccidentTaskKind.支払方法が未定, "支払方法が決まらないまま $days 日目です。決まるまで、会計は確定できません", days))
        }
        if (view.accident.workRelation == PatientTrafficAccidentWorkRelation.不明) add(AccidentTask(AccidentTaskKind.仕事中か不明, "仕事中か通勤中なら労災になり、健康保険は使えません"))
        if (view.routes.any { it.route.illnessReportStatus == AccidentPaymentRouteIllnessReportStatus.未提出 }) add(AccidentTask(AccidentTaskKind.傷病届が未提出, "第三者行為による傷病届を、患者から保険者に出してもらってください"))
        val missing = route.trafficAccidentInsurerId?.let { AccidentConsents.missing(view.consents.map { it.consent }, it, PaymentRoutes.documentsFor(route.method), today) }.orEmpty()
        if (missing.isNotEmpty()) add(AccidentTask(AccidentTaskKind.同意書がない, "${missing.joinToString("と") { "「$it」" }}を保険会社に渡すことへの、有効な同意がありません"))
        if (handover?.isPending == true) add(AccidentTask(AccidentTaskKind.書類が未交付, "診断書と明細書を、まだ患者に渡していません"))
        // 傷害の期限を示すのは、患者が自分で請求し、まだ書類を渡していないときだけ。後遺障害は、診断書を渡すまで
        view.deadlines.filter { it.daysLeft in 0..NOTICE_DAYS && (if (it.kind == ClaimDeadlineKind.後遺障害) view.residualCertificates.none { one -> one.certificate.handedOn != null } else handover?.isDone == false) }
            .forEach { add(AccidentTask(AccidentTaskKind.請求の期限が近い, "患者が自賠責に${it.kind}の請求をできるのは、${it.lastDay} までです。書類を渡したかを確かめてください", it.daysLeft)) }
    }

    /** 患者が自分で請求する事故の、書類の渡し具合（UC-086） */
    private class Handover(val isPending: Boolean, val isDone: Boolean)

    private fun handoversOf(views: List<TrafficAccidentView>, today: LocalDate): Map<Long, Handover> {
        val accidents = views.filter { view -> view.routes.any { it.route.method == AccidentPaymentRouteMethod.窓口で全額 } }.map { it.accident }
        if (accidents.isEmpty()) return emptyMap()
        val work = AccidentStatementWork(accidents, accidents.minOf { it.firstVisitOn }, today)
        return AccidentClaimMonths.rowsOf(work).mapValues { (_, all) ->
            val rows = all.filter { it.route.method == AccidentPaymentRouteMethod.窓口で全額 }
            Handover(rows.any { if (it.statement == null) !it.isOngoing else it.statement.status == AccidentStatementStatus.確定 }, rows.any { it.statement != null && it.statement.status != AccidentStatementStatus.確定 })
        }
    }

    /** 期限を示し始める日数（NFR-050） */
    private const val NOTICE_DAYS = 30
    private const val SCAN_LIMIT = 1000
}

class TrafficAccidentListQuery : Query {
    @GraphQLDescription("UC-081 A2：患者を横断した交通事故の一覧。登録の新しい順。methods で今の支払方法を、onlyWithTasks で確かめることが残るものを選ぶ。limit は 500 件まで")
    fun trafficAccidentList(
        methods: List<AccidentPaymentRouteMethod> = emptyList(), onlyWithTasks: Boolean = false, status: PatientTrafficAccidentStatus? = null, limit: Int = 100,
    ): TrafficAccidentList = TrafficAccidentLists.of(methods.toSet(), onlyWithTasks, status, limit)
}
