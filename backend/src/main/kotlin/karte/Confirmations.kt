package com.sunlightjetrans.henrypoc.karte

import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.actor
import com.sunlightjetrans.henrypoc.common.reject
import com.sunlightjetrans.henrypoc.common.requireDoctor
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

/** 職員が変更した診療録と傷病名を、医師が確認する（BR-059、BR-113）。診療録と傷病名の操作から使う */
object Confirmations {
    fun openOfDocument(documentId: Long): ConfirmationRequest? = open { ConfirmationRequestTable.clinicalDocumentId eq documentId }
    fun openOfDisease(diseaseId: Long): ConfirmationRequest? = open { ConfirmationRequestTable.patientDiseaseId eq diseaseId }

    private fun open(target: () -> Op<Boolean>): ConfirmationRequest? =
        ConfirmationRequestTable.list { target() and (ConfirmationRequestTable.status eq ConfirmationRequestStatus.未確認) }.singleOrNull()

    /** 確認の前に重ねて変更しても、依頼は 1 件のままとし、最初の変更の前の内容を残す */
    fun requestForDocument(document: ClinicalDocument, doctorId: Long, previous: String?) {
        if (openOfDocument(document.id) != null) return
        ConfirmationRequestTable.add(ConfirmationRequest(0, document.patientId, document.id, null, actor().staffId, doctorId, ConfirmationRequestStatus.未確認, null, previous))
    }

    fun requestForDisease(disease: PatientDisease, doctorId: Long, previous: String?) {
        if (openOfDisease(disease.id) != null) return
        ConfirmationRequestTable.add(ConfirmationRequest(0, disease.patientId, null, disease.id, actor().staffId, doctorId, ConfirmationRequestStatus.未確認, null, previous))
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
