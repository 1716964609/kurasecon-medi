package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

val AccidentPaymentRoute.period get() = Period(startDate, endDate)

data class AccidentInsurerView(val accidentInsurer: TrafficAccidentInsurer, @GraphQLDescription("保険会社") val autoInsurer: AutoInsurer)

@GraphQLDescription("保険会社に渡す文書や情報の種類（BR-319）")
enum class AccidentDocument { 診断書, 診療報酬明細書, 後遺障害診断書, 画像, 照会への回答 }

data class DisclosureConsentView(
    val consent: AccidentDisclosureConsent, @GraphQLDescription("渡してよい内容") val documents: List<AccidentDocument>,
    @GraphQLDescription("渡す相手の保険会社") val insurerName: String, @GraphQLDescription("説明した職員") val explainedByName: String,
)

data class InsurerContactView(val contact: InsurerContact, @GraphQLDescription("保険会社の名称") val insurerName: String?, @GraphQLDescription("記録した職員") val staffName: String)

data class PaymentRouteView(
    val route: AccidentPaymentRoute, @GraphQLDescription("会計で使う保険組合せの名称") val insuranceName: String,
    @GraphQLDescription("支払う保険会社の名称") val insurerName: String?, @GraphQLDescription("途中で止まることがあると説明した職員（BR-318）") val explainedByName: String?,
)

@GraphQLDescription("自賠責に請求する損害の種類")
enum class ClaimDeadlineKind { 傷害, 後遺障害 }

@GraphQLDescription("患者が自賠責に請求できる期限（BR-348）")
data class ClaimDeadline(val kind: ClaimDeadlineKind, @GraphQLDescription("請求できる最後の日") val lastDay: LocalDate, @GraphQLDescription("今日から最後の日までの日数。過ぎていればマイナス") val daysLeft: Int)

@GraphQLDescription("患者の交通事故と、それにひも付くもの")
data class TrafficAccidentView(
    val accident: PatientTrafficAccident,
    @GraphQLDescription("自院がこれまでに計算した診療費の合計。支払方法を問わず、文書料は含まない。ほかの医療機関の分と休業損害などは分からないので、限度額の残りは示さない（BR-328、C-042）。事故を直す操作の戻り値では空") val calculatedTotal: BigDecimal?,
    val insurers: List<AccidentInsurerView>,
    @GraphQLDescription("支払方法の期間。古い順（BR-316）") val routes: List<PaymentRouteView>,
    @GraphQLDescription("診療の情報を渡すことへの同意。古い順（BR-319）") val consents: List<DisclosureConsentView>,
    @GraphQLDescription("保険会社との連絡。新しい順") val contacts: List<InsurerContactView>,
    @GraphQLDescription("診断書。期間と版の順で、差し替えた古い版も含む（UC-083）") val certificates: List<AccidentCertificateView>,
    @GraphQLDescription("後遺障害診断書。版の順で、差し替えた古い版も含む（UC-089）") val residualCertificates: List<ResidualCertificateView>,
    @GraphQLDescription("患者が自賠責に請求できる期限。後遺障害は、症状固定を登録した後だけ") val deadlines: List<ClaimDeadline>,
    @GraphQLDescription("登録の内容から分かる、確かめること（BR-312、BR-313）") val notices: List<String>,
)

/** 患者の交通事故と、支払方法の期間 */
object TrafficAccidents {
    fun of(patientId: Long): List<PatientTrafficAccident> = PatientTrafficAccidentTable.list { PatientTrafficAccidentTable.patientId eq patientId }.sortedWith(compareByDescending<PatientTrafficAccident> { it.accidentDate }.thenByDescending { it.id })

    /** 事故ごとの、支払方法の期間。古い順 */
    fun routesOf(accidentIds: Collection<Long>): Map<Long, List<AccidentPaymentRoute>> =
        if (accidentIds.isEmpty()) emptyMap() else AccidentPaymentRouteTable.list { AccidentPaymentRouteTable.patientTrafficAccidentId inList accidentIds }.sortedBy { it.startDate }.groupBy { it.patientTrafficAccidentId }

    fun insurersOf(accidentIds: Collection<Long>): List<AccidentInsurerView> {
        val insurers = TrafficAccidentInsurerTable.list { TrafficAccidentInsurerTable.patientTrafficAccidentId inList accidentIds }
        val companies = AutoInsurerTable.listByIds(insurers.map { it.autoInsurerId }.toSet())
        return insurers.map { AccidentInsurerView(it, companies.getValue(it.autoInsurerId)) }
    }

    fun isAtWork(relation: PatientTrafficAccidentWorkRelation) = relation == PatientTrafficAccidentWorkRelation.仕事中 || relation == PatientTrafficAccidentWorkRelation.通勤中

    fun view(accidents: List<PatientTrafficAccident>, totals: Map<Long, BigDecimal> = emptyMap()): List<TrafficAccidentView> {
        val ids = accidents.map { it.id }
        val routes = routesOf(ids)
        val insurers = insurersOf(ids)
        val names = insurers.associate { it.accidentInsurer.id to it.autoInsurer.name }
        val combinations = InsuranceCombinationTable.listByIds(routes.values.flatten().map { it.insuranceCombinationId }.toSet())
        val consents = AccidentConsents.ofAccidents(ids)
        val contacts = InsurerContactTable.list { InsurerContactTable.patientTrafficAccidentId inList ids }.sortedWith(compareByDescending<InsurerContact> { it.contactedAt }.thenByDescending { it.id })
        val staff = StaffTable.listByIds((routes.values.flatten().mapNotNull { it.explainedBy } + consents.map { it.explainedBy } + contacts.map { it.staffId }).toSet())
        val certificates = AccidentCertificates.view(AccidentCertificates.of(ids))
        val residuals = ResidualCertificates.view(ResidualCertificates.of(ids), accidents.associateBy { it.id }).groupBy { it.certificate.patientTrafficAccidentId }
        return accidents.map { accident ->
            val own = routes[accident.id].orEmpty()
            val residual = residuals[accident.id].orEmpty()
            TrafficAccidentView(
                accident, totals[accident.id], insurers.filter { it.accidentInsurer.patientTrafficAccidentId == accident.id },
                own.map { PaymentRouteView(it, combinations.getValue(it.insuranceCombinationId).name, it.trafficAccidentInsurerId?.let(names::getValue), it.explainedBy?.let(staff::getValue)?.name) },
                consents.filter { it.patientTrafficAccidentId == accident.id }.map { DisclosureConsentView(it, AccidentConsents.documentsOf(it), names.getValue(it.trafficAccidentInsurerId), staff.getValue(it.explainedBy).name) },
                contacts.filter { it.patientTrafficAccidentId == accident.id }.map { InsurerContactView(it, it.trafficAccidentInsurerId?.let(names::getValue), staff.getValue(it.staffId).name) },
                certificates.filter { it.certificate.patientTrafficAccidentId == accident.id }, residual, deadlinesOf(accident),
                noticesOf(accident, own) + listOfNotNull("発行した後遺障害診断書と、症状固定の登録が合いません。新しい版を作ってください".takeIf { residual.any { it.needsRevision } }),
            )
        }
    }

    /** 傷害は事故日の、後遺障害は症状固定日の、翌日から 3 年 */
    fun deadlinesOf(accident: PatientTrafficAccident): List<ClaimDeadline> {
        fun after(kind: ClaimDeadlineKind, date: LocalDate) = date.plusYears(CLAIM_YEARS).let { ClaimDeadline(kind, it, ChronoUnit.DAYS.between(AppClock.today(), it).toInt()) }
        return listOfNotNull(after(ClaimDeadlineKind.傷害, accident.accidentDate), accident.endedOn?.takeIf { accident.status == PatientTrafficAccidentStatus.症状固定 }?.let { after(ClaimDeadlineKind.後遺障害, it) })
    }

    private const val CLAIM_YEARS = 3L

    private fun noticesOf(accident: PatientTrafficAccident, routes: List<AccidentPaymentRoute>): List<String> = listOfNotNull(
        when (accident.workRelation) {
            PatientTrafficAccidentWorkRelation.仕事中, PatientTrafficAccidentWorkRelation.通勤中 ->
                "${accident.workRelation}の事故なので、健康保険は使えません" + if (routes.any { it.method == AccidentPaymentRouteMethod.労災 }) "" else "。労災を使うときは、労災保険を登録してください"
            PatientTrafficAccidentWorkRelation.不明 -> "仕事中か通勤中かが分かるまで、健康保険を選べません"
            PatientTrafficAccidentWorkRelation.どちらでもない -> null
        },
        "相手がいない事故には、相手の自賠責を使えません".takeIf { accident.counterpart == PatientTrafficAccidentCounterpart.相手がいない },
        "患者自身の人身傷害保険と、健康保険を使えるかを確かめてください".takeIf { accident.counterpart in WITHOUT_INSURER },
    )

    private val WITHOUT_INSURER = setOf(PatientTrafficAccidentCounterpart.保険なし, PatientTrafficAccidentCounterpart.逃げた, PatientTrafficAccidentCounterpart.相手がいない)

    fun findCombination(accident: PatientTrafficAccident, insurance: PatientHealthInsurance?, workers: PatientAccidentInsurance?, subsidyIds: List<Long>): InsuranceCombination? =
        InsuranceCombinationTable.list { InsuranceCombinationTable.patientTrafficAccidentId eq accident.id }
            .firstOrNull { it.patientHealthInsuranceId == insurance?.id && it.patientAccidentInsuranceId == workers?.id && InsuranceCombinations.subsidyIdsOf(it.id) == subsidyIds }

    /** 会計で選ぶ保険組合せ。なければ作る。事故だけなら「自賠責（事故日）」 */
    fun combinationFor(accident: PatientTrafficAccident, insurance: PatientHealthInsurance? = null, workers: PatientAccidentInsurance? = null, subsidyIds: List<Long> = emptyList()): InsuranceCombination {
        findCombination(accident, insurance, workers, subsidyIds)?.let { return it }
        val name = nameOf(accident, insurance, workers, namesOfSubsidies(subsidyIds))
        return InsuranceCombinationTable.add(InsuranceCombination(0, accident.patientId, insurance?.id, workers?.id, name, accident.id)).also { new ->
            subsidyIds.forEachIndexed { i, id -> InsuranceCombinationSubsidyTable.add(InsuranceCombinationSubsidy(0, new.id, id, i + 1)) }
        }
    }

    /** 健康保険では「協会（第三者行為 事故日）」（UC-087 手順 4） */
    private fun nameOf(accident: PatientTrafficAccident, insurance: PatientHealthInsurance?, workers: PatientAccidentInsurance?, subsidies: List<String> = emptyList()) = when {
        insurance != null -> "${(listOf(insurance.insuranceSystem.name) + subsidies).joinToString(" + ")}（第三者行為 ${accident.accidentDate}）"
        workers != null -> "労災 + 交通事故（${accident.accidentDate}）"
        else -> "自賠責（${accident.accidentDate}）"
    }

    private fun namesOfSubsidies(ids: List<Long>): List<String> {
        if (ids.isEmpty()) return emptyList()
        val held = PatientPublicSubsidyTable.listByIds(ids.toSet())
        val names = PublicSubsidyTable.listByIds(held.values.map { it.publicSubsidyId }.toSet())
        return ids.map { names.getValue(held.getValue(it).publicSubsidyId).name }
    }

    /** 事故日を直したら、組合せの表示名も直す */
    fun renameCombinations(accident: PatientTrafficAccident) {
        val combinations = InsuranceCombinationTable.list { InsuranceCombinationTable.patientTrafficAccidentId eq accident.id }
        val insurances = PatientHealthInsuranceTable.listByIds(combinations.mapNotNull { it.patientHealthInsuranceId }.toSet())
        val workers = PatientAccidentInsuranceTable.listByIds(combinations.mapNotNull { it.patientAccidentInsuranceId }.toSet())
        combinations.forEach { InsuranceCombinationTable.overwrite(it.copy(name = nameOf(accident, it.patientHealthInsuranceId?.let(insurances::getValue), it.patientAccidentInsuranceId?.let(workers::getValue), namesOfSubsidies(InsuranceCombinations.subsidyIdsOf(it.id))))) }
    }

    fun newRoute(accident: PatientTrafficAccident, method: AccidentPaymentRouteMethod, combination: InsuranceCombination, start: LocalDate) =
        AccidentPaymentRoute(0, accident.id, method, combination.id, startDate = start, registeredBy = actor().staffId)

    /** 仕事中と通勤中の事故で使う、患者の労災保険 */
    fun requireWorkersInsurance(accident: PatientTrafficAccident, id: Long): PatientAccidentInsurance {
        val insurance = PatientAccidentInsuranceTable.get(id)
        if (insurance.patientId != accident.patientId) reject("ほかの患者の労災保険です")
        if (!isAtWork(accident.workRelation)) reject("労災は、仕事中か通勤中の事故だけで選べます", "BR-312")
        return insurance
    }

    fun insurerOf(accidentId: Long, id: Long): TrafficAccidentInsurer =
        TrafficAccidentInsurerTable.list { (TrafficAccidentInsurerTable.id eq id) and (TrafficAccidentInsurerTable.patientTrafficAccidentId eq accidentId) }.singleOrNull() ?: reject("この事故に登録した保険会社を選んでください")
}
