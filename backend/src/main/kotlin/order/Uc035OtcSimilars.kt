package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseMasterTable
import com.sunlightjetrans.kurasecon.medi.karte.Diseases
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientPublicSubsidyTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientSex
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PublicSubsidyTable
import java.time.LocalDate
import java.time.Month
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.notInList

@GraphQLDescription("一部保険外療養の判断。処方する医師だけが入力する（BR-091）")
data class OtcJudgementInput(
    @GraphQLDescription("「○」は支払う、「―」は支払わない") val result: OtcSimilarJudgementResult,
    @GraphQLDescription("支払わない理由。「―」のときに必要") val exemptReason: OtcSimilarJudgementExemptReason? = null,
    @GraphQLDescription("確認に使ったもの（受給者証、お薬手帳など）") val evidence: String? = null,
    @GraphQLDescription("長期使用のとき、お薬手帳や紹介状で確認できた最も古い使用日（A2）") val useStartedOn: LocalDate? = null,
)

@GraphQLDescription("前回の判断と理由")
data class PreviousOtcJudgement(val prescribedOn: LocalDate, val judgement: OtcSimilarJudgement)

@GraphQLDescription("対象薬ごとに、判断に使う情報")
data class OtcMedicineCheck(
    val facilityMedicineId: Long,
    val name: String,
    val master: OtcSimilarMedicine,
    @GraphQLDescription("OTC 薬にない効能") val exemptIndications: List<OtcExemptIndication>,
    @GraphQLDescription("過去 1 年の処方から分かる、続けて使い始めた日（BR-088）") val usedSince: LocalDate?,
    @GraphQLDescription("使用が 6 か月に達する日") val longTermFrom: LocalDate?,
    val previous: PreviousOtcJudgement?,
    @GraphQLDescription("最初に示す判断。A1 は「―」、A2 は「○」。空なら医師が選ぶ") val suggestedResult: OtcSimilarJudgementResult?,
)

@GraphQLDescription("一部保険外療養の判断に使う情報")
data class OtcSimilarCheck(
    val age: Int?,
    @GraphQLDescription("自動で「―」になる理由（A1）") val automaticReason: OtcSimilarJudgementExemptReason?,
    @GraphQLDescription("国の公費（難病などを含む）") val nationalSubsidyNames: List<String>,
    @GraphQLDescription("地方の公費。例外にはならない（BR-090）") val localSubsidyNames: List<String>,
    @GraphQLDescription("登録されている病名") val diseaseNames: List<String>,
    val medicines: List<OtcMedicineCheck>,
    @GraphQLDescription("妊娠と授乳についての、最後の回答。女性でないか、確かめたことがなければ空") val pregnancyAnswer: PatientPregnancyAnswer?,
    @GraphQLDescription("妊娠と授乳を確かめるように知らせる文（A5）。確かめなくてよければ空") val pregnancyNotice: String?,
)

data class PregnancyAnswerInput(
    val pregnancy: PatientPregnancyAnswerPregnancy,
    val isLactating: Boolean,
    @GraphQLDescription("確かめた方法。本人の申告（問診票）を基本とする") val method: PatientPregnancyAnswerMethod,
    @GraphQLDescription("回答した日。省けば今日") val answeredOn: LocalDate? = null,
)

/** 妊娠と授乳についての回答（BR-256） */
object PregnancyAnswers {
    /** その日までの、最後の回答 */
    fun latestOn(patientId: Long, date: LocalDate): PatientPregnancyAnswer? = PatientPregnancyAnswerTable.newest(PatientPregnancyAnswerTable.answeredOn, 1) {
        (PatientPregnancyAnswerTable.patientId eq patientId) and (PatientPregnancyAnswerTable.answeredOn lessEq date)
    }.firstOrNull()

    /** 妊娠の可能性があるときも、妊婦が使えない薬は使えないとみなす */
    fun isExempt(answer: PatientPregnancyAnswer, target: OtcSimilarMedicine) =
        (target.isExemptForPregnancy && answer.pregnancy != PatientPregnancyAnswerPregnancy.していない) || (target.isExemptForLactation && answer.isLactating)

    fun record(patient: Patient, input: PregnancyAnswerInput): PatientPregnancyAnswer {
        val answeredOn = input.answeredOn ?: AppClock.today()
        validate {
            check(patient.sex == PatientSex.女, "BR-256") { "妊娠と授乳を確かめるのは、女性の患者だけです" }
            check(answeredOn <= AppClock.today(), "BR-256") { "回答した日が、今日より後です" }
        }
        return PatientPregnancyAnswerTable.add(PatientPregnancyAnswer(0, patient.id, answeredOn, input.pregnancy, input.isLactating, input.method, actor().staffId, AppClock.now()))
    }
}

/** 判断する薬の使い方 */
class OtcUse(val name: String, val code: String, val form: OrderRpDosageForm, val isAsNeeded: Boolean, val days: Int?)

private class CodedPeriod(val code: String, val prescribedOn: LocalDate, val period: Period?, val judgement: OtcSimilarJudgement?)

/** ある患者に、ある日に処方するときの判断（BR-087） */
class OtcSimilarCase(val patient: Patient, isInpatient: Boolean, private val date: LocalDate) {
    val automaticReason: OtcSimilarJudgementExemptReason? = when {
        patient.birthDate?.let { date <= endOfSchoolYearAt18(it) } == true -> OtcSimilarJudgementExemptReason.`18歳年度末まで`
        isInpatient -> OtcSimilarJudgementExemptReason.入院時
        else -> null
    }

    private val subsidies by lazy {
        val held = PatientPublicSubsidyTable.list {
            (PatientPublicSubsidyTable.patientId eq patient.id) and isValidOn(PatientPublicSubsidyTable.validFrom, PatientPublicSubsidyTable.validTo, date)
        }
        PublicSubsidyTable.listByIds(held.map { it.publicSubsidyId }).values.partition { it.regionCode == null }
    }
    val nationalSubsidyNames get() = subsidies.first.map { it.name }
    val localSubsidyNames get() = subsidies.second.map { it.name }

    val diseases by lazy { Diseases.of(patient.id).filter { !it.isSuspected && it.startDate <= date && (it.endDate == null || it.endDate >= date) } }
    private val hasCancer by lazy { DiseaseMasterTable.listByIds(diseases.map { it.diseaseMasterId }).values.any { it.icd10Code.orEmpty().startsWith("C") } }

    val pregnancyAnswer by lazy { if (patient.sex == PatientSex.女) PregnancyAnswers.latestOn(patient.id, date) else null }

    private val history: List<CodedPeriod> by lazy {
        val orders = OrderTable.list {
            (OrderTable.patientId eq patient.id) and (OrderTable.startDate greaterEq date.minusYears(1)) and (OrderTable.startDate less date) and
                (OrderTable.kind eq OrderKind.処方) and (OrderTable.status notInList Orders.CLOSED)
        }.associateBy { it.id }
        OrderRps.of(orders.keys.toList()).flatMap { (orderId, rps) ->
            val start = orders.getValue(orderId).startDate!!
            rps.flatMap { view -> view.items.map { CodedPeriod(it.code, start, periodOf(view.rp, start), it.otcSimilarJudgement) } }
        }.sortedByDescending { it.prescribedOn }
    }

    /** 頓服は長期使用に数えない（BR-088） */
    private fun periodOf(rp: OrderRp, start: LocalDate): Period? {
        if (rp.dosageForm != OrderRpDosageForm.内用 || rp.isAsNeeded || rp.days == null) return null
        val end = listOfNotNull(OrderRps.lastDay(start, rp.days, rp.intervalDays), rp.discontinuedFrom?.minusDays(1)).min()
        return Period(start, end).takeIf { end >= start }
    }

    /** 中断が 1 か月以内なら、続けて使ったとみなす（BR-088） */
    fun usedSince(code: String): LocalDate? {
        var since: LocalDate? = null
        for (use in history.filter { it.code == code }.mapNotNull { it.period }) if ((since ?: date) <= use.to!!.plusMonths(1)) since = use.from
        return since
    }

    fun previous(code: String): PreviousOtcJudgement? =
        history.firstOrNull { it.code == code && it.judgement != null }?.let { PreviousOtcJudgement(it.prescribedOn, it.judgement!!) }

    /** 理由と登録内容に矛盾がないかを調べ、記録する判断を返す。問題があれば null */
    fun judge(problems: Problems, target: OtcSimilarMedicine, use: OtcUse, input: OtcJudgementInput?, doctorId: Long): OtcSimilarJudgement? {
        fun record(result: OtcSimilarJudgementResult, reason: OtcSimilarJudgementExemptReason?, since: LocalDate?) =
            OtcSimilarJudgement(0, 0, result, reason, input?.evidence?.ifBlank { null }, since, doctorId, AppClock.now())
        if (automaticReason != null) return record(OtcSimilarJudgementResult.`―`, automaticReason, null)
        if (input == null) return null
        problems.check(actor().staffId == doctorId, "BR-091") { "「${use.name}」の一部保険外療養は、処方する医師だけが判断できます" }
        if (input.result == OtcSimilarJudgementResult.`○`) {
            problems.check(input.exemptReason == null, "BR-087") { "「${use.name}」：「○」のときは、支払わない理由を選ばないでください" }
            return record(input.result, null, null)
        }
        val reason = input.exemptReason ?: return null.also { problems.add("「${use.name}」：支払わない理由を選んでください", "BR-087") }
        checkReason(problems, target, use, input, reason)
        val since = if (reason == OtcSimilarJudgementExemptReason.長期使用) listOfNotNull(input.useStartedOn, usedSince(use.code)).minOrNull() else null
        return record(input.result, reason, since)
    }

    private fun checkReason(problems: Problems, target: OtcSimilarMedicine, use: OtcUse, input: OtcJudgementInput, reason: OtcSimilarJudgementExemptReason) {
        fun check(isValid: Boolean, rule: String = "BR-087", text: () -> String) = problems.check(isValid, rule) { "「${use.name}」：${text()}" }
        val hasEvidence = !input.evidence.isNullOrBlank()
        when (reason) {
            OtcSimilarJudgementExemptReason.`18歳年度末まで` -> check(false) { "患者は、18 歳に達した年度の末日を過ぎているか、生年月日が登録されていません" }
            OtcSimilarJudgementExemptReason.入院時 -> check(false) { "入院の処方ではありません" }
            OtcSimilarJudgementExemptReason.がん -> check(hasCancer || hasEvidence) { "がんの病名が登録されていません。病名を登録するか、確認に使ったものを入力してください" }
            OtcSimilarJudgementExemptReason.`指定難病・小児慢性` ->
                check(nationalSubsidyNames.isNotEmpty() || hasEvidence) { "難病などの公費が登録されていません。公費を登録するか、確認に使ったものを入力してください" }
            OtcSimilarJudgementExemptReason.国の公費 -> {
                val isLocalOnly = localSubsidyNames.isNotEmpty()
                check(nationalSubsidyNames.isNotEmpty(), if (isLocalOnly) "BR-090" else "BR-087") {
                    if (isLocalOnly) "地方の公費は例外になりません。特別の料金を支払います" else "国の公費が登録されていません"
                }
            }
            OtcSimilarJudgementExemptReason.`検査・処置・手術` ->
                check(use.days != null && use.days <= MAX_DAYS_OF_PROCEDURE) { "検査、処置、手術の当日に、$MAX_DAYS_OF_PROCEDURE 日以内で処方するときだけが対象です。日数を変えるか、「○」を選んでください" }
            OtcSimilarJudgementExemptReason.長期使用 -> checkLongTerm(target, use, input, hasEvidence, ::check)
            OtcSimilarJudgementExemptReason.OTCにない効能 -> {
                val indications = OtcExemptIndicationTable.list { OtcExemptIndicationTable.otcSimilarMedicineId eq target.id }
                check(indications.isNotEmpty()) { "OTC 薬にない効能は登録されていません" }
                val isMatched = indications.any { it.diseaseMasterId != null && it.diseaseMasterId in diseases.map { disease -> disease.diseaseMasterId } }
                check(indications.isEmpty() || isMatched || hasEvidence) { "該当する病名が登録されていません。病名を登録するか、対象の効能を入力してください" }
            }
            OtcSimilarJudgementExemptReason.`妊婦・授乳婦` -> {
                val isListed = target.isExemptForPregnancy || target.isExemptForLactation
                check(isListed, "BR-256") { "妊婦と授乳婦の除外の対象ではない薬です" }
                check(patient.sex == PatientSex.女, "BR-256") { "患者の性別と理由が合いません" }
                if (isListed && patient.sex == PatientSex.女) {
                    val answer = pregnancyAnswer
                    check(answer != null, "BR-256") { "妊娠と授乳について、まだ確かめていません。回答を入力してください" }
                    check(answer == null || PregnancyAnswers.isExempt(answer, target), "BR-256") { "${answer?.answeredOn} の回答は、この薬の除外に当てはまりません。変わっていれば、新しい回答を入力してください" }
                }
            }
        }
    }

    private fun checkLongTerm(target: OtcSimilarMedicine, use: OtcUse, input: OtcJudgementInput, hasEvidence: Boolean, check: (Boolean, String, () -> String) -> Unit) {
        if (use.form != OrderRpDosageForm.内用) {
            check(target.longTermCondition != null, "BR-089") { "長期使用の例外が定められていない外用薬です" }
            check(target.longTermCondition == null || hasEvidence, "BR-089") { "次の条件に当たることを確認し、確認に使ったものを入力してください：${target.longTermCondition}" }
            return
        }
        check(!use.isAsNeeded, "BR-088") { "頓服は長期使用に含みません" }
        check(input.useStartedOn == null || input.useStartedOn <= date, "BR-088") { "使い始めた日が、処方する日より後です" }
        check(input.useStartedOn == null || hasEvidence, "BR-088") { "使い始めた日を確認したもの（お薬手帳、紹介状など）を入力してください" }
        val since = listOfNotNull(input.useStartedOn, usedSince(use.code)).minOrNull() ?: date
        val reachesOn = since.plusMonths(LONG_TERM_MONTHS)
        check(reachesOn <= date, "BR-088") { "確認できた使用は 6 か月未満です。6 か月に達するのは $reachesOn です。それまでは「○」になります" }
    }

    companion object {
        private const val MAX_DAYS_OF_PROCEDURE = 14
        const val LONG_TERM_MONTHS = 6L

        /** 18 歳に達する日は、誕生日の前日である（BR-087） */
        fun endOfSchoolYearAt18(birthDate: LocalDate): LocalDate {
            val reachedOn = birthDate.plusYears(18).minusDays(1)
            val end = LocalDate.of(reachedOn.year, Month.MARCH, 31)
            return if (reachedOn <= end) end else end.plusYears(1)
        }
    }
}

object OtcSimilars {
    /** 一部保険外療養が始まる日。これより前の処方は対象にならない（BR-092） */
    val STARTS_ON: LocalDate = LocalDate.of(2027, 3, 1)

    /** 薬のコードで、その日の対象薬を探す。薬価の改定で番号が変わった薬も、同じコードなら同じ薬とする */
    fun targetsOn(codes: Collection<String>, date: LocalDate): Map<String, OtcSimilarMedicine> {
        if (date < STARTS_ON) return emptyMap()
        return versionsOf(codes) { isValidOn(OtcSimilarMedicineTable.effectiveFrom, OtcSimilarMedicineTable.effectiveTo, date) }.toMap()
    }

    /** 期間の違う版も含めた、薬のコードと対象薬 */
    fun versionsOf(codes: Collection<String>, condition: () -> Op<Boolean> = { Op.TRUE }): List<Pair<String, OtcSimilarMedicine>> {
        val wanted = codes.toSet()
        val codeOf = MedicineMasterTable.list { MedicineMasterTable.code inList wanted }.associate { it.id to it.code }
        return OtcSimilarMedicineTable.list { (OtcSimilarMedicineTable.medicineMasterId inList codeOf.keys) and condition() }.map { codeOf.getValue(it.medicineMasterId) to it }
    }

    /** [judgements] は、薬を保存した順に並べる */
    fun store(rpId: Long, judgements: List<OtcSimilarJudgement?>) {
        if (judgements.all { it == null }) return
        val items = OrderRpItemTable.list { OrderRpItemTable.orderRpId eq rpId }.sortedBy { it.id }
        OtcSimilarJudgementTable.addAll(items.zip(judgements).mapNotNull { (item, judgement) -> judgement?.copy(orderRpItemId = item.id) })
    }

    /** 薬品ごとの、最後の判断 */
    fun latestOf(itemIds: List<Long>): Map<Long, OtcSimilarJudgement> =
        OtcSimilarJudgementTable.list { OtcSimilarJudgementTable.orderRpItemId inList itemIds }.sortedBy { it.id }.associateBy { it.orderRpItemId }

    /** UC-035 A4：欄が未入力なら、処方箋を発行させない */
    fun requireJudged(rps: List<RpView>, date: LocalDate) {
        val items = rps.flatMap { it.items }
        val targets = targetsOn(items.map { it.code }, date)
        val missing = items.filter { it.item.facilityMedicineId != null && it.code in targets && it.otcSimilarJudgement == null }.map { it.name }.distinct()
        if (missing.isNotEmpty()) reject("一部保険外療養の欄が未入力なので、処方箋を発行できません：${missing.joinToString("、")}", "BR-087")
    }

    fun check(patientId: Long, isInpatient: Boolean, facilityMedicineIds: List<Long>, date: LocalDate): OtcSimilarCheck {
        val patient = PatientTable.get(patientId)
        val case = OtcSimilarCase(patient, isInpatient, date)
        val medicines = FacilityMedicineTable.getAll(facilityMedicineIds.distinct())
        val codeOf = MedicineMasterTable.listByIds(medicines.map { it.medicineMasterId }).mapValues { it.value.code }
        val targets = targetsOn(codeOf.values, date)
        val indications = OtcExemptIndicationTable.list { OtcExemptIndicationTable.otcSimilarMedicineId inList targets.values.map { it.id } }.groupBy { it.otcSimilarMedicineId }
        val checks = medicines.mapNotNull { medicine ->
            val code = codeOf.getValue(medicine.medicineMasterId)
            val target = targets[code] ?: return@mapNotNull null
            val since = case.usedSince(code)
            val longTermFrom = since?.plusMonths(OtcSimilarCase.LONG_TERM_MONTHS)
            val suggested = when {
                case.automaticReason != null -> OtcSimilarJudgementResult.`―`
                longTermFrom != null && longTermFrom > date -> OtcSimilarJudgementResult.`○`
                else -> null
            }
            OtcMedicineCheck(medicine.id, medicine.name, target, indications[target.id].orEmpty(), since, longTermFrom, case.previous(code), suggested)
        }
        val age = patient.birthDate?.let { java.time.Period.between(it, date).years }
        val answer = case.pregnancyAnswer
        val needsAnswer = patient.sex == PatientSex.女 && case.automaticReason == null && targets.values.any { it.isExemptForPregnancy || it.isExemptForLactation }
        val notice = when {
            !needsAnswer || answer?.answeredOn == date -> null
            answer == null -> "妊娠と授乳について、まだ確かめていません。確かめて入力してください"
            else -> "妊娠と授乳について、今回の受診で確かめていません。前回（${answer.answeredOn}）の回答は「妊娠：${answer.pregnancy}、授乳：${if (answer.isLactating) "している" else "していない"}」です"
        }
        return OtcSimilarCheck(age, case.automaticReason, case.nationalSubsidyNames, case.localSubsidyNames, case.diseases.map { it.displayName }, checks, answer, notice)
    }

    /** 保存した処方の判断を、入力または変更する。前の判断も残す */
    fun judge(orderRpItemId: Long, input: OtcJudgementInput): Order {
        val item = OrderRpItemTable.get(orderRpItemId)
        val rp = OrderRpTable.get(item.orderRpId)
        val order = OrderTable.lock(rp.orderId)
        if (order.kind != OrderKind.処方 || order.status in Orders.CLOSED) reject("判断できるのは、取り消していない処方だけです")
        if (actor().staffId != order.doctorId) reject("一部保険外療養は、処方する医師だけが判断できます", "BR-091")
        val date = order.startDate ?: AppClock.today()
        val view = OrderRps.of(listOf(order.id)).getValue(order.id).flatMap { it.items }.first { it.item.id == item.id }
        val target = targetsOn(listOf(view.code), date)[view.code]?.takeIf { item.facilityMedicineId != null } ?: reject("$date の一部保険外療養の対象薬ではありません：${view.name}", "BR-092")
        val case = OtcSimilarCase(PatientTable.get(order.patientId), order.scope == OrderScope.入院, date)
        var judgement: OtcSimilarJudgement? = null
        validate { judgement = case.judge(this, target, OtcUse(view.name, view.code, rp.dosageForm, rp.isAsNeeded, rp.days), input, order.doctorId) }
        OtcSimilarJudgementTable.add(judgement!!.copy(orderRpItemId = item.id))
        Orders.notify(order)
        return order
    }
}

class OtcSimilarQuery : Query {
    @GraphQLDescription("UC-035：処方する薬のうち対象薬について、年齢、公費、過去の使用、前回の判断などを示す")
    fun otcSimilarCheck(patientId: Long, facilityMedicineIds: List<Long>, isInpatient: Boolean = false, on: LocalDate? = null): OtcSimilarCheck =
        OtcSimilars.check(patientId, isInpatient, facilityMedicineIds, on ?: AppClock.today())

    @GraphQLDescription("UC-035 BR-256：妊娠と授乳についての回答。新しい順に、最大で 100 件")
    fun pregnancyAnswers(patientId: Long): List<PatientPregnancyAnswer> {
        PatientTable.get(patientId)
        return PatientPregnancyAnswerTable.newest(PatientPregnancyAnswerTable.answeredOn, 100) { PatientPregnancyAnswerTable.patientId eq patientId }
    }
}

class OtcSimilarMutation(private val prescriptions: ElectronicPrescriptions) : Mutation {
    @GraphQLDescription("UC-035 A5 BR-256：妊娠と授乳について確かめた回答を足す。前の回答は残る。間違いは、新しい回答を足して直す")
    fun recordPregnancyAnswer(patientId: Long, input: PregnancyAnswerInput): PatientPregnancyAnswer = PregnancyAnswers.record(PatientTable.get(patientId), input)

    @GraphQLDescription("UC-035：保存した処方の対象薬について、「○」か「―」を選ぶ")
    fun judgeOtcSimilar(orderRpItemId: Long, input: OtcJudgementInput): OrderView {
        val order = OtcSimilars.judge(orderRpItemId, input)
        prescriptions.reissue(order.id, order)
        return OrderViews.of(order)
    }
}
