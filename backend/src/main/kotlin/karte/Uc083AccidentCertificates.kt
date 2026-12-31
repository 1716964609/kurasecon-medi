package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.SimplePdf
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

@GraphQLDescription("自賠責の診断書の内容。下書きでは、書きかけでもよい")
data class AccidentCertificateInput(
    @GraphQLDescription("診療月の中の期間。治癒が近いときだけ、続いた 2 か月（BR-330）") val periodStart: LocalDate, val periodEnd: LocalDate,
    val treatmentStartedOn: LocalDate,
    @GraphQLDescription("載せる傷病名。事故にひも付いたものを、載せる順に並べる（BR-367）") val patientDiseaseIds: List<Long>,
    @GraphQLDescription("症状の経過、治療の内容、今後の見通し") val course: String = "", val findings: String? = null,
    val initialConsciousness: String = NONE, val preExisting: String = NONE,
    val residualDisability: AccidentCertificateResidualDisability = AccidentCertificateResidualDisability.未定,
    val inpatientFrom: LocalDate? = null, val inpatientTo: LocalDate? = null, val inpatientDays: Int,
    val outpatientFrom: LocalDate? = null, val outpatientTo: LocalDate? = null, val outpatientActualDays: Int,
    val fixationKind: String? = null, val fixationFrom: LocalDate? = null, val fixationTo: LocalDate? = null,
    val attendantReason: String? = null, val attendantFrom: LocalDate? = null, val attendantTo: LocalDate? = null,
    val outcome: AccidentCertificateOutcome,
    @GraphQLDescription("治癒した日、または治癒の見込みの日") val healedOn: LocalDate? = null,
    @GraphQLDescription("確定する医師。医師が自分で書くときは省く（BR-332）") val doctorId: Long? = null,
)

data class AccidentCertificateView(val certificate: AccidentCertificate, @GraphQLDescription("載せた傷病名。載せる順") val diseases: List<AccidentCertificateDisease>, val doctorName: String)

@GraphQLDescription("診断書を書き始めるときの内容（UC-083 手順 2）")
data class AccidentCertificateDraft(
    @GraphQLDescription("初期値。この期間の診断書があれば、その内容。まだ保存していなければ、番号は 0") val certificate: AccidentCertificate,
    val diseases: List<AccidentCertificateDisease>,
    @GraphQLDescription("この期間の下書き、または確定した診断書。あれば、その番号を渡して保存する") val existing: AccidentCertificateView?,
    @GraphQLDescription("この期間より前の、最後に確定した診断書") val previous: AccidentCertificateView?,
    @GraphQLDescription("診療の記録から数えた日数") val recorded: AccidentCareDays,
)

@GraphQLDescription("医師の確認を待っている診断書")
data class AccidentCertificateTask(val patient: Patient, val accident: PatientTrafficAccident, val certificate: AccidentCertificateView)

@GraphQLDescription("印刷する診断書。確定したときの内容（BR-333）")
data class AccidentCertificateDocument(
    val certificate: AccidentCertificateView, val accidentDate: LocalDate,
    val patientName: String, val patientBirthDate: LocalDate?, val patientAddress: String?,
    val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String,
    @GraphQLDescription("保存した PDF。GET /files/{storageKey} で開く") val storageKey: String?,
)

private const val NONE = "なし"

object AccidentCertificates {
    fun of(accidentIds: Collection<Long>): List<AccidentCertificate> =
        AccidentCertificateTable.list { AccidentCertificateTable.patientTrafficAccidentId inList accidentIds }.sortedWith(compareBy({ it.periodStart }, { it.version }, { it.id }))

    fun view(certificates: List<AccidentCertificate>): List<AccidentCertificateView> {
        if (certificates.isEmpty()) return emptyList()
        val diseases = AccidentCertificateDiseaseTable.list { AccidentCertificateDiseaseTable.accidentCertificateId inList certificates.map { it.id } }.groupBy { it.accidentCertificateId }
        val doctors = StaffTable.listByIds(certificates.map { it.doctorId }.toSet())
        return certificates.map { AccidentCertificateView(it, diseases[it.id].orEmpty().sortedBy { row -> row.sortOrder }, doctors.getValue(it.doctorId).name) }
    }

    fun diseasesOf(accident: PatientTrafficAccident): List<PatientDisease> = Diseases.of(accident.patientId).filter { it.patientTrafficAccidentId == accident.id }

    fun prepare(accident: PatientTrafficAccident, from: LocalDate, to: LocalDate, care: AccidentCare): AccidentCertificateDraft {
        val start = maxOf(from, accident.firstVisitOn)
        val end = listOfNotNull(to, accident.endedOn?.takeIf { it >= start }).min()
        if (end < start) reject("期間の末日を、自院の初診日（${accident.firstVisitOn}）以後にしてください")
        val all = of(listOf(accident.id))
        val existing = all.lastOrNull { it.status == AccidentCertificateStatus.下書き && Period(it.periodStart, it.periodEnd).overlaps(Period(start, end)) }
            ?: all.lastOrNull { it.status == AccidentCertificateStatus.確定 && Period(it.periodStart, it.periodEnd).overlaps(Period(start, end)) }
        val previous = all.lastOrNull { it.status == AccidentCertificateStatus.確定 && it.periodEnd < start }
        val views = view(listOfNotNull(existing, previous)).associateBy { it.certificate.id }
        val recorded = care.daysOf(accident, existing?.periodStart ?: start, existing?.periodEnd ?: end)
        if (existing != null) return AccidentCertificateDraft(existing, views.getValue(existing.id).diseases, views[existing.id], previous?.let { views[it.id] }, recorded)
        val initial = AccidentCertificate(
            0, accident.id, 1, null, start, end, previous?.treatmentStartedOn ?: accident.firstVisitOn, previous?.course.orEmpty(), previous?.findings, previous?.initialConsciousness ?: NONE, previous?.preExisting ?: NONE,
            previous?.residualDisability ?: AccidentCertificateResidualDisability.未定, recorded.inpatientFrom, recorded.inpatientTo, recorded.inpatientDays, recorded.outpatientFrom, recorded.outpatientTo, recorded.outpatientActualDays,
            outcome = outcomeOf(accident), healedOn = accident.endedOn.takeIf { accident.status == PatientTrafficAccidentStatus.治癒 }, doctorId = previous?.doctorId ?: 0, status = AccidentCertificateStatus.下書き,
        )
        return AccidentCertificateDraft(initial, linesOf(0, diseasesOf(accident).filter { it.startDate <= end }), null, previous?.let { views[it.id] }, recorded)
    }

    /** 症状固定は、診断書の転帰では「中止」とする */
    private fun outcomeOf(accident: PatientTrafficAccident) = when (accident.status) {
        PatientTrafficAccidentStatus.治療中 -> AccidentCertificateOutcome.継続
        PatientTrafficAccidentStatus.治癒 -> AccidentCertificateOutcome.治癒
        PatientTrafficAccidentStatus.転医 -> AccidentCertificateOutcome.転医
        PatientTrafficAccidentStatus.症状固定, PatientTrafficAccidentStatus.中止 -> AccidentCertificateOutcome.中止
        PatientTrafficAccidentStatus.死亡 -> AccidentCertificateOutcome.死亡
    }

    private fun linesOf(certificateId: Long, diseases: List<PatientDisease>) =
        diseases.mapIndexed { i, it -> AccidentCertificateDisease(0, certificateId, it.id, it.displayName, it.startDate, i + 1) }

    /** [id] が下書きならそれを直し、確定した診断書なら、新しい版の下書きを作る（A4） */
    fun save(accident: PatientTrafficAccident, id: Long?, input: AccidentCertificateInput): AccidentCertificate {
        val source = id?.let(AccidentCertificateTable::lock)
        if (source != null && source.patientTrafficAccidentId != accident.id) reject("ほかの事故の診断書です")
        if (source?.status == AccidentCertificateStatus.差し替え済) reject("差し替えた古い版は直せません。新しい版を直してください", "BR-333")
        val revised = source?.takeIf { it.status == AccidentCertificateStatus.確定 }
        val doctorId = if (actor().isDoctor) actor().staffId else input.doctorId ?: reject("診断書を確定する医師を選んでください", "BR-332")
        Hospitalizations.requireDoctorOn(doctorId, AppClock.today())
        val diseases = checkedDiseases(accident, input)
        validate {
            checkPeriod(accident, input) { isValid, rule, message -> check(isValid, rule) { message } }
            val others = of(listOf(accident.id)).filter { it.id != source?.id && it.status == AccidentCertificateStatus.下書き }
            check(others.none { Period(it.periodStart, it.periodEnd).overlaps(Period(input.periodStart, input.periodEnd)) }, "BR-330") { "期間が重なる下書きがあります。その下書きを直してください" }
            listOf(input.course to 2000, input.findings to 2000, input.initialConsciousness to 500, input.preExisting to 500, input.attendantReason to 500, input.fixationKind to 100)
                .forEach { (text, max) -> check((text?.length ?: 0) <= max) { "$max 文字までの欄に、${text!!.length} 文字あります" } }
            for ((name, first, last) in listOf(Triple("入院", input.inpatientFrom, input.inpatientTo), Triple("通院", input.outpatientFrom, input.outpatientTo), Triple("固定", input.fixationFrom, input.fixationTo), Triple("付き添い", input.attendantFrom, input.attendantTo))) {
                check(first == null || last == null || first <= last) { "${name}の末日が、初日より前です" }
            }
        }
        val record = AccidentCertificate(
            source?.id ?: 0, accident.id, source?.version ?: 1, source?.replacesId, input.periodStart, input.periodEnd, input.treatmentStartedOn, input.course.trim(), input.findings.clean(), input.initialConsciousness.trim(), input.preExisting.trim(),
            input.residualDisability, input.inpatientFrom, input.inpatientTo, input.inpatientDays, input.outpatientFrom, input.outpatientTo, input.outpatientActualDays, input.fixationKind.clean(), input.fixationFrom, input.fixationTo,
            input.attendantReason.clean(), input.attendantFrom, input.attendantTo, input.outcome, input.healedOn, doctorId, AccidentCertificateStatus.下書き,
        )
        val saved = when {
            revised != null -> AccidentCertificateTable.add(record.copy(id = 0, version = revised.version + 1, replacesId = revised.id))
            source != null -> AccidentCertificateTable.save(record)
            else -> AccidentCertificateTable.add(record)
        }
        replaceDiseases(saved.id, diseases)
        return saved
    }

    private fun String?.clean() = this?.trim()?.ifEmpty { null }

    private fun replaceDiseases(id: Long, diseases: List<PatientDisease>) {
        AccidentCertificateDiseaseTable.list { AccidentCertificateDiseaseTable.accidentCertificateId eq id }.forEach { AccidentCertificateDiseaseTable.remove(it.id) }
        AccidentCertificateDiseaseTable.addAll(linesOf(id, diseases))
    }

    private fun checkedDiseases(accident: PatientTrafficAccident, input: AccidentCertificateInput): List<PatientDisease> {
        val own = diseasesOf(accident).associateBy { it.id }
        val ids = input.patientDiseaseIds.distinct()
        if (ids.any { it !in own }) reject("この事故にひも付いた傷病名だけを載せられます。先に、傷病名で事故を選んでください", "BR-367")
        return ids.map(own::getValue)
    }

    private fun checkPeriod(accident: PatientTrafficAccident, input: AccidentCertificateInput, check: (Boolean, String?, String) -> Unit) {
        val months = YearMonth.from(input.periodStart).let { first -> (YearMonth.from(input.periodEnd).year - first.year) * 12 + YearMonth.from(input.periodEnd).monthValue - first.monthValue }
        check(input.periodStart <= input.periodEnd, null, "期間の末日が、初日より前です")
        check(input.periodStart >= accident.firstVisitOn, null, "期間の初日が、自院の初診日（${accident.firstVisitOn}）より前です")
        check(months <= 1, "BR-330", "1 枚の診断書にまとめられるのは、続いた 2 か月までです")
        check(months != 1 || input.outcome != AccidentCertificateOutcome.継続 || input.healedOn != null, "BR-330", "2 か月分をまとめられるのは、治癒が近いときだけです。治癒の見込みの日を入力するか、1 か月ずつに分けてください")
        check(input.treatmentStartedOn in accident.accidentDate..input.periodEnd, null, "治療の開始日を、事故日（${accident.accidentDate}）から期間の末日までにしてください")
        val days = Period(input.periodStart, input.periodEnd).days
        check(input.inpatientDays in 0..days && input.outpatientActualDays in 0..days, "BR-331", "入院と通院の日数を、期間の日数（$days 日）までにしてください")
    }

    private val Period.days get() = java.time.temporal.ChronoUnit.DAYS.between(from!!, to!!).toInt() + 1

    /** 手順 4・5。日付と日数を診療の記録と照らし、古い版を差し替える */
    fun confirm(id: Long, care: AccidentCare, storage: FileStorage): AccidentCertificate {
        requireDoctor("診断書の確定", "BR-332")
        val draft = AccidentCertificateTable.lock(id)
        if (draft.status != AccidentCertificateStatus.下書き) reject("この診断書は、すでに確定しています。直すときは、新しい版を作ってください", "BR-333")
        if (draft.doctorId != actor().staffId) reject("この診断書を書く医師だけが確定できます。代わるときは、自分の名前で下書きを保存し直してください", "BR-332")
        val accident = PatientTrafficAccidentTable.lock(draft.patientTrafficAccidentId)
        val lines = AccidentCertificateDiseaseTable.list { AccidentCertificateDiseaseTable.accidentCertificateId eq id }.sortedBy { it.sortOrder }
        val replaced = draft.replacesId?.let(AccidentCertificateTable::lock)
        val recorded = care.daysOf(accident, draft.periodStart, draft.periodEnd)
        validate {
            check(lines.isNotEmpty(), "BR-367") { "傷病名を一つ以上選んでください" }
            check(draft.course.isNotBlank()) { "症状の経過、治療の内容、今後の見通しを入力してください" }
            check(draft.initialConsciousness.isNotBlank()) { "初診時の意識障害を入力してください。なければ「なし」と書きます" }
            check(draft.preExisting.isNotBlank()) { "前からの病気と障害を入力してください。なければ「なし」と書きます" }
            check(draft.outcome != AccidentCertificateOutcome.治癒 || draft.healedOn != null) { "治癒した日を入力してください" }
            check(draft.periodEnd <= AppClock.today()) { "期間の末日（${draft.periodEnd}）が来てから確定してください。その前に治療が終わったときは、末日をその日にしてください" }
            check(draft.inpatientDays == recorded.inpatientDays && draft.inpatientFrom.matches(recorded.inpatientFrom) && draft.inpatientTo.matches(recorded.inpatientTo), "BR-331") {
                "入院の日数または日付が、記録と合いません。記録では ${recorded.inpatientDays} 日${spanOf(recorded.inpatientFrom, recorded.inpatientTo)}です。記録が違うときは、先に記録を直してください"
            }
            check(draft.outpatientActualDays == recorded.outpatientActualDays && draft.outpatientFrom.matches(recorded.outpatientFrom) && draft.outpatientTo.matches(recorded.outpatientTo), "BR-331") {
                "通院の実日数または日付が、記録と合いません。記録では ${recorded.outpatientActualDays} 日${if (recorded.outpatientDates.isEmpty()) "" else "（${recorded.outpatientDates.joinToString("、")}）"}です。記録が違うときは、先に記録を直してください"
            }
            val confirmed = of(listOf(accident.id)).filter { it.status == AccidentCertificateStatus.確定 && it.id != replaced?.id }
            check(confirmed.none { Period(it.periodStart, it.periodEnd).overlaps(Period(draft.periodStart, draft.periodEnd)) }, "BR-330") { "期間が重なる、確定した診断書があります。直すときは、その診断書の新しい版を作ってください" }
        }
        if (replaced != null) AccidentCertificateTable.save(replaced.copy(status = AccidentCertificateStatus.差し替え済))
        // 発行したときの名称を残す（BR-333）
        val diseases = PatientDiseaseTable.listByIds(lines.map { it.patientDiseaseId })
        replaceDiseases(id, lines.map { diseases.getValue(it.patientDiseaseId) })
        val confirmed = draft.copy(
            status = AccidentCertificateStatus.確定, confirmedAt = AppClock.now(), inpatientFrom = recorded.inpatientFrom, inpatientTo = recorded.inpatientTo, outpatientFrom = recorded.outpatientFrom, outpatientTo = recorded.outpatientTo,
        )
        AccidentCertificateTable.save(confirmed)
        val title = "自賠責の診断書 ${YearMonth.from(draft.periodStart)}（第 ${draft.version} 版）"
        val stored = storage.save(institutionId(), "application/pdf", SimplePdf.of("診断書（自動車損害賠償責任保険）", printed(documentOf(confirmed))).inputStream())
        val file = PatientFileTable.add(PatientFile(0, accident.patientId, null, title, null, stored.mimeType, stored.key, AppClock.now()))
        return AccidentCertificateTable.save(confirmed.copy(patientFileId = file.id))
    }

    /** 日付を省いた下書きは、記録の日付を使う */
    private fun LocalDate?.matches(recorded: LocalDate?) = this == null || this == recorded
    private fun spanOf(from: LocalDate?, to: LocalDate?) = if (from == null) "" else "（$from～$to）"

    fun documentOf(certificate: AccidentCertificate): AccidentCertificateDocument {
        val accident = PatientTrafficAccidentTable.get(certificate.patientTrafficAccidentId)
        val patient = PatientTable.get(accident.patientId)
        val institution = MedicalInstitutionTable.get(institutionId())
        return AccidentCertificateDocument(
            view(listOf(certificate)).single(), accident.accidentDate, patient.name, patient.birthDate, patient.address, institution.name, institution.address, institution.phoneNumber,
            certificate.patientFileId?.let(PatientFileTable::get)?.storageKey,
        )
    }

    private fun printed(document: AccidentCertificateDocument): List<String> = with(document.certificate.certificate) {
        fun span(kind: String?, from: LocalDate?, to: LocalDate?) = if (kind == null) NONE else "$kind${if (from == null && to == null) "" else "　${from ?: ""}～${to ?: ""}"}"
        listOf("氏名　${document.patientName}", "生年月日　${document.patientBirthDate ?: ""}", "住所　${document.patientAddress ?: ""}", "受傷日　${document.accidentDate}", "治療の開始日　$treatmentStartedOn", "対象の期間　$periodStart～$periodEnd", "", "傷病名") +
            document.certificate.diseases.map { "　${it.sortOrder}　${it.displayName}（${it.startedOn}～）" } +
            listOf(
                "", "症状の経過、治療の内容、今後の見通し", course, "", "主な検査の所見", findings ?: NONE, "", "初診時の意識障害　$initialConsciousness", "前からの病気と障害　$preExisting", "後遺障害の見込み　$residualDisability",
                "入院　$inpatientDays 日${spanOf(inpatientFrom, inpatientTo)}", "通院　実日数 $outpatientActualDays 日${spanOf(outpatientFrom, outpatientTo)}", "固定具　${span(fixationKind, fixationFrom, fixationTo)}",
                "付き添い　${span(attendantReason, attendantFrom, attendantTo)}", "転帰　$outcome${healedOn?.let { "　$it" } ?: ""}", "", "上記のとおり診断します。", "${confirmedAt?.toLocalDate() ?: ""}",
                document.institutionAddress, "${document.institutionName}　${document.institutionPhoneNumber}", "医師　${document.certificate.doctorName}",
            )
    }
}

class AccidentCertificateQuery(private val care: AccidentCare) : Query {
    @GraphQLDescription("UC-083 手順 2：診断書の初期値と、記録から数えた日数。from と to は診療月の初日と末日でよく、初診日と治療を終えた日に合わせて縮める")
    fun prepareAccidentCertificate(accidentId: Long, from: LocalDate, to: LocalDate): AccidentCertificateDraft = AccidentCertificates.prepare(PatientTrafficAccidentTable.get(accidentId), from, to, care)

    @GraphQLDescription("UC-083 手順 6：印刷する診断書。保険会社に渡すときは accidentInsurerId を付ける。その保険会社への有効な同意がなければ断る（BR-340）")
    fun accidentCertificate(id: Long, accidentInsurerId: Long? = null): AccidentCertificateDocument {
        val certificate = AccidentCertificateTable.get(id)
        if (certificate.status == AccidentCertificateStatus.下書き) reject("医師が確定した診断書だけを印刷できます", "BR-332")
        if (accidentInsurerId != null) {
            TrafficAccidents.insurerOf(certificate.patientTrafficAccidentId, accidentInsurerId)
            AccidentConsents.require(certificate.patientTrafficAccidentId, accidentInsurerId, listOf(AccidentDocument.診断書), AppClock.today())
        }
        return AccidentCertificates.documentOf(certificate)
    }

    @GraphQLDescription("UC-083 手順 1：自分の確認を待っている診断書の下書き。期間の古い順")
    fun accidentCertificatesToConfirm(): List<AccidentCertificateTask> {
        val drafts = AccidentCertificateTable.list { (AccidentCertificateTable.doctorId eq actor().staffId) and (AccidentCertificateTable.status eq AccidentCertificateStatus.下書き) }.sortedWith(compareBy({ it.periodStart }, { it.id }))
        val accidents = PatientTrafficAccidentTable.listByIds(drafts.map { it.patientTrafficAccidentId }.toSet())
        val patients = PatientTable.listByIds(accidents.values.map { it.patientId }.toSet())
        return AccidentCertificates.view(drafts).map { view -> accidents.getValue(view.certificate.patientTrafficAccidentId).let { AccidentCertificateTask(patients.getValue(it.patientId), it, view) } }
    }
}

class AccidentCertificateMutation(private val care: AccidentCare, private val storage: FileStorage) : Mutation {
    @GraphQLDescription("UC-083：診断書の下書きを保存する。id に下書きを渡すと直し、確定した診断書を渡すと、新しい版の下書きを作る（A4）。医師でない職員は、確定する医師を選ぶ")
    fun saveAccidentCertificate(accidentId: Long, input: AccidentCertificateInput, id: Long? = null): AccidentCertificateView =
        AccidentCertificates.view(listOf(AccidentCertificates.save(PatientTrafficAccidentTable.lock(accidentId), id, input))).single()

    @GraphQLDescription("UC-083 手順 4～6：医師が診断書を確定し、PDF を患者ファイルに保存する。前の版は「差し替え済」になる")
    fun confirmAccidentCertificate(id: Long): AccidentCertificateView = AccidentCertificates.view(listOf(AccidentCertificates.confirm(id, care, storage))).single()
}
