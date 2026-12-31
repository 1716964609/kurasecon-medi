package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("新しい支払方法（UC-081、UC-087、UC-088）")
data class PaymentRouteInput(
    @GraphQLDescription("確認中のほかの四つから選ぶ（BR-315）") val method: AccidentPaymentRouteMethod,
    @GraphQLDescription("支払う保険会社。一括対応と、保険会社が一部負担金を払う健康保険では必ず要る。ほかの支払方法では使わない") val accidentInsurerId: Long? = null,
    @GraphQLDescription("保険会社が認めた傷病と部位") val coveredRange: String? = null,
    @GraphQLDescription("途中で止まることがあると患者に説明した日。一括対応では必ず要る（BR-318）") val explainedOn: LocalDate? = null,
    @GraphQLDescription("労災で使う、患者の労災保険") val accidentInsuranceId: Long? = null,
    @GraphQLDescription("健康保険で使う、ふだんの保険組合せ。公費も一緒に使うときに選ぶ。省けば、開始日に有効な医療保険だけ") val insuranceCombinationId: Long? = null,
    @GraphQLDescription("健康保険の一部負担金を払う人。省けば患者（UC-087 A2）") val copaymentPayer: AccidentPaymentRouteCopaymentPayer? = null,
    @GraphQLDescription("第三者行為による傷病届を、保険者に出した日。まだなら空にして、後で recordIllnessReport で登録する") val illnessReportOn: LocalDate? = null,
)

/** 切り替えてよいかを確かめる。入金はレセコンが持つので、ここには口だけを置く（C-002） */
fun interface RouteSwitchCheck {
    /** [from] から後を切り替えられない理由。なければ空（BR-357） */
    fun blockersOf(target: AccidentPaymentRoute, from: LocalDate): List<String>
}

/** 検査が済んだ、新しい支払方法。まだ何も保存していない */
class CheckedRoute(
    private val accident: PatientTrafficAccident, private val input: PaymentRouteInput, private val start: LocalDate, private val insurerId: Long?,
    private val insurance: PatientHealthInsurance?, private val workers: PatientAccidentInsurance?, private val subsidyIds: List<Long>,
) {
    private val payer = if (input.method == AccidentPaymentRouteMethod.健康保険) input.copaymentPayer ?: AccidentPaymentRouteCopaymentPayer.患者 else null

    /** 払う人も保険も、[current] と同じか */
    fun isSameAs(current: AccidentPaymentRoute) = current.method == input.method && current.trafficAccidentInsurerId == insurerId && current.copaymentPayer == payer &&
        TrafficAccidents.findCombination(accident, insurance, workers, subsidyIds)?.id == current.insuranceCombinationId

    /** 保険組合せがなければ作る。支払方法は、まだ保存しない */
    fun toRoute(): AccidentPaymentRoute {
        val isLumpSum = input.method == AccidentPaymentRouteMethod.一括対応
        val isHealthInsurance = input.method == AccidentPaymentRouteMethod.健康保険
        return TrafficAccidents.newRoute(accident, input.method, TrafficAccidents.combinationFor(accident, insurance, workers, subsidyIds), start).copy(
            trafficAccidentInsurerId = insurerId, coveredRange = input.coveredRange?.trim()?.ifEmpty { null }?.takeIf { isLumpSum },
            explainedOn = input.explainedOn.takeIf { isLumpSum }, explainedBy = actor().staffId.takeIf { isLumpSum },
            copaymentPayer = payer,
            illnessReportStatus = if (!isHealthInsurance) null else if (input.illnessReportOn == null) AccidentPaymentRouteIllnessReportStatus.未提出 else AccidentPaymentRouteIllnessReportStatus.提出済,
            illnessReportOn = input.illnessReportOn.takeIf { isHealthInsurance },
        )
    }
}

/** 事故の支払方法の期間。決めるときも切り替えるときも、同じ検査をする */
object PaymentRoutes {
    private const val MAX_RANGE = 500

    /** 保険会社に渡すことになる文書（UC-081 手順 4） */
    fun documentsFor(method: AccidentPaymentRouteMethod): List<AccidentDocument> = when (method) {
        AccidentPaymentRouteMethod.一括対応 -> listOf(AccidentDocument.診断書, AccidentDocument.診療報酬明細書)
        // 保険会社が一部負担金を払うか、事故の分の明細書を求めたとき（UC-087 A2、A5）
        AccidentPaymentRouteMethod.健康保険 -> listOf(AccidentDocument.診療報酬明細書)
        else -> emptyList()
    }

    /** [start] から始まる支払方法にできるかを検査する。何も保存しない */
    fun check(accident: PatientTrafficAccident, input: PaymentRouteInput, start: LocalDate): CheckedRoute {
        val isLumpSum = input.method == AccidentPaymentRouteMethod.一括対応
        if (input.method == AccidentPaymentRouteMethod.確認中) reject("支払方法を選んでください", "BR-315")
        val isHealthInsurance = input.method == AccidentPaymentRouteMethod.健康保険
        val isCovered = isHealthInsurance && input.copaymentPayer == AccidentPaymentRouteCopaymentPayer.保険会社
        validate {
            check(!isLumpSum || input.accidentInsurerId != null, "BR-315") { "一括対応では、支払う保険会社を選んでください" }
            check(!isCovered || input.accidentInsurerId != null, "BR-315") { "一部負担金を払う保険会社を選んでください" }
            check(!isHealthInsurance || !TrafficAccidents.isAtWork(accident.workRelation), "BR-312") { "仕事中と通勤中の事故では、健康保険を使えません。労災保険を登録してください" }
            check(!isHealthInsurance || accident.workRelation != PatientTrafficAccidentWorkRelation.不明, "BR-312") { "仕事中か通勤中かが分かるまで、健康保険を選べません" }
            check(input.illnessReportOn == null || input.illnessReportOn in accident.accidentDate..AppClock.today()) { "傷病届を出した日を、事故日から今日までの日付にしてください" }
            check(!isLumpSum || input.explainedOn != null, "BR-318") { "保険会社が途中でやめることがあり、そのときは患者が払うことになると説明した日を入力してください" }
            check(input.explainedOn == null || input.explainedOn <= AppClock.today()) { "説明した日が未来の日付です" }
            check((input.coveredRange?.length ?: 0) <= MAX_RANGE) { "保険会社が認めた傷病と部位は $MAX_RANGE 文字までにしてください" }
            check(input.method != AccidentPaymentRouteMethod.労災 || TrafficAccidents.isAtWork(accident.workRelation), "BR-312") { "労災は、仕事中か通勤中の事故だけで選べます" }
            check(input.method != AccidentPaymentRouteMethod.労災 || input.accidentInsuranceId != null, "BR-312") { "先に労災保険を登録して、選んでください" }
        }
        val insurer = input.accidentInsurerId?.takeIf { isLumpSum || isCovered }?.let { TrafficAccidents.insurerOf(accident.id, it) }
        if (insurer != null) {
            val missing = AccidentConsents.missing(AccidentConsents.ofAccidents(listOf(accident.id)), insurer.id, documentsFor(input.method), AppClock.today())
            if (missing.isNotEmpty()) reject("この保険会社に${missing.joinToString("と") { "「$it」" }}を渡すことへの同意がないので、「${input.method}」にできません。先に同意書を登録してください", "BR-319")
        }
        val workers = input.accidentInsuranceId?.takeIf { input.method == AccidentPaymentRouteMethod.労災 }?.let { TrafficAccidents.requireWorkersInsurance(accident, it) }
        val (insurance, subsidyIds) = if (isHealthInsurance) insuranceOf(accident, input.insuranceCombinationId, start) else null to emptyList()
        return CheckedRoute(accident, input, start, insurer?.id, insurance, workers, subsidyIds)
    }

    /** UC-087 手順 2・4：開始日に有効な医療保険と、一緒に使う公費 */
    private fun insuranceOf(accident: PatientTrafficAccident, baseId: Long?, start: LocalDate): Pair<PatientHealthInsurance, List<Long>> {
        val base = baseId?.let { InsuranceCombinations.requireUsable(it, accident.patientId, start) }
        if (base != null && (base.patientHealthInsuranceId == null || base.patientAccidentInsuranceId != null || base.patientTrafficAccidentId != null)) reject("医療保険を含む、ふだんの保険組合せを選んでください", "BR-312")
        val insurance = if (base != null) PatientHealthInsuranceTable.get(base.patientHealthInsuranceId!!)
        else HealthInsurances.of(accident.patientId).firstOrNull { start in it.period } ?: reject("$start に有効な医療保険が登録されていません。先に保険を登録してください", "BR-312")
        if (!HealthInsurances.isClaimable(insurance.insuranceSystem)) reject("「${insurance.insuranceSystem}」では、健康保険の診療にできません", "BR-312")
        return insurance to base?.let { InsuranceCombinations.subsidyIdsOf(it.id) }.orEmpty()
    }

    val SWITCH_REASONS = listOf(AccidentPaymentRouteEndReason.保険会社がやめた, AccidentPaymentRouteEndReason.患者が希望した, AccidentPaymentRouteEndReason.登録を間違えた, AccidentPaymentRouteEndReason.その他)
    private val SWITCHABLE = listOf(AccidentPaymentRouteMethod.一括対応, AccidentPaymentRouteMethod.窓口で全額, AccidentPaymentRouteMethod.健康保険)

    /** UC-088 事前条件：切り替える日の支払方法。まだ決まっていないものと労災は、切り替えではない */
    fun requireSwitchable(accidentId: Long, start: LocalDate): AccidentPaymentRoute {
        val target = TrafficAccidents.routesOf(listOf(accidentId))[accidentId].orEmpty().firstOrNull { start in it.period } ?: reject("$start には、この事故の支払方法がありません", "BR-355")
        if (target.method == AccidentPaymentRouteMethod.確認中) reject("$start の支払方法は、まだ決まっていません。切り替えずに、支払方法を決めてください", "BR-316")
        if (target.method !in SWITCHABLE) reject("支払方法が「${target.method}」の期間は、切り替えられません")
        return target
    }

    fun requireDifferent(target: AccidentPaymentRoute, new: CheckedRoute) {
        if (new.isSameAs(target)) reject("今の支払方法と同じです")
    }

    /** [target] を [new] の前日で終え、残りの期間を [new] にする。始まりが同じなら、置き換える（BR-316） */
    fun replace(target: AccidentPaymentRoute, new: AccidentPaymentRoute, reason: AccidentPaymentRouteEndReason, note: String?): AccidentPaymentRoute {
        val rest = new.copy(endDate = target.endDate, endReason = target.endReason, endNote = target.endNote)
        val saved = if (new.startDate == target.startDate) rest.copy(id = target.id, correctionNote = correctionOf(target, reason, note)).also(AccidentPaymentRouteTable::overwrite) else {
            AccidentPaymentRouteTable.overwrite(target.copy(endDate = new.startDate.minusDays(1), endReason = reason, endNote = note))
            AccidentPaymentRouteTable.add(rest)
        }
        changed(target.patientTrafficAccidentId)
        // 保留中のレセプトは、保険を確かめるまで請求しない（BR-206）
        InsuranceChanges.changed(PatientTrafficAccidentTable.get(target.patientTrafficAccidentId).patientId)
        return saved
    }

    /** 置き換えても、前の支払方法と理由を残す（BR-358）。長くなったら、新しいものを残す */
    private fun correctionOf(old: AccidentPaymentRoute, reason: AccidentPaymentRouteEndReason, note: String?): String? {
        if (old.method == AccidentPaymentRouteMethod.確認中) return old.correctionNote
        val insurer = old.trafficAccidentInsurerId?.let { id -> TrafficAccidents.insurersOf(listOf(old.patientTrafficAccidentId)).single { it.accidentInsurer.id == id }.autoInsurer.name }
        val line = "${AppClock.today()} 「${old.method}」${insurer?.let { "（$it）" } ?: ""}を置き換えた。${listOfNotNull("$reason", note).joinToString("：")}"
        return listOfNotNull(old.correctionNote, line).joinToString("\n").takeLast(MAX_CORRECTION)
    }

    private const val MAX_CORRECTION = 2000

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
