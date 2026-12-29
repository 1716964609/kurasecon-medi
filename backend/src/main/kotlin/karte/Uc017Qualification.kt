package com.sunlightjetrans.henrypoc.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.institutionId
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.toJstDate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue

data class QualificationDifference(val item: String, val registered: String?, val fetched: String?)

data class QualificationResult(
    val check: QualificationCheck,
    val qualification: Qualification,
    @GraphQLDescription("該当する患者。見つからなければ空（A4）") val patient: Patient?,
    val differences: List<QualificationDifference>,
    @GraphQLDescription("職員に知らせること") val message: String,
)

private val json = jacksonObjectMapper()

private object QualificationChecks {
    fun qualificationOf(check: QualificationCheck): Qualification = check.content?.let { json.readValue<Qualification>(it) } ?: reject("取得した内容が残っていない")

    /** 患者番号、または氏名と生年月日で探す。一人に決まらなければ、職員が選ぶ */
    fun findPatient(q: Qualification): Patient? {
        fun plain(value: String) = value.filterNot { it.isWhitespace() || it == '\u3000' }
        val sameNameAndBirth = { p: Patient -> plain(p.name) == plain(q.name) && p.birthDate == q.birthDate }
        val all = PatientTable.listAll()
        return all.firstOrNull { q.patientNumber != null && it.patientNumber == q.patientNumber } ?: all.filter(sameNameAndBirth).singleOrNull()
    }

    /** BR-034：終了日がなければ、取得日の 1 年後の月初を入れる */
    fun endOf(q: Qualification, checkedOn: LocalDate): LocalDate = q.validTo ?: checkedOn.plusYears(1).withDayOfMonth(1)

    fun differences(patient: Patient, q: Qualification, today: LocalDate): List<QualificationDifference> {
        val current = HealthInsurances.of(patient.id).firstOrNull { today in it.period }
        val pairs = listOf(
            Triple("氏名", patient.name, q.name), Triple("生年月日", patient.birthDate, q.birthDate), Triple("性別", patient.sex, q.sex),
            Triple("保険制度", current?.insuranceSystem, q.insuranceSystem), Triple("保険者番号", current?.insurerNumber, q.insurerNumber),
            Triple("記号", current?.symbol, q.symbol), Triple("番号", current?.number, q.number), Triple("本人・家族", current?.relationship, q.relationship),
            Triple("負担割合", current?.let { HealthInsurances.burdenRateOn(it, patient.birthDate, today) }, q.burdenRate),
            Triple("開始日", current?.validFrom, q.validFrom),
        ) + listOfNotNull(q.validTo?.let { Triple("終了日", current?.validTo, it) })
        // 1 文字でも違えば不一致とする（BR-032）
        return pairs.map { (item, a, b) -> QualificationDifference(item, a?.toString(), b?.toString()) }.filter { it.registered != it.fetched }
    }

    fun result(check: QualificationCheck): QualificationResult {
        val q = qualificationOf(check)
        val patient = check.patientId?.let(PatientTable::get)
        val differences = patient?.let { differences(it, q, AppClock.today()) }.orEmpty()
        val message = when {
            q.isUncommissioned -> "生活保護が未委託である。福祉事務所に確認する。この番号のまま請求してはならない（BR-036）"
            check.result == QualificationCheckResult.無効 -> "資格を喪失している。新しい保険を患者に確認する"
            patient == null -> "該当する患者が見つからない。患者を選ぶか、新しく登録する"
            differences.isEmpty() -> "登録内容と一致した"
            else -> "登録内容と違う。更新するかどうかを確認する"
        }
        return QualificationResult(check, q, patient, differences, message)
    }

    fun resultKind(patient: Patient?, q: Qualification): QualificationCheckResult = when {
        !q.isValid || (q.validTo != null && q.validTo < AppClock.today()) -> QualificationCheckResult.無効
        patient != null && differences(patient, q, AppClock.today()).isEmpty() -> QualificationCheckResult.一致
        else -> QualificationCheckResult.変更あり
    }

    fun confirmationMethod(check: QualificationCheck) = when (check.method) {
        QualificationCheckMethod.マイナンバーカード -> InsuranceConfirmationMethod.マイナンバーカード
        QualificationCheckMethod.保険証番号 -> InsuranceConfirmationMethod.保険証番号
    }

    /** 一致したときは、直すことがないので、そのまま確認の記録を残す */
    fun confirmIfSame(check: QualificationCheck, q: Qualification) {
        if (check.result != QualificationCheckResult.一致 || check.patientId == null || q.isUncommissioned) return
        recordConfirmation(check.patientId, InsuranceConfirmationTargetKind.保険証, confirmationMethod(check))
        UnverifiedQualifications.resolve(check.patientId)
    }
}

class QualificationQuery : Query {
    @GraphQLDescription("UC-017 BR-033：保険証などを確認した記録。新しい順に、最大で 100 件")
    fun insuranceConfirmations(patientId: Long): List<InsuranceConfirmation> {
        PatientTable.get(patientId)
        return InsuranceConfirmationTable.list { InsuranceConfirmationTable.patientId eq patientId }
            .sortedWith(compareByDescending<InsuranceConfirmation> { it.confirmedAt }.thenByDescending { it.id }).take(100)
    }

    @GraphQLDescription("UC-017：資格確認の結果をもう一度見る")
    fun qualificationResult(checkId: Long): QualificationResult = QualificationChecks.result(QualificationCheckTable.get(checkId))
}

class QualificationMutation(private val verifier: QualificationVerifier) : Mutation {
    @GraphQLDescription("UC-017：カードリーダーに置いたマイナンバーカードで、資格を取得する")
    fun checkQualificationByCard(): QualificationResult = record(QualificationCheckMethod.マイナンバーカード, verifier.readCard())

    @GraphQLDescription("UC-017 A1：保険証の記号・番号で資格を取得する")
    fun checkQualificationByNumber(inquiry: QualificationInquiry): QualificationResult =
        record(QualificationCheckMethod.保険証番号, verifier.inquire(inquiry))

    @GraphQLDescription("UC-017 A4：取得した結果を、患者に関連付ける")
    fun linkQualificationCheck(checkId: Long, patientId: Long): QualificationResult {
        val check = QualificationCheckTable.lock(checkId)
        if (check.patientId != null) reject("この結果は、すでに患者に関連付けられている")
        val patient = PatientTable.get(patientId)
        val q = QualificationChecks.qualificationOf(check)
        val saved = QualificationCheckTable.save(check.copy(patientId = patientId, result = QualificationChecks.resultKind(patient, q)))
        QualificationChecks.confirmIfSame(saved, q)
        return QualificationChecks.result(saved)
    }

    @GraphQLDescription("UC-017 BR-032：職員が差異を確認した後で、保険情報を更新する")
    fun applyQualification(checkId: Long): PatientHealthInsurance {
        val check = QualificationCheckTable.lock(checkId)
        val patientId = check.patientId ?: reject("先に患者を選ぶ")
        val q = QualificationChecks.qualificationOf(check)
        if (check.appliedAt != null) reject("この結果は、すでに反映している")
        if (q.isUncommissioned) reject("生活保護が未委託である。福祉事務所に確認する", "BR-036")
        if (check.result == QualificationCheckResult.無効) reject("資格を喪失しているので、反映できない")
        val insurance = replaceInsurance(patientId, q, QualificationChecks.endOf(q, check.checkedAt.toJstDate()))
        InsuranceCombinations.sync(patientId)
        QualificationCheckTable.save(check.copy(appliedAt = AppClock.now()))
        recordConfirmation(patientId, InsuranceConfirmationTargetKind.保険証, QualificationChecks.confirmationMethod(check))
        UnverifiedQualifications.resolve(patientId)
        return insurance
    }

    @GraphQLDescription("UC-017：保険証などを目で見て確認したことを記録する")
    fun confirmInsuranceManually(patientId: Long, targetKind: InsuranceConfirmationTargetKind): InsuranceConfirmation {
        PatientTable.get(patientId)
        return recordConfirmation(patientId, targetKind, InsuranceConfirmationMethod.手動)
    }

    private fun record(method: QualificationCheckMethod, answer: QualificationAnswer): QualificationResult {
        val q = when (answer) {
            is QualificationAnswer.Found -> answer.qualification
            QualificationAnswer.NotFound -> reject("該当する資格が見つからない。番号を確認する")
            QualificationAnswer.NoAnswer -> reject("オンライン資格確認システムが応答しない。資格情報がないまま受け付ける（UC-018）")
        }
        val patient = QualificationChecks.findPatient(q)
        val check = QualificationCheckTable.add(
            QualificationCheck(
                0, institutionId(), patient?.id, AppClock.now(), method, QualificationChecks.resultKind(patient, q), q.validTo, null, json.writeValueAsString(q),
            ),
        )
        QualificationChecks.confirmIfSame(check, q)
        return QualificationChecks.result(check)
    }

    /** 古い保険を、新しい保険の開始前日で終える。同じ日か後に始まる保険は、登録の誤りとして新しい内容に直す */
    private fun replaceInsurance(patientId: Long, q: Qualification, validTo: LocalDate): PatientHealthInsurance {
        val new = PatientHealthInsurance(
            0, patientId, q.insuranceSystem, q.insurerNumber, q.symbol, q.number, q.relationship, q.burdenRate, q.validFrom, validTo,
        )
        val overlapping = HealthInsurances.of(patientId).filter { it.period.overlaps(new.period) }
        val (started, later) = overlapping.partition { it.validFrom < q.validFrom }
        started.forEach { PatientHealthInsuranceTable.save(it.copy(validTo = q.validFrom.minusDays(1))) }
        if (later.size > 1) reject("取得した期間に、登録済みの保険が 2 件以上ある。先に保険を整理する")
        val corrected = later.singleOrNull()
        val record = HealthInsurances.normalized(new.copy(id = corrected?.id ?: 0))
        HealthInsurances.check(record)
        return if (corrected == null) PatientHealthInsuranceTable.add(record) else PatientHealthInsuranceTable.save(record)
    }
}
