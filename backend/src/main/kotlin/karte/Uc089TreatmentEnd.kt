package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.SimplePdf
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

/** 事故の治療の終わり（UC-089）。決めるのは医師だけで、ほかの操作から日付を入れない（BR-359） */
object TreatmentEnds {
    private const val MAX_REASON = 300
    private const val MAX_HISTORY = 500

    /** 病名の転帰。症状固定では病名を終えない */
    private fun outcomeOf(status: PatientTrafficAccidentStatus): PatientDiseaseOutcome? = when (status) {
        PatientTrafficAccidentStatus.治癒 -> PatientDiseaseOutcome.治癒
        PatientTrafficAccidentStatus.転医 -> PatientDiseaseOutcome.転医
        PatientTrafficAccidentStatus.中止 -> PatientDiseaseOutcome.中止
        PatientTrafficAccidentStatus.死亡 -> PatientDiseaseOutcome.死亡
        PatientTrafficAccidentStatus.治療中, PatientTrafficAccidentStatus.症状固定 -> null
    }

    fun end(accidentId: Long, status: PatientTrafficAccidentStatus, on: LocalDate, changedReason: String?): PatientTrafficAccident {
        requireDoctor("事故の治療の終わりの登録", "BR-359")
        val old = PatientTrafficAccidentTable.lock(accidentId)
        val isChange = old.status != PatientTrafficAccidentStatus.治療中
        val reason = changedReason?.trim()?.ifEmpty { null }
        validate {
            check(status != PatientTrafficAccidentStatus.治療中) { "治癒、症状固定、転医、中止、死亡のどれかを選んでください" }
            check(on >= old.firstVisitOn) { "治療の終わりの日が、自院の初診日（${old.firstVisitOn}）より前です" }
            check(on <= AppClock.today()) { "治療の終わりの日が未来の日付です" }
            check(!isChange || reason != null, "BR-360") { "治療の終わりは、${old.endedOn} の「${old.status}」と登録されています。直す理由を入力してください" }
            check((reason?.length ?: 0) <= MAX_REASON) { "直した理由は $MAX_REASON 文字までにしてください" }
        }
        if (isChange && old.status == status && old.endedOn == on) reject("登録されている内容と同じです", "BR-360")
        // 前の日付と理由を残す。長くなったら、新しいものを残す（BR-360）
        val history = if (!isChange) old.endChangedReason else historyOf(old, "直した", reason!!)
        val new = old.copy(status = status, endedOn = on, endedBy = actor().staffId, endChangedReason = history)
        PatientTrafficAccidentTable.overwrite(new)
        followDiseases(new)
        // 症状固定の後の会計に、確かめることを示し直す（A5）
        enqueue(Topic.事故の支払方法の変更, accidentId)
        return new
    }

    /** A6：終わりの登録を取り消し、「治療中」に戻す。前の状態と日付、理由を残す（BR-360） */
    fun resume(accidentId: Long, reason: String): PatientTrafficAccident {
        requireDoctor("事故の治療の再開", "BR-359")
        val old = PatientTrafficAccidentTable.lock(accidentId)
        if (old.status == PatientTrafficAccidentStatus.治療中) reject("この事故は「治療中」です")
        validate {
            check(reason.isNotBlank(), "BR-360") { "「治療中」に戻す理由を入力してください" }
            check(reason.trim().length <= MAX_REASON) { "戻す理由は $MAX_REASON 文字までにしてください" }
        }
        if (ResidualCertificates.of(listOf(accidentId)).any { it.status == ResidualDisabilityCertificateStatus.確定 }) reject("後遺障害診断書を確定しているので、「治療中」に戻せません", "BR-360")
        val new = old.copy(status = PatientTrafficAccidentStatus.治療中, endedOn = null, endedBy = null, endChangedReason = historyOf(old, "治療中に戻した", reason.trim()))
        PatientTrafficAccidentTable.overwrite(new)
        followDiseases(new)
        enqueue(Topic.事故の支払方法の変更, accidentId)
        return new
    }

    private fun historyOf(old: PatientTrafficAccident, what: String, reason: String): String =
        listOfNotNull(old.endChangedReason, "${AppClock.today()} ${old.endedOn} の「${old.status}」を$what：$reason").joinToString("\n").takeLast(MAX_HISTORY)

    /** A1：続いている事故の病名に、同じ日の転帰を付ける。日付を直したときは前に付けたものも直し、「治療中」に戻したときは消す。別に付けた転帰は変えない */
    private fun followDiseases(new: PatientTrafficAccident) {
        val after = outcomeOf(new.status)
        AccidentCertificates.diseasesOf(new).filter { it.endDate == null || it.isEndedWithAccident }.forEach { disease ->
            val ends = after != null && disease.startDate <= new.endedOn!!
            if (!ends && disease.endDate == null) return@forEach
            Diseases.change(disease.id, null) { it.copy(outcome = after.takeIf { ends }, endDate = new.endedOn.takeIf { ends }, isEndedWithAccident = ends) }
        }
    }
}

@GraphQLDescription("部位ごとの所見。関節の可動域では、左右の両方の値が要る。ほかの種類では、所見が要る（BR-362）")
data class ResidualFindingInput(
    val kind: ResidualDisabilityFindingKind, val site: String, @GraphQLDescription("運動の種類（屈曲、伸展など）。可動域だけで使う") val movement: String? = null,
    @GraphQLDescription("他動の値（度）") val passiveRight: Int? = null, val passiveLeft: Int? = null,
    @GraphQLDescription("自動の値（度）。自動の値だけのときは、description に理由を書く") val activeRight: Int? = null, val activeLeft: Int? = null,
    val description: String? = null,
)

@GraphQLDescription("後遺障害診断書の内容。下書きでは、書きかけでもよい。症状固定日は、事故に登録した日になる。等級の欄はない（BR-361）")
data class ResidualCertificateInput(
    val occupation: String? = null, val diseaseNames: String,
    val inpatientFrom: LocalDate? = null, val inpatientTo: LocalDate? = null, val inpatientDays: Int, val outpatientFrom: LocalDate? = null, val outpatientTo: LocalDate? = null, val outpatientActualDays: Int,
    @GraphQLDescription("前からあった障害。なければ「なし」") val preExisting: String = "なし",
    val subjectiveSymptoms: String = "", val objectiveFindings: String = "", @GraphQLDescription("症状が重くなる、または軽くなる見通し") val prospect: String = "",
    val findings: List<ResidualFindingInput> = emptyList(),
)

data class ResidualCertificateView(
    val certificate: ResidualDisabilityCertificate, val findings: List<ResidualDisabilityFinding>, val doctorName: String,
    @GraphQLDescription("確定した後に、事故の症状固定日が変わったので、新しい版が要るか（UC-089 A4）") val needsRevision: Boolean,
)

@GraphQLDescription("後遺障害診断書を書き始めるときの内容（UC-089 手順 4）")
data class ResidualCertificateDraft(
    @GraphQLDescription("初期値。書きかけか、確定した診断書があれば、その内容。まだ保存していなければ、番号は 0") val certificate: ResidualDisabilityCertificate, val findings: List<ResidualDisabilityFinding>,
    @GraphQLDescription("下書き、または確定した診断書。あれば、その番号を渡して保存する") val existing: ResidualCertificateView?,
    val accidentDate: LocalDate, @GraphQLDescription("自院の初診日から症状固定日までの、記録から数えた日数") val recorded: AccidentCareDays,
)

@GraphQLDescription("印刷する後遺障害診断書。確定したときの内容（NFR-048）")
data class ResidualCertificateDocument(
    val certificate: ResidualCertificateView, val accidentDate: LocalDate, val patientName: String, val patientBirthDate: LocalDate?, val patientAddress: String?,
    val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String,
    @GraphQLDescription("保存した PDF。GET /files/{storageKey} で開く") val storageKey: String?,
)

object ResidualCertificates {
    private const val NONE = "なし"
    private val ANGLES = -180..360

    fun of(accidentIds: Collection<Long>): List<ResidualDisabilityCertificate> = if (accidentIds.isEmpty()) emptyList() else
        ResidualDisabilityCertificateTable.list { ResidualDisabilityCertificateTable.patientTrafficAccidentId inList accidentIds }.sortedWith(compareBy({ it.version }, { it.id }))

    fun view(certificates: List<ResidualDisabilityCertificate>, accidents: Map<Long, PatientTrafficAccident>): List<ResidualCertificateView> {
        if (certificates.isEmpty()) return emptyList()
        val findings = ResidualDisabilityFindingTable.list { ResidualDisabilityFindingTable.residualDisabilityCertificateId inList certificates.map { it.id } }.sortedBy { it.sortOrder }.groupBy { it.residualDisabilityCertificateId }
        val doctors = StaffTable.listByIds(certificates.map { it.doctorId }.toSet())
        return certificates.map {
            val accident = accidents.getValue(it.patientTrafficAccidentId)
            val isCurrent = accident.status == PatientTrafficAccidentStatus.症状固定 && accident.endedOn == it.symptomFixedOn
            ResidualCertificateView(it, findings[it.id].orEmpty(), doctors.getValue(it.doctorId).name, it.status == ResidualDisabilityCertificateStatus.確定 && !isCurrent)
        }
    }

    fun view(certificate: ResidualDisabilityCertificate): ResidualCertificateView =
        view(listOf(certificate), mapOf(certificate.patientTrafficAccidentId to PatientTrafficAccidentTable.get(certificate.patientTrafficAccidentId))).single()

    private fun requireFixed(accident: PatientTrafficAccident): LocalDate =
        accident.endedOn.takeIf { accident.status == PatientTrafficAccidentStatus.症状固定 } ?: reject("後遺障害診断書は、症状固定を登録した事故だけで作れます", "BR-359")

    fun prepare(accident: PatientTrafficAccident, care: AccidentCare): ResidualCertificateDraft {
        val fixedOn = requireFixed(accident)
        val all = of(listOf(accident.id))
        val existing = (all.lastOrNull { it.status == ResidualDisabilityCertificateStatus.下書き } ?: all.lastOrNull { it.status == ResidualDisabilityCertificateStatus.確定 })?.let(::view)
        val recorded = care.daysOf(accident, accident.firstVisitOn, fixedOn)
        if (existing != null) return ResidualCertificateDraft(existing.certificate, existing.findings, existing, accident.accidentDate, recorded)
        val names = AccidentCertificates.diseasesOf(accident).filter { it.startDate <= fixedOn }.joinToString("、") { it.displayName }
        val initial = ResidualDisabilityCertificate(
            0, accident.id, 1, null, fixedOn, null, names, recorded.inpatientFrom, recorded.inpatientTo, recorded.inpatientDays, recorded.outpatientFrom, recorded.outpatientTo, recorded.outpatientActualDays, NONE, "", "", "", 0,
            ResidualDisabilityCertificateStatus.下書き,
        )
        return ResidualCertificateDraft(initial, emptyList(), null, accident.accidentDate, recorded)
    }

    /** [id] が下書きならそれを直し、確定した診断書なら、新しい版の下書きを作る（A4） */
    fun save(accident: PatientTrafficAccident, id: Long?, input: ResidualCertificateInput): ResidualDisabilityCertificate {
        requireDoctor("後遺障害診断書", "BR-359")
        val fixedOn = requireFixed(accident)
        val source = id?.let(ResidualDisabilityCertificateTable::lock)
        if (source != null && source.patientTrafficAccidentId != accident.id) reject("ほかの事故の診断書です")
        if (source?.status == ResidualDisabilityCertificateStatus.差し替え済) reject("差し替えた古い版は直せません。新しい版を直してください")
        val others = of(listOf(accident.id)).filter { it.id != source?.id && it.status != ResidualDisabilityCertificateStatus.差し替え済 }
        if (others.isNotEmpty()) reject("この事故の後遺障害診断書が、すでにあります。その${if (others.any { it.status == ResidualDisabilityCertificateStatus.下書き }) "下書きを直して" else "新しい版を作って"}ください")
        val length = ChronoUnit.DAYS.between(accident.firstVisitOn, fixedOn).toInt() + 1
        validate {
            listOf(input.occupation to 100, input.diseaseNames to 1000, input.preExisting to 1000, input.subjectiveSymptoms to 2000, input.objectiveFindings to 2000, input.prospect to 1000)
                .forEach { (text, max) -> check((text?.length ?: 0) <= max) { "$max 文字までの欄に、${text!!.length} 文字あります" } }
            for ((name, first, last) in listOf(Triple("入院", input.inpatientFrom, input.inpatientTo), Triple("通院", input.outpatientFrom, input.outpatientTo))) check(first == null || last == null || first <= last) { "${name}の末日が、初日より前です" }
            check(input.inpatientDays in 0..length && input.outpatientActualDays in 0..length, "BR-331") { "入院と通院の日数を、初診日から症状固定日までの日数（$length 日）までにしてください" }
            check(input.findings.size <= 999) { "所見は 999 件までにしてください" }
            for (finding in input.findings) {
                check(finding.site.isNotBlank() && finding.site.length <= 100) { "所見の部位を 100 文字までで入力してください" }
                check((finding.movement?.length ?: 0) <= 50 && (finding.description?.length ?: 0) <= 1000) { "運動の種類は 50 文字、所見は 1000 文字までにしてください" }
                check(listOfNotNull(finding.passiveRight, finding.passiveLeft, finding.activeRight, finding.activeLeft).all { it in ANGLES }, "BR-362") { "「${finding.site}」の可動域を、${ANGLES.first} 度から ${ANGLES.last} 度までにしてください" }
            }
        }
        val record = ResidualDisabilityCertificate(
            source?.id ?: 0, accident.id, source?.version ?: 1, source?.replacesId, fixedOn, input.occupation.clean(), input.diseaseNames.trim(), input.inpatientFrom, input.inpatientTo, input.inpatientDays,
            input.outpatientFrom, input.outpatientTo, input.outpatientActualDays, input.preExisting.trim(), input.subjectiveSymptoms.trim(), input.objectiveFindings.trim(), input.prospect.trim(), actor().staffId, ResidualDisabilityCertificateStatus.下書き,
        )
        val saved = when (source?.status) {
            null -> ResidualDisabilityCertificateTable.add(record)
            ResidualDisabilityCertificateStatus.確定 -> ResidualDisabilityCertificateTable.add(record.copy(id = 0, version = source.version + 1, replacesId = source.id))
            else -> ResidualDisabilityCertificateTable.save(record)
        }
        ResidualDisabilityFindingTable.list { ResidualDisabilityFindingTable.residualDisabilityCertificateId eq saved.id }.forEach { ResidualDisabilityFindingTable.remove(it.id) }
        ResidualDisabilityFindingTable.addAll(input.findings.mapIndexed { i, it ->
            val isMotion = it.kind == ResidualDisabilityFindingKind.関節の可動域
            ResidualDisabilityFinding(
                0, saved.id, it.kind, it.site.trim(), it.movement.clean().takeIf { isMotion }, it.passiveRight.takeIf { isMotion }, it.passiveLeft.takeIf { isMotion }, it.activeRight.takeIf { isMotion }, it.activeLeft.takeIf { isMotion },
                it.description.clean(), i + 1,
            )
        })
        return saved
    }

    private fun String?.clean() = this?.trim()?.ifEmpty { null }

    /** 手順 6・7 */
    fun confirm(id: Long, storage: FileStorage): ResidualDisabilityCertificate {
        requireDoctor("後遺障害診断書の確定", "BR-359")
        val accidentId = ResidualDisabilityCertificateTable.get(id).patientTrafficAccidentId
        val accident = PatientTrafficAccidentTable.lock(accidentId)
        val draft = ResidualDisabilityCertificateTable.lock(id)
        if (draft.status != ResidualDisabilityCertificateStatus.下書き) reject("この診断書は、すでに確定しています。直すときは、新しい版を作ってください")
        if (draft.doctorId != actor().staffId) reject("この診断書を書く医師だけが確定できます。代わるときは、自分の名前で下書きを保存し直してください")
        val fixedOn = requireFixed(accident)
        val findings = ResidualDisabilityFindingTable.list { ResidualDisabilityFindingTable.residualDisabilityCertificateId eq id }.sortedBy { it.sortOrder }
        validate {
            check(draft.symptomFixedOn == fixedOn, "BR-360") { "事故の症状固定日が $fixedOn に変わっています。下書きを保存し直してください" }
            for ((name, text) in listOf("傷病名" to draft.diseaseNames, "自覚症状" to draft.subjectiveSymptoms, "他覚的な所見と検査の結果" to draft.objectiveFindings, "今後の見通し" to draft.prospect)) check(text.isNotBlank()) { "${name}を入力してください" }
            check(draft.preExisting.isNotBlank()) { "前からあった障害を入力してください。なければ「なし」と書きます" }
            for (finding in findings) problemOf(finding)?.let { add(it, "BR-362") }
        }
        draft.replacesId?.let(ResidualDisabilityCertificateTable::lock)?.let { ResidualDisabilityCertificateTable.save(it.copy(status = ResidualDisabilityCertificateStatus.差し替え済)) }
        val confirmed = ResidualDisabilityCertificateTable.save(draft.copy(status = ResidualDisabilityCertificateStatus.確定, confirmedAt = AppClock.now()))
        val stored = storage.save(institutionId(), "application/pdf", SimplePdf.of("自動車損害賠償責任保険後遺障害診断書", printed(documentOf(confirmed))).inputStream())
        val file = PatientFileTable.add(PatientFile(0, accident.patientId, null, "後遺障害診断書 ${draft.symptomFixedOn}（第 ${draft.version} 版）", null, stored.mimeType, stored.key, AppClock.now()))
        return ResidualDisabilityCertificateTable.save(confirmed.copy(patientFileId = file.id))
    }

    /** 可動域は、けがをした側としない側の両方。他動の値を基本とし、自動の値だけのときは理由を書く（BR-362） */
    private fun problemOf(finding: ResidualDisabilityFinding): String? {
        val name = "「${listOfNotNull(finding.site, finding.movement).joinToString(" ")}」"
        val hasDescription = finding.description != null
        if (finding.kind != ResidualDisabilityFindingKind.関節の可動域) return if (hasDescription) null else "${name}の所見を入力してください"
        fun isHalf(right: Int?, left: Int?) = (right == null) != (left == null)
        return when {
            finding.movement == null -> "${name}の運動の種類（屈曲、伸展など）を入力してください"
            isHalf(finding.passiveRight, finding.passiveLeft) || isHalf(finding.activeRight, finding.activeLeft) -> "${name}の可動域は、左右の両方を入力してください"
            finding.passiveRight == null && finding.activeRight == null -> "${name}の可動域を、左右とも入力してください"
            finding.passiveRight == null && !hasDescription -> "${name}を他動で測れなかった理由を入力してください"
            else -> null
        }
    }

    /** 手順 8：渡した日。患者に渡すときは、同意書がなくてよい（BR-363） */
    fun recordHandover(id: Long, to: ResidualDisabilityCertificateHandedTo, on: LocalDate, accidentInsurerId: Long?): ResidualDisabilityCertificate {
        val certificate = ResidualDisabilityCertificateTable.lock(id)
        if (certificate.status != ResidualDisabilityCertificateStatus.確定) reject("医師が確定した、いちばん新しい診断書だけを渡せます")
        if (on > AppClock.today()) reject("渡した日が未来の日付です")
        if (on < certificate.confirmedAt!!.toJstDate()) reject("渡した日が、診断書を確定した日より前です")
        if (to == ResidualDisabilityCertificateHandedTo.保険会社) requireConsent(certificate, accidentInsurerId, on)
        return ResidualDisabilityCertificateTable.save(certificate.copy(handedOn = on, handedTo = to))
    }

    private fun requireConsent(certificate: ResidualDisabilityCertificate, accidentInsurerId: Long?, on: LocalDate) {
        val accidentId = certificate.patientTrafficAccidentId
        val documents = listOf(AccidentDocument.後遺障害診断書)
        if (accidentInsurerId != null) {
            TrafficAccidents.insurerOf(accidentId, accidentInsurerId)
            return AccidentConsents.require(accidentId, accidentInsurerId, documents, on)
        }
        val consents = AccidentConsents.ofAccidents(listOf(accidentId))
        if (consents.none { AccidentConsents.missing(consents, it.trafficAccidentInsurerId, documents, on).isEmpty() }) reject("「後遺障害診断書」を保険会社に渡すことへの、有効な同意がありません", "BR-340")
    }

    fun document(id: Long, accidentInsurerId: Long?): ResidualCertificateDocument {
        val certificate = ResidualDisabilityCertificateTable.get(id)
        if (certificate.status == ResidualDisabilityCertificateStatus.下書き) reject("医師が確定した診断書だけを印刷できます")
        if (accidentInsurerId != null) requireConsent(certificate, accidentInsurerId, AppClock.today())
        return documentOf(certificate)
    }

    private fun documentOf(certificate: ResidualDisabilityCertificate): ResidualCertificateDocument {
        val accident = PatientTrafficAccidentTable.get(certificate.patientTrafficAccidentId)
        val patient = PatientTable.get(accident.patientId)
        val institution = MedicalInstitutionTable.get(institutionId())
        return ResidualCertificateDocument(
            view(certificate), accident.accidentDate, patient.name, patient.birthDate, patient.address, institution.name, institution.address, institution.phoneNumber, certificate.patientFileId?.let(PatientFileTable::get)?.storageKey,
        )
    }

    private fun printed(document: ResidualCertificateDocument): List<String> = with(document.certificate.certificate) {
        fun span(from: LocalDate?, to: LocalDate?) = if (from == null && to == null) "" else "（${from ?: ""}～${to ?: ""}）"
        fun pair(name: String, right: Int?, left: Int?) = if (right == null) null else "$name 右 $right 度、左 $left 度"
        listOf(
            "氏名　${document.patientName}", "生年月日　${document.patientBirthDate ?: ""}", "住所　${document.patientAddress ?: ""}", "職業　${occupation ?: ""}", "受傷日　${document.accidentDate}", "症状固定日　$symptomFixedOn",
            "入院　$inpatientDays 日${span(inpatientFrom, inpatientTo)}", "通院　実日数 $outpatientActualDays 日${span(outpatientFrom, outpatientTo)}", "", "傷病名", diseaseNames, "", "前からあった障害　$preExisting", "", "自覚症状", subjectiveSymptoms, "",
            "他覚的な所見と検査の結果", objectiveFindings, "", "部位ごとの障害",
        ) + document.certificate.findings.map {
            "　${it.kind}　${listOfNotNull(it.site, it.movement).joinToString(" ")}　${listOfNotNull(pair("他動", it.passiveRight, it.passiveLeft), pair("自動", it.activeRight, it.activeLeft), it.description).joinToString("　")}"
        }.ifEmpty { listOf("　$NONE") } + listOf(
            "", "今後の見通し", prospect, "", "上記のとおり診断します。", "${confirmedAt?.toJstDate() ?: ""}", document.institutionAddress, "${document.institutionName}　${document.institutionPhoneNumber}", "医師　${document.certificate.doctorName}",
        )
    }
}

class ResidualCertificateQuery(private val care: AccidentCare) : Query {
    @GraphQLDescription("UC-089 手順 4：後遺障害診断書の初期値と、記録から数えた日数。症状固定を登録した事故だけで使える")
    fun prepareResidualCertificate(accidentId: Long): ResidualCertificateDraft = ResidualCertificates.prepare(PatientTrafficAccidentTable.get(accidentId), care)

    @GraphQLDescription("UC-089 手順 8：印刷する後遺障害診断書。保険会社に渡すときは accidentInsurerId を付ける。後遺障害診断書を含む、有効な同意がなければ断る（BR-340、BR-363）")
    fun residualCertificate(id: Long, accidentInsurerId: Long? = null): ResidualCertificateDocument = ResidualCertificates.document(id, accidentInsurerId)
}

class TreatmentEndMutation(private val storage: FileStorage) : Mutation {
    @GraphQLDescription("UC-089 手順 1、A1、A2、A4：医師が、治癒、症状固定、転医、中止、死亡と、その日付を登録する。治癒、転医、中止、死亡では、続いている事故の病名に転帰を付ける。" +
        "登録した後に直すときは changedReason が要り、前の日付と理由が endChangedReason に残る（BR-360）。まだ請求していない診療月は accidentMonths、請求の期限は deadlines で分かる")
    fun endAccidentTreatment(accidentId: Long, status: PatientTrafficAccidentStatus, on: LocalDate, changedReason: String? = null): TrafficAccidentView =
        TrafficAccidents.view(listOf(TreatmentEnds.end(accidentId, status, on, changedReason))).single()

    @GraphQLDescription("UC-089 A6：医師が、終わりを登録した事故を「治療中」に戻す。reason は必須で、前の状態と日付と一緒に endChangedReason に残る（BR-360）。終わりと一緒に付けた病名の転帰は消し、別に付けた転帰は変えない。" +
        "後遺障害診断書を確定していたら断る。下書きは残る")
    fun resumeAccidentTreatment(accidentId: Long, reason: String): TrafficAccidentView = TrafficAccidents.view(listOf(TreatmentEnds.resume(accidentId, reason))).single()

    @GraphQLDescription("UC-089 手順 5：医師が、後遺障害診断書の下書きを保存する。id に下書きを渡すと直し、確定した診断書を渡すと、新しい版の下書きを作る（A4）")
    fun saveResidualCertificate(accidentId: Long, input: ResidualCertificateInput, id: Long? = null): ResidualCertificateView = ResidualCertificates.view(ResidualCertificates.save(PatientTrafficAccidentTable.lock(accidentId), id, input))

    @GraphQLDescription("UC-089 手順 6～8：医師が後遺障害診断書を確定し、PDF を患者ファイルに保存する。前の版は「差し替え済」になる")
    fun confirmResidualCertificate(id: Long): ResidualCertificateView = ResidualCertificates.view(ResidualCertificates.confirm(id, storage))

    @GraphQLDescription("UC-089 手順 8：後遺障害診断書を渡した相手と日を記録する。保険会社に渡すときは、後遺障害診断書を含む有効な同意が要る（BR-363）。accidentInsurerId を付けると、その保険会社への同意を確かめる")
    fun recordResidualCertificateHandover(id: Long, to: ResidualDisabilityCertificateHandedTo, on: LocalDate, accidentInsurerId: Long? = null): ResidualCertificateView =
        ResidualCertificates.view(ResidualCertificates.recordHandover(id, to, on, accidentInsurerId))
}
