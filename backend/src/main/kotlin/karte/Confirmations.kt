package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.generator.annotations.GraphQLName
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

@GraphQLName("ConfirmationRequest")
@GraphQLDescription("職員が診療録または傷病名を変更した後、担当医に送る確認の依頼。")
data class ConfirmationRequestView(
    val id: Long,
    @GraphQLDescription("患者") val patientId: Long,
    @GraphQLDescription("対象の記録") val clinicalDocumentId: Long?,
    @GraphQLDescription("対象の傷病名") val patientDiseaseId: Long?,
    @GraphQLDescription("変更した職員") val requestedBy: Long,
    @GraphQLDescription("担当医") val doctorId: Long,
    @GraphQLDescription("状態") val status: ConfirmationRequestStatus,
    @GraphQLDescription("処理日時") val decidedAt: OffsetDateTime?,
    @GraphQLDescription("変更前の内容。破棄したときに戻す。新しく作ったものなら空") val previousContent: String?,
    val patient: Patient,
    @GraphQLDescription("氏名の横に出す、アレルギーと感染症の注意（BR-223）") val alerts: PatientAlerts,
    @GraphQLDescription("変更した職員の氏名") val requestedByName: String,
    @GraphQLDescription("診療録の今の本文。傷病名の依頼と、破棄してなくなった診療録では空（BR-275）") val currentContent: String?,
    @GraphQLDescription("傷病名の今の名称。診療録の依頼と、破棄してなくなった傷病名では空（BR-275）") val diseaseName: String?,
    @GraphQLDescription("傷病名の今の開始日") val diseaseStartDate: LocalDate?,
    @GraphQLDescription("職員が最後に変更した日時。日時を残す前に作った傷病名の依頼では空（BR-275）") val editedAt: OffsetDateTime?,
    @GraphQLDescription("外来と入院のどちらか。傷病名では、今の入外区分。破棄してなくなった傷病名では空（BR-275）") val scope: PatientDiseaseScope?,
)

/** 職員が変更した診療録と傷病名を、医師が確認する（BR-059、BR-113）。診療録と傷病名の操作から使う */
object Confirmations {
    fun openOfDocument(documentId: Long): ConfirmationRequest? = open { ConfirmationRequestTable.clinicalDocumentId eq documentId }
    fun openOfDisease(diseaseId: Long): ConfirmationRequest? = open { ConfirmationRequestTable.patientDiseaseId eq diseaseId }

    private fun open(target: () -> Op<Boolean>): ConfirmationRequest? =
        ConfirmationRequestTable.list { target() and (ConfirmationRequestTable.status eq ConfirmationRequestStatus.未確認) }.singleOrNull()

    /** 確認の前に重ねて変更しても、依頼は 1 件のままとし、最初の変更の前の内容を残す */
    fun requestForDocument(document: ClinicalDocument, doctorId: Long, previous: String?) {
        request(openOfDocument(document.id), ConfirmationRequest(0, document.patientId, document.id, null, actor().staffId, doctorId, ConfirmationRequestStatus.未確認, null, previous))
    }

    fun requestForDisease(disease: PatientDisease, doctorId: Long, previous: String?) {
        request(openOfDisease(disease.id), ConfirmationRequest(0, disease.patientId, null, disease.id, actor().staffId, doctorId, ConfirmationRequestStatus.未確認, null, previous))
    }

    private fun request(open: ConfirmationRequest?, new: ConfirmationRequest) {
        if (open == null) ConfirmationRequestTable.add(new.copy(editedAt = AppClock.now())) else ConfirmationRequestTable.save(open.copy(editedAt = AppClock.now()))
    }

    fun view(request: ConfirmationRequest): ConfirmationRequestView = view(listOf(request)).single()

    /** 一覧で使うので、患者、職員、診療録、傷病名を、それぞれまとめて読む */
    fun view(requests: List<ConfirmationRequest>): List<ConfirmationRequestView> {
        val patients = PatientTable.listByIds(requests.map { it.patientId })
        val alerts = Precautions.alerts(patients.keys)
        val staff = StaffTable.listByIds(requests.map { it.requestedBy })
        val documents = ClinicalDocumentTable.listByIds(requests.mapNotNull { it.clinicalDocumentId })
        val diseases = PatientDiseaseTable.listByIds(requests.mapNotNull { it.patientDiseaseId })
        return requests.map {
            val disease = it.patientDiseaseId?.let(diseases::get)
            val document = it.clinicalDocumentId?.let(documents::get)
            val scope = document?.let { found -> if (found.sessionId != null) PatientDiseaseScope.外来 else PatientDiseaseScope.入院 } ?: disease?.scope
            ConfirmationRequestView(
                it.id, it.patientId, it.clinicalDocumentId, it.patientDiseaseId, it.requestedBy, it.doctorId, it.status, it.decidedAt, it.previousContent,
                patients.getValue(it.patientId), alerts.getValue(it.patientId), staff.getValue(it.requestedBy).name, document?.takeIf { found -> found.status != ClinicalDocumentStatus.削除済 }?.content,
                disease?.displayName, disease?.startDate, it.editedAt, scope,
            )
        }
    }

    fun close(request: ConfirmationRequest, status: ConfirmationRequestStatus): ConfirmationRequest =
        ConfirmationRequestTable.save(request.copy(status = status, decidedAt = AppClock.now()))

    /** 担当医が確認する。担当医が退職した後は、別の医師が確認する */
    fun requireDecider(doctorId: Long, rule: String) {
        requireDoctor("承認", rule)
        if (actor().staffId == doctorId) return
        if (AppClock.today() in StaffTable.get(doctorId).employment) reject("担当医が確認します。担当医が退職した後だけ、別の医師が確認できます", rule)
    }

    fun decide(id: Long, isApproved: Boolean): ConfirmationRequest {
        val request = ConfirmationRequestTable.lock(id)
        if (request.status != ConfirmationRequestStatus.未確認) reject("この依頼は処理済みです")
        requireDecider(request.doctorId, "BR-113")
        request.clinicalDocumentId?.let { OutpatientRecords.decide(it, isApproved, request.previousContent) }
        val hasDisease = request.patientDiseaseId?.let { Diseases.decide(it, isApproved, request.previousContent) } ?: true
        val status = if (isApproved) ConfirmationRequestStatus.承認済 else ConfirmationRequestStatus.破棄済
        // 新しく作った傷病名を破棄したときは、傷病名がなくなり、依頼だけが残る
        return close(if (hasDisease) request else request.copy(patientDiseaseId = null), status)
    }
}
